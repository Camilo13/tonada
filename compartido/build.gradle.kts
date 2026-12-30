import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.android.multiplatform.library)
}

kotlin {
  android {
    namespace = "io.github.camilo13.tonada.compartido"
    compileSdk {
      version = release(37) {
        minorApiLevel = 2
      }
    }
    minSdk = 26
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
  }

  // El computador (Linux y Windows). Aquí corren las pruebas de lo compartido.
  jvm { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

  // El iPhone. En Linux se compila (no se arma la app): así, si algo de Android o de Java se cuela
  // en commonMain, falla enseguida y no el día que toque hacer la del iPhone.
  iosArm64()
  // El simulador: en un Mac (el de GitHub) corre las pruebas de verdad.
  iosSimulatorArm64()

  // jvmComunMain: lo que Android y el computador hacen igual, con Java. El iPhone tiene lo suyo en iosMain.
  @OptIn(ExperimentalKotlinGradlePluginApi::class)
  applyDefaultHierarchyTemplate {
    common {
      group("jvmComun") {
        withJvm()
        withCompilations { it.target.name == "android" }
      }
    }
  }

  sourceSets {
    commonMain.dependencies { implementation(libs.kotlinx.datetime) }
    commonTest.dependencies { implementation(libs.kotlin.test) }
  }
}
