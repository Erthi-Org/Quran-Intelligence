pluginManagement {
    repositories {
        google {
            content { excludeGroupByRegex("org[.]jetbrains[.]kotlin([.].*)?") }
        }
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content { excludeGroupByRegex("org[.]jetbrains[.]kotlin([.].*)?") }
        }
        mavenCentral()
    }
}
rootProject.name = "QuranIntelligence"
include(":app", ":core")
