package io.github.camilo13.tonada.youtube

import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonParserException
import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.reglas.MAXIMO_DE_SPOTIFY
import io.github.camilo13.tonada.reglas.TipoDeSpotify
import io.github.camilo13.tonada.reglas.enlaceDentroDe
import io.github.camilo13.tonada.reglas.esServidorDeSpotify
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Una canción de Spotify: lo que hace falta para buscarla en YouTube Music. */
data class CancionDeSpotify(val id: String, val titulo: String, val artistas: List<String>, val duracionMs: Long, val imagen: String? = null) {
  /** «Feid, Ryan Castro», como se ve en la fila. */
  val artista: String? get() = artistas.joinToString(", ").ifEmpty { null }
}

/**
 * Lo que trajo un enlace de Spotify: una canción ([canciones] trae solo esa), un álbum o una
 * lista. [de] es el artista del álbum o quien hizo la lista.
 */
data class DeSpotify(val tipo: TipoDeSpotify, val id: String, val nombre: String, val de: String?, val imagen: String?, val canciones: List<CancionDeSpotify>)

private val DATOS = Regex("<script id=\"__NEXT_DATA__\" type=\"application/json\">(.*?)</script>", RegexOption.DOT_MATCHES_ALL)

private val CANCION_EN_LISTA = Regex("spotify:track:([A-Za-z0-9]{22})")

/**
 * Lee la página para insertar de Spotify (open.spotify.com/embed/…), la que ponen los blogs: es
 * pública y trae el nombre, los artistas y la duración en un JSON. Sin Android, para probarlo.
 *
 * @throws NoSePudo NO_SE_PUEDE si Spotify dice que no existe (o es privada) y CAMBIO si la
 *   página ya no tiene la forma de siempre.
 */
fun deSpotify(enlace: EnlaceDeSpotify, pagina: String): DeSpotify =
  try {
    leerPagina(enlace, pagina)
  } catch (e: NoSePudo) {
    throw e
  } catch (e: RuntimeException) {
    // Un dato de otro tipo del que se esperaba: la página cambió.
    throw NoSePudo(Motivo.CAMBIO, e)
  }

private fun leerPagina(enlace: EnlaceDeSpotify, pagina: String): DeSpotify {
  val datos = DATOS.find(pagina)?.groupValues?.get(1) ?: throw NoSePudo(Motivo.CAMBIO)
  val props =
    try {
      JsonParser.`object`().from(datos).getObject("props").getObject("pageProps")
    } catch (e: JsonParserException) {
      throw NoSePudo(Motivo.CAMBIO, e)
    }
  if (props.getInt("status", 200) == 404) throw NoSePudo(Motivo.NO_SE_PUEDE)
  val e = props.getObject("state").getObject("data").getObject("entity")
  val nombre = (e.getString("name") ?: e.getString("title"))?.trim()?.takeIf { it.isNotEmpty() } ?: throw NoSePudo(Motivo.CAMBIO)
  val imagen = imagenDe(e)
  val canciones =
    when (enlace.tipo) {
      TipoDeSpotify.CANCION -> {
        val artistas = objetos(e.getArray("artists")).mapNotNull { it.getString("name")?.trim()?.takeIf(String::isNotEmpty) }
        listOf(CancionDeSpotify(enlace.id, nombre, artistas, e.getNumber("duration", 0).toLong(), imagen))
      }
      else ->
        objetos(e.getArray("trackList"))
          .filter { it.getString("entityType", "track") == "track" }
          .mapNotNull { t ->
            val id = CANCION_EN_LISTA.matchEntire(t.getString("uri", ""))?.groupValues?.get(1) ?: return@mapNotNull null
            val titulo = t.getString("title")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val artistas = t.getString("subtitle", "").split(",").map { it.trim() }.filter { it.isNotEmpty() }
            // Del álbum, la carátula es la misma para todas; de una lista no viene la de cada una.
            CancionDeSpotify(id, titulo, artistas, t.getNumber("duration", 0).toLong(), imagen.takeIf { enlace.tipo == TipoDeSpotify.ALBUM })
          }
          .distinctBy { it.id }
          .take(MAXIMO_DE_SPOTIFY)
    }
  if (canciones.isEmpty()) throw NoSePudo(if (enlace.tipo == TipoDeSpotify.CANCION) Motivo.CAMBIO else Motivo.NO_SE_PUEDE)
  val de =
    when (enlace.tipo) {
      TipoDeSpotify.CANCION -> canciones.first().artista
      else -> e.getString("subtitle")?.trim()?.takeIf { it.isNotEmpty() }
    }
  return DeSpotify(enlace.tipo, enlace.id, nombre, de, imagen, canciones)
}

/** La carátula más grande que no pase de 640 px (la de 300 se ve bien en la página). */
private fun imagenDe(e: JsonObject): String? {
  val identidad = objetos(e.getObject("visualIdentity").getArray("image")).mapNotNull { i -> i.getString("url")?.let { it to i.getInt("maxWidth", 0) } }
  val tapa = objetos(e.getObject("coverArt").getArray("sources")).mapNotNull { i -> i.getString("url")?.let { it to i.getInt("width", 0) } }
  return (identidad + tapa).filter { it.first.startsWith("https://") && it.second <= 640 }.maxByOrNull { it.second }?.first
}

private fun objetos(a: JsonArray?): List<JsonObject> = a.orEmpty().filterIsInstance<JsonObject>()

/**
 * Habla con Spotify: solo con open.spotify.com y, para los enlaces cortos, con los servidores por
 * los que pasan. No usa cuenta ni manda nada del celular: solo el código de lo compartido.
 * Bloquea: se llama fuera del hilo principal.
 */
class LectorDeSpotify {
  fun leer(enlace: EnlaceDeSpotify): DeSpotify = deSpotify(enlace, traer("https://open.spotify.com/embed/${enlace.tipo.enLaDireccion}/${enlace.id}"))

  /**
   * Sigue un enlace corto («spotify.link/…») hasta el de verdad, paso a paso para no salir de los
   * servidores de Spotify. null si no lleva a una canción, álbum o lista.
   */
  fun seguir(corto: String): EnlaceDeSpotify? {
    var url = corto
    repeat(SALTOS) {
      val conexion = abrir(url) ?: return null
      try {
        val codigo = conexion.responseCode
        if (codigo in 300..399) {
          val destino = conexion.getHeaderField("Location") ?: return null
          enlaceDentroDe(destino)?.let { return it }
          url = runCatching { URL(URL(url), destino).toString() }.getOrNull() ?: return null
          return@repeat
        }
        if (codigo != 200) return null
        return enlaceDentroDe(leerTodo(conexion, MAXIMO_CORTO))
      } catch (e: IOException) {
        throw NoSePudo(Motivo.SIN_INTERNET, e)
      } finally {
        conexion.disconnect()
      }
    }
    return null
  }

  private fun traer(url: String): String {
    val conexion = abrir(url) ?: throw NoSePudo(Motivo.CAMBIO)
    try {
      val codigo = conexion.responseCode
      if (codigo == 404) throw NoSePudo(Motivo.NO_SE_PUEDE)
      if (codigo != 200) throw NoSePudo(if (codigo == 429 || codigo >= 500) Motivo.LENTA else Motivo.CAMBIO)
      return leerTodo(conexion, MAXIMO_PAGINA)
    } catch (e: IOException) {
      throw NoSePudo(Motivo.SIN_INTERNET, e)
    } finally {
      conexion.disconnect()
    }
  }

  /** Solo https y solo a Spotify; los saltos se siguen a mano. */
  private fun abrir(url: String): HttpURLConnection? {
    val direccion =
      try {
        URL(url)
      } catch (e: IOException) {
        return null
      }
    if (direccion.protocol != "https" || !esServidorDeSpotify(direccion.host)) return null
    val conexion =
      try {
        direccion.openConnection() as HttpURLConnection
      } catch (e: IOException) {
        throw NoSePudo(Motivo.SIN_INTERNET, e)
      }
    conexion.instanceFollowRedirects = false
    conexion.connectTimeout = ESPERA_MS
    conexion.readTimeout = ESPERA_MS
    conexion.setRequestProperty("User-Agent", AGENTE)
    conexion.setRequestProperty("Accept-Language", "es")
    return conexion
  }

  private fun leerTodo(conexion: HttpURLConnection, maximo: Int): String =
    conexion.inputStream.use { entrada ->
      val salida = ByteArrayOutputStream()
      val buffer = ByteArray(16 * 1024)
      while (true) {
        val n = entrada.read(buffer)
        if (n < 0) break
        if (salida.size() + n > maximo) throw IOException("La página de Spotify es demasiado grande")
        salida.write(buffer, 0, n)
      }
      salida.toString("UTF-8")
    }

  private companion object {
    const val ESPERA_MS = 20_000
    const val SALTOS = 6

    /** Una lista de 100 pesa unos 160 KB. */
    const val MAXIMO_PAGINA = 3 * 1024 * 1024
    const val MAXIMO_CORTO = 512 * 1024
    const val AGENTE = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
  }
}
