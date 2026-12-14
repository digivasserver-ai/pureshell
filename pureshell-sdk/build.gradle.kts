plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("maven-publish")
}

android {
    namespace = "dev.lab.pureshell"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testNamespace = "dev.lab.pureshell.test"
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

// Sources jar for the Maven publication (manual artifact wiring below;
// AGP's singleVariant component is not used — see publishing block).
val sourceJar = tasks.register<Jar>("sourceJar") {
    archiveClassifier.set("sources")
    from("src/main/java", "src/main/kotlin")
}

// Maven publication: com.digivas.pureshell:pureshell:1.2.0-rc4
// Publish locally:  ./gradlew :pureshell-sdk:publishReleasePublicationToMavenLocal
// Version decision: coordinates stay at 1.2.0-rc4 (matches existing git tag)
// for the mavenLocal proof; the GA version (1.3.0 candidate — SDK surface is
// new since 1.2.0) is decided at release time, before any Central upload.
// At GA, Central also requires a javadoc jar (Dokka) + GPG signing + Sonatype
// repo — add those then; mavenLocal needs neither.
publishing {
    publications {
        // Deferred to afterEvaluate below: bundleReleaseAar is registered by AGP
        // after script evaluation, so registering the publication eagerly fails
        // with "Task with name 'bundleReleaseAar' not found".
    }
    repositories {
        mavenLocal()
    }
}

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
            groupId = "com.digivas.pureshell"
            artifactId = "pureshell"
            version = "1.2.0-rc4"
            artifact(tasks.named("bundleReleaseAar"))
            artifact(sourceJar) { classifier = "sources" }
            pom {
                name.set("PureShell")
                description.set("Shell as a Capability for Android — Apache-2.0 embeddable SDK with PTY/JNI, local HTTP API, dual shell modes. No root, no proot, no GPL.")
                url.set("https://github.com/digivasserver-ai/pureshell")
                licenses {
                    license {
                        name.set("The Apache License, Version 2.0")
                        url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                        distribution.set("repo")
                    }
                }
                developers {
                    developer {
                        id.set("digivasserver-ai")
                        name.set("Digivas Connect")
                        email.set("hello@digivas.io")
                    }
                }
                scm {
                    connection.set("scm:git:git://github.com/digivasserver-ai/pureshell.git")
                    developerConnection.set("scm:git:ssh://git@github.com/digivasserver-ai/pureshell.git")
                    url.set("https://github.com/digivasserver-ai/pureshell")
                }
            }
        }
    }
}
}

dependencies {
    // Deliberately NO androidx dependencies in the SDK itself - pure Android SDK only.
    // Test-only dependencies are used by the contract instrumentation tests.
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}
