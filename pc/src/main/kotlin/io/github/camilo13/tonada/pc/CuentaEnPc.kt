package io.github.camilo13.tonada.pc

import io.github.camilo13.tonada.cuenta.ArchivosDelAparato
import io.github.camilo13.tonada.cuenta.Caja
import io.github.camilo13.tonada.cuenta.FallaDeCuenta
import io.github.camilo13.tonada.cuenta.Motivo
import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.datos.ArchivoDeCancion
import io.github.camilo13.tonada.datos.Cancion
import java.awt.Desktop
import java.net.URI
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.util.Properties
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.IOException
import okio.Source
import okio.source

/** La cuenta: lo que está en la carpeta «Tonada» sube, y ahí queda lo que baja. */
class ArchivosDePc(private val nuestra: CarpetaTonada) : ArchivosDelAparato {
  override suspend fun esDeTonada(c: Cancion): Boolean = nuestra.esDeAqui(c)

  override fun abrir(c: Cancion): Source? =
    try {
      rutaDe(c.rutaRelativa, c.nombreArchivo).source()
    } catch (_: NoSuchFileException) {
      null
    }

  override suspend fun comprobarQueCaben(bytes: Long) {
    if (!hayCarpeta().cabe(bytes)) throw FallaDeCuenta(Motivo.APARATO_LLENO, "No hay espacio en este computador para bajar más música.")
  }

  override suspend fun guardar(cancionId: String, nombre: String, bajado: okio.Path): ArchivoDeCancion {
    val quedo = hayCarpeta().guardar(nombre) { Files.copy(bajado.toNioPath(), it) }
    return ArchivoDeCancion(cancionId, null, quedo.rutaRelativa, quedo.nombreArchivo, quedo.tamano, 0, true)
  }

  private suspend fun hayCarpeta(): CarpetaTonada = nuestra.also { if (!it.esta()) throw FallaDeCuenta(Motivo.SIN_CARPETA, NO_APARECE_LA_CARPETA) }
}

/** Un archivo que solo puede leer el usuario del computador, como hacen git y otros programas. */
class CajaEnArchivo(private val archivo: Path) : Caja {
  override suspend fun leer(): String? = withContext(Dispatchers.IO) { if (archivo.exists()) archivo.readText().ifBlank { null } else null }

  override suspend fun guardar(secreto: String) =
    withContext(Dispatchers.IO) {
      archivo.deleteIfExists()
      // En Windows, la carpeta de datos de cada usuario ya está cerrada para los demás.
      if ("posix" in archivo.fileSystem.supportedFileAttributeViews()) {
        Files.createFile(archivo, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
      }
      archivo.writeText(secreto)
    }

  override suspend fun vaciar() {
    withContext(Dispatchers.IO) { archivo.deleteIfExists() }
  }
}

/** La puso Gradle al armar la app (pc/build.gradle.kts). Sin ella, Tonada funciona igual, pero sin cuenta. */
fun claveDeGoogle(): ClaveDeGoogle {
  val p = Properties()
  ClaveDeGoogle::class.java.getResourceAsStream("/google.properties")?.use(p::load)
  return ClaveDeGoogle(p.getProperty("id").orEmpty(), p.getProperty("secreto").orEmpty())
}

/** En Linux, Java solo sabe abrir el navegador en GNOME: `xdg-open` está en todos los escritorios. */
fun abrirEnElNavegador(url: String) {
  if (Lugares.enWindows) Desktop.getDesktop().browse(URI(url))
  else
    try {
      ProcessBuilder("xdg-open", url).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    } catch (e: IOException) {
      if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) Desktop.getDesktop().browse(URI(url)) else throw e
    }
}
