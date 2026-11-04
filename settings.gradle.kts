pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        ivy {
            name = "sherpaOnnxGitHubRelease"
            url = uri("https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.1")
            patternLayout { artifact("[artifact]-[revision]-android.[ext]") }
            metadataSources { artifact() }
            content { includeGroup("com.k2fsa") }
        }
    }
}
rootProject.name = "Capri"
include(":app")
