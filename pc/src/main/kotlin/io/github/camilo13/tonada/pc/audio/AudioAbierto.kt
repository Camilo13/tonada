package io.github.camilo13.tonada.pc.audio

import java.io.Closeable
import java.io.IOException
import java.nio.file.Path
import org.bytedeco.ffmpeg.avcodec.AVCodec
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avformat.AVInputFormat
import org.bytedeco.ffmpeg.avformat.AVStream
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.global.avformat.AV_DISPOSITION_ATTACHED_PIC
import org.bytedeco.ffmpeg.global.avformat.av_find_best_stream
import org.bytedeco.ffmpeg.global.avformat.avformat_alloc_context
import org.bytedeco.ffmpeg.global.avformat.avformat_close_input
import org.bytedeco.ffmpeg.global.avformat.avformat_find_stream_info
import org.bytedeco.ffmpeg.global.avformat.avformat_open_input
import org.bytedeco.ffmpeg.global.avutil.AVMEDIA_TYPE_AUDIO
import org.bytedeco.ffmpeg.global.avutil.AV_LOG_QUIET
import org.bytedeco.ffmpeg.global.avutil.AV_TIME_BASE
import org.bytedeco.ffmpeg.global.avutil.av_dict_get
import org.bytedeco.ffmpeg.global.avutil.av_log_set_level

/** El archivo no se pudo abrir, o no trae sonido. */
class NoEsAudio(cual: String) : IOException("No se puede oír $cual")

/**
 * Un audio abierto con FFmpeg: de aquí salen el sonido, las etiquetas y la carátula. Es un archivo o
 * una [Fuente], que sigue siendo de quien la abrió: aquí no se cierra.
 */
internal class AudioAbierto private constructor(private val nombre: String, fuente: Fuente?) : Closeable {
  constructor(ruta: Path) : this(ruta.toString(), null)

  constructor(fuente: Fuente) : this("lo que llega de internet", fuente)

  private val puente = fuente?.let(::PuenteConFfmpeg)
  val formato: AVFormatContext = if (puente == null) AVFormatContext(null) else avformat_alloc_context().apply { pb(puente.contexto) }

  /** El número de la pista de sonido adentro del archivo. */
  val pista: Int

  init {
    if (avformat_open_input(formato, nombre, null as AVInputFormat?, null as AVDictionary?) < 0) {
      puente?.close()
      throw NoEsAudio(nombre)
    }
    val encontrada =
      if (avformat_find_stream_info(formato, null as AVDictionary?) < 0) -1
      else av_find_best_stream(formato, AVMEDIA_TYPE_AUDIO, -1, -1, null as AVCodec?, 0)
    if (encontrada < 0) {
      close()
      throw NoEsAudio(nombre)
    }
    pista = encontrada
  }

  val flujo: AVStream = formato.streams(pista)

  val duracionMs: Long = (formato.duration().coerceAtLeast(0)) * 1000 / AV_TIME_BASE

  /** Una etiqueta («title», «artist»…). En un Ogg van en la pista; en los demás, en el archivo. */
  fun etiqueta(nombre: String): String? =
    listOf(formato.metadata(), flujo.metadata()).firstNotNullOfOrNull { d ->
      d?.let { av_dict_get(it, nombre, null, 0) }?.value()?.getString(Charsets.UTF_8)?.trim()?.ifEmpty { null }
    }

  /** La carátula que trae adentro, tal cual (JPEG o PNG). */
  fun caratula(): ByteArray? {
    for (i in 0 until formato.nb_streams()) {
      val s = formato.streams(i)
      if (s.disposition() and AV_DISPOSITION_ATTACHED_PIC == 0) continue
      val imagen = s.attached_pic()
      if (imagen.size() <= 0) continue
      return ByteArray(imagen.size()).also { imagen.data().get(it) }
    }
    return null
  }

  override fun close() {
    avformat_close_input(formato)
    puente?.close()
  }

  companion object {
    init {
      // Lo que falla se dice en la pantalla; lo demás que cuenta FFmpeg no hace falta.
      av_log_set_level(AV_LOG_QUIET)
    }
  }
}

/** Lo que dice el archivo de sí mismo. */
data class Etiquetas(val titulo: String?, val artista: String?, val album: String?, val pista: Int?, val duracionMs: Long)

/** null si no es un audio que se pueda oír. */
fun leerEtiquetas(ruta: Path): Etiquetas? =
  try {
    AudioAbierto(ruta).use { a ->
      Etiquetas(
        titulo = a.etiqueta("title"),
        artista = a.etiqueta("artist") ?: a.etiqueta("album_artist"),
        album = a.etiqueta("album"),
        // «3» o «3/12».
        pista = a.etiqueta("track")?.substringBefore('/')?.trim()?.toIntOrNull()?.takeIf { it > 0 },
        duracionMs = a.duracionMs,
      )
    }
  } catch (_: NoEsAudio) {
    null
  }

/** Lo que se muestra en los detalles y no se guarda en la base. [origen]: de qué video la bajó Tonada. */
data class DeAdentro(val kbps: Long?, val origen: String?)

fun leerDeAdentro(ruta: Path): DeAdentro? =
  try {
    AudioAbierto(ruta).use { a -> DeAdentro(listOf(a.flujo.codecpar().bit_rate(), a.formato.bit_rate()).firstOrNull { it > 0 }?.let { it / 1000 }, a.etiqueta("PURL")) }
  } catch (_: NoEsAudio) {
    null
  }

fun leerCaratula(ruta: Path): ByteArray? =
  try {
    AudioAbierto(ruta).use { it.caratula() }
  } catch (_: NoEsAudio) {
    null
  }
