package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.reglas.enlaceDentroDe
import io.github.camilo13.tonada.reglas.esServidorDeSpotify
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Habla con Spotify: solo con open.spotify.com y, para los enlaces cortos, con los servidores por
 * los que pasan. No usa cuenta ni manda nada del celular: solo el código de lo compartido.
 * Bloquea: se llama fuera del hilo principal.
 */
class LectorDeSpotify {
  fun leer(enlace: EnlaceDeSpotify): DeSpotify = deSpotify(enlace, traer(paginaDeSpotify(enlace)))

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
    conexion.inputStream.use { String(it.leerHasta(maximo, "La página de Spotify es demasiado grande"), Charsets.UTF_8) }

  private companion object {
    const val ESPERA_MS = 20_000
    const val SALTOS = 6

    /** Una lista de 100 pesa unos 160 KB. */
    const val MAXIMO_PAGINA = 3 * 1024 * 1024
    const val MAXIMO_CORTO = 512 * 1024
    const val AGENTE = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
  }
}
