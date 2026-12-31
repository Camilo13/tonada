package io.github.camilo13.tonada.pc.internet

import io.github.camilo13.tonada.pc.audio.ArchivoEntero
import io.github.camilo13.tonada.pc.audio.Fuente
import io.github.camilo13.tonada.youtube.DireccionesDeAudio
import io.github.camilo13.tonada.youtube.Trozo
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.FileTime
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.inputStream
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.setLastModifiedTime

/**
 * Las canciones que se oyen de internet. Las que llegaron enteras se quedan un tiempo en [carpeta]
 * (hasta [maximo] bytes, y se van las más viejas): repetirlas no gasta internet, y guardarlas con ⬇
 * es copiarlas.
 */
class AudiosEnLinea(
  private val carpeta: Path,
  private val direcciones: DireccionesDeAudio,
  private val trozo: (url: String, desde: Long, hasta: Long) -> Trozo,
  private val hayRed: () -> Boolean,
  private val maximo: Long = MAXIMO,
) {
  private val abiertos = mutableSetOf<AudioEnLinea>()
  private var lista: AudioEnLinea? = null
  private var numero = 0

  init {
    // Lo que quedó a medias la vez pasada.
    carpeta.createDirectories().listDirectoryEntries("*$A_MEDIAS").forEach(::borrar)
  }

  /** Para que suene. Sin esperar: lo que falte se espera al leer. */
  @Synchronized
  fun abrir(video: String): Fuente {
    val previa = lista
    lista = null
    if (previa != null && (previa.video != video || previa.falla != null)) previa.close()
    val guardada = archivoDe(video)
    if (guardada.exists()) {
      if (previa?.video == video) previa.close()
      marcar(guardada)
      return ArchivoEntero(guardada)
    }
    if (previa != null && previa.video == video && previa.falla == null) return previa.also { it.seguir() }
    return nuevo(video, soloElComienzo = false)
  }

  /** Deja llegando el comienzo de la que sigue, para que empiece sin esperar. Si no se puede, no pasa nada. */
  @Synchronized
  fun preparar(video: String) {
    if (lista?.video == video) return
    lista?.close()
    lista = if (archivoDe(video).exists()) null else nuevo(video, soloElComienzo = true)
  }

  private fun nuevo(video: String, soloElComienzo: Boolean): AudioEnLinea =
    AudioEnLinea(video, carpeta.resolve("$video.${++numero}$A_MEDIAS"), direcciones, trozo, hayRed, soloElComienzo, ::alSoltar).also { abiertos += it }

  /** Ya nadie la usa: si llegó entera, se queda. */
  @Synchronized
  private fun alSoltar(a: AudioEnLinea) {
    abiertos -= a
    if (!a.entero) return borrar(a.archivo)
    try {
      Files.move(a.archivo, archivoDe(a.video), StandardCopyOption.REPLACE_EXISTING)
      marcar(archivoDe(a.video))
      podar()
    } catch (_: IOException) {
      borrar(a.archivo)
    }
  }

  /**
   * Si el audio de [video] ya llegó (y es del tamaño [bytes], si se sabe), lo copia a [destino]. Si
   * está sonando y todavía llega, lo espera: no se baja dos veces.
   */
  fun copiar(video: String, bytes: Long?, destino: File, avance: (Float) -> Unit = {}, seguir: () -> Boolean): Boolean {
    val llegando = synchronized(this) { if (archivoDe(video).exists()) null else abiertos.firstOrNull { it.video == video && it.falla == null } ?: return false }
    if (llegando != null && !llegando.esperarEntera(avance, seguir)) return false
    // Se abre con el candado puesto: así no lo mueven ni lo borran entre mirar y abrir.
    val entrada =
      synchronized(this) {
        val esta = archivoDe(video).takeIf { it.exists() } ?: abiertos.firstOrNull { it.video == video && it.entero }?.archivo ?: return false
        if (bytes != null && esta.fileSize() != bytes) return false
        esta.inputStream()
      }
    entrada.use { de ->
      destino.outputStream().use { a ->
        val paso = ByteArray(256 * 1024)
        while (true) {
          if (!seguir()) throw InterruptedIOException("Cancelado")
          val n = de.read(paso)
          if (n < 0) return true
          a.write(paso, 0, n)
        }
      }
    }
  }

  /** Cuánto ocupa lo que se guardó. */
  fun ocupa(): Long = guardadas().sumOf { tamano(it) }

  @Synchronized fun borrarTodo() = guardadas().forEach(::borrar)

  private fun podar() {
    var total = ocupa()
    for (viejo in guardadas().sortedBy { fecha(it) }) {
      if (total <= maximo) return
      total -= tamano(viejo)
      borrar(viejo)
    }
  }

  private fun archivoDe(video: String): Path = carpeta.resolve(video + ENTERA)

  private fun guardadas(): List<Path> = carpeta.listDirectoryEntries().filter { it.name.endsWith(ENTERA) }

  private fun marcar(p: Path) {
    try {
      p.setLastModifiedTime(FileTime.fromMillis(System.currentTimeMillis()))
    } catch (_: IOException) {}
  }

  private fun fecha(p: Path): Long = try { p.getLastModifiedTime().toMillis() } catch (_: IOException) { 0 }

  private fun tamano(p: Path): Long = try { p.fileSize() } catch (_: IOException) { 0 }

  private fun borrar(p: Path) {
    try {
      p.deleteIfExists()
    } catch (_: IOException) {
      // En Windows no se borra uno abierto: se irá la próxima vez.
    }
  }

  private companion object {
    const val A_MEDIAS = ".parte"
    const val ENTERA = ".audio"
    const val MAXIMO = 300L * 1024 * 1024
  }
}
