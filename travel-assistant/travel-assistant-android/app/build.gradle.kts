plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

fun setting(key: String): String = providers.gradleProperty(key)
    .orElse(providers.environmentVariable(key)).orNull.orEmpty().trim()

val configuredApi = setting("TRAVEL_ASSISTANT_API_URL").trimEnd('/')
require(configuredApi.isEmpty() || configuredApi.matches(Regex("https?://[a-zA-Z0-9.:_-]+(?:/[a-zA-Z0-9._-]+)*"))) {
    "TRAVEL_ASSISTANT_API_URL must be an HTTP(S) base URL without query, credentials or fragment"
}

android {
    namespace = "com.yq.travel.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.yq.travel.android"
        minSdk = 26
        targetSdk = 35
        versionCode = 20
        versionName = "0.9.0"
    }
    buildTypes {
        debug {
            val api = configuredApi.ifEmpty { "http://10.0.2.2:8001/api/v1" }
            buildConfigField("String", "API_URL", "\"$api\"")
        }
        release {
            val api = configuredApi.takeIf { it.startsWith("https://") }.orEmpty()
            buildConfigField("String", "API_URL", "\"$api\"")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    sourceSets.getByName("main").assets.srcDir("../licenses")
    testOptions.unitTests.isIncludeAndroidResources = true
}

kotlin { jvmToolchain(17) }

dependencies {
    val compose = platform("androidx.compose:compose-bom:2025.04.01")
    implementation(compose)
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.compose.material3:material3")
    val commonmark = "0.33.0"
    implementation("org.commonmark:commonmark:$commonmark")
    implementation("org.commonmark:commonmark-ext-gfm-tables:$commonmark")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-kotlinx-serialization:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation(compose)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.robolectric:robolectric:4.14.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
