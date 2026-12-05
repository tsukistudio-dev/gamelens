plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
import java.util.Properties
val signProps = Properties().apply { val f = file(System.getProperty("user.home") + "/keys/signing.properties"); if (f.exists()) f.inputStream().use { load(it) } }
val proProps = Properties().apply { val f = rootProject.file("pro.properties"); if (f.exists()) f.inputStream().use { load(it) } }
fun proFlag(k: String) = proProps.getProperty(k, "")
android {
    namespace = "com.tsukistudio.gamelens"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.tsukistudio.gamelens"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "0.4.3-test"
        buildConfigField("boolean", "PRO_UNLOCKED", if (proFlag("unlocked") == "true") "true" else "false")
        buildConfigField("String", "GUMROAD_PRODUCT_ID", "\"" + proFlag("gumroad_product_id") + "\"")
        buildConfigField("String", "KOFI_URL", "\"" + proFlag("kofi_url") + "\"")
        ndk { abiFilters += (project.findProperty("abis") as String? ?: "arm64-v8a").split(",") }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        if (signProps.isNotEmpty()) create("gl") {
            storeFile = file(signProps["storeFile"] as String); storePassword = signProps["storePassword"] as String
            keyAlias = signProps["keyAlias"] as String; keyPassword = signProps["keyPassword"] as String
            enableV1Signing = true; enableV2Signing = true; enableV3Signing = true
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.findByName("gl"); isMinifyEnabled = true; isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") }
        create("preview") { initWith(getByName("release")); signingConfig = signingConfigs.findByName("gl") ?: signingConfigs.getByName("debug"); matchingFallbacks += "release" }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}
dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:text-recognition-japanese:16.0.1")
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    implementation("com.google.mlkit:text-recognition-korean:16.0.1")
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.mlkit:language-id:17.0.6")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
