// The native game library is built separately with CMake (see android/README.md),
// because the recompile + shader steps are long and need host tools. Gradle only
// packages the resulting .so files from app/jniLibs/arm64-v8a.
import java.util.Properties

plugins {
    id("com.android.application")
}

// Release signing comes from android/keystore.properties (kept out of git; see INSTALL.md's
// "Building a release" section). Without it, release builds fall back to the debug key, which
// is fine for testing but not for sharing: updates must be signed with the same key.
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "io.github.shadowrecompds"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.shadowrecompds"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        if (keystoreProperties.containsKey("storeFile")) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    sourceSets {
        getByName("main") {
            // SDL's Java glue comes straight from the SDL submodule.
            java.directories += "../../thirdparty/SDL/android-project/app/src/main/java"
            jniLibs.directories += "jniLibs"
        }
    }

    packaging {
        jniLibs {
            // libadrenotools loads the Turnip driver and its hook libraries from
            // nativeLibraryDir, so the libraries must be extracted at install time.
            useLegacyPackaging = true
            keepDebugSymbols += "**/*.so"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
