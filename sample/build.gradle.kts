plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.lab.pureshell.sample"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.lab.pureshell.sample"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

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
}

dependencies {
    // Consume the SDK exactly as an external embedder would: published AAR
    // from a Maven repository (mavenLocal here; Maven Central at GA),
    // NOT the sibling :pureshell-sdk project. Proof of embeddability.
    implementation("io.github.digivasserver-ai:pureshell:1.3.0-rc1")
}
