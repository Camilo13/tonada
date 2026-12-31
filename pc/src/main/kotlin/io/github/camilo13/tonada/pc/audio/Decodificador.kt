package io.github.camilo13.tonada.pc.audio

import java.io.Closeable
import java.nio.file.Path
import org.bytedeco.ffmpeg.avcodec.AVCodecContext
import org.bytedeco.ffmpeg.avcodec.AVPacket
import org.bytedeco.ffmpeg.avutil.AVChannelLayout
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.global.avcodec.av_packet_alloc
import org.bytedeco.ffmpeg.global.avcodec.av_packet_free
import org.bytedeco.ffmpeg.global.avcodec.av_packet_unref
import org.bytedeco.ffmpeg.global.avcodec.avcodec_alloc_context3
import org.bytedeco.ffmpeg.global.avcodec.avcodec_find_decoder
import org.bytedeco.ffmpeg.global.avcodec.avcodec_flush_buffers
import org.bytedeco.ffmpeg.global.avcodec.avcodec_free_context
import org.bytedeco.ffmpeg.global.avcodec.avcodec_open2
import org.bytedeco.ffmpeg.global.avcodec.avcodec_parameters_to_context
import org.bytedeco.ffmpeg.global.avcodec.avcodec_receive_frame
import org.bytedeco.ffmpeg.global.avcodec.avcodec_send_packet
import org.bytedeco.ffmpeg.global.avformat.AVSEEK_FLAG_BACKWARD
import org.bytedeco.ffmpeg.global.avformat.av_read_frame
import org.bytedeco.ffmpeg.global.avformat.av_seek_frame
import org.bytedeco.ffmpeg.global.avutil.AVERROR_EAGAIN
import org.bytedeco.ffmpeg.global.avutil.AVERROR_EOF
import org.bytedeco.ffmpeg.global.avutil.AV_CHANNEL_ORDER_UNSPEC
import org.bytedeco.ffmpeg.global.avutil.AV_NOPTS_VALUE
import org.bytedeco.ffmpeg.global.avutil.AV_SAMPLE_FMT_S16
import org.bytedeco.ffmpeg.global.avutil.av_channel_layout_default
import org.bytedeco.ffmpeg.global.avutil.av_frame_alloc
import org.bytedeco.ffmpeg.global.avutil.av_frame_free
import org.bytedeco.ffmpeg.global.avutil.av_q2d
import org.bytedeco.ffmpeg.global.swresample.swr_alloc_set_opts2
import org.bytedeco.ffmpeg.global.swresample.swr_convert
import org.bytedeco.ffmpeg.global.swresample.swr_free
import org.bytedeco.ffmpeg.global.swresample.swr_get_out_samples
import org.bytedeco.ffmpeg.global.swresample.swr_init
import org.bytedeco.ffmpeg.swresample.SwrContext
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.PointerPointer

/** El sonido que se le da a los parlantes: siempre igual, venga como venga el archivo. */
const val FRECUENCIA = 48_000
const val CANALES = 2
const val BYTES_POR_MUESTRA = 2 * CANALES

/** Con tantos pedazos dañados seguidos, el archivo no sirve de ahí en adelante. */
private const val PEDAZOS_MALOS = 200

/** Vuelve un archivo de audio sonido de 48 kHz, estéreo y 16 bits, pedazo por pedazo. */
internal class Decodificador(private val audio: AudioAbierto) : Closeable {
  constructor(ruta: Path) : this(AudioAbierto(ruta))

  private val codec: AVCodecContext
  private val salida = AVChannelLayout()
  private var conversor = SwrContext(null)
  private val paquete = av_packet_alloc()
  private val cuadro = av_frame_alloc()
  private var bytes = BytePointer(0L)
  private val base = av_q2d(audio.flujo.time_base())
  private val inicio = audio.flujo.start_time().takeIf { it != AV_NOPTS_VALUE } ?: 0L
  private var saltarHastaMs = 0.0

  /** Dónde termina lo último que dio [leer]. */
  var posicionMs = 0.0
    private set

  val duracionMs: Long
    get() = audio.duracionMs

  init {
    val decodificador = avcodec_find_decoder(audio.flujo.codecpar().codec_id())
    if (decodificador == null || decodificador.isNull) {
      audio.close()
      throw NoEsAudio("ese audio")
    }
    codec = avcodec_alloc_context3(decodificador)
    avcodec_parameters_to_context(codec, audio.flujo.codecpar())
    // Un WAV puede no decir cuál canal es cuál: se toma lo normal para esa cantidad.
    if (codec.ch_layout().order() == AV_CHANNEL_ORDER_UNSPEC) av_channel_layout_default(codec.ch_layout(), codec.ch_layout().nb_channels())
    av_channel_layout_default(salida, CANALES)
    val abrio =
      avcodec_open2(codec, decodificador, null as AVDictionary?) >= 0 &&
        swr_alloc_set_opts2(conversor, salida, AV_SAMPLE_FMT_S16, FRECUENCIA, codec.ch_layout(), codec.sample_fmt(), codec.sample_rate(), 0, null) >= 0 &&
        swr_init(conversor) >= 0
    if (!abrio) {
      close()
      throw NoEsAudio("ese audio")
    }
  }

  /** El pedazo que sigue, o null si ya terminó. */
  fun leer(): ByteArray? {
    var malos = 0
    while (malos < PEDAZOS_MALOS) {
      val r = avcodec_receive_frame(codec, cuadro)
      when {
        r >= 0 -> convertir()?.let { return it }
        r == AVERROR_EOF() -> return null
        else -> {
          // Pide más, o un pedazo venía dañado: se salta y el resto de la canción sigue sonando.
          if (r != AVERROR_EAGAIN()) malos++
          alimentar()
        }
      }
    }
    return null
  }

  private fun alimentar() {
    while (av_read_frame(audio.formato, paquete) >= 0) {
      val esDeAqui = paquete.stream_index() == audio.pista
      if (esDeAqui) avcodec_send_packet(codec, paquete)
      av_packet_unref(paquete)
      if (esDeAqui) return
    }
    avcodec_send_packet(codec, null as AVPacket?)
  }

  private fun convertir(): ByteArray? {
    val cabe = swr_get_out_samples(conversor, cuadro.nb_samples())
    if (bytes.capacity() < cabe.toLong() * BYTES_POR_MUESTRA) {
      bytes.close()
      bytes = BytePointer(cabe.toLong() * BYTES_POR_MUESTRA)
    }
    val muestras =
      PointerPointer<BytePointer>(1L).use { p -> swr_convert(conversor, p.put(0, bytes), cabe, cuadro.extended_data(), cuadro.nb_samples()) }
    val marca = cuadro.best_effort_timestamp()
    if (marca != AV_NOPTS_VALUE) posicionMs = (marca - inicio) * base * 1000
    if (muestras <= 0) return null
    val duracion = muestras * 1000.0 / FRECUENCIA
    val desde = posicionMs
    posicionMs += duracion
    // Al adelantar, el archivo cae un poco antes de lo pedido: eso no se oye.
    if (posicionMs <= saltarHastaMs) return null
    val sobran = if (saltarHastaMs > desde) ((saltarHastaMs - desde) * FRECUENCIA / 1000).toInt().coerceIn(0, muestras - 1) else 0
    saltarHastaMs = 0.0
    val pedazo = ByteArray((muestras - sobran) * BYTES_POR_MUESTRA)
    bytes.position(sobran.toLong() * BYTES_POR_MUESTRA).get(pedazo)
    bytes.position(0)
    return pedazo
  }

  fun irA(ms: Long) {
    val destino = ms.coerceAtLeast(0)
    av_seek_frame(audio.formato, audio.pista, inicio + (destino / 1000.0 / base).toLong(), AVSEEK_FLAG_BACKWARD)
    avcodec_flush_buffers(codec)
    swr_init(conversor)
    saltarHastaMs = destino.toDouble()
    posicionMs = destino.toDouble()
  }

  override fun close() {
    bytes.close()
    swr_free(conversor)
    av_frame_free(cuadro)
    av_packet_free(paquete)
    avcodec_free_context(codec)
    salida.close()
    audio.close()
  }
}
