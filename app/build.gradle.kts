plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Unified private Berry Android release key: env BERRY_KEYSTORE or ~/.berry-keys/berry-android/berry-release.p12.
// The key itself lives only in the private berry-android-signing repo; never commit it here.
val releaseKeystore: File? = run {
    val home = System.getProperty("user.home") ?: ""
    listOfNotNull(
        System.getenv("BERRY_KEYSTORE"),
        System.getenv("BERRY_KEYSTORE_PATH"),
        if (home.isNotBlank()) File(home, ".berry-keys/berry-android/berry-release.p12").absolutePath else null,
    ).map { File(it.replaceFirst(Regex("^~"), home)) }.firstOrNull { it.isFile }
}
val releaseStorePassword: String? = System.getenv("BERRY_KEYSTORE_PASSWORD")
    ?: releaseKeystore?.parentFile?.let { File(it, "password.txt") }?.takeIf { it.isFile }?.readText()?.trim()
val releaseKeyAlias: String = System.getenv("BERRY_KEY_ALIAS") ?: "berry-release"
val releaseKeyPassword: String? = System.getenv("BERRY_KEY_PASSWORD") ?: releaseStorePassword

android {
    namespace = "com.berry.osandroid"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "com.berry.osandroid"
        minSdk = 31
        targetSdk = 36
        versionCode = 10014
        versionName = "0.3.12"
        buildToolsVersion = "37.0.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    signingConfigs {
        if (releaseKeystore != null && releaseStorePassword != null) {
            create("release") {
                storeFile = releaseKeystore
                storeType = "PKCS12"
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }
    buildTypes {
        getByName("debug") {
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
    buildFeatures { compose = true }
    lint { checkReleaseBuilds = false }
    packaging { jniLibs { useLegacyPackaging = true } }
}

kotlin {
    compilerOptions {
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi",
        )
    }
}

dependencies {
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.compose.foundation:foundation:1.13.1")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
