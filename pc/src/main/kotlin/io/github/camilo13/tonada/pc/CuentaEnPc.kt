package io.github.camilo13.tonada.pc

import io.github.camilo13.tonada.cuenta.ArchivosDelAparato
import io.github.camilo13.tonada.cuenta.Caja
import io.github.camilo13.tonada.cuenta.FallaDeCuenta
import io.github.camilo13.tonada.cuenta.Motivo
import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.datos.ArchivoDeCancion
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.reglas.nombreLibre
import java.awt.Desktop
import java.net.URI
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.util.Properties
import kotlin.io.path.createDirectories
import kotlin.io.path.createDirectory
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.isDirectory
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okio.IOException
import okio.Source
import okio.source

/** La carpeta «Tonada» que hay dentro de la de la música: lo que está ahí sube a la cuenta, y ahí queda lo que baja. */
class ArchivosDePc(private val carpeta: Flow<Path>, private val delSistema: Path) : ArchivosDelAparato {
  override suspend fun esDeTonada(c: Cancion): Boolean = c.rutaRelativa.startsWith(archivoEn(carpeta.first().resolve(CARPETA).resolve("x"), 0, "", "", null, null, 0, 0).rutaRelativa)

  override fun abrir(c: Cancion): Source? =
    try {
      rutaDe(c.rutaRelativa, c.nombreArchivo).source()
    } catch (_: NoSuchFileException) {
      null
    }

  override suspend fun comprobarQueCaben(bytes: Long) =
    withContext(Dispatchers.IO) {
      if (Files.getFileStore(raiz()).usableSpace < bytes + RESERVA) throw FallaDeCuenta(Motivo.APARATO_LLENO, "No hay espacio en este computador para bajar más música.")
    }

  override suspend fun guardar(cancionId: String, nombre: String, bajado: okio.Path): ArchivoDeCancion =
    withContext(Dispatchers.IO) {
      val destino = raiz().resolve(CARPETA)
      if (!destino.isDirectory()) destino.createDirectory()
      val libre = nombreLibre(nombre) { destino.resolve(it).exists() }
      // Empieza por punto: mientras se copia, la biblioteca no lo ve a medias.
      val aMedias = destino.resolve(".$libre.bajando")
      try {
        Files.copy(bajado.toNioPath(), aMedias, StandardCopyOption.REPLACE_EXISTING)
        Files.move(aMedias, destino.resolve(libre))
      } finally {
        aMedias.deleteIfExists()
      }
      val quedo = archivoEn(destino.resolve(libre), destino.resolve(libre).fileSize(), "", "", null, null, 0, 0)
      ArchivoDeCancion(cancionId, null, quedo.rutaRelativa, quedo.nombreArchivo, quedo.tamano, 0, true)
    }

  /** La del sistema se crea si no está. La que eligió la persona no: puede ser un disco que se desconectó. */
  private suspend fun raiz(): Path {
    val elegida = carpeta.first()
    if (elegida == delSistema) elegida.createDirectories()
    if (!elegida.isDirectory()) throw FallaDeCuenta(Motivo.SIN_CARPETA, "No aparece la carpeta de tu música. ¿Está conectado el disco?")
    return elegida
  }

  private companion object {
    const val CARPETA = "Tonada"
    const val RESERVA = 300L * 1024 * 1024
  }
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
