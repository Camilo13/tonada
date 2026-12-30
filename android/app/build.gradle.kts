plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
  alias(libs.plugins.room3)
}

// En GitHub Actions llegan por -PcodigoVersion=… y -PnombreVersion=…; en el computador, los de abajo.
val codigoVersion = (findProperty("codigoVersion") as String?)?.toInt() ?: 1
val nombreVersion = (findProperty("nombreVersion") as String?) ?: "2.0"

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

// El esquema de la base queda en app/schemas (va a git): así cada cambio de versión se puede
// revisar y probar su migración, y nunca se pierden los datos de una versión a otra.
room3 {
  schemaDirectory("$projectDir/schemas")
}

// Los tipos de compartido/ no pasan por el compilador de Compose, que entonces no sabe que no
// cambian. Aquí se le dice, para que no redibuje de más.
composeCompiler {
  stabilityConfigurationFiles.add(layout.projectDirectory.file("compose-estables.conf"))
}

dependencies {
  implementation(project(":compartido"))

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
  implementation(libs.newpipe.extractor)
  implementation(libs.newpipe.nanojson)
  coreLibraryDesugaring(libs.desugar.jdk.libs.nio)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}
