import java.io.BufferedOutputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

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
        versionCode = 26
        versionName = "0.6.5"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}


val generatedCompilerAssetsDir = layout.buildDirectory.dir("generated/compiler-assets")

android.sourceSets.getByName("main").assets.srcDir(generatedCompilerAssetsDir)

val generateJavaCompilerStubs by tasks.registering {
    val androidPlatformJar = android.sdkDirectory.resolve("platforms/android-35/android.jar")
    val outputJar = generatedCompilerAssetsDir.map { it.file("java-core-stubs.jar") }
    inputs.file(androidPlatformJar)
    outputs.file(outputJar)

    doLast {
        if (!androidPlatformJar.isFile) {
            throw GradleException("Android platform android.jar not found: $androidPlatformJar")
        }
        val target = outputJar.get().asFile
        target.parentFile.mkdirs()
        ZipFile(androidPlatformJar).use { source ->
            ZipOutputStream(BufferedOutputStream(FileOutputStream(target))).use { output ->
                val entries = source.entries()
                var copied = 0
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val name = entry.name
                    val isJavaApi = name.startsWith("java/") ||
                        name.startsWith("javax/") ||
                        name.startsWith("org/xml/sax/") ||
                        name.startsWith("org/w3c/dom/")
                    if (!entry.isDirectory && isJavaApi && name.endsWith(".class")) {
                        output.putNextEntry(ZipEntry(name))
                        source.getInputStream(entry).use { it.copyTo(output) }
                        output.closeEntry()
                        copied++
                    }
                }
                if (copied == 0) throw GradleException("No Java API classes found in $androidPlatformJar")
            }
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(generateJavaCompilerStubs)
}
