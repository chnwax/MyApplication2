import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.baselineprofile)
    kotlin("plugin.serialization") version "2.3.21"
}

// Klucze API: lokalnie z local.properties (poza gitem), w GitHub Actions ze zmiennych środowiskowych (Secrets).
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.reader(Charsets.UTF_8)?.use { load(it) }
}
fun secret(name: String): String =
    localProps.getProperty(name) ?: providers.environmentVariable(name).orNull ?: ""

// versionCode = liczba commitów na HEAD, liczona tak samo lokalnie i w GitHub Actions.
// Każdy push na main daje więc wyższy numer, a aplikacja porównuje go z tagiem releasu v<versionCode>.
val gitCommitCount: Int = runCatching {
    providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }
        .standardOutput.asText.get().trim().toInt()
}.getOrElse {
    logger.warn("versionCode: nie udało się policzyć commitów (git w PATH?), używam 1")
    1
}

android {
    namespace = "com.example.myapplication"
    compileSdk = 36

    signingConfigs {
        // W CI podpisujemy tym samym kluczem debug co na tym PC (sekret DEBUG_KEYSTORE_B64),
        // żeby APK z GitHuba instalował się jako aktualizacja obecnej aplikacji. Lokalnie bez zmian.
        getByName("debug") {
            providers.environmentVariable("CI_DEBUG_KEYSTORE").orNull?.let { storeFile = file(it) }
        }
    }

    defaultConfig {
        applicationId = "com.example.myapplication"
        minSdk = 31
        targetSdk = 36
        versionCode = gitCommitCount
        versionName = "1.$gitCommitCount"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "DEFAULT_SERVER_URL", "\"http://192.168.0.164\"")
        buildConfigField("String", "TMDB_API_KEY",   "\"${secret("TMDB_API_KEY")}\"")
        buildConfigField("String", "FANART_API_KEY", "\"${secret("FANART_API_KEY")}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        freeCompilerArgs.addAll(listOf("-Xannotation-default-target=param-property"))
    }
}

dependencies {
    // Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)

    // Compose BOM
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Activity + Lifecycle
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-process:2.9.0")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.8.9")

    // DataStore
    implementation("androidx.datastore:datastore-preferences:1.1.4")

    // Encrypted storage for server credentials (Basic auth)
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // Media3 / ExoPlayer
    implementation("androidx.media3:media3-exoplayer:1.9.0")
    implementation("androidx.media3:media3-exoplayer-hls:1.9.0")
    implementation("androidx.media3:media3-ui:1.9.0")
    implementation("androidx.media3:media3-common:1.9.0")
    implementation("androidx.media3:media3-session:1.9.0")
    implementation("androidx.media3:media3-datasource:1.9.0")
    implementation("androidx.media3:media3-database:1.9.0")

    // FFmpeg software audio decoder — enables E-AC3 (Dolby Digital+), AC3, DTS, TrueHD
    // on devices without hardware decoder. Prebuilt by Jellyfin, matched to media3 1.9.0.
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.9.0+1")

    // OkHttp (explicit; used in AnimeApp.kt — transitive from Coil but declared for stability)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Coil — image loading + disk cache
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Drag-and-drop for LazyColumn
    implementation("sh.calvin.reorderable:reorderable:2.4.0")

    // WorkManager
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // Baseline profiles
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    // Baseline profile produced by :baselineprofile, merged into the release build.
    baselineProfile(project(":baselineprofile"))

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Serialization (type-safe navigation routes)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")

    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
