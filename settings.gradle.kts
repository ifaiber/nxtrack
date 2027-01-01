pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com[.]android([.].*)?")
                includeGroupByRegex("androidx([.].*)?")
                includeGroupByRegex("com[.]google[.]android([.].*)?")
                includeGroup("com.google.testing.platform")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com[.]android([.].*)?")
                includeGroupByRegex("androidx([.].*)?")
                includeGroupByRegex("com[.]google[.]android([.].*)?")
                includeGroup("com.google.testing.platform")
            }
        }
        mavenCentral()
    }
}
rootProject.name = "SaldoClaro"
include(":app", ":domain", ":data", ":home", ":accounts", ":movements", ":budgets", ":ui", ":categories", ":reports", ":settings", ":backup", ":recurring", ":assistant")
