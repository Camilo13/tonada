package io.github.camilo13.tonada.iphone.internet

import io.github.camilo13.tonada.cuenta.Internet
import io.github.camilo13.tonada.cuenta.Pedido
import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.parecida
import io.github.camilo13.tonada.importar.Bajada
import io.github.camilo13.tonada.importar.DondeQuedan
import io.github.camilo13.tonada.importar.EscritorM4a
import io.github.camilo13.tonada.importar.GuardarDeInternet
import io.github.camilo13.tonada.importar.ImagenDeCaratula
import io.github.camilo13.tonada.importar.Resultado
import io.github.camilo13.tonada.iphone.Carpeta
import io.github.camilo13.tonada.reglas.CONEXION_LENTA_SIGO
import io.github.camilo13.tonada.reglas.DesdeNombre
import io.github.camilo13.tonada.reglas.ESPERANDO_TURNO
import io.github.camilo13.tonada.reglas.Formato
import io.github.camilo13.tonada.reglas.LADO_DE_CARATULA
import io.github.camilo13.tonada.reglas.cuadroDeCaratula
import io.github.camilo13.tonada.reglas.nombreDeVideo
import io.github.camilo13.tonada.reglas.nombreParaGuardar
import io.github.camilo13.tonada.reglas.textoBajando
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.Prioridad
import io.github.camilo13.tonada.youtube.SpotifyEnYouTube
import io.github.camilo13.tonada.youtube.Video
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import okio.ByteString
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.use
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

const val NO_CABE_EN_EL_IPHONE = "No queda espacio en el iPhone. Borra algo y vuelve a intentar."

/** La carpeta de Tonada, para la fila de lo que se guarda. Siempre está. */
class EnEsteIphone(private val carpeta: Carpeta) : DondeQuedan {
  override val sinEspacio = NO_CABE_EN_EL_IPHONE

  override suspend fun impedimento(): String? = null

  override suspend fun quedaEspacio() = carpeta.caben(0)

  override fun anotar(que: String) = println("Tonada: $que")
}

/**
 * Guarda en la carpeta de Tonada la canción de un video de YouTube: baja los pedazos de su audio, que ya
 * es AAC, y los pasa tal cual a un .m4a con el nombre, el artista y la carátula. Sin volver a codificar.
 */
class GuardarEnIphone(
  private val disco: FileSystem,
  private val carpeta: Carpeta,
  private val dePaso: Path,
  private val internet: Internet,
  private val red: () -> Red,
  private val youtube: YouTube,
  private val lecturas: Lecturas,
  spotify: Spotify,
  enYouTube: SpotifyEnYouTube,
  hora: (Long) -> String,
  avance: (Bajada?) -> Unit,
) : GuardarDeInternet(spotify::leer, enYouTube, lecturas::pausaHasta, hora, avance) {
  override suspend fun intentar(id: String, conocidas: List<Cancion>, forzar: Boolean, nombre: DesdeNombre?): Resultado {
    avance(Bajada(textoBajando(null, null), null))
    var titulo: String? = null
    val audio = dePaso / "$id.aac"
    val cancion = dePaso / "$id.m4a"
    try {
      val video = leer(id)
      val (t, artista) = nombre ?: nombreDeVideo(video.titulo, video.canal)
      titulo = t
      if (!forzar) parecida(conocidas, t, video.duracionMs)?.let { return Resultado.Tenia(it, t) }
      // Lo que se baja y lo que queda guardado.
      if (!carpeta.caben(video.duracionMs / 8 * video.audio.kbps * 2)) return Resultado.SinEspacio
      avance(Bajada(textoBajando(t, 0), 0f))
      disco.createDirectories(dePaso)
      bajar(video, audio, t)
      avance(Bajada("Guardando «$t»…", null))
      val caratula = youtube.imagen(video)?.let(::caratulaDe)
      armar(audio, cancion, listOfNotNull("TITLE" to t, artista?.let { "ARTIST" to it }), caratula, video.audio.kbps)
      currentCoroutineContext().ensureActive()
      val quedo = carpeta.meter(cancion, nombreParaGuardar(if (artista != null) "$artista - $t" else t, Formato.M4A))
      return Resultado.Guardada({ carpeta.rutaDe(it) == quedo }, t, id)
    } catch (e: NoSePudo) {
      return Resultado.Fallo(e.motivo, titulo)
    } finally {
      disco.delete(audio)
      disco.delete(cancion)
    }
  }

  private suspend fun leer(id: String): Video {
    var intentos = 0
    while (true) {
      try {
        return lecturas.video(id, Prioridad.BAJAR) { avance(Bajada(textoBajando(null, null), null, ESPERANDO_TURNO)) }
      } catch (e: NoSePudo) {
        if (e.motivo != Motivo.SIN_INTERNET) throw e
        if (!hayOVuelve(red)) throw e
        if (++intentos >= INTENTOS_DE_LEER) throw NoSePudo(Motivo.LENTA, e)
        avance(Bajada(textoBajando(null, null), null, CONEXION_LENTA_SIGO))
        delay(2_000L * intentos)
      }
    }
  }

  /** Los pedazos, de a [A_LA_VEZ] y en orden. Si YouTube ya no acepta la dirección, se pide otra y sigue donde iba. */
  private suspend fun bajar(video: Video, destino: Path, titulo: String) {
    var pedazos = youtube.pedazosDe(video)
    val cuantos = pedazos.size
    var van = 0
    var renovadas = 0
    disco.write(destino) {
      while (van < cuantos) {
        val desde = van
        try {
          val tanda = coroutineScope { pedazos.subList(desde, minOf(desde + A_LA_VEZ, cuantos)).map { async { pedazo(it, titulo, desde.toFloat() / cuantos) } }.awaitAll() }
          tanda.forEach { write(it) }
          van += tanda.size
          avance(Bajada(textoBajando(titulo, van * 100 / cuantos), van.toFloat() / cuantos))
        } catch (e: YaNoSirve) {
          if (++renovadas > RENOVACIONES) throw NoSePudo(Motivo.CAMBIO, e)
          lecturas.olvidar(video.id)
          pedazos = youtube.pedazosDe(leer(video.id))
          // Con otros pedazos, el audio saldría revuelto.
          if (pedazos.size != cuantos) throw NoSePudo(Motivo.CAMBIO)
        }
      }
    }
  }

  /** YouTube no aceptó la dirección: venció, o el iPhone cambió de red. */
  private class YaNoSirve : Exception("La dirección ya no sirve")

  private suspend fun YouTube.pedazosDe(v: Video): List<String> =
    try {
      pedazos(v)
    } catch (e: NoSePudo) {
      if (e.motivo != Motivo.CAMBIO) throw e
      lecturas.olvidar(v.id)
      pedazos(leer(v.id))
    }

  private suspend fun pedazo(url: String, titulo: String, fraccion: Float): ByteString {
    val insistir = Insistir(red)
    while (true) {
      try {
        return internet.pedir(Pedido("GET", url)) { r ->
          when {
            r.codigo == 200 -> soloTramas(r.cuerpo.readByteString())
            r.codigo in listOf(403, 404, 410) -> throw YaNoSirve()
            r.codigo == 408 || r.codigo == 429 || r.codigo >= 500 -> throw IOException("YouTube respondió ${r.codigo}")
            else -> throw NoSePudo(Motivo.CAMBIO)
          }
        }
      } catch (e: IOException) {
        insistir.trasFalla(e) { avance(Bajada(textoBajando(titulo, (fraccion * 100).toInt()), fraccion, CONEXION_LENTA_SIGO)) }
      }
    }
  }

  /** Se lee dos veces: la primera para medir cada trama, que el índice va adelante. */
  private fun armar(audio: Path, destino: Path, etiquetas: List<Pair<String, String>>, caratula: ImagenDeCaratula?, kbps: Int) {
    val tamanos = ArrayList<Int>(16_384)
    var primera: TramaDeAac? = null
    try {
      disco.read(audio) {
        while (true) {
          val t = trama() ?: break
          if (primera == null) primera = t
          tamanos += t.datos.size
        }
      }
      val como = primera ?: throw IOException("No llegó audio")
      disco.sink(destino).buffer().use { salida ->
        EscritorM4a(salida, como.configuracion, como.frecuencia, como.canales, tamanos.toIntArray(), IntArray(tamanos.size) { MUESTRAS_POR_TRAMA }, etiquetas, caratula, kbps).use { m4a ->
          disco.read(audio) { while (true) m4a.escribir((trama() ?: break).datos) }
        }
      }
    } catch (e: IOException) {
      // Si fue por falta de espacio, la fila lo dice.
      if (!carpeta.caben(0)) throw e
      throw NoSePudo(Motivo.CAMBIO, e)
    } catch (e: IllegalArgumentException) {
      throw NoSePudo(Motivo.CAMBIO, e)
    }
  }

  private companion object {
    const val INTENTOS_DE_LEER = 3
    const val A_LA_VEZ = 3
    const val RENOVACIONES = 2
  }
}

/** El cuadro de la imagen del video, en JPEG. Una imagen dañada es como no tener: la canción se guarda igual. */
fun caratulaDe(imagen: ByteArray): ImagenDeCaratula? =
  runCatching {
      val original = Image.makeFromEncoded(imagen)
      val puntos = Bitmap.makeFromImage(original)
      val c = cuadroDeCaratula(puntos.width, puntos.height) { x, y -> puntos.getColor(x, y) }
      val lado = minOf(c.lado, LADO_DE_CARATULA)
      val s = Surface.makeRasterN32Premul(lado, lado)
      val corte = Rect.makeXYWH(c.x.toFloat(), c.y.toFloat(), c.lado.toFloat(), c.lado.toFloat())
      s.canvas.drawImageRect(original, corte, Rect.makeWH(lado.toFloat(), lado.toFloat()), SamplingMode.MITCHELL, null, true)
      ImagenDeCaratula(checkNotNull(s.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, 90)).bytes, lado, lado)
    }
    .getOrNull()
