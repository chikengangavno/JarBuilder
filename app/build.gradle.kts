plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
dependencies {
    implementation("org.eclipse.jdt:ecj:3.42.0")
}

android {
    namespace = "com.jarbuilder.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.jarbuilder.app"
        minSdk = 29
        targetSdk = 35
        versionCode = 14
        versionName = "0.4.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
