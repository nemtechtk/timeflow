plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.timeflow.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.timeflow.app"
        minSdk = 26
        targetSdk = 35
        // Растёт с каждой сборкой (минуты с 1970 года), поэтому новый APK ставится поверх старого
        versionCode = (System.currentTimeMillis() / 60_000L).toInt()
        versionName = "1.3"
    }

    // Один и тот же ключ на любом компьютере и в GitHub Actions — иначе Android не даёт обновить приложение
    signingConfigs {
        create("shared") {
            storeFile = file("timeflow.keystore")
            storePassword = "timeflow"
            keyAlias = "timeflow"
            keyPassword = "timeflow"
        }
    }

    buildTypes {
        // APK из GitHub Actions: без отладки и с R8 — заметно быстрее и меньше
        debug {
            signingConfig = signingConfigs.getByName("shared")
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        release {
            signingConfig = signingConfigs.getByName("shared")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    lint { abortOnError = false }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.graphics:graphics-shapes:1.0.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    // XML-тема Theme.Material3.* для окна активити
    implementation("com.google.android.material:material:1.12.0")
}
