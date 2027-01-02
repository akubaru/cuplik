import java.util.Properties

plugins {
    id("com.android.application")
}

// Kept outside git. Without it, release builds come out unsigned.
val signingFile = rootProject.file("keystore.properties")
val signing = Properties().apply {
    if (signingFile.exists()) signingFile.inputStream().use(::load)
}

android {
    namespace = "io.github.akubaru.cuplik"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.akubaru.cuplik"
        minSdk = 30
        targetSdk = 37
        versionCode = 1
        versionName = "1.0 beta 1"
    }

    buildFeatures { buildConfig = true }

    signingConfigs {
        if (signingFile.exists()) {
            create("release") {
                storeFile = rootProject.file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
            buildConfigField("boolean", "PROTOTYPE", "false")
        }
        debug {
            // Separate ID, so test builds never clash with signed beta builds.
            applicationIdSuffix = ".proto"
            versionNameSuffix = " prototype"
            // Turns on unfinished features (image tap, text) and the test report.
            buildConfigField("boolean", "PROTOTYPE", "true")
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

// Text recognition is prototype-only until beta 3, so its libraries stay out of releases.
androidComponents {
    onVariants(selector().withBuildType("release")) {
        it.packaging.jniLibs.excludes.add("**/*.so")
    }
}

dependencies {
    implementation("androidx.core:core:1.16.0")
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
    testImplementation("junit:junit:4.13.2")
}
