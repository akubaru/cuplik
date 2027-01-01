plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.akubaru.cuplik"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.akubaru.cuplik"
        minSdk = 30
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        debug {
            // Separate ID, so prototypes never clash with signed beta builds.
            applicationIdSuffix = ".proto"
            versionNameSuffix = " prototype"
            ndk { abiFilters += "arm64-v8a" }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // The engine reads traineddata from a real path, so it is copied out once.
    androidResources { noCompress += "traineddata" }
}

dependencies {
    implementation("androidx.core:core:1.16.0")
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
    testImplementation("junit:junit:4.13.2")
}
