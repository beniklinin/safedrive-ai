import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Backend address + shared secret come from local.properties (gitignored). See local.properties.example.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun localProp(name: String): String = (localProps.getProperty(name) ?: "").replace("\"", "\\\"")

// Demo mode (default): the AI is simulated on the phone (mock/MockAiClient) and the app never calls the
// backend. Back to a real server: safedrive.mock=false in local.properties, or -Psafedrive.mock=false.
val mockAi = (providers.gradleProperty("safedrive.mock").orNull ?: localProp("safedrive.mock")).trim().ifBlank { "true" }.also {
    require(it == "true" || it == "false") { "safedrive.mock must be true or false. Got: $it" }
}.toBoolean()

// Security rule 3 (CLAUDE.md): app <-> backend is HTTPS only. Blank = AI offline (allowed).
val proxyUrl = localProp("safedrive.proxyUrl").also {
    require(it.isBlank() || it.startsWith("https://")) {
        "safedrive.proxyUrl must start with https:// (HTTPS only, see CLAUDE.md). Got: $it"
    }
}

android {
    namespace = "com.safedrive"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.safedrive"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("boolean", "MOCK_AI", "$mockAi")
        // Demo builds carry no server address and no secret, even if local.properties still has them.
        buildConfigField("String", "PROXY_URL", "\"${if (mockAi) "" else proxyUrl}\"")
        buildConfigField("String", "PROXY_SECRET", "\"${if (mockAi) "" else localProp("safedrive.proxySecret")}\"")
        // Manual Drive Mode turns itself off after this many minutes without the car (DECISIONS 2026-11-23).
        // Override in local.properties only to test on the phone (e.g. 2).
        buildConfigField("int", "MANUAL_TIMEOUT_MIN", localProp("safedrive.manualTimeoutMin").ifBlank { "60" })
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        // Mocks call android.util.Log; return defaults instead of throwing in JVM unit tests.
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)

    // voice/ + brain/ (partner)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    debugImplementation(libs.androidx.lifecycle.runtime.compose) // voice debug screen only
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
}
