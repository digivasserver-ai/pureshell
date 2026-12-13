plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.lab.pureshell"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        targetSdk = 36
    }

    sourceSets["main"].jniLibs.srcDir("src/main/prebuilt")

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        jniLibs.useLegacyPackaging = true
    }
}

dependencies {
    // Deliberately NO androidx dependencies - pure Android SDK only
}
