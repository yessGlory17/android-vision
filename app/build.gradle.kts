import java.util.Properties

plugins {
    id("com.android.application")
}

// Release signing key, kept out of version control. See keystore.properties.example.
val keystore = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file ->
    Properties().apply { file.inputStream().use(::load) }
}

android {
    namespace = "dev.kurucan.vision"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.cosmonex.minerva"
        minSdk = 33 // Reliable virtual displays with shell privileges arrived in Android 13.
        targetSdk = 35
        versionCode = 147
        versionName = "1.0.0-rc143"
        // x86_64 is for emulator testing only; the release build ships just the phone ABI.
        ndk { abiFilters += listOf("arm64-v8a") }
    }
    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = rootProject.file(keystore.getProperty("storeFile"))
            storePassword = keystore.getProperty("storePassword")
            keyAlias = keystore.getProperty("keyAlias")
            keyPassword = keystore.getProperty("keyPassword")
        }
    }
    buildTypes {
        debug { ndk { abiFilters += "x86_64" } }
        release {
            isMinifyEnabled = false
            // Without keystore.properties the release build falls back to the debug key so it can still be
            // installed locally. Never distribute an APK signed with the debug key.
            signingConfig = signingConfigs.getByName(if (keystore != null) "release" else "debug")
        }
    }
    buildFeatures { aidl = true; buildConfig = true }
    androidResources { noCompress += "task" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.activity:activity-ktx:1.13.1")
    val camerax = "1.6.2"
    implementation("androidx.camera:camera-core:$camerax")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("com.google.mediapipe:tasks-vision:1.5.0") {
        // Background components meant for model downloads, unused here (the model is bundled):
        // keep them from adding startup permissions and scheduled jobs.
        exclude(group = "androidx.work")
        exclude(group = "com.google.android.play")
    }
    implementation("com.google.ar:core:1.58.0")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    testImplementation("junit:junit:4.13.2")
}
