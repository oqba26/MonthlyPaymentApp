// Forcefully clear conflicting Android environment variables
System.clearProperty("ANDROID_PREFS_ROOT")
System.clearProperty("ANDROID_USER_HOME")

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven { url = uri("https://maven.myket.ir/") }
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.10.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://maven.myket.ir/") }
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "MonthlyPaymentApp"
include(":app", ":PersianDate")
