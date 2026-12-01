plugins {
    id("org.jetbrains.kotlin.jvm")
}

group = "top.projectxero.ca"
version = "1.0.0"

repositories {
    mavenCentral()
}

// 中间产物放 build/intermediates，最终 jar 统一放 build/extensions/CAAccel。
layout.buildDirectory.set(rootProject.layout.projectDirectory.dir("build/intermediates/CAAccel"))

java {
    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8)
    }
}

sourceSets {
    main {
        kotlin.srcDir("src")
    }
    test {
        kotlin.srcDir("test")
    }
    create("bench") {
        kotlin.srcDir("bench")
    }
}

dependencies {
    "benchImplementation"(kotlin("stdlib"))
    "benchImplementation"("org.mozilla:rhino:1.9.2")
}

sourceSets["bench"].apply {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}

// 主 jar 保持 Java 8 目标以兼容 Android；基准任务跑在开发机 JVM 上，
// Rhino 1.9.2 本身要求 Java 11+，所以只把 bench 配置的解析目标抬到 17。
configurations.matching { it.name.startsWith("bench") && it.isCanBeResolved }.configureEach {
    attributes {
        attribute(
            TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE,
            17,
        )
    }
}

tasks.jar {
    archiveFileName.set("caaccel.jar")
    destinationDirectory.set(rootProject.layout.projectDirectory.dir("build/extensions/CAAccel"))
}

// caaccel 的测试都是带 main 的独立程序，由 caaccelTest 驱动；禁用空的 JUnit test 任务。
tasks.named("test") {
    enabled = false
}

val testClassNames = listOf("AccelTest", "MatchStringTest", "MoreAccelTest")
val caaccelTestTasks = testClassNames.map { name ->
    tasks.register<JavaExec>("run$name") {
        description = "运行 CAAccel 测试：$name"
        group = "verification"
        classpath = sourceSets["test"].runtimeClasspath
        mainClass.set(name)
    }
}

tasks.register("caaccelTest") {
    group = "verification"
    description = "Run caaccel standalone test programs"
    dependsOn(caaccelTestTasks)
}

tasks.register<JavaExec>("bench") {
    group = "verification"
    description = "Run matchString benchmark against Rhino"
    classpath = sourceSets["bench"].runtimeClasspath
    mainClass.set("BenchMatchString")
}
