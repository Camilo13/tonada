package io.github.camilo13.tonada.iphone.internet

import io.github.camilo13.tonada.cuenta.Internet
import io.github.camilo13.tonada.cuenta.Pedido
import io.github.camilo13.tonada.cuenta.Respuesta
import io.github.camilo13.tonada.iphone.audio.sonido
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import javax.imageio.ImageIO
import kotlin.io.path.readBytes
import kotlinx.coroutines.delay
import okio.Buffer
import okio.ByteString
import okio.ByteString.Companion.toByteString
import okio.IOException

fun muestra(nombre: String): String = checkNotNull(object {}.javaClass.getResource("/youtube/$nombre")) { "Falta $nombre" }.readText()

/**
 * Un YouTube y un Spotify que contestan lo mismo que los de verdad, recortado. El audio es un tono de 2
 * segundos en [PEDAZOS] pedazos, como los da YouTube.
 */
class InternetDeMentira : Internet {
  /** Lo que se pidió, en orden: el método y la dirección. */
  val pedidos = CopyOnWriteArrayList<String>()
  val cuerpos = CopyOnWriteArrayList<String>()

  /** Los videos por los que se preguntó. */
  val leidos = CopyOnWriteArrayList<String>()
  @Volatile var conRed = true

  /** En vez de dejar ver el video. */
  @Volatile var estado = """{"status":"OK"}"""

  /** Cuántos pedazos se rechazan, como cuando la dirección vence, y cuántos se cortan a la mitad. */
  val rechazos = AtomicInteger(0)
  val cortes = AtomicInteger(0)
  @Volatile var demoraMs = 0L
  @Volatile var titulo = "Los Kjarkas - Llorando se fue (Video Oficial)"
  @Volatile var buscadas: String = muestra("canciones.json")

  /** Si está, lo que sale al buscar en YouTube Music, por lo que se escribió. */
  @Volatile var alBuscar: ((String) -> String)? = null
  val deSpotify = HashMap<String, String>()

  override suspend fun <T> pedir(pedido: Pedido, leer: suspend (Respuesta) -> T): T {
    pedidos += "${pedido.metodo} ${pedido.url}"
    val cuerpo = pedido.cuerpo?.let { Buffer().also(it.escribir).readUtf8() }.orEmpty()
    cuerpos += cuerpo
    if (!conRed) throw IOException("Sin internet")
    if (demoraMs > 0) delay(demoraMs)
    val (codigo, cabeceras, datos) = contestar(pedido.url, cuerpo)
    return leer(Respuesta(codigo, cabeceras, Buffer().write(datos)))
  }

  private fun contestar(url: String, cuerpo: String): Triple<Int, Map<String, String>, ByteString> {
    fun bien(t: String) = Triple(200, emptyMap<String, String>(), t.toByteArray().toByteString())
    val sigue = "LLAVE-DE-MAS" in cuerpo || "LLAVE-DE-MAS" in url
    return when {
      "/next" in url -> bien(muestra("mezcla.json"))
      // Cada filtro de YouTube Music se distingue por unas letras.
      "music.youtube.com/youtubei/v1/search" in url && "AAGAAgASgAMAB" in cuerpo -> bien(muestra("artistas.json"))
      "music.youtube.com/youtubei/v1/search" in url && "AAGAEgACgAMAB" in cuerpo -> bien(muestra("albumes.json"))
      "music.youtube.com/youtubei/v1/search" in url && "AAGAAgACgBMAB" in cuerpo -> bien(muestra("de-la-gente.json"))
      "music.youtube.com/youtubei/v1/search" in url -> bien(if (sigue) """{"continuationContents":{"musicShelfContinuation":{"contents":[]}}}""" else alBuscar?.invoke(ESCRITO.find(cuerpo)!!.groupValues[1]) ?: buscadas)
      "www.youtube.com/youtubei/v1/search" in url -> bien(muestra("videos.json"))
      "/browse" in url && sigue -> bien(muestra("lista-sigue.json"))
      "/browse" in url -> bien(muestra(if ("VLOLAK5uy" in cuerpo) "album.json" else if ("VLPLno" in cuerpo) "lista-no-existe.json" else "lista.json"))
      "/visitor_id" in url -> bien("""{"responseContext":{"visitorData":"VISITANTE"}}""")
      "/player" in url -> url.substringAfter("&id=").let { id ->
        leidos += id
        bien(
          """{"playabilityStatus":$estado,"videoDetails":{"videoId":"$id","title":"$titulo","author":"Los Kjarkas - Topic","lengthSeconds":"2","thumbnail":{"thumbnails":[]}},
            "streamingData":{"hlsManifestUrl":"https://manifest.googlevideo.com/maestra/${leidos.size}/$id"}}"""
        )
      }
      "/maestra/" in url -> bien(maestra(url.substringAfter("/maestra/")))
      "/audio/" in url -> bien((listOf("#EXTM3U", "#EXT-X-VERSION:3", "#EXT-X-PLAYLIST-TYPE:VOD", "#EXT-X-TARGETDURATION:7") + List(PEDAZOS) { "#EXTINF:7.0,\nhttps://rr1.googlevideo.com/pedazo/$it" } + "#EXT-X-ENDLIST").joinToString("\n"))
      "/pedazo/" in url && rechazos.getAndUpdate { maxOf(0, it - 1) } > 0 -> Triple(403, emptyMap(), ByteString.EMPTY)
      "/pedazo/" in url && cortes.getAndUpdate { maxOf(0, it - 1) } > 0 -> throw IOException("Se cortó")
      "/pedazo/" in url -> Triple(200, emptyMap(), TONO[url.substringAfterLast('/').toInt()])
      "i.ytimg.com" in url && "maxresdefault" in url -> Triple(404, emptyMap(), ByteString.EMPTY)
      "i.ytimg.com" in url || "googleusercontent.com" in url || "yt3.ggpht.com" in url -> Triple(200, emptyMap(), FOTO)
      url.startsWith("https://spotify.link/") -> Triple(307, mapOf("location" to "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC?si=x"), ByteString.EMPTY)
      "open.spotify.com/embed/" in url -> deSpotify[url.substringAfterLast('/')]?.let(::bien) ?: Triple(404, emptyMap(), ByteString.EMPTY)
      else -> Triple(404, emptyMap(), ByteString.EMPTY)
    }
  }

  companion object {
    const val PEDAZOS = 5
    private val ESCRITO = Regex(""""query":"([^"]*)"""")

    /** Una página de canciones de YouTube Music de 2 segundos, como duran los tonos: su id, su nombre y su artista. */
    fun pagina(canciones: List<Triple<String, String, String>>): String {
      fun columna(vararg t: String) = """{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[${t.joinToString(",") { """{"text":"$it"}""" }}]}}}"""
      val filas = canciones.joinToString(",") { (id, titulo, artista) ->
        """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$id"},"flexColumns":[${columna(titulo)},${columna(artista, " • ", "0:02")}],
          "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[{"url":"https://yt3.googleusercontent.com/$id=w120-h120","width":120,"height":120}]}}}}}"""
      }
      return """{"contents":{"tabbedSearchResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[{"musicShelfRenderer":{"contents":[$filas]}}]}}}}]}}}"""
    }

    /** Un doblaje y el original; cada uno liviano y normal. El vencimiento va en la dirección, como en la de verdad. */
    fun maestra(cual: String): String {
      val vence = System.currentTimeMillis() / 1000 + 6 * 3600
      fun audio(grupo: String, que: String, mas: String) = """#EXT-X-MEDIA:URI="https://manifest.googlevideo.com/expire/$vence/audio/$que/$grupo/$cual",TYPE=AUDIO,GROUP-ID="$grupo",LANGUAGE="es",NAME="Uno, con coma",$mas"""
      val doblado = okio.Buffer().writeUtf8("\n\u000d\n\u0005acont\u0012\u0006dubbed").readByteString().base64Url()
      return listOf(
          "#EXTM3U",
          audio("233", "liviano", "DEFAULT=YES,AUTOSELECT=YES"),
          audio("234", "doblado", "DEFAULT=NO,YT-EXT-XTAGS=\"$doblado\""),
          audio("234", "normal", "DEFAULT=YES,AUTOSELECT=YES"),
          "#EXT-X-STREAM-INF:BANDWIDTH=72636,CODECS=\"avc1.4D400C,mp4a.40.5\",RESOLUTION=240x240,AUDIO=\"233\"",
          "https://manifest.googlevideo.com/video/1",
          "#EXT-X-STREAM-INF:BANDWIDTH=160909,CODECS=\"avc1.4D400C,mp4a.40.2\",RESOLUTION=240x240,AUDIO=\"234\"",
          "https://manifest.googlevideo.com/video/2",
        )
        .joinToString("\n")
    }

    /** El tono en pedazos, cada uno con las etiquetas del comienzo que trae YouTube. */
    val TONO: List<ByteString> by lazy {
      val fuente = Buffer().write(sonido("aac").readBytes())
      val tramas = ArrayList<ByteString>()
      while (!fuente.exhausted()) {
        val largo = (fuente[3].toInt() and 3 shl 11) or (fuente[4].toInt() and 0xff shl 3) or (fuente[5].toInt() and 0xff shr 5)
        tramas += fuente.readByteString(largo.toLong())
      }
      tramas.chunked((tramas.size + PEDAZOS - 1) / PEDAZOS).map { p -> Buffer().writeUtf8("ID3").writeByte(4).writeShort(0).writeInt(63).write(ByteArray(63)).apply { p.forEach { write(it) } }.readByteString() }
    }

    /** Una foto de video, más ancha que alta. */
    val FOTO: ByteString by lazy {
      val foto = BufferedImage(640, 360, BufferedImage.TYPE_INT_RGB)
      for (x in 0 until 640) for (y in 0 until 360) foto.setRGB(x, y, (x * 255 / 640 shl 16) or (y * 255 / 360 shl 8) or 90)
      ByteArrayOutputStream().also { ImageIO.write(foto, "jpg", it) }.toByteArray().toByteString()
    }
  }
}
