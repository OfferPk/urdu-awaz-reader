plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "pk.offer.urduawaz"
    compileSdk = 34

    defaultConfig {
        applicationId = "pk.offer.urduawaz"
        minSdk = 26
        targetSdk = 34
        versionCode = 12
        versionName = "2.1"
    }

    // One fixed signing key for every version, from v1.0 onward, so each new
    // APK installs over the old one. app/debug.keystore is a standard Android
    // debug keystore (password "android", alias "androiddebugkey") committed
    // on purpose, the same approach as Breach Watch. NEVER replace this file:
    // a different key would break update-over-install for everyone.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storeType = "PKCS12"
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            storeFile = file("debug.keystore")
            storeType = "PKCS12"
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Framework only at runtime: no AndroidX, no Compose, no network library.
    // The app has no INTERNET permission, so nothing can leave the phone.
    testImplementation("junit:junit:4.13.2")
}
