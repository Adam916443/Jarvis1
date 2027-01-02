package app.shilex.android.api

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import app.shilex.android.Branding
import app.shilex.android.Diag
import app.shilex.android.data.KeyVault
import app.shilex.android.telegram.TelegramAgent
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/** A small, authenticated HTTP API bound to the phone's Wi-Fi address only. */
class LocalApiServer(context: Context) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val clients = ConcurrentHashMap.newKeySet<Socket>()
    private val semaphore = Semaphore(MAX_CLIENTS)
    private val agent = TelegramAgent(app, okhttp3.OkHttpClient())
    private val agentLock = Mutex()
    @Volatile private var listener: ServerSocket? = null
    @Volatile private var listenJob: Job? = null

    @Synchronized
    fun start() {
        if (listenJob?.isActive == true) return
        listenJob = scope.launch { listen() }
    }

    @Synchronized
    fun stop() {
        listenJob?.cancel()
        listenJob = null
        runCatching { listener?.close() }
        listener = null
        clients.forEach { runCatching { it.close() } }
        clients.clear()
        _status.value = "Off"
    }

    private suspend fun listen() = coroutineScope {
        while (isActive) {
            val address = wifiAddress(app)
            if (address == null) {
                _status.value = "Waiting for Wi-Fi"
                delay(RETRY_MS)
                continue
            }
            val server = ServerSocket()
            try {
                server.reuseAddress = true
                server.soTimeout = ACCEPT_TIMEOUT_MS
                server.bind(InetSocketAddress(address, PORT), MAX_CLIENTS)
                listener = server
                _status.value = "Listening at http://${address.hostAddress}:$PORT"
                while (isActive && wifiAddress(app) == address) {
                    val client = try {
                        server.accept()
                    } catch (_: SocketTimeoutException) {
                        continue
                    }
                    if (!semaphore.tryAcquire()) {
                        runCatching { respond(client, 503, error("busy", "Too many active requests.")) }
                        runCatching { client.close() }
                        continue
                    }
                    clients += client
                    launch {
                        try {
                            serve(client)
                        } finally {
                            clients.remove(client)
                            runCatching { client.close() }
                            semaphore.release()
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocketException) {
                if (isActive) {
                    Diag.w("local api: socket stopped (${e.javaClass.simpleName})")
                }
            } catch (e: IOException) {
                if (isActive) {
                    Diag.w("local api: listen failed (${e.javaClass.simpleName})")
                    _status.value = "Waiting for Wi-Fi"
                }
            } finally {
                if (listener === server) listener = null
                runCatching { server.close() }
            }
            delay(RETRY_MS)
        }
    }

    private suspend fun serve(socket: Socket) {
        socket.soTimeout = CLIENT_TIMEOUT_MS
        try {
            val input = socket.getInputStream()
            val requestLine = readLine(input, MAX_LINE_BYTES)
            val pieces = requestLine.split(' ', limit = 3)
            if (pieces.size != 3 || pieces[2] != "HTTP/1.1") {
                respond(socket, 400, error("bad_request", "Expected an HTTP/1.1 request."))
                return
            }
            val headers = readHeaders(input)
            val token = KeyVault(app).read(KeyVault.LOCAL_API_TOKEN)
            val supplied = headers["authorization"]?.removePrefix("Bearer ")
            if (token.isNullOrBlank() || supplied == null || !constantTimeEquals(token, supplied)) {
                respond(socket, 401, error("unauthorized", "Use the configured bearer token."))
                return
            }
            val path = pieces[1].substringBefore('?')
            if (pieces[0] == "GET" && path == "/v1/health") {
                respond(socket, 200, JSONObject().put("ok", true).put("assistant", Branding.ASSISTANT_NAME))
                return
            }
            if (pieces[0] != "POST") {
                respond(socket, 405, error("method_not_allowed", "Use POST for assistant requests."))
                return
            }
            if (path !in setOf("/v1/chat", "/v1/voice")) {
                respond(socket, 404, error("not_found", "Unknown API endpoint."))
                return
            }
            if (!headers["content-type"].orEmpty().lowercase(Locale.ROOT).startsWith("application/json")) {
                respond(socket, 415, error("unsupported_media_type", "Send application/json."))
                return
            }
            if (headers.containsKey("transfer-encoding")) {
                respond(socket, 400, error("bad_request", "Chunked transfer encoding is not supported."))
                return
            }
            val length = headers["content-length"]?.toIntOrNull()
            if (length == null || length < 0 || length > MAX_BODY_BYTES) {
                respond(socket, 413, error("body_too_large", "A valid Content-Length is required (maximum 5.5 MB)."))
                return
            }
            val body = readFully(input, length)
            val payload = try {
                JSONObject(String(body, Charsets.UTF_8))
            } catch (_: Exception) {
                respond(socket, 400, error("invalid_json", "Request body must be a JSON object."))
                return
            }
            val reply = agentLock.withLock {
                if (path == "/v1/chat") {
                    val message = payload.opt("message") as? String
                        ?: return@withLock null
                    if (message.isBlank() || message.length > MAX_TEXT_CHARS) return@withLock null
                    agent.reply(message.trim())
                } else {
                    val encoded = payload.opt("audio_base64") as? String
                        ?: return@withLock null
                    if (encoded.length > MAX_AUDIO_BYTES * 4 / 3 + 16) return@withLock null
                    val audio = try {
                        Base64.getDecoder().decode(encoded)
                    } catch (_: IllegalArgumentException) {
                        return@withLock null
                    }
                    if (audio.isEmpty() || audio.size > MAX_AUDIO_BYTES) return@withLock null
                    val mime = (payload.opt("mime_type") as? String)?.takeIf { it.startsWith("audio/") }
                        ?: "audio/ogg"
                    agent.replyToVoice(audio, mime, (payload.opt("caption") as? String).orEmpty())
                }
            }
            if (reply == null) {
                respond(
                    socket,
                    400,
                    error(
                        "invalid_request",
                        if (path == "/v1/chat") "Provide a non-empty message of at most 4,000 characters."
                        else "Provide valid audio_base64 (audio up to 4 MB) and an optional audio mime_type/caption.",
                    ),
                )
            } else {
                respond(socket, 200, JSONObject().put("reply", reply))
            }
        } catch (_: EOFException) {
            runCatching { respond(socket, 400, error("bad_request", "Incomplete HTTP request.")) }
        } catch (e: SocketTimeoutException) {
            runCatching { respond(socket, 408, error("timeout", "Request timed out.")) }
        } catch (e: IOException) {
            runCatching { respond(socket, 400, error("bad_request", "Malformed HTTP request.")) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Diag.w("local api: request failed (${e.javaClass.simpleName})")
            runCatching { respond(socket, 500, error("internal_error", "Request failed.")) }
        }
    }

    private fun readHeaders(input: java.io.InputStream): Map<String, String> {
        val result = linkedMapOf<String, String>()
        var total = 0
        while (true) {
            val line = readLine(input, MAX_LINE_BYTES)
            total += line.length + 2
            if (total > MAX_HEADER_BYTES) throw IOException("headers too large")
            if (line.isEmpty()) return result
            val split = line.indexOf(':')
            if (split <= 0) throw IOException("invalid header")
            val name = line.substring(0, split).trim().lowercase(Locale.ROOT)
            val value = line.substring(split + 1).trim()
            if (name in result) throw IOException("duplicate header")
            result[name] = value
        }
    }

    private fun readLine(input: java.io.InputStream, maxBytes: Int): String {
        val bytes = ByteArrayOutputStream()
        while (bytes.size() <= maxBytes) {
            val next = input.read()
            if (next < 0) throw EOFException()
            if (next == '\n'.code) {
                val line = bytes.toByteArray()
                if (line.isEmpty() || line.last() != '\r'.code.toByte()) throw IOException("invalid line ending")
                return String(line, 0, line.size - 1, Charsets.US_ASCII)
            }
            bytes.write(next)
        }
        throw IOException("line too long")
    }

    private fun readFully(input: java.io.InputStream, length: Int): ByteArray {
        val bytes = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val count = input.read(bytes, offset, length - offset)
            if (count < 0) throw EOFException()
            offset += count
        }
        return bytes
    }

    private fun respond(socket: Socket, status: Int, body: JSONObject) {
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            404 -> "Not Found"
            405 -> "Method Not Allowed"
            408 -> "Request Timeout"
            413 -> "Payload Too Large"
            415 -> "Unsupported Media Type"
            500 -> "Internal Server Error"
            else -> "Service Unavailable"
        }
        val bytes = body.toString().toByteArray(Charsets.UTF_8)
        val output = socket.getOutputStream()
        output.write("HTTP/1.1 $status $reason\r\n".toByteArray(Charsets.US_ASCII))
        output.write("Content-Type: application/json; charset=utf-8\r\n".toByteArray(Charsets.US_ASCII))
        output.write("Content-Length: ${bytes.size}\r\n".toByteArray(Charsets.US_ASCII))
        output.write("Cache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
        output.write(bytes)
        output.flush()
    }

    private fun error(code: String, message: String) = JSONObject().put("error", JSONObject().put("code", code).put("message", message))

    private fun constantTimeEquals(expected: String, received: String): Boolean =
        MessageDigest.isEqual(expected.toByteArray(Charsets.UTF_8), received.toByteArray(Charsets.UTF_8))

    companion object {
        const val PORT = 8765
        private const val MAX_CLIENTS = 4
        private const val MAX_TEXT_CHARS = 4_000
        private const val MAX_AUDIO_BYTES = 4_000_000
        private const val MAX_BODY_BYTES = 5_500_000
        private const val MAX_HEADER_BYTES = 8_192
        private const val MAX_LINE_BYTES = 4_096
        private const val ACCEPT_TIMEOUT_MS = 1_500
        private const val CLIENT_TIMEOUT_MS = 30_000
        private const val RETRY_MS = 2_000L

        private val _status = MutableStateFlow("Off")
        val status: StateFlow<String> = _status.asStateFlow()

        fun newToken(): String {
            val bytes = ByteArray(32)
            SecureRandom().nextBytes(bytes)
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }

        fun baseUrl(context: Context): String? =
            wifiAddress(context.applicationContext)?.let { "http://${it.hostAddress}:$PORT" }

        private fun wifiAddress(context: Context): Inet4Address? {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            return manager.allNetworks.firstNotNullOfOrNull { network ->
                val isWifi = manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                if (!isWifi) null else manager.getLinkProperties(network)?.linkAddresses
                    ?.mapNotNull { it.address as? Inet4Address }
                    ?.firstOrNull { it.isSiteLocalAddress && !it.isLoopbackAddress }
            }
        }
    }
}
