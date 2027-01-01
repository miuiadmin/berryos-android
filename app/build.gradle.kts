plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.berry.osandroid"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "com.berry.osandroid"
        minSdk = 31
        targetSdk = 36
        versionCode = 10000
        versionName = "0.1.0"
        buildToolsVersion = "37.0.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    signingConfigs {
        create("release") {
            // Unified Berry Android release key (same key as berry-ipa-runtime; see docs/signing.md).
            storeFile = rootProject.file("keystore/berry-release.p12")
            storeType = "PKCS12"
            storePassword = System.getenv("BERRY_KEYSTORE_PASSWORD") ?: "berry-ipa-runtime"
            keyAlias = System.getenv("BERRY_KEY_ALIAS") ?: "berry-release"
            keyPassword = System.getenv("BERRY_KEY_PASSWORD") ?: "berry-ipa-runtime"
            enableV1Signing = true
            enableV2Signing = true
        }
    }
    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("release")
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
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
