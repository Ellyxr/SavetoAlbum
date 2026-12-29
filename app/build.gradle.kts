plugins {
    id("com.android.application")
}

android {
    namespace = "app.savetoalbum"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "app.savetoalbum"
        minSdk = 29
        targetSdk = 36
        versionCode = 13
        versionName = "1.3"
    }

    signingConfigs {
        // The key file is private and stays outside the project. Back it up: updates need this exact file.
        // It began as Android's standard test key, so its password is the well-known default.
        create("own") {
            storeFile = file("${System.getProperty("user.home")}/savetoalbum.jks")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("own")
        }
        release {
            signingConfig = signingConfigs.getByName("own")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Reads QR codes offline. The only third-party library in the app.
    implementation("com.google.zxing:core:3.5.3")
}
