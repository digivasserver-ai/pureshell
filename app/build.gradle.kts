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
        versionCode = 10
        versionName = "1.2.0-deepsync"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The PTY bridge is a JNI .so. It is built OUTSIDE Gradle with the Termux
    // clang (aarch64-linux-android), then dropped in as a prebuilt. Gradle's own
    // externalNativeBuild needs the full NDK (~1GB); this avoids it because Termux's
    // clang already targets the same bionic ABI. See tools/build_pty.sh.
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
        // The bundled binaries are already-stripped Android ELFs; compressing them
        // buys little and costs a decompress on every cold start.
        jniLibs.useLegacyPackaging = true
    }
}

// Copy prebuilt shell binaries from pureshell-sdk module to app assets
tasks.register("copyShellBinaries", Copy::class) {
    from(project(":pureshell-sdk").layout.projectDirectory.dir("src/main/assets/bin"))
    into(layout.projectDirectory.dir("src/main/assets/bin"))
    include("**/sh")
}

// Ensure shell binaries are copied before assembly
afterEvaluate {
    tasks.findByName("assembleDebug")?.dependsOn("copyShellBinaries")
    tasks.findByName("assembleRelease")?.dependsOn("copyShellBinaries")
    // Also declare explicit dependency from merge tasks
    tasks.configureEach {
        if (name.startsWith("merge") && name.endsWith("Assets")) {
            dependsOn("copyShellBinaries")
        }
    }
}

dependencies {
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