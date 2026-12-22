pluginManagement {
    repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/") // Google's copy of Maven Central, which turns build servers away less often
        mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); maven("https://maven-central.storage-download.googleapis.com/maven2/") // Google's copy of Maven Central, which turns build servers away less often
        mavenCentral() }
}
rootProject.name = "Launcher"
include(":core", ":app")
