// The native game library is built separately with CMake (see android/README.md),
// because the recompile + shader steps are long and need host tools. Gradle only
// packages the resulting .so files from app/jniLibs/arm64-v8a.
plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.shadowrecompds"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.shadowrecompds"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-m1"
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Sideload builds: sign with the debug key until a release key exists.
            signingConfig = signingConfigs.getByName("debug")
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
