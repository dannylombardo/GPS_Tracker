plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "com.dannylombardo.gpstracker"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.dannylombardo.gpstracker"
        minSdk = 29
        targetSdk = 36
        versionCode = 11
        versionName = "0.11.0"
    }

    signingConfigs {
        // A fixed debug key checked into the repo, so every APK built by CI can be
        // installed over the previous one without wiping the trip database.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // The Google Play upload key. It's private, so it never goes in the repo: CI gets it from
        // the PLAY_UPLOAD_KEYSTORE_BASE64 and PLAY_UPLOAD_KEYSTORE_PASSWORD secrets (see
        // .github/workflows/android.yml) and passes the decoded file's path here. Play then re-signs
        // the app with Google's own app signing key (Play App Signing).
        create("play") {
            val keystore = System.getenv("PLAY_UPLOAD_KEYSTORE")
            val password = System.getenv("PLAY_UPLOAD_KEYSTORE_PASSWORD")
            if (!keystore.isNullOrBlank() && !password.isNullOrBlank()) {
                storeFile = file(keystore)
                storePassword = password
                keyAlias = System.getenv("PLAY_UPLOAD_KEY_ALIAS") ?: "upload"
                keyPassword = password
            }
        }
    }

    // The map library ships native code for each kind of processor. Phones are ARM
    // (arm64 for anything recent, armeabi-v7a for older ones); x86_64 is only for the emulator.
    val phoneAbis = listOf("arm64-v8a", "armeabi-v7a")
    val emulatorAbis = phoneAbis + "x86_64"

    buildTypes {
        // The APK people install (the "latest" release link). R8 strips the code and
        // resources the app never uses, e.g. the thousands of unused Material icons.
        // It's signed with the same key as the old debug downloads, so it installs as an
        // update over them and keeps every drive.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
            ndk { abiFilters += phoneAbis }
        }
        debug {
            ndk { abiFilters += emulatorAbis }
        }
        // The Google Play build: the same shrunk app as release, as an app bundle (bundlePlay)
        // signed with the private upload key. Play builds can't install over the GitHub download
        // (different key), so moving over means Settings > Export & backup, then restore.
        create("play") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            val upload = signingConfigs.getByName("play")
            signingConfig = if (upload.storeFile != null) upload else null
        }
        // The release build, but debuggable and with emulator code, so CI can run the
        // shrunk app on an emulator (screenshots) and catch anything R8 removed by mistake.
        create("qa") {
            initWith(getByName("release"))
            isDebuggable = true
            matchingFallbacks += "release"
            ndk {
                abiFilters.clear()
                abiFilters += emulatorAbis
            }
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
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.maplibre)

    testImplementation(libs.junit)
    // The real org.json, since Android's copy is only stubs in plain unit tests.
    testImplementation(libs.org.json)
}
