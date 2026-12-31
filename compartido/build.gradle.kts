import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.android.multiplatform.library)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
  alias(libs.plugins.room3)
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

  // ConstructorDeBase lo escribe Room para cada aparato.
  compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }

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
    commonMain.dependencies {
      api(libs.room3.runtime)
      api(libs.datastore.preferences.core)
      api(libs.kotlinx.coroutines.core)
      api(libs.compose.runtime)
      implementation(libs.compose.foundation)
      implementation(libs.compose.material3)
      api(libs.kotlinx.datetime)
      api(libs.okio)
      implementation(libs.kotlinx.serialization.json)
    }
    // Leer YouTube. «api», porque ConexionHttp es una pieza de NewPipe y las apps la usan.
    named("jvmComunMain").dependencies {
      api(libs.newpipe.extractor)
      implementation(libs.newpipe.nanojson)
    }
    commonTest.dependencies { implementation(libs.kotlin.test) }
    jvmTest.dependencies {
      implementation(libs.junit)
      implementation(libs.room3.testing)
      implementation(libs.sqlite.bundled)
      implementation(libs.kotlinx.coroutines.test)
      implementation(libs.okio.fakefilesystem)
    }
  }
}

// El esquema de la base queda en compartido/schemas (va a git): así cada cambio de versión se
// puede probar con los datos de la anterior.
room3 {
  schemaDirectory("$projectDir/schemas")
}

dependencies {
  add("kspAndroid", libs.room3.compiler)
  add("kspJvm", libs.room3.compiler)
  add("kspIosArm64", libs.room3.compiler)
  add("kspIosSimulatorArm64", libs.room3.compiler)
}
