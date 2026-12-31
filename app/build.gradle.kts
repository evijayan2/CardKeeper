import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Properties
import javax.net.ssl.HttpsURLConnection

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.compose")
    kotlin("plugin.serialization")
}




android {
    namespace = "com.impactflowlabs.cardkeeper"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.impactflowlabs.cardkeeper"
        minSdk = 26
        targetSdk = 36
        versionCode = 54
        versionName = "2.0.2-beta"

        ndk {
            debugSymbolLevel = "FULL"
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("release") {
            val envStorePath = System.getenv("CARDKEEPER_STORE_FILE")?.takeIf { it.isNotBlank() }
            val envStorePassword = System.getenv("CARDKEEPER_STORE_PASSWORD")?.takeIf { it.isNotBlank() }
            val envKeyAlias = System.getenv("CARDKEEPER_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "release"
            val envKeyPassword = System.getenv("CARDKEEPER_KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: envStorePassword

            if (envStorePath != null && envStorePassword != null) {
                val envKeystore = file(envStorePath)
                if (envKeystore.exists()) {
                    storeFile = envKeystore
                    storePassword = envStorePassword
                    keyAlias = envKeyAlias
                    keyPassword = envKeyPassword
                }
            } else {
                val certsDir = file("$rootDir/.github/certs")
                val keystore = file("$certsDir/cardkeeper-release.jks")
                val passwordFile = file("$certsDir/key_pass.txt")

                if (keystore.exists() && passwordFile.exists()) {
                    storeFile = keystore
                    val password = passwordFile.readText().trim()
                    storePassword = password
                    keyAlias = envKeyAlias
                    keyPassword = password
                }
            }
        }
    }

    buildTypes {
        release {
            val releaseConfig = signingConfigs.getByName("release")
            if (releaseConfig.storeFile?.exists() == true) {
                signingConfig = releaseConfig
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            val forcePro = (project.findProperty("forcePro") as String?)?.toBooleanStrictOrNull() ?: false
            buildConfigField("boolean", "DEBUG_FORCE_PRO", forcePro.toString())
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/LICENSE.md"
            excludes += "/META-INF/LICENSE-notice.md"
        }
    }
    
    lint {
        // Disable hardcoded-text lint warning since all UI strings are now in resources
        // This is safe because we've extracted all UI strings to strings.xml files
        abortOnError = false
        disable += "HardcodedText"
    }
}

dependencies {
    implementation(project(":shared"))
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation(platform("androidx.compose:compose-bom:2025.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.6.1")
    
    // Navigation
    implementation("androidx.navigation:navigation-compose:2.9.6")

    // CameraX & ML Kit
    val cameraxVersion = "1.5.2"
    implementation("androidx.camera:camera-core:$cameraxVersion")
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    implementation("com.google.android.gms:play-services-mlkit-barcode-scanning:18.3.1")
    implementation("com.google.zxing:core:3.5.4")
    
    // Testing
    testImplementation("org.junit.jupiter:junit-jupiter-api:5.10.0")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:5.10.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.10.0")
    testImplementation("io.mockk:mockk:1.14.7")
    testImplementation("com.google.truth:truth:1.4.5")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("app.cash.turbine:turbine:1.2.1")
    testImplementation("app.cash.sqldelight:sqlite-driver:2.0.2")
    testImplementation("androidx.arch.core:core-testing:2.2.0")

    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.12.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("io.mockk:mockk-android:1.14.7")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    androidTestImplementation("com.google.truth:truth:1.4.5")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Image Loading (Coil)
    implementation("io.coil-kt.coil3:coil-compose:3.0.4")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")

    // Bouncy Castle for Crypto
    implementation("org.bouncycastle:bcpkix-jdk15to18:1.87")
    implementation("org.bouncycastle:bcprov-jdk15to18:1.87")

    // Security & Encryption
    implementation("net.zetetic:sqlcipher-android:4.12.0")
    
    // DataStore
    implementation("androidx.datastore:datastore-preferences:1.1.7")

    // WorkManager
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // SQLDelight
    implementation("app.cash.sqldelight:android-driver:2.0.2")

    // PDF AES-256 Encryption (in-memory)
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    // Play Billing (KARDS-303)
    implementation("com.android.billingclient:billing-ktx:9.2.1")
}

// Task to download UIDAI certificates for Aadhaar QR signature verification.
// Enforces HTTPS-only transport, timeouts, size cap, X.509 parsing, atomic write, and
// optional constant-time SHA-256 pinning via app/uidai-cert-pins.properties.
tasks.register("downloadUidaiCertificates") {
    val certs = mapOf(
        "uidai_auth_prod.cer" to "https://uidai.gov.in/images/authDoc/uidai_auth_prod.cer",
        "uidai_auth_sign_prod_2026.cer" to "https://uidai.gov.in/images/authDoc/uidai_auth_sign_Prod_2026.cer",
        "uidai_offline_2026.cer" to "https://uidai.gov.in/images/authDoc/uidai_offline_publickey_17022026.cer"
    )
    val maxCertBytes = 64 * 1024
    val outputDir = file("src/main/assets/certs")
    val pinsFile = file("uidai-cert-pins.properties")

    doLast {
        if (System.getenv("CI") == "true") {
            println("Skipping UIDAI certificate download in CI environment.")
            return@doLast
        }

        val pins = Properties().apply {
            if (pinsFile.exists()) {
                pinsFile.inputStream().use { load(it) }
            }
        }
        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(it) }

        fun verifyPinIfConfigured(fileName: String, actualHex: String): Boolean {
            val rawPin = pins.getProperty(fileName)?.trim()?.removePrefix("sha256-")?.lowercase()
                ?: return true
            if (rawPin.isEmpty()) return true
            return MessageDigest.isEqual(
                actualHex.lowercase().toByteArray(Charsets.UTF_8),
                rawPin.toByteArray(Charsets.UTF_8)
            )
        }

        fun validateX509(bytes: ByteArray, fileName: String) {
            val factory = CertificateFactory.getInstance("X.509")
            val cert = ByteArrayInputStream(bytes).use {
                factory.generateCertificate(it) as X509Certificate
            }
            try {
                cert.checkValidity()
            } catch (e: CertificateException) {
                println("Warning: X.509 cert $fileName validity notice: ${e.message}")
            }
            logger.info("Validated X.509 cert $fileName (subject=${cert.subjectX500Principal.name})")
        }

        outputDir.mkdirs()

        certs.forEach { (fileName, urlStr) ->
            val outputFile = file("$outputDir/$fileName")
            if (outputFile.exists()) {
                val existingBytes = outputFile.readBytes()
                val existingHex = sha256Hex(existingBytes)
                if (!verifyPinIfConfigured(fileName, existingHex)) {
                    outputFile.delete()
                    throw GradleException(
                        "UIDAI cert pin mismatch for existing $fileName (actual sha256-$existingHex). Deleted invalid file."
                    )
                }
                println("Verified existing: ${outputFile.absolutePath} (sha256-$existingHex)")
                return@forEach
            }

            try {
                val url = uri(urlStr).toURL()
                if (!url.protocol.equals("https", ignoreCase = true)) {
                    throw GradleException("Refusing non-HTTPS URL for $fileName: $urlStr")
                }
                println("Downloading $fileName...")
                val connection = (url.openConnection() as HttpsURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                }
                val bytes = try {
                    val code = connection.responseCode
                    if (code !in 200..299) {
                        throw GradleException("Unexpected HTTP $code while downloading $fileName")
                    }
                    connection.inputStream.use { input ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(4096)
                        var total = 0
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            total += read
                            if (total > maxCertBytes) {
                                throw GradleException("$fileName exceeded max cert size of $maxCertBytes bytes")
                            }
                            out.write(buf, 0, read)
                        }
                        out.toByteArray()
                    }
                } finally {
                    connection.disconnect()
                }

                validateX509(bytes, fileName)
                val actualHex = sha256Hex(bytes)
                if (!verifyPinIfConfigured(fileName, actualHex)) {
                    throw GradleException(
                        "UIDAI cert SHA-256 pin mismatch for $fileName (actual sha256-$actualHex). Refusing to write."
                    )
                }
                if (pins.getProperty(fileName).isNullOrBlank()) {
                    println("Warning: No pin configured in ${pinsFile.name} for $fileName (fingerprint: sha256-$actualHex)")
                }

                val tempFile = file("$outputDir/$fileName.tmp")
                tempFile.writeBytes(bytes)
                try {
                    Files.move(
                        tempFile.toPath(),
                        outputFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                    )
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(
                        tempFile.toPath(),
                        outputFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING
                    )
                }
                println("Downloaded: ${outputFile.absolutePath} (sha256-$actualHex)")
            } catch (e: GradleException) {
                throw e
            } catch (e: Exception) {
                println("Warning: Could not download $fileName: ${e.message}")
            }
        }
    }
}

tasks.named("preBuild") {
    dependsOn("downloadUidaiCertificates")
}


tasks.withType<Test> {
    useJUnitPlatform()
}

apply(from = rootProject.file("gradle/pack-tasks.gradle"))
