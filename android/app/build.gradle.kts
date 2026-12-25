plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
  alias(libs.plugins.room3)
}

// En GitHub Actions llegan por -PcodigoVersion=… y -PnombreVersion=…; en el computador, los de abajo.
val codigoVersion = (findProperty("codigoVersion") as String?)?.toInt() ?: 1
val nombreVersion = (findProperty("nombreVersion") as String?) ?: "0.1"

android {
  // El código vive en io.github.camilo13.tonada; el nombre de paquete instalado lleva «.nativa»
  // para convivir con la TWA (io.github.camilo13.tonada). Ese nombre se queda así para siempre:
  // cambiarlo la volvería otra app y se perderían sus datos.
  namespace = "io.github.camilo13.tonada"
  compileSdk {
    // Compose de diciembre de 2026 exige compilar con Android 37.1 o más nuevo.
    version = release(37) {
      minorApiLevel = 2
    }
  }

  defaultConfig {
    applicationId = "io.github.camilo13.tonada.nativa"
    minSdk = 26
    targetSdk = 37
    versionCode = codigoVersion
    versionName = nombreVersion
    manifestPlaceholders["nombreApp"] = "Tonada (nueva)"
  }

  buildTypes {
    debug {
      // Lo que se instala por cable no choca con la APK firmada en GitHub.
      applicationIdSuffix = ".debug"
      versionNameSuffix = "-prueba"
      manifestPlaceholders["nombreApp"] = "Tonada (prueba)"
    }
    release {
      // Sin firma aquí: la firma la pone GitHub Actions con apksigner, como en apk.yml.
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }
}

// El esquema de la base queda en app/schemas (va a git): así cada cambio de versión se puede
// revisar y probar su migración, y nunca se pierden los datos de una versión a otra.
room3 {
  schemaDirectory("$projectDir/schemas")
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui.tooling.preview)
  debugImplementation(libs.androidx.compose.ui.tooling)

  implementation(libs.media3.exoplayer)
  implementation(libs.media3.session)
  implementation(libs.datastore.preferences)
  implementation(libs.kotlinx.coroutines.guava)

  implementation(libs.room3.runtime)
  implementation(libs.sqlite.framework)
  ksp(libs.room3.compiler)

  implementation(libs.navigation3.runtime)
  implementation(libs.navigation3.ui)
  implementation(libs.kotlinx.serialization.core)
  implementation(libs.coil.compose)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}
