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
        // Sherpa-ONNX 的 aar 只在 JitPack 上
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "DaFeiYuPet"
include(":app")
