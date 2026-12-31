package io.github.camilo13.tonada.importar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.text.format.DateFormat
import android.util.Log
import androidx.core.graphics.get
import androidx.core.graphics.scale
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.reglas.Formato
import io.github.camilo13.tonada.reglas.LADO_DE_CARATULA
import io.github.camilo13.tonada.reglas.cuadroDeCaratula
import io.github.camilo13.tonada.youtube.CacheEnLinea
import io.github.camilo13.tonada.youtube.hayRed
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.Date

/** Guarda en Música/Tonada del celular, con MediaStore, y lee el audio con lo que trae Android. */
class GuardarEnAndroid(private val contexto: Context, private val yaSono: CacheEnLinea) : DondeGuardar {
  override val temporales: File
    get() = contexto.cacheDir

  override fun hayRed(): Boolean = hayRed(contexto)

  override fun hayEspacioPara(bytes: Long): Boolean = io.github.camilo13.tonada.importar.hayEspacioPara(bytes)

  override fun hora(ms: Long): String = DateFormat.getTimeFormat(contexto).format(Date(ms))

  override fun copiarLoQueSono(video: String, bytes: Long?, destino: File, avance: (Float) -> Unit, seguir: () -> Boolean): Boolean =
    yaSono.copiar(video, bytes, destino, seguir)

  override suspend fun guardar(nombre: String, formato: Formato, llenar: (OutputStream) -> Unit): (Cancion) -> Boolean {
    val numero =
      guardarEnMusica(contexto, nombre, formato.mime) { pfd -> FileOutputStream(pfd.fileDescriptor).buffered(64 * 1024).use(llenar) }
    return { it.numero == numero }
  }

  override fun anotar(que: String) {
    Log.w(TAG, que)
  }

  override fun <T> conPista(archivo: File, formato: Formato, leer: (PistaDeAudio) -> T): T {
    val mime = if (formato == Formato.OPUS) MediaFormat.MIMETYPE_AUDIO_OPUS else MediaFormat.MIMETYPE_AUDIO_AAC
    val extractor = MediaExtractor()
    try {
      extractor.setDataSource(archivo.path)
      val pista = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == mime }
      checkNotNull(pista) { "No trae ${formato.extension}" }
      extractor.selectTrack(pista)
      return leer(PistaDeAndroid(extractor, extractor.getTrackFormat(pista)))
    } finally {
      extractor.release()
    }
  }

  private class PistaDeAndroid(private val extractor: MediaExtractor, private val formato: MediaFormat) : PistaDeAudio {
    /** Android la trae como «csd-0». */
    override val configuracion: ByteArray? = formato.getByteBuffer("csd-0")?.let { b -> ByteArray(b.remaining()).also { b.duplicate().get(it) } }
    override val frecuencia: Int
      get() = formato.getInteger(MediaFormat.KEY_SAMPLE_RATE)

    override val canales: Int
      get() = formato.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

    override fun cadaPaquete(hacer: (ByteArray, () -> Long) -> Unit) {
      val maximo = if (formato.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) formato.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
      val buffer = ByteBuffer.allocateDirect(maxOf(maximo, 64 * 1024))
      while (true) {
        buffer.clear()
        val n = extractor.readSampleData(buffer, 0)
        if (n < 0) return
        hacer(ByteArray(n).also { buffer.get(it) }) { extractor.sampleTime }
        extractor.advance()
      }
    }
  }

  override fun caratula(imagen: ByteArray): ImagenDeCaratula? {
    val original = BitmapFactory.decodeByteArray(imagen, 0, imagen.size) ?: return null
    try {
      val c = cuadroDeCaratula(original.width, original.height) { x, y -> original[x, y] }
      val recorte = Bitmap.createBitmap(original, c.x, c.y, c.lado, c.lado)
      val final = if (c.lado > LADO_DE_CARATULA) recorte.scale(LADO_DE_CARATULA, LADO_DE_CARATULA) else recorte
      val jpeg = ByteArrayOutputStream().also { final.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
      return ImagenDeCaratula(jpeg, final.width, final.height)
    } catch (e: RuntimeException) {
      return null
    }
  }

  private companion object {
    const val TAG = "TonadaYouTube"
  }
}
