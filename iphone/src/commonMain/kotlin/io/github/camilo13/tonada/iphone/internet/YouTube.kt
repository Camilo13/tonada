package io.github.camilo13.tonada.iphone.internet

import io.github.camilo13.tonada.cuenta.Cuerpo
import io.github.camilo13.tonada.cuenta.Internet
import io.github.camilo13.tonada.cuenta.Pedido
import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.esImagenDeInternet
import io.github.camilo13.tonada.reglas.listaDeYouTube
import io.github.camilo13.tonada.youtube.ArtistaEnInternet
import io.github.camilo13.tonada.youtube.Busquedas
import io.github.camilo13.tonada.youtube.BusquedasRecientes
import io.github.camilo13.tonada.youtube.Descubridor
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.ListaCompartida
import io.github.camilo13.tonada.youtube.ListaEnInternet
import io.github.camilo13.tonada.youtube.MAXIMO_DE_LISTA
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.PaginaEnInternet
import io.github.camilo13.tonada.youtube.PorDondeSigue
import io.github.camilo13.tonada.youtube.TipoDeBusqueda
import io.github.camilo13.tonada.youtube.Video
import io.github.camilo13.tonada.youtube.en
import io.github.camilo13.tonada.youtube.imagenesDe
import io.github.camilo13.tonada.youtube.texto
import io.github.camilo13.tonada.youtube.videoEnHls
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okio.ByteString.Companion.encodeUtf8
import okio.IOException

/**
 * YouTube en el iPhone: busca, lee listas, trae mezclas y pregunta por un video, sin cuenta y sin decir nada de la
 * persona. Hace los mismos pedidos que la librería de NewPipe, que es de Java y aquí no corre. Lo que
 * contesta se lee en `LeerYouTube.kt`. Todo lanza NoSePudo.
 */
class YouTube(private val internet: Internet, reloj: () -> Long = ::ahoraMs) : Busquedas, Descubridor {
  private val recientes = BusquedasRecientes(reloj)
  private val candado = Mutex()

  // ---------- Buscar ----------

  /** Si justo se está guardando otra, no se espera: se busca. */
  override fun yaBuscado(texto: String, tipo: TipoDeBusqueda): PaginaEnInternet? {
    if (!candado.tryLock()) return null
    try {
      return recientes.de(texto, tipo)
    } finally {
      candado.unlock()
    }
  }

  override suspend fun buscar(texto: String, tipo: TipoDeBusqueda): PaginaEnInternet {
    yaBuscado(texto, tipo)?.let { return it }
    var t = unTramo(texto, tipo, null)
    // YouTube a veces responde sin nada a una búsqueda que sí tiene: se pregunta una vez más.
    if (t.canciones.isEmpty()) t = unTramo(texto, tipo, null)
    val pagina = PaginaEnInternet(t.canciones, t.sigue?.let(::Llave))
    // Lo vacío no se guarda: así, al volver, se vuelve a preguntar.
    if (pagina.canciones.isNotEmpty()) candado.withLock { recientes.guardar(texto, tipo, pagina) }
    return pagina
  }

  override suspend fun masDe(texto: String, antes: PaginaEnInternet, tipo: TipoDeBusqueda): PaginaEnInternet {
    val llave = (antes.siguiente as? Llave)?.valor ?: return antes
    val t = unTramo(texto, tipo, llave)
    val vistas = antes.canciones.map { it.id }.toSet()
    val juntas = PaginaEnInternet(antes.canciones + t.canciones.filter { it.id !in vistas }, t.sigue?.let(::Llave))
    candado.withLock { recientes.guardar(texto, tipo, juntas) }
    return juntas
  }

  private class Llave(val valor: String) : PorDondeSigue

  private suspend fun unTramo(texto: String, tipo: TipoDeBusqueda, llave: String?): Tramo =
    when (tipo) {
      TipoDeBusqueda.CANCIONES -> leerCanciones(if (llave == null) enMusic(texto, SOLO_CANCIONES) else preguntar("$EN_MUSIC&ctoken=$llave&continuation=$llave", MUSIC))
      TipoDeBusqueda.VIDEOS ->
        leerVideos(
          preguntar("$WEB/search?prettyPrint=false", PAGINA) {
            if (llave == null) {
              put("query", texto.trim())
              put("params", SOLO_VIDEOS)
            } else {
              put("continuation", llave)
            }
          }
        )
    }

  private suspend fun enMusic(texto: String, filtro: String): JsonElement =
    preguntar(EN_MUSIC, MUSIC) {
      put("query", texto.trim())
      put("params", filtro)
    }

  // ---------- Para el Inicio y Explorar ----------

  /** La de YouTube Music (`RDAMVM`) es más variada que la de YouTube (`RD`). */
  override suspend fun mezcla(video: String): List<EnInternet> =
    leerMezcla(
      preguntar("$WEB/next?prettyPrint=false", PAGINA) {
        put("videoId", video)
        put("playlistId", "RDAMVM$video")
      }
    )

  override suspend fun artistas(texto: String): List<ArtistaEnInternet> = leerArtistas(enMusic(texto, SOLO_ARTISTAS))

  override suspend fun albumes(texto: String): List<ListaEnInternet> = leerListas(enMusic(texto, SOLO_ALBUMES), deLaGente = false)

  override suspend fun listasDeLaGente(texto: String): List<ListaEnInternet> = leerListas(enMusic(texto, SOLO_LISTAS), deLaGente = true)

  override suspend fun listaCompartida(lista: String): ListaCompartida = lista(listaDeYouTube(lista) ?: throw NoSePudo(Motivo.NO_SE_PUEDE))

  override suspend fun deLista(lista: String): List<EnInternet> = listaCompartida(lista).canciones

  // ---------- Una lista o un álbum ----------

  /** Por su id. Hasta [MAXIMO_DE_LISTA] canciones, que YouTube da de a 100. */
  suspend fun lista(id: String): ListaCompartida {
    val (l, primera) = leerLista(preguntar(NAVEGAR, PAGINA, sinEso = Motivo.NO_SE_PUEDE) { put("browseId", "VL$id") })
    val canciones = l.canciones.toMutableList()
    var llave = primera
    while (llave != null && canciones.size < MAXIMO_DE_LISTA) {
      val (mas, sigue) = leerMasDeLista(preguntar(NAVEGAR, PAGINA) { put("continuation", llave) })
      if (mas.isEmpty()) break
      canciones += mas
      llave = sigue
    }
    return completa(l, canciones)
  }

  // ---------- Un video ----------

  /**
   * Lo de un video, con la dirección de su audio en HLS. Son de los pedidos que YouTube vigila: se
   * llega por [Lecturas].
   */
  suspend fun video(id: String): Video {
    val quien = preguntar("$WEB/visitor_id?prettyPrint=false", VISION).en("responseContext", "visitorData").texto ?: throw NoSePudo(Motivo.CAMBIO)
    val respuesta =
      preguntar("https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false&t=${alAzar(12)}&id=$id", VISION.conVisitante(quien)) {
        put("videoId", id)
        put("cpn", alAzar(16))
        put("contentCheckOk", true)
        put("racyCheckOk", true)
      }
    val video = videoEnHls(id, respuesta)
    return video.copy(audio = mejorAudio(traer(video.audio.url)))
  }

  /** Los pedazos del audio de [v], en orden. */
  suspend fun pedazos(v: Video): List<String> = pedazosDe(traer(v.audio.url))

  /** La imagen del video, o null si no se pudo: la canción se guarda igual, sin carátula. */
  suspend fun imagen(video: Video): ByteArray? {
    for (url in imagenesDe(video)) {
      try {
        return caratula(url)
      } catch (_: IOException) {
        // Hay imágenes que YouTube lista pero no tiene en grande: se prueba con la siguiente.
      }
    }
    return null
  }

  /** Una carátula, por su dirección, de los servidores de YouTube o de Spotify. Lanza IOException. */
  suspend fun caratula(url: String): ByteArray =
    if (!esImagenDeInternet(url)) throw IOException("No es de YouTube")
    else internet.pedir(Pedido("GET", url)) { r ->
      if (r.codigo != 200) throw IOException("Respondió ${r.codigo}")
      if (r.cuerpo.request(MAXIMO_DE_IMAGEN + 1)) throw IOException("Es demasiado grande")
      r.cuerpo.readByteArray()
    }

  // ---------- Hablar con YouTube ----------

  /** Cómo se presenta: lo que va en cada pedido y sus cabeceras. */
  private class Cliente(val datos: JsonObject, val cabeceras: Map<String, String>) {
    fun conVisitante(quien: String) =
      Cliente(
        buildJsonObject {
          datos.forEach { (k, v) -> put(k, v) }
          put("visitorData", quien)
        },
        cabeceras,
      )
  }

  /** [sinEso]: qué quiere decir que conteste «eso no existe». */
  private suspend fun preguntar(url: String, cliente: Cliente, sinEso: Motivo = Motivo.CAMBIO, que: JsonObjectBuilder.() -> Unit = {}): JsonElement {
    val cuerpo =
      buildJsonObject {
          putJsonObject("context") {
            put("client", cliente.datos)
            putJsonObject("request") {
              putJsonArray("internalExperimentFlags") {}
              put("useSsl", true)
            }
            putJsonObject("user") { put("lockedSafetyMode", false) }
          }
          que()
        }
        .toString()
        .encodeUtf8()
    val pedido = Pedido("POST", url, cliente.cabeceras, Cuerpo("application/json", cuerpo.size.toLong()) { it.write(cuerpo) })
    return pedir(pedido, sinEso) {
      try {
        Json.parseToJsonElement(it)
      } catch (e: IllegalArgumentException) {
        throw NoSePudo(Motivo.CAMBIO, e)
      }
    }
  }

  private suspend fun traer(url: String): String = pedir(Pedido("GET", url, VISION.cabeceras), Motivo.CAMBIO) { it }

  /** A veces la conexión se corta, o YouTube está ocupado: se intenta hasta tres veces. */
  private suspend fun <T> pedir(pedido: Pedido, sinEso: Motivo, leer: (String) -> T): T {
    var falla: NoSePudo? = null
    repeat(INTENTOS) { intento ->
      if (intento > 0) delay(700L * intento)
      try {
        return internet.pedir(pedido) { r ->
          when {
            r.bien -> leer(r.cuerpo.readUtf8())
            r.codigo == 429 -> throw NoSePudo(Motivo.ROBOT)
            r.codigo >= 500 -> throw IOException("YouTube respondió ${r.codigo}")
            r.codigo == 400 || r.codigo == 404 -> throw NoSePudo(sinEso)
            else -> throw NoSePudo(Motivo.CAMBIO)
          }
        }
      } catch (e: IOException) {
        falla = NoSePudo(Motivo.SIN_INTERNET, e)
      }
    }
    throw falla!!
  }

  private companion object {
    const val WEB = "https://www.youtube.com/youtubei/v1"
    const val EN_MUSIC = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
    const val NAVEGAR = "$WEB/browse?prettyPrint=false"
    const val INTENTOS = 3
    const val MAXIMO_DE_IMAGEN = 4L * 1024 * 1024

    /** Los filtros de la página de YouTube Music («Canciones», «Artistas», «Álbumes» y «Listas de la comunidad») y de la de YouTube («Video»). */
    const val SOLO_CANCIONES = "Eg-KAQwIARAAGAAgACgAMABqChAEEAUQAxAKEAk%3D"
    const val SOLO_ARTISTAS = "Eg-KAQwIABAAGAAgASgAMABqChAEEAUQAxAKEAk%3D"
    const val SOLO_ALBUMES = "Eg-KAQwIABAAGAEgACgAMABqChAEEAUQAxAKEAk%3D"
    const val SOLO_LISTAS = "Eg-KAQwIABAAGAAgACgBMABqChAEEAUQAxAKEAk%3D"
    const val SOLO_VIDEOS = "EgIQAfABAQ%3D%3D"

    /** El mismo navegador que dice ser NewPipe. */
    const val NAVEGADOR = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

    private const val LETRAS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun alAzar(cuantas: Int) = CharArray(cuantas) { LETRAS[Random.nextInt(LETRAS.length)] }.concatToString()

    private fun cliente(nombre: String, version: String, cabeceras: Map<String, String>, idioma: String = "es-CO", mas: JsonObjectBuilder.() -> Unit) =
      Cliente(
        buildJsonObject {
          put("clientName", nombre)
          put("clientVersion", version)
          put("hl", idioma)
          put("gl", "CO")
          put("utcOffsetMinutes", 0)
          mas()
        },
        cabeceras,
      )

    private fun deNavegador(origen: String, numero: String, version: String) =
      mapOf("User-Agent" to NAVEGADOR, "Origin" to origen, "Referer" to origen, "X-YouTube-Client-Name" to numero, "X-YouTube-Client-Version" to version)

    const val VERSION_DE_MUSIC = "1.20260804.16.00"
    const val VERSION_DE_LA_PAGINA = "2.20260805.01.00"

    /** YouTube Music. En inglés, como NewPipe: así siempre contesta con la misma forma. */
    val MUSIC = cliente("WEB_REMIX", VERSION_DE_MUSIC, deNavegador("https://music.youtube.com", "67", VERSION_DE_MUSIC), "en-GB") { put("platform", "DESKTOP") }

    val PAGINA =
      // Con esa cookie no sale la página que pregunta por las cookies.
      cliente("WEB", VERSION_DE_LA_PAGINA, deNavegador("https://www.youtube.com", "1", VERSION_DE_LA_PAGINA) + ("Cookie" to "SOCS=CAE=")) {
        put("platform", "DESKTOP")
        put("originalUrl", "https://www.youtube.com")
      }

    /** La app de YouTube de Apple Vision Pro: la que da el audio sin cifrar. */
    val VISION =
      cliente(
        "VISIONOS",
        "1.04",
        mapOf("User-Agent" to "com.google.visionos.youtube/1.04(RealityDevice17,1; U; CPU visionOS 26_6_0 like Mac OS X; CO)", "X-Goog-Api-Format-Version" to "2"),
      ) {
        put("clientScreen", "WATCH")
        put("platform", "MOBILE")
        put("deviceMake", "Apple")
        put("deviceModel", "RealityDevice17,1")
        put("osName", "visionOS")
        put("osVersion", "26.6.0.23O770")
      }
  }
}
