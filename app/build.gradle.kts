plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.yarthorn.messenger"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.komar4ikk.komarium"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"
    }

    signingConfigs {
        create("komarium") {
            storeFile = System.getenv("KEYSTORE_FILE")?.let { file(it) }
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = "komarium"
            keyPassword = System.getenv("KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("komarium")
            isMinifyEnabled = false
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
    }
    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/INDEX.LIST",
            )
        }
    }
}

// Две копии XML-парсера (xpp3 и xpp3_min) приходят транзитивно и конфликтуют - оставляем полную.
configurations.all {
    exclude(group = "xpp3", module = "xpp3_min")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.5")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // База данных (история сообщений)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Загрузка и показ картинок
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0") // превью кадра для кружочков

    // Камера для кружочков
    implementation("androidx.camera:camera-camera2:1.4.0")
    implementation("androidx.camera:camera-lifecycle:1.4.0")
    implementation("androidx.camera:camera-video:1.4.0")
    implementation("androidx.camera:camera-view:1.4.0")

    // Звонки (WebRTC; Google свою сборку больше не публикует - берём сборку Stream)
    implementation("io.getstream:stream-webrtc-android:1.3.10")

    // Плеер голосовых и кружочков
    implementation("androidx.media3:media3-exoplayer:1.4.1")

    // XMPP
    implementation("org.igniterealtime.smack:smack-android-extensions:4.4.8")
    implementation("org.igniterealtime.smack:smack-tcp:4.4.8")
    // OMEMO-шифрование (та же криптография Signal, что в Conversations)
    implementation("org.igniterealtime.smack:smack-omemo:4.4.8")
    implementation("org.igniterealtime.smack:smack-omemo-signal:4.4.8")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
