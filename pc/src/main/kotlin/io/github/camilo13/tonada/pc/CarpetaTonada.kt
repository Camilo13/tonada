package io.github.camilo13.tonada.pc

import io.github.camilo13.tonada.datos.Archivo
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.reglas.nombreLibre
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createDirectory
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.isDirectory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

const val NO_APARECE_LA_CARPETA = "No aparece la carpeta de tu música. ¿Está conectado el disco?"

/** La carpeta «Tonada» que hay dentro de la de la música: ahí queda lo que se baja de internet y de la cuenta. */
class CarpetaTonada(private val musica: Flow<Path>, private val delSistema: Path) {
  suspend fun esDeAqui(c: Cancion): Boolean = c.rutaRelativa.startsWith(comoArchivo(musica.first().resolve(NOMBRE).resolve("x"), 0).rutaRelativa)

  /** La del sistema se crea si no está. La que eligió la persona no: puede ser un disco que se desconectó. */
  suspend fun esta(): Boolean =
    withContext(Dispatchers.IO) {
      val elegida = musica.first()
      if (elegida == delSistema) elegida.createDirectories()
      elegida.isDirectory()
    }

  /** Si caben [bytes] y todavía queda espacio para el resto del computador. */
  suspend fun cabe(bytes: Long): Boolean = withContext(Dispatchers.IO) { Files.getFileStore(musica.first()).usableSpace >= bytes + RESERVA_EN_DISCO }

  /**
   * Un archivo nuevo: [escribir] lo llena en la dirección que le toca. Si ya hay uno que se llama así,
   * queda con un número. [en]: otra carpeta de la música, si todavía está.
   */
  suspend fun guardar(nombre: String, en: Path? = null, escribir: (Path) -> Unit): Archivo {
    val raiz = musica.first()
    return runInterruptible(Dispatchers.IO) {
      val carpeta = en?.takeIf { it.startsWith(raiz) && it.isDirectory() } ?: raiz.resolve(NOMBRE)
      if (!carpeta.isDirectory()) carpeta.createDirectory()
      val libre = nombreLibre(nombre) { carpeta.resolve(it).exists() }
      // Empieza por punto: mientras se escribe, la biblioteca no lo ve a medias.
      val aMedias = carpeta.resolve(".$libre.bajando")
      try {
        aMedias.deleteIfExists()
        escribir(aMedias)
        Files.move(aMedias, carpeta.resolve(libre))
      } finally {
        aMedias.deleteIfExists()
      }
      comoArchivo(carpeta.resolve(libre), carpeta.resolve(libre).fileSize())
    }
  }

  private fun comoArchivo(ruta: Path, tamano: Long) = archivoEn(ruta, tamano, "", "", null, null, 0, 0)

  private companion object {
    const val NOMBRE = "Tonada"
  }
}

/** Lo que se le deja libre al resto del computador. */
internal const val RESERVA_EN_DISCO = 300L * 1024 * 1024
