package io.github.camilo13.tonada.pc

import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.readLines

/** Las carpetas de cada sistema: dónde guarda Tonada lo suyo y dónde suele estar la música. */
object Lugares {
  val casa: Path = Path.of(System.getProperty("user.home"))
  private val sistema = System.getProperty("os.name").lowercase()
  val enWindows = "win" in sistema

  /** La base (♥, listas) y los ajustes. Con -Dtonada.datos=… se usa otra, para probar sin tocar la de verdad. */
  val datos: Path by lazy {
    val elegida = System.getProperty("tonada.datos")?.let(Path::of)
    val normal =
      when {
        enWindows -> (variable("LOCALAPPDATA") ?: casa.resolve("AppData/Local")).resolve("Tonada")
        "mac" in sistema -> casa.resolve("Library/Application Support/Tonada")
        else -> (variable("XDG_DATA_HOME") ?: casa.resolve(".local/share")).resolve("tonada")
      }
    (elegida ?: normal).createDirectories()
  }

  /**
   * Donde queda el programa en Windows (lo dice pc/build.gradle.kts). Nunca en la carpeta de [datos]: al
   * actualizar o desinstalar, el instalador borra entera la del programa.
   */
  val programaEnWindows: Path by lazy { (variable("LOCALAPPDATA") ?: casa.resolve("AppData/Local")).resolve("Programs/Tonada") }

  private var candado: FileLock? = null

  /** Dos Tonadas a la vez escribirían en los mismos archivos. El candado se suelta solo al cerrarla. */
  fun soyLaUnica(): Boolean {
    candado = FileChannel.open(datos.resolve("abierta.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE).tryLock()
    return candado != null
  }

  /** La carpeta de música del sistema: en Linux puede llamarse «Música» o «Music». */
  fun musica(): Path {
    val deLinux = (variable("XDG_CONFIG_HOME") ?: casa.resolve(".config")).resolve("user-dirs.dirs")
    val dicha =
      if (deLinux.exists()) carpetaDeMusicaEn(deLinux.readLines(), casa) else null
    return listOfNotNull(dicha, casa.resolve("Música"), casa.resolve("Music")).firstOrNull { it.isDirectory() } ?: casa.resolve("Music")
  }

  private fun variable(nombre: String): Path? = System.getenv(nombre)?.takeIf { it.isNotBlank() }?.let(Path::of)
}

/** De ~/.config/user-dirs.dirs, la línea XDG_MUSIC_DIR="$HOME/Música". */
internal fun carpetaDeMusicaEn(lineas: List<String>, casa: Path): Path? =
  lineas
    .firstNotNullOfOrNull { Regex("XDG_MUSIC_DIR=\"(.+)\"").matchEntire(it.trim())?.groupValues?.get(1) }
    ?.let { Path.of(it.replace("\$HOME", casa.toString())) }
    // Sin carpeta propia, Linux pone la de la persona: esa entera no es la música.
    ?.takeIf { it != casa }
