import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Customer edition: ./gradlew assembleDebug -Pclient=iry  (name, own application id, and NO
// non-commercial models: the "Hey Jarvis" word model and the VoxCeleb-trained voice model are
// left out, so the wake word and the voice lock are hidden in that build).
val clientName: String? = (project.findProperty("client") as String?)?.takeIf { it.isNotBlank() && it != "false" }

android {
    namespace = "app.shilex.android"
    compileSdk = 35

    defaultConfig {
        applicationId = if (clientName != null) "app.shilex.android.${clientName.lowercase().filter { it.isLetterOrDigit() }}" else "app.shilex.android"
        buildConfigField("String", "ASSISTANT_NAME", "\"${clientName ?: "JARVIS"}\"")
        buildConfigField("boolean", "CLIENT_EDITION", (clientName != null).toString())
        manifestPlaceholders["appLabel"] = clientName ?: "JARVIS"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        // Phones only (ONNX Runtime ships native code per CPU type).
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") + if (project.hasProperty("emulator")) listOf("x86_64") else emptyList() }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The release key never enters the repo: scripts/android_release.py passes its path and
    // password (from the macOS Keychain) as environment variables. Without them the release
    // build is unsigned. Android installs an update only if it is signed with this same key.
    val releaseKeystore = System.getenv("SHILEX_KEYSTORE")
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("SHILEX_KEYSTORE_PASSWORD")
                keyAlias = "jarvis"
                keyPassword = System.getenv("SHILEX_KEYSTORE_PASSWORD")
            }
        }
    }

    // Stable debug signing, so each new build installs as an UPDATE (data and keys kept) instead of
    // needing an uninstall. Only when CI provides the key; otherwise Android's random debug key.
    val debugKeystore = System.getenv("SHILEX_DEBUG_KEYSTORE")?.takeIf { it.isNotBlank() }
    if (debugKeystore != null) {
        signingConfigs.create("stableDebug") {
            storeFile = file(debugKeystore)
            storePassword = System.getenv("SHILEX_DEBUG_KEYSTORE_PASSWORD")
            keyAlias = "jarvis"
            keyPassword = System.getenv("SHILEX_DEBUG_KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        debug {
            if (debugKeystore != null) signingConfig = signingConfigs.getByName("stableDebug")
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // SpeexDSP's echo canceller (BSD), built from src/main/cpp.
    ndkVersion = "27.0.12077973"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    // Android calls such as Log do nothing in local unit tests instead of throwing.
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.okhttp)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    // On-device wake word (openWakeWord ONNX models), MIT licence.
    implementation(libs.onnxruntime.android)
    // Offline speech for local commands (Vosk, Apache 2.0); the model comes from fetchVoskModel.
    implementation(libs.vosk.android)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    // Android's own org.json is a stub in local unit tests.
    testImplementation(libs.org.json)
}

// Vosk's small Indian-English model (Apache 2.0, 36 MB zip): too big for git, so it is
// downloaded once at build time and checked against a pinned SHA-256.
val voskModel = "vosk-model-small-en-in-0.4"
val voskSha256 = "20663dcac4d5cb783a579c54d98339344a688e4ec6e1b4a4b059fd1235454cc7"
val voskAssets = layout.buildDirectory.dir("generated/vosk-assets")

val fetchVoskModel by tasks.registering {
    val out = voskAssets.get().asFile
    outputs.dir(out)
    doLast {
        if (out.resolve("vosk/am/final.mdl").exists()) return@doLast
        val zip = temporaryDir.resolve("$voskModel.zip")
        uri("https://alphacephei.com/vosk/models/$voskModel.zip").toURL().openStream().use { input ->
            zip.outputStream().use { input.copyTo(it) }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(zip.readBytes())
            .joinToString("") { "%02x".format(it) }
        check(digest == voskSha256) { "Vosk model download doesn't match its pinned hash ($digest)" }
        project.copy {
            from(zipTree(zip))
            into(out)
            exclude("**/README")
            eachFile { path = path.replaceFirst(voskModel, "vosk") }
            includeEmptyDirs = false
        }
    }
}

android.sourceSets["main"].assets.srcDir(voskAssets)
tasks.named("preBuild") { dependsOn(fetchVoskModel) }

// WeSpeaker ResNet34 speaker model (ONNX, 26 MB, from the sherpa-onnx model releases) for the
// "only wake for my voice" lock. Downloaded once at build time, pinned by SHA-256, debug builds only
// (the pretrained weights come from VoxCeleb, so check their terms before a release build).
val speakerSha256 = "6928c40c3b5c695352998c261cb6f2250c4e52a991e324c0f63c2e10fe7c31f8"
val speakerAssets = layout.buildDirectory.dir("generated/speaker-assets")

val fetchSpeakerModel by tasks.registering {
    val out = speakerAssets.get().asFile
    outputs.dir(out)
    doLast {
        val target = out.resolve("speaker/wespeaker.onnx")
        fun digest() = MessageDigest.getInstance("SHA-256").digest(target.readBytes()).joinToString("") { "%02x".format(it) }
        if (target.exists() && digest() == speakerSha256) return@doLast
        target.parentFile.mkdirs()
        uri("https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/wespeaker_en_voxceleb_resnet34.onnx")
            .toURL().openStream().use { input -> target.outputStream().use { input.copyTo(it) } }
        check(digest() == speakerSha256) { "Speaker model download doesn't match its pinned hash (${digest()})" }
    }
}

if (clientName == null) {
    android.sourceSets["debug"].assets.srcDir(speakerAssets)
    tasks.named("preBuild") { dependsOn(fetchSpeakerModel) }
} else {
    // Customer edition: nothing from src/debug/assets (wake word models) and no speaker model.
    android.sourceSets["debug"].assets.setSrcDirs(emptyList<File>())
}
