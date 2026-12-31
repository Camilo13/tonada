import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
}

// En GitHub Actions llegan por -PcodigoVersion=… y -PnombreVersion=…; en el computador, los de abajo.
val codigoVersion = (findProperty("codigoVersion") as String?)?.toInt() ?: 1
val nombreVersion = (findProperty("nombreVersion") as String?) ?: "2.0"

// La clave de Google no está en el repositorio (ver CUENTA.md): sale de local.properties o del entorno.
val deAqui = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.map { t -> Properties().apply { load(t.reader()) } }

fun secreto(enArchivo: String, enEntorno: String) = providers.environmentVariable(enEntorno).orElse(deAqui.map { it.getProperty(enArchivo).orEmpty() }).orElse("").get()

android {
  // El mismo nombre de paquete de la Tonada vieja (la TWA), firmada con la misma llave y con un
  // versionCode mayor (10000 + corrida): la APK nueva se instala encima de la vieja como una
  // actualización, sin dos íconos ni nada que desinstalar. Ese nombre ya no se cambia: cambiarlo
  // la volvería otra app y se perderían sus datos.
  namespace = "io.github.camilo13.tonada"
  compileSdk {
    // Compose de diciembre de 2026 exige compilar con Android 37.1 o más nuevo.
    version = release(37) {
      minorApiLevel = 2
    }
  }

  defaultConfig {
    applicationId = "io.github.camilo13.tonada"
    minSdk = 26
    targetSdk = 37
    versionCode = codigoVersion
    versionName = nombreVersion
    manifestPlaceholders["nombreApp"] = "Tonada"
    buildConfigField("String", "GOOGLE_ID", "\"${secreto("google.id", "TONADA_GOOGLE_ID")}\"")
    buildConfigField("String", "GOOGLE_SECRETO", "\"${secreto("google.secreto", "TONADA_GOOGLE_SECRETO")}\"")
  }

  buildTypes {
    debug {
      // Lo que se instala por cable no choca con la APK firmada en GitHub. Sigue siendo
      // io.github.camilo13.tonada.nativa.debug, la de las pruebas en el TECNO, con sus datos.
      applicationIdSuffix = ".nativa.debug"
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
    // La librería de NewPipe usa partes de Java que Android trae recién desde el 13 (java.nio):
    // así funcionan también en Android 8 a 12.
    isCoreLibraryDesugaringEnabled = true
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }
}

dependencies {
  implementation(project(":compartido"))

  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.browser)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui.tooling.preview)
  debugImplementation(libs.androidx.compose.ui.tooling)

  implementation(libs.media3.exoplayer)
  implementation(libs.media3.session)
  implementation(libs.datastore.preferences)
  implementation(libs.kotlinx.coroutines.guava)

  implementation(libs.sqlite.framework)

  implementation(libs.navigation3.runtime)
  implementation(libs.navigation3.ui)
  implementation(libs.kotlinx.serialization.core)
  implementation(libs.coil.compose)
  implementation(libs.newpipe.extractor)
  implementation(libs.newpipe.nanojson)
  coreLibraryDesugaring(libs.desugar.jdk.libs.nio)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}
