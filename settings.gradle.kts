@file:Suppress("UnstableApiUsage")

pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "ca-kotlin"

include(":caaccel")
include(":aar")
project(":caaccel").projectDir = file("extensions/CAAccel")
