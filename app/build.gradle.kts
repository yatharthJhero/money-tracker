plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
}

room {
    // Exported schema JSON files are committed to Git; they are the record used to
    // verify future migrations. See docs/ARCHITECTURE.md.
    schemaDirectory("$projectDir/schemas")
}

android {
    namespace = "com.yatha.moneytracker"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.yatha.moneytracker"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
        // A copy of debug with its own application ID, used only as the target of instrumented
        // tests. Gradle installs and then uninstalls the app under test after every
        // connected*AndroidTest run; with this ID that can never touch the real
        // com.yatha.moneytracker app or the expenses stored in it. See docs/DECISIONS.md (D-014).
        create("isolated") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".isolated"
        }
    }
    // The sample-validation lab is shared by the two non-production build types, while
    // release compiles a no-op bridge. Keeping the implementation in this separate source
    // directory makes it possible to verify that the release APK contains no lab activity,
    // session controller, redactor or export code.
    sourceSets {
        getByName("debug") {
            kotlin.directories.add("src/sampleCollection/java")
            res.directories.add("src/sampleCollection/res")
            manifest.srcFile("src/sampleCollection/AndroidManifest.xml")
        }
        getByName("isolated") {
            kotlin.directories.add("src/sampleCollection/java")
            res.directories.add("src/sampleCollection/res")
            manifest.srcFile("src/sampleCollection/AndroidManifest.xml")
        }
    }
    // Run instrumented tests against the isolated app, not debug (D-014).
    testBuildType = "isolated"
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    // SavedStateHandle, used to keep form input across process death. Already on the classpath
    // through activity-compose; declared because the app now uses it directly (D-017, D-018).
    implementation(libs.androidx.lifecycle.viewmodel.savedstate)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    // Compose UI tests need this manifest entry in the app under test, which is the
    // isolated build type (D-014). Same artifact as above; nothing new is downloaded.
    "isolatedImplementation"(libs.androidx.compose.ui.test.manifest)
}
