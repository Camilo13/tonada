package io.github.camilo13.tonada.pc.internet

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.importar.DondeGuardar
import io.github.camilo13.tonada.importar.DondeQuedan
import io.github.camilo13.tonada.importar.ImagenDeCaratula
import io.github.camilo13.tonada.importar.PistaDeAudio
import io.github.camilo13.tonada.pc.CarpetaTonada
import io.github.camilo13.tonada.pc.NO_APARECE_LA_CARPETA
import io.github.camilo13.tonada.pc.audio.AudioAbierto
import io.github.camilo13.tonada.pc.audio.NoEsAudio
import io.github.camilo13.tonada.reglas.Formato
import io.github.camilo13.tonada.reglas.LADO_DE_CARATULA
import io.github.camilo13.tonada.reglas.cuadroDeCaratula
import java.io.File
import java.io.OutputStream
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneId
import kotlin.io.path.createDirectories
import kotlin.io.path.outputStream
import kotlinx.coroutines.runBlocking
import org.bytedeco.ffmpeg.global.avcodec.AV_CODEC_ID_AAC
import org.bytedeco.ffmpeg.global.avcodec.AV_CODEC_ID_OPUS
import org.bytedeco.ffmpeg.global.avcodec.av_packet_alloc
import org.bytedeco.ffmpeg.global.avcodec.av_packet_free
import org.bytedeco.ffmpeg.global.avcodec.av_packet_unref
import org.bytedeco.ffmpeg.global.avformat.av_read_frame
import org.bytedeco.ffmpeg.global.avutil.AV_NOPTS_VALUE
import org.bytedeco.ffmpeg.global.avutil.av_q2d
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

const val NO_CABE_EN_EL_PC = "No queda espacio en este computador. Borra algo y vuelve a intentar."

/** La carpeta «Tonada» del computador, para la fila de lo que se guarda. */
class EnEstePc(private val nuestra: CarpetaTonada) : DondeQuedan {
  override val sinEspacio = NO_CABE_EN_EL_PC

  override suspend fun impedimento() = if (nuestra.esta()) null else NO_APARECE_LA_CARPETA

  override suspend fun quedaEspacio() = nuestra.cabe(0)

  override fun anotar(que: String) = System.err.println("Tonada: $que")
}

/** Guarda en la carpeta «Tonada» del computador. El audio lo lee FFmpeg y la carátula la recorta Skia. */
class GuardarEnPc(
  private val nuestra: CarpetaTonada,
  private val audios: AudiosEnLinea,
  private val conRed: () -> Boolean,
  private val dePaso: Path,
) : DondeGuardar {
  init {
    // Lo que quedó de paso si el computador se apagó a la mitad.
    dePaso.createDirectories().toFile().listFiles()?.forEach { it.delete() }
  }

  override val temporales: File
    get() = dePaso.toFile()

  override fun hayRed(): Boolean = conRed()

  override fun hayEspacioPara(bytes: Long): Boolean = runBlocking { nuestra.cabe(bytes) }

  override fun hora(ms: Long): String = horaDe(ms)

  override fun copiarLoQueSono(video: String, bytes: Long?, destino: File, avance: (Float) -> Unit, seguir: () -> Boolean): Boolean =
    audios.copiar(video, bytes, destino, avance, seguir)

  override suspend fun guardar(nombre: String, formato: Formato, llenar: (OutputStream) -> Unit): (Cancion) -> Boolean {
    val quedo = nuestra.guardar(nombre) { it.outputStream().buffered(64 * 1024).use(llenar) }
    return { it.rutaRelativa == quedo.rutaRelativa && it.nombreArchivo == quedo.nombreArchivo }
  }

  override fun anotar(que: String) = System.err.println("Tonada: $que")

  override fun <T> conPista(archivo: File, formato: Formato, leer: (PistaDeAudio) -> T): T =
    try {
      AudioAbierto(archivo.toPath()).use { audio ->
        val esperado = if (formato == Formato.OPUS) AV_CODEC_ID_OPUS else AV_CODEC_ID_AAC
        check(audio.flujo.codecpar().codec_id() == esperado) { "No trae ${formato.extension}" }
        leer(PistaDeFfmpeg(audio))
      }
    } catch (e: NoEsAudio) {
      throw IllegalStateException(e)
    }

  private class PistaDeFfmpeg(private val audio: AudioAbierto) : PistaDeAudio {
    private val datos = audio.flujo.codecpar()

    override val configuracion: ByteArray? = datos.extradata_size().takeIf { it > 0 }?.let { n -> ByteArray(n).also { datos.extradata().get(it) } }
    override val frecuencia: Int
      get() = datos.sample_rate()

    override val canales: Int
      get() = datos.ch_layout().nb_channels()

    override fun cadaPaquete(hacer: (ByteArray, () -> Long) -> Unit) {
      val base = av_q2d(audio.flujo.time_base()) * 1_000_000
      val paquete = av_packet_alloc()
      try {
        while (av_read_frame(audio.formato, paquete) >= 0) {
          if (paquete.stream_index() == audio.pista) {
            hacer(ByteArray(paquete.size()).also { paquete.data().get(it) }) { ((paquete.pts().takeIf { it != AV_NOPTS_VALUE } ?: 0) * base).toLong() }
          }
          av_packet_unref(paquete)
        }
      } finally {
        av_packet_free(paquete)
      }
    }
  }

  override fun caratula(imagen: ByteArray): ImagenDeCaratula? =
    // Una imagen dañada es como no tener: la canción se guarda igual.
    runCatching {
        Image.makeFromEncoded(imagen).use { original ->
          val c = Bitmap.makeFromImage(original).use { b -> cuadroDeCaratula(b.width, b.height) { x, y -> b.getColor(x, y) } }
          val lado = minOf(c.lado, LADO_DE_CARATULA)
          Surface.makeRasterN32Premul(lado, lado).use { s ->
            val corte = Rect.makeXYWH(c.x.toFloat(), c.y.toFloat(), c.lado.toFloat(), c.lado.toFloat())
            s.canvas.drawImageRect(original, corte, Rect.makeWH(lado.toFloat(), lado.toFloat()), SamplingMode.MITCHELL, null, true)
            s.makeImageSnapshot().use { ImagenDeCaratula(checkNotNull(it.encodeToData(EncodedImageFormat.JPEG, 90)).bytes, lado, lado) }
          }
        }
      }
      .getOrNull()
}

/** «5:32 p. m.». A mano: el Java que va con la app no trae cómo se dice la hora en español. */
fun horaDe(ms: Long, donde: ZoneId = ZoneId.systemDefault()): String {
  val t = Instant.ofEpochMilli(ms).atZone(donde)
  return "${(t.hour + 11) % 12 + 1}:${t.minute.toString().padStart(2, '0')} ${if (t.hour < 12) "a. m." else "p. m."}"
}
