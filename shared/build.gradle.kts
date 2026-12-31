plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.multiplatform")

    id("org.jetbrains.compose") version "1.8.1"
    id("org.jetbrains.kotlin.plugin.compose")
    id("app.cash.sqldelight")
    kotlin("plugin.serialization")
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            freeCompilerArgs.addAll("-Xexpect-actual-classes")
        }
    }
    
    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)
            implementation("org.jetbrains.compose.material:material-icons-extended:1.7.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.0")
            implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.6.1")
            implementation("androidx.datastore:datastore-preferences-core:1.1.1")
            implementation("androidx.lifecycle:lifecycle-viewmodel:2.8.4")
            implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
            implementation("io.coil-kt.coil3:coil-compose:3.0.4")
            implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")
            implementation("app.cash.sqldelight:coroutines-extensions:2.0.2")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.0")
        }
        androidMain.dependencies {
            implementation("app.cash.sqldelight:android-driver:2.0.2")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
        }
    }
}

sqldelight {
    databases {
        create("SqlDelightDatabase") {
            packageName.set("com.impactflowlabs.cardkeeper")
        }
    }
}

android {
    namespace = "com.impactflowlabs.cardkeeper.shared"
    compileSdk = 36
    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// AGP lint can start before the Android Kotlin compile has written its classes
// (e.g. clean release builds), which crashes lint with FileNotFoundException on
// shared/build/tmp/kotlin-classes. Order each lint analysis task after its compile.
tasks.matching {
    it.name.startsWith("lintAnalyze") || it.name.startsWith("lintVitalAnalyze")
}.configureEach {
    val compileTask = if (name.contains("Release")) {
        "compileReleaseKotlinAndroid"
    } else {
        "compileDebugKotlinAndroid"
    }
    dependsOn(compileTask)
}




