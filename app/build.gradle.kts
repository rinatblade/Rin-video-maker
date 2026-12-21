plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.rin.videomaker"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.rin.videomaker"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // A fixed key so that new versions install over old ones.
    signingConfigs {
        create("rin") {
            storeFile = file("rin.keystore")
            storePassword = "rinvideo"
            keyAlias = "rin"
            keyPassword = "rinvideo"
        }
    }
    buildTypes {
        getByName("release") { signingConfig = signingConfigs.getByName("rin"); isMinifyEnabled = false }
        getByName("debug") { signingConfig = signingConfigs.getByName("rin") }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    lint { checkReleaseBuilds = false }
}

dependencies {
    androidTestImplementation("androidx.test:runner:1.5.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
}
