plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.jonas.maomovie"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jonas.maomovie"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "1.1.2"
    }

    // Assinatura de release via variáveis de ambiente (CI/secrets).
    // Sem elas, o release é gerado unsigned para permitir build local limpo.
    val releaseKeystorePath = System.getenv("KEYSTORE_PATH")?.trim().orEmpty()
    val releaseKeystorePassword = System.getenv("KEYSTORE_PASSWORD").orEmpty()
    val releaseKeyAlias = System.getenv("KEY_ALIAS")?.trim().orEmpty()
    val releaseKeyPassword = System.getenv("KEY_PASSWORD").orEmpty()
    val releaseKeystoreFile = releaseKeystorePath
        .takeIf { it.isNotEmpty() }
        ?.let { file(it) }
    if (releaseKeystoreFile != null &&
        releaseKeystoreFile.isFile &&
        releaseKeystorePassword.isNotEmpty() &&
        releaseKeyAlias.isNotEmpty() &&
        releaseKeyPassword.isNotEmpty()
    ) {
        signingConfigs {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("org.jsoup:jsoup:1.18.3")

    // Room / SQLite local database
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    // Media3 / ExoPlayer embedded playback (HLS + progressive + headers)
    val media3Version = "1.5.0"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")
    implementation("androidx.media3:media3-datasource:$media3Version")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
