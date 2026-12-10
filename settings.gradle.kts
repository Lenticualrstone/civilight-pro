pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "civilight-pro"

include(":app")
include(":core:model", ":core:format", ":core:plugin")
include(":core:data", ":core:designsystem", ":core:brand", ":core:ui", ":core:navigation")
include(":core:effects")
include(":core:link")
listOf("home", "scenario", "mindmap", "wiki", "settings").forEach {
    include(":feature:$it:api", ":feature:$it:impl")
}
