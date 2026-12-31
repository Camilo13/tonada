pluginManagement {
  repositories {
    google {
      content {
        includeGroupByRegex("androidx.*")
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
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
        includeGroupByRegex("androidx.*")
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
      }
    }
    mavenCentral()
    // Solo para la librería de NewPipe (y su lector de JSON), que se publican en JitPack.
    maven("https://jitpack.io") {
      content {
        includeGroup("com.github.teamnewpipe")
        includeGroup("com.github.TeamNewPipe")
        includeGroupByRegex("com\\.github\\.teamnewpipe\\..*")
        includeGroupByRegex("com\\.github\\.TeamNewPipe\\..*")
      }
    }
  }
}

rootProject.name = "Tonada"

// Lo que se escribe una sola vez para todos los aparatos, y la app de cada uno (ver ARQUITECTURA.md).
include(":compartido")

include(":pc")

include(":iphone")

include(":app")

project(":app").projectDir = file("android/app")
