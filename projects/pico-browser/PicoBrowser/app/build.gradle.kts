plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.pico.browser"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.pico.browser"
        minSdk = 29
        targetSdk = 34
        versionCode = 2
        versionName = "0.2.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Personal build: signed with the auto-generated debug key so the APK installs directly.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    lint {
        // Don't let a lint warning stop a personal release build.
        checkReleaseBuilds = false
        abortOnError = false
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
    // Only used to switch WebView dark mode on/off. Everything else is plain Android framework code.
    implementation("androidx.webkit:webkit:1.9.0")
    // Pull-to-refresh (tiny; can be switched off in Settings).
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
}
