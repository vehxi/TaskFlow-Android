plugins {
    id("com.android.application")
}

android {
    namespace = "ru.vehxi.taskflow"
    compileSdk { version = release(37) }

    defaultConfig {
        applicationId = "ru.vehxi.taskflow"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
