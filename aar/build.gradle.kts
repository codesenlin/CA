plugins {
    `java-library`
}

val sdkRoot = providers.environmentVariable("ANDROID_HOME")
    .orElse(providers.environmentVariable("ANDROID_SDK_ROOT"))
    .orElse(providers.gradleProperty("android.sdk"))
    .orNull

val androidJar: File? = sdkRoot?.let { sdk ->
    File(sdk, "platforms").listFiles()
        ?.filter { it.isDirectory && File(it, "android.jar").isFile }
        ?.maxByOrNull { it.name }
        ?.let { File(it, "android.jar") }
}

dependencies {
    if (androidJar != null) compileOnly(files(androidJar))
}

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

tasks.jar {
    archiveFileName.set("aar.jar")
    doFirst {
        if (androidJar == null || !androidJar.isFile) {
            error("ANDROID_HOME / ANDROID_SDK_ROOT 未设置或没有 platforms/*/android.jar，无法编译 CA AAR Java 入口")
        }
    }
}
