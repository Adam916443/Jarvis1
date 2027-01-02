package app.shilex.android.data

import android.content.Context
import android.content.SharedPreferences

/** Plain preferences (no secrets). Defaults match the desktop app. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var model: String
        // The old default (a preview Google now calls legacy) is replaced by the current one.
        get() = prefs.getString("model", DEFAULT_MODEL)?.takeUnless { it == OLD_DEFAULT } ?: DEFAULT_MODEL
        set(value) = prefs.edit().putString("model", value).apply()

    var voice: String
        get() = prefs.getString("voice", "Puck") ?: "Puck"
        set(value) = prefs.edit().putString("voice", value).apply()

    /** "auto", "english", "hindi" or "hinglish", as on desktop. */
    var replyLanguage: String
        get() = prefs.getString("reply_language", "auto") ?: "auto"
        set(value) = prefs.edit().putString("reply_language", value).apply()

    /** Mute the mic while the assistant speaks, unless headphones are in use. */
    var halfDuplex: Boolean
        get() = prefs.getBoolean("half_duplex", true)
        set(value) = prefs.edit().putBoolean("half_duplex", value).apply()

    /** Talk over a reply on the loudspeaker (audio/TalkOver, with the echo canceller). */
    var talkOver: Boolean
        get() = prefs.getBoolean("talk_over", true)
        set(value) = prefs.edit().putBoolean("talk_over", value).apply()

    /** Wave over the proximity sensor to cut a reply off (audio/WaveStop). */
    var waveToStop: Boolean
        get() = prefs.getBoolean("wave_to_stop", true)
        set(value) = prefs.edit().putBoolean("wave_to_stop", value).apply()

    /** Listen on the phone for the wake phrase between sessions (debug builds only for now). */
    var wakeWord: Boolean
        get() = prefs.getBoolean("wake_word", true)
        set(value) = prefs.edit().putBoolean("wake_word", value).apply()

    /** Telegram bot control: on, and the one chat that may command JARVIS (0 = not paired). */
    var telegramOn: Boolean
        get() = prefs.getBoolean("telegram_on", false)
        set(value) = prefs.edit().putBoolean("telegram_on", value).apply()

    var telegramChat: Long
        get() = prefs.getLong("telegram_chat", 0L)
        set(value) = prefs.edit().putLong("telegram_chat", value).apply()

    /** Authenticated API server available only on the phone's Wi-Fi network. */
    var localApiOn: Boolean
        get() = prefs.getBoolean("local_api_on", false)
        set(value) = prefs.edit().putBoolean("local_api_on", value).apply()

    /**
     * Answer "Hey Jarvis" while the phone is locked. Only harmless tools run then
     * (Capabilities.allowedWhileLocked); anything personal waits for the user to unlock.
     */
    var wakeWhenLocked: Boolean
        get() = prefs.getBoolean("wake_when_locked", true)
        set(value) = prefs.edit().putBoolean("wake_when_locked", value).apply()

    /** After the wake word, simple commands run on the phone (no Gemini) when it can hear them. */
    var localCommands: Boolean
        get() = prefs.getBoolean("local_commands", true)
        set(value) = prefs.edit().putBoolean("local_commands", value).apply()

    /**
     * Let local commands use the phone's network speech service when it has no on-device one.
     * Off by default: that service sends the audio to its provider (usually Google).
     */
    var networkSpeech: Boolean
        get() = prefs.getBoolean("network_speech", false)
        set(value) = prefs.edit().putBoolean("network_speech", value).apply()

    /** Learn on the phone how this user uses JARVIS (learn/Habits). */
    var learning: Boolean
        get() = prefs.getBoolean("learning", true)
        set(value) = prefs.edit().putBoolean("learning", value).apply()

    /** Gemini may search Google while answering (news, scores, prices). The question text goes to Google. */
    var googleSearch: Boolean
        get() = prefs.getBoolean("google_search", true)
        set(value) = prefs.edit().putBoolean("google_search", value).apply()

    /** Send the results of scheduled tasks to the paired Telegram chat. Off: Telegram's servers can read those messages. */
    var taskResultsToTelegram: Boolean
        get() = prefs.getBoolean("task_results_telegram", false)
        set(value) = prefs.edit().putBoolean("task_results_telegram", value).apply()

    /** Only the owner's voice wakes JARVIS (speaker/SpeakerLock); needs the voiceprint taught first. */
    var speakerLock: Boolean
        get() = prefs.getBoolean("speaker_lock", false)
        set(value) = prefs.edit().putBoolean("speaker_lock", value).apply()

    /** Strictness of the voice lock: negative = looser, positive = stricter (added to the threshold). */
    var speakerBias: Float
        get() = prefs.getFloat("speaker_bias", 0f)
        set(value) = prefs.edit().putFloat("speaker_bias", value).apply()

    /** The Terms version the user accepted (0 = none yet), and when. */
    var termsVersion: Int
        get() = prefs.getInt("terms_version", 0)
        set(value) = prefs.edit().putInt("terms_version", value).putLong("terms_at", System.currentTimeMillis()).apply()

    /** Screen mode: the landscape layout for a TV or monitor (ui/ScreenHome.kt). */
    var screenMode: Boolean
        get() = prefs.getBoolean("screen_mode", false)
        set(value) = prefs.edit().putBoolean("screen_mode", value).apply()

    /** Home as a chat (true, the default) or as the card dashboard (false). */
    var chatLayout: Boolean
        get() = prefs.getBoolean("chat_layout", true)
        set(value) = prefs.edit().putBoolean("chat_layout", value).apply()

    /** The look of the app (ui/HudThemes.kt): jarvis, stark, matrix, nebula or sunset. */
    var theme: String
        get() = prefs.getString("theme", "jarvis") ?: "jarvis"
        set(value) = prefs.edit().putString("theme", value).apply()

    /** What JARVIS calls the user in its greeting; empty = no name. */
    var userName: String
        get() = prefs.getString("user_name", "") ?: ""
        set(value) = prefs.edit().putString("user_name", value.trim().take(30)).apply()

    /** The first-run setup was finished (or skipped) once. */
    var onboarded: Boolean
        get() = prefs.getBoolean("onboarded", false)
        set(value) = prefs.edit().putBoolean("onboarded", value).apply()

    /** The floating orb over other apps (needs "Display over other apps"). */
    var floatingOrb: Boolean
        get() = prefs.getBoolean("floating_orb", false)
        set(value) = prefs.edit().putBoolean("floating_orb", value).apply()

    /** Where the user last left the floating orb, in screen pixels; -1 = not moved yet. */
    var orbX: Int
        get() = prefs.getInt("orb_x", -1)
        set(value) = prefs.edit().putInt("orb_x", value).apply()

    var orbY: Int
        get() = prefs.getInt("orb_y", -1)
        set(value) = prefs.edit().putInt("orb_y", value).apply()

    /** The last city asked about; weather questions without a city use it. */
    var homeCity: String
        get() = prefs.getString("home_city", "") ?: ""
        set(value) = prefs.edit().putString("home_city", value).apply()

    /** Calls [onChange] after any setting changes, from any screen or the notification. */
    fun watch(onChange: () -> Unit): SharedPreferences.OnSharedPreferenceChangeListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> onChange() }
            .also(prefs::registerOnSharedPreferenceChangeListener)

    fun unwatch(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(listener)

    val speechLanguages: List<String> = listOf("en-IN", "hi-IN")

    companion object {
        const val DEFAULT_MODEL = "gemini-3.8-live"
        private const val OLD_DEFAULT = "gemini-3.1-flash-live-preview"

        /** Tried in this order when Gemini refuses or doesn't know a voice model for this key. */
        val FALLBACK_MODELS = listOf("gemini-3.8-live", "gemini-3.1-flash-live-preview", "gemini-2.5-flash-native-audio-preview-12-2025")
    }
}
