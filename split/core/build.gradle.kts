plugins { kotlin("multiplatform") version "2.4.21" }

repositories { mavenCentral() }

kotlin {
    js(IR) {
        browser()
        binaries.executable()
    }
    sourceSets {
        getByName("jsMain") {
            kotlin.setSrcDirs(listOf("../../src/core", "src"))
        }
    }
}
