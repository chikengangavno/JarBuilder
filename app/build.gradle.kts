plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val compileAndroidCompilerApiShim by tasks.registering(org.gradle.api.tasks.compile.JavaCompile::class) {
    source(file("src/shims/java/javax/lang/model/SourceVersion.java"))
    classpath = files()
    destinationDirectory.set(layout.buildDirectory.dir("generated/compiler-api-shim/classes"))
    options.release.set(8)
    options.encoding = "UTF-8"
}

val androidCompilerApiShimJar by tasks.registering(org.gradle.jvm.tasks.Jar::class) {
    dependsOn(compileAndroidCompilerApiShim)
    archiveFileName.set("android-compiler-api-shim.jar")
    destinationDirectory.set(layout.buildDirectory.dir("generated/compiler-api-shim"))
    from(compileAndroidCompilerApiShim.flatMap { it.destinationDirectory })
}

dependencies {
    implementation("org.eclipse.jdt.core.compiler:ecj:4.6.1")
    implementation("androidx.core:core:1.15.0")
    implementation(files(androidCompilerApiShimJar.flatMap { it.archiveFile }))
}

android {
    namespace = "com.jarbuilder.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.jarbuilder.app"
        minSdk = 29
        targetSdk = 35
        versionCode = 23
        versionName = "0.6.2"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
