pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // Vieta ai singoli moduli di dichiarare repository propri: le dipendenze
    // si risolvono solo da qui. Evita build che funzionano "su una macchina sola".
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Spese"
include(":app")
