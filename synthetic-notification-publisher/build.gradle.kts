plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.yatha.moneytracker.syntheticpublisher"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.yatha.moneytracker.syntheticpublisher"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0-test-only"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}
