import java.util.Properties

plugins {
    id("com.android.application")
}

// Release signing is read from keystore.properties (not committed).
val keystoreFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystoreFile.exists()) keystoreFile.inputStream().use { load(it) }
}

android {
    namespace = "app.still.launcher"
    compileSdk = 37

    defaultConfig {
        // The code stays in app.still.launcher; the installed ID is under a domain the author controls.
        applicationId = "io.github.sarangvehale.still"
        minSdk = 26
        targetSdk = 37
        versionCode = 29
        versionName = "2.11.0"
    }

    signingConfigs {
        if (keystoreFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }

    dependenciesInfo {
        // No Google-encrypted dependency blob in the APK.
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    // The app itself has no libraries beyond the Kotlin standard library.
    testImplementation("junit:junit:4.13.2")
    // android.jar stubs org.json in local unit tests, so tests need a real one.
    testImplementation("org.json:json:20250517")
}
