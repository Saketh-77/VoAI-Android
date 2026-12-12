import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

fun property(file: String, key: String): String = rootProject.file(file).takeIf { it.exists() }
    ?.let { source -> Properties().apply { source.inputStream().use { load(it) } }.getProperty(key) }?.trim().orEmpty()

android {
    namespace = "io.github.saketh77.voai"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "io.github.saketh77.voai"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SERVER_HOST", "\"${property("server.properties", "VOAI_SERVER_HOST")}\"")
    }

    buildTypes {
        // The token goes only into a debug build made on the owner's computer (server-client D4).
        debug { buildConfigField("String", "APP_TOKEN", "\"${property("local.properties", "VOAI_APP_TOKEN")}\"") }
        release { buildConfigField("String", "APP_TOKEN", "\"\"") }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    val camera = "1.7.0"
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.camera:camera-camera2:$camera")
    implementation("androidx.camera:camera-lifecycle:$camera")
    implementation("androidx.camera:camera-view:$camera")
    implementation("com.google.mlkit:text-recognition-devanagari:16.0.1")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")

    androidTestImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:rules:1.7.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Fails the build when the committed core is not the released one (core-bridge, "Damaged file").
val verifyCore = tasks.register("verifyCore") {
    val vendor = layout.projectDirectory.dir("src/main/assets/vendor").asFile
    inputs.dir(vendor)
    doLast {
        val expected = vendor.resolve("SHA256SUMS").readLines().first { it.endsWith("  voai-core.js") }.substringBefore(' ')
        val actual = MessageDigest.getInstance("SHA-256").digest(vendor.resolve("voai-core.js").readBytes())
            .joinToString("") { "%02x".format(it) }
        check(actual == expected) { "voai-core.js is not the released file (SHA256SUMS)" }
    }
}
tasks.named("preBuild") { dependsOn(verifyCore) }
