plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.lab.pureshell"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.digivas.deepsync.pureshell"
        minSdk = 26
        targetSdk = 36
        versionCode = 12
        versionName = "1.4.0-float"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // PTY bridge (.so) and shell binaries arrive via the :pureshell-sdk library
    // dependency below: its jniLibs prebuilt dir and assets merge into this APK,
    // so the demo app dogfoods exactly what embedders consume. (Built outside
    // Gradle with Termux clang — see tools/build_pty.sh; committed in the SDK.)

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
        // The bundled binaries are already-stripped Android ELFs; compressing them
        // buys little and costs a decompress on every cold start.
        jniLibs.useLegacyPackaging = true
    }
}

// (No copyShellBinaries task: app assets point directly at the SDK's committed
//  prebuilt shell binaries via sourceSets above. A copy into src/ made the
//  release lint-model task fail Gradle's implicit-dependency validation.)

dependencies {
    implementation(project(":pureshell-sdk"))
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    // Deliberately NO androidx dependencies in the app itself.
    //
    // 1) The build originally pulled appcompat + core-ktx and died with
    //    "AAPT2 Daemon startup failed" - AAPT2 is a native binary the Gradle daemon
    //    cannot launch inside this proot. Removing the AARs removes the
    //    AarResourcesCompilerTransform step that triggered it.
    // 2) We did not need them anyway: MainActivity extends android.app.Activity and
    //    TerminalView extends android.view.View. AppCompat was only supplying a theme.
    // Result: no AAR resource compilation, no daemon, ~0 extra MB in the APK.
}