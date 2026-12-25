pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://repo.uxplima.com/repository/maven-public/")
    }
    plugins {
        id("uxm.paper-plugin") version "0.13.8"
        id("uxm.java") version "0.13.8"
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        maven("https://repo.uxplima.com/repository/maven-public/")
    }
    versionCatalogs {
        create("uxm") { from("com.uxplima.gradle:uxm-catalog:0.13.8") }
    }
}

rootProject.name = "uxmAuth"

include(
    ":uxmAuth-api",
    ":uxmAuth-common",
    ":uxmAuth-handshake",
    ":uxmAuth-paper",
    ":uxmAuth-velocity",
)
