import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

import com.android.build.api.dsl.LibraryExtension

buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("com.android.tools.build:gradle:9.5.3")
    }
}

apply(plugin = "com.android.library")

configure<LibraryExtension> {
    namespace = "com.xero.ca.aar"
    compileSdk = 37

    defaultConfig {
        minSdk = 21
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    sourceSets {
        getByName("main") {
            java.setSrcDirs(listOf(file("../src/androidMain/java")))
            assets.setSrcDirs(listOf(file("src/main/assets")))
        }
    }
}

val aarOutput = layout.buildDirectory.file("outputs/aar/ca-aar-release.aar")

tasks.register("assembleCaAar") {
    group = "build"
    description = "AGP AAR + build/split/*.jar → build/outputs/aar/ca.aar"
    dependsOn("assembleRelease")
    doLast {
        val withDex = providers.gradleProperty("withDex").orNull == "true"
        val src = aarOutput.get().asFile
        if (!src.isFile) error("AGP AAR 不存在: $src")
        val caRoot = rootProject.projectDir.parentFile
        val out = File(caRoot, "build/outputs/aar/ca.aar")
        out.parentFile.mkdirs()
        val jars = if (!withDex) emptyList() else File(caRoot, "build/split").listFiles()
            ?.filter { it.isDirectory && File(it, it.name + ".jar").isFile }
            ?: emptyList()
        ZipFile(src).use { zin ->
            ZipOutputStream(out.outputStream()).use { zout ->
                for (entry in zin.entries()) {
                    if (entry.isDirectory) continue
                    zout.putNextEntry(ZipEntry(entry.name))
                    zin.getInputStream(entry).use { it.copyTo(zout) }
                    zout.closeEntry()
                }
                for (dir in jars) {
                    zout.putNextEntry(ZipEntry("libs/" + dir.name + ".jar"))
                    File(dir, dir.name + ".jar").inputStream().use { it.copyTo(zout) }
                    zout.closeEntry()
                }
            }
        }
        println("CA AAR: " + out + " (" + out.length() + " bytes, " + jars.size + " libs)")
    }
}
