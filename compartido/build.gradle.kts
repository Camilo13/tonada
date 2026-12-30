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

  sourceSets {
    commonTest.dependencies { implementation(libs.kotlin.test) }
  }
}
