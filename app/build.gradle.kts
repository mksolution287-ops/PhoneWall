import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {

    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    id("com.google.gms.google-services")
    alias(libs.plugins.google.firebase.crashlytics)

}

// Optional Wallhaven API key, read from local.properties (never commit it):
// WALLHAVEN_API_KEY=your_key_here
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val wallhavenApiKey: String = localProps.getProperty("WALLHAVEN_API_KEY", "9jsNGq0VuzWV1ck3YclM33sSCq8wPrL3")
// Pexels API key (https://www.pexels.com/api/). Without it the app shows Wallhaven only.
val pexelsApiKey: String = localProps.getProperty("PEXELS_API_KEY", "58783422-84753caf5bd5f0ffc5346fb6d")

val oneSignalAppId: String = localProps.getProperty("ONESIGNAL_APP_ID", "bf1ca2ff-25ef-46b7-93d0-7cec9a65844f")


android {
    namespace = "com.lumora.wallpapers"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.lumora.wallpapers"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        buildConfigField("String", "ONESIGNAL_APP_ID", "\"$oneSignalAppId\"")

        buildConfigField("String", "WALLHAVEN_BASE_URL", "\"https://wallhaven.cc/api/v1/\"")
        buildConfigField("String", "WALLHAVEN_API_KEY", "\"$wallhavenApiKey\"")
        buildConfigField("String", "PEXELS_BASE_URL", "\"https://api.pexels.com/v1/\"")
        buildConfigField("String", "PEXELS_API_KEY", "\"$pexelsApiKey\"")
        // replace the Pexels key line
        val pixabayApiKey: String = localProps.getProperty("PIXABAY_API_KEY", "")

// defaultConfig: replace the two PEXELS buildConfigFields
        buildConfigField("String", "PIXABAY_BASE_URL", "\"https://pixabay.com/\"")
        buildConfigField("String", "PHONEWALL_BASE_URL", "\"https://phonewall-backend.onrender.com/api/v1/\"")
        buildConfigField("String", "PIXABAY_API_KEY", "\"$pixabayApiKey\"")

    }

    buildTypes {
        debug {
            providers.gradleProperty("phoneWallDebugBaseUrl").orNull?.let { url ->
                require(url.matches(Regex("http://localhost:[0-9]+/api/v1/"))) {
                    "phoneWallDebugBaseUrl must point to the localhost API over adb reverse"
                }
                buildConfigField("String", "PHONEWALL_BASE_URL", "\"$url\"")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
}
kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

configurations.configureEach {
    exclude(group = "com.google.android.libraries.ads.mobile.sdk", module = "ads-mobile-sdk")
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20090211")
    implementation("com.onesignal:OneSignal:[5.6.1, 5.99.99]")

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.media3.ui)
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.config)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.inappmessaging.display)
    implementation(libs.firebase.messaging)
    implementation(libs.play.services.ads.api)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.paging.runtime)
    implementation(libs.androidx.paging.compose)

    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.androidx.datastore.preferences)

    implementation("androidx.media3:media3-exoplayer:1.8.0")

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.room.paging)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime)
    implementation("androidx.lifecycle:lifecycle-process:2.9.0")
    implementation(platform("com.google.firebase:firebase-bom:34.0.0"))   // use the current version from the Firebase docs
    implementation("com.google.firebase:firebase-firestore")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation("io.coil-kt.coil3:coil-video:3.0.4")
    implementation("com.google.android.gms:play-services-ads:25.6.0")
    implementation("com.google.ads.mediation:facebook:6.22.1.0")
    implementation("com.google.ads.mediation:applovin:13.7.1.0")
}
