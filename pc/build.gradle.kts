import java.util.Properties
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
  alias(libs.plugins.kotlin.jvm)
  alias(libs.plugins.compose.multiplatform)
  alias(libs.plugins.compose.compiler)
}

// La versión la pone la etiqueta (v3.0), como en Android. Windows pide tres números.
val nombreVersion = providers.gradleProperty("nombreVersion").getOrElse("0.0-dev")
val numeros = Regex("\\d+").findAll(nombreVersion.substringBefore('-')).map { it.value }.toList()
val versionDelInstalador = (numeros + listOf("0", "0", "0")).take(3).joinToString(".").let { if (it.startsWith("0")) "1.0.0" else it }

// FFmpeg abre todos los formatos y va adentro de la app: solo el de este sistema, no el de los otros.
val enWindows = "win" in providers.systemProperty("os.name").get().lowercase()
val sistema = if (enWindows) "windows-x86_64" else "linux-x86_64"

kotlin { jvmToolchain(21) }

dependencies {
  implementation(project(":compartido"))
  implementation(if (enWindows) libs.compose.desktop.windows else libs.compose.desktop.linux)
  implementation(libs.compose.material3)
  implementation(libs.kotlinx.coroutines.swing)
  implementation(libs.sqlite.bundled)
  implementation(libs.ffmpeg)
  implementation(libs.jna)
  runtimeOnly(variantOf(libs.ffmpeg) { classifier(sistema) })
  runtimeOnly(variantOf(libs.javacpp) { classifier(sistema) })

  testImplementation(libs.kotlin.test)
  testImplementation(libs.kotlinx.coroutines.test)
}

compose.desktop {
  application {
    mainClass = "io.github.camilo13.tonada.pc.MainKt"
    jvmArgs += listOf("-Dtonada.version=$nombreVersion", "--enable-native-access=ALL-UNNAMED")
    // Para un computador viejo: Java aparta mucha memoria de entrada si no se le dice que empiece
    // con poca, y optimizar a fondo no le sirve a una ventana (el sonido lo hace FFmpeg).
    jvmArgs += listOf("-Xms32m", "-Xmx512m", "-XX:+UseSerialGC", "-XX:MinHeapFreeRatio=10", "-XX:MaxHeapFreeRatio=20", "-XX:TieredStopAtLevel=1")
    nativeDistributions {
      // En Linux no hay un paquete que sirva en todos: va la carpeta armada con pc/instalar.sh.
      targetFormats(TargetFormat.Msi)
      packageName = "Tonada"
      packageVersion = versionDelInstalador
      description = "Tu música, siempre contigo"
      vendor = "Tonada"
      licenseFile.set(rootProject.file("LICENSE"))
      // Lo que dice ./gradlew :pc:suggestRuntimeModules.
      // Más jdk.crypto.ec, que no sale ahí: es el candado de https de Google.
      modules("java.instrument", "java.management", "java.net.http", "jdk.dynalink", "jdk.unsupported", "jdk.crypto.ec")
      linux { iconFile.set(project.file("iconos/tonada.png")) }
      windows {
        menu = true
        shortcut = true
        perUserInstall = true
        // Queda en AppData/Local/Tonada-app. Sin esto quedaría en AppData/Local/Tonada, donde están los ♥ y las
        // listas, y el instalador borra esa carpeta entera al actualizar o desinstalar. No puede ir dentro de
        // otra (Programs/Tonada): jpackage no anota que la de afuera también se quita, y no arma el instalador.
        installationPath = "Tonada-app"
        // Siempre el mismo: así una versión nueva reemplaza la instalada.
        upgradeUuid = "8d2f6f0e-6a0b-4b3c-9d0e-5f1c7b1a9e42"
        iconFile.set(project.file("iconos/tonada.ico"))
        // Sin fileAssociation: en Windows eso la dejaría como el programa que abre los audios, sin
        // preguntar. Con «Abrir con → Elegir otra aplicación» se le pasa el archivo igual.
      }
    }
  }
}

// La clave de Google no está en el repositorio (ver CUENTA.md): sale de local.properties o del entorno.
val deAqui = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.map { t -> Properties().apply { load(t.reader()) } }

fun secreto(enArchivo: String, enEntorno: String) = providers.environmentVariable(enEntorno).orElse(deAqui.map { it.getProperty(enArchivo).orEmpty() }).orElse("")

val claveDeGoogle =
  tasks.register<WriteProperties>("claveDeGoogle") {
    destinationFile = layout.buildDirectory.file("google/google.properties")
    property("id", secreto("google.id", "TONADA_GOOGLE_ID"))
    property("secreto", secreto("google.secreto", "TONADA_GOOGLE_SECRETO"))
  }

tasks.processResources { from(claveDeGoogle) }

// ./gradlew :pc:test -Ptonada.musica=/home/…/Música dibuja las páginas con esa música.
tasks.withType<Test>().configureEach {
  providers.gradleProperty("tonada.musica").orNull?.let { systemProperty("tonada.musica", it) }
  // Lo pone pc/probar-instalador.ps1.
  providers.gradleProperty("tonada.msi").orNull?.let { systemProperty("tonada.msi", it) }
  // Muchas esperan a que suene algo: varias a la vez, si el computador tiene con qué.
  maxParallelForks = (Runtime.getRuntime().availableProcessors() / 4).coerceAtLeast(1)
}
