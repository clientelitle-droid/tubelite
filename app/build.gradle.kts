plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "app.tubelite"
    compileSdk = 35
    defaultConfig { applicationId = "app.tubelite"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "0.1" }
    buildTypes { release { signingConfig = signingConfigs.getByName("debug") } }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { checkReleaseBuilds = false }
}
dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.3")
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
}
