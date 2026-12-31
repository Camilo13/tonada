plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.compose.multiplatform)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

kotlin {
  // No hay app de iPhone para Java: es para correr aquí, sin un Mac, las pruebas de todo lo que está
  // en commonMain (las pantallas también). Lo que solo existe en un iPhone va en iosMain.
  jvm()

  listOf(iosArm64(), iosSimulatorArm64()).forEach {
    it.binaries.framework {
      baseName = "TonadaKit"
      isStatic = true
    }
  }
  // A la app, el SQLite del iPhone se lo pone Xcode. Y en el simulador el llavero solo le contesta a quien dice qué app es.
  iosSimulatorArm64().binaries.getTest("DEBUG").linkerOpts("-lsqlite3", "-sectcreate", "__TEXT", "__entitlements", file("src/iosTest/permisos.plist").path)

  sourceSets {
    commonMain.dependencies {
      implementation(project(":compartido"))
      implementation(libs.compose.foundation)
      implementation(libs.compose.material3)
      implementation(libs.compose.backhandler)
      implementation(libs.kotlinx.serialization.json)
    }
    iosMain.dependencies { implementation(libs.sqlite.framework) }
    commonTest.dependencies { implementation(libs.kotlin.test) }
    jvmTest.dependencies {
      // Para abrir con FFmpeg lo que se arma aquí, y comparar.
      implementation(project(":pc"))
      implementation(libs.junit)
      implementation(libs.sqlite.bundled)
      implementation(libs.kotlinx.coroutines.test)
      implementation(libs.okio.fakefilesystem)
    }
  }
}

// Los sonidos de las pruebas son los mismos del PC.
val sonidos = rootProject.file("pc/src/test/resources/sonidos").path

tasks.withType<Test>().configureEach {
  systemProperty("tonada.sonidos", sonidos)
  maxParallelForks = (Runtime.getRuntime().availableProcessors() / 4).coerceAtLeast(1)
  // ./gradlew :iphone:jvmTest -Ptonada.musica=/home/…/Música: además, con esa música. Solo la lee.
  providers.gradleProperty("tonada.musica").orNull?.let { systemProperty("tonada.musica", it) }
}

tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeTest>().configureEach {
  environment("TONADA_SONIDOS", sonidos)
  // Así le llega a lo que corre adentro del simulador.
  environment("SIMCTL_CHILD_TONADA_SONIDOS", sonidos)
}
