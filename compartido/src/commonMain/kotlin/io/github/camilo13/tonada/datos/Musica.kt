package io.github.camilo13.tonada.datos

import io.github.camilo13.tonada.reglas.desdeNombre
import io.github.camilo13.tonada.reglas.repararTexto
import kotlinx.coroutines.flow.Flow

/** La música que hay en este aparato. En Android la da MediaStore; en el computador, una carpeta. */
interface MusicaDelAparato {
  /** Los audios que hay ahora, o null si no se pueden leer (sin permiso): entonces no se toca nada. */
  suspend fun leer(): List<Archivo>?

  /** Avisa cuando llega o se borra alguno. */
  fun cambios(): Flow<Unit>
}

/** Un archivo de audio del aparato, antes de volverse canción de Tonada. */
data class Archivo(
  /** El que le da el sistema, si usa números (MediaStore). */
  val numero: Long?,
  val rutaRelativa: String,
  val nombreArchivo: String,
  val tamano: Long,
  val titulo: String,
  val artista: String,
  val album: String?,
  val albumId: Long,
  val pista: Int?,
  val duracionMs: Long,
  val agregada: Long,
)

const val ARTISTA_DESCONOCIDO = "Artista desconocido"
const val DURACION_MINIMA_MS = 30_000L

/**
 * El nombre y el artista. Si el archivo no trae artista, se adivinan del nombre del archivo
 * («Los Kjarkas - Llorando se fue.mp3»).
 */
fun nombreYArtista(tituloEtiqueta: String?, artistaEtiqueta: String?, archivo: String): Pair<String, String> {
  val titulo = tituloEtiqueta.limpio()
  val artista = artistaEtiqueta.limpio()
  val adivinado = desdeNombre(archivo)
  if (artista != null) return (titulo ?: adivinado.titulo).ifEmpty { archivo } to artista
  // Sin etiqueta Android pone como título el nombre del archivo: ahí vale más lo adivinado.
  val sinEtiqueta = titulo == null || titulo == archivo.substringBeforeLast('.')
  return if (sinEtiqueta) adivinado.titulo.ifEmpty { archivo } to (adivinado.artista ?: ARTISTA_DESCONOCIDO)
  else titulo to ARTISTA_DESCONOCIDO
}

private const val SIN_DATO = "<unknown>"

/** Una etiqueta sin espacios de más y con las tildes arregladas. Android escribe «<unknown>» si no la trae. */
fun String?.limpio(): String? =
  this?.trim()?.takeIf { it.isNotEmpty() && it != SIN_DATO }?.let(::repararTexto)
