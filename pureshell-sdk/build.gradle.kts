plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("maven-publish")
    id("signing")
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

// Placeholder javadoc jar: Central staging requires a javadoc artifact.
// Kotlin sources produce no javadoc, so this packs the java sources dir as-is;
// replace with a Dokka jar at GA (also needs GPG + Sonatype, below).
val javadocJar = tasks.register<Jar>("javadocJar") {
    archiveClassifier.set("javadoc")
    from("src/main/java")
}

// Maven publication: io.github.digivasserver-ai:pureshell:1.3.0-rc1
// Publish locally:  ./gradlew :pureshell-sdk:publishReleasePublicationToMavenLocal
// Publish to Central staging (CI, on v* tags):
//   :pureshell-sdk:publishReleasePublicationToSonatypeRepository
//   needs -Psigning.keyId/-Psigning.password/-Psigning.secretKeyRingFile=<abs path>
//   and OSSRH_USERNAME/OSSRH_PASSWORD (or -PmavenCentralUsername/-PmavenCentralPassword).
// Version decision (2026-12-15): the public surface widened deliberately —
// TerminalEmulator/KeyEncoder/ShellSession promoted from internal to public
// (see api.txt), so the coordinate moves 1.2.0-rc4 -> 1.3.0-rc1 (minor bump:
// additive API, no breaking change to the frozen PureShell facade).
publishing {
    publications {
        // Deferred to afterEvaluate below: bundleReleaseAar is registered by AGP
        // after script evaluation, so registering the publication eagerly fails
        // with "Task with name 'bundleReleaseAar' not found".
    }
    repositories {
        mavenLocal()
        // Named "sonatype" so publishReleasePublicationToSonatypeRepository
        // exists (CI's publish-maven job). OSSRH itself is EOL (2025-06-30) —
        // this is Sonatype's OSSRH Staging API compatibility endpoint, which
        // accepts the classic Nexus-style maven-publish deploy and translates
        // it to the Central Portal Publisher API. Credentials are the Portal
        // User Token pair (OSSRH_USERNAME/OSSRH_PASSWORD env hold those values;
        // old OSSRH tokens return 401). Never from version control.
        maven {
            name = "sonatype"
            url = uri("https://ossrh-staging-api.central.sonatype.com/service/local/staging/deploy/maven2/")
            credentials {
                username = (findProperty("mavenCentralUsername") ?: System.getenv("OSSRH_USERNAME"))?.toString()
                password = (findProperty("mavenCentralPassword") ?: System.getenv("OSSRH_PASSWORD"))?.toString()
            }
        }
    }
}

// Signing is property-driven: the signing plugin reads -Psigning.keyId,
// -Psigning.password and -Psigning.secretKeyRingFile (absolute path) from the
// project properties automatically. The sign() call below is conditional on
// signing.keyId being present, so local/mavenLocal builds stay unsigned and
// never require a keyring.

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
            groupId = "io.github.digivasserver-ai"
            artifactId = "pureshell"
            version = "1.3.0-rc1"
            artifact(tasks.named("bundleReleaseAar"))
            artifact(sourceJar) { classifier = "sources" }
            artifact(javadocJar) { classifier = "javadoc" }
            pom {
                name.set("PureShell")
                description.set("Shell as a Capability for Android — Apache-2.0 embeddable SDK with PTY/JNI, terminal session/emulator, dual shell modes. No root, no proot, no GPL.")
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
    if (findProperty("signing.keyId") != null) {
        signing { sign(publishing.publications["release"]) }
    }
}

dependencies {
    // Deliberately NO androidx dependencies in the SDK itself - pure Android SDK only.
    // Test-only dependencies are used by the contract instrumentation tests.
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}
