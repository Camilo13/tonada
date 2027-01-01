package io.github.camilo13.tonada.iphone.internet

import io.github.camilo13.tonada.cuenta.Internet
import io.github.camilo13.tonada.cuenta.Pedido
import io.github.camilo13.tonada.cuenta.Respuesta
import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.reglas.enlaceDentroDe
import io.github.camilo13.tonada.reglas.esServidorDeSpotify
import io.github.camilo13.tonada.youtube.DeSpotify
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.deSpotify
import io.github.camilo13.tonada.youtube.paginaDeSpotify
import okio.IOException

/**
 * Habla con Spotify, y con nadie más: lo mismo que `LectorDeSpotify` en Android y en el computador.
 * No usa cuenta ni manda nada del iPhone: solo el código de lo compartido.
 */
class Spotify(private val internet: Internet) {
  suspend fun leer(enlace: EnlaceDeSpotify): DeSpotify =
    deSpotify(
      enlace,
      pedir(paginaDeSpotify(enlace)) { r ->
        when {
          r.codigo == 404 -> throw NoSePudo(Motivo.NO_SE_PUEDE)
          r.codigo != 200 -> throw NoSePudo(if (r.codigo == 429 || r.codigo >= 500) Motivo.LENTA else Motivo.CAMBIO)
          else -> r.texto(MAXIMO_DE_PAGINA)
        }
      } ?: throw NoSePudo(Motivo.CAMBIO),
    )

  /**
   * Sigue un enlace corto («spotify.link/…») hasta el de verdad, paso a paso para no salir de los
   * servidores de Spotify. null si no lleva a una canción, álbum o lista.
   */
  suspend fun seguir(corto: String): EnlaceDeSpotify? {
    var url = corto
    repeat(SALTOS) {
      val (destino, pagina) = pedir(url) { r -> if (r.codigo in 300..399) r.cabeceras["location"] to null else null to if (r.codigo == 200) r.texto(MAXIMO_CORTO) else null } ?: return null
      if (destino == null) return pagina?.let(::enlaceDentroDe)
      enlaceDentroDe(destino)?.let { return it }
      // «/algo»: en el mismo servidor.
      url = if (destino.startsWith("/")) "https://${servidorDe(url)}$destino" else destino
    }
    return null
  }

  /** Solo https y solo a Spotify; si no, null. */
  private suspend fun <T> pedir(url: String, leer: suspend (Respuesta) -> T): T? {
    if (!esServidorDeSpotify(servidorDe(url))) return null
    try {
      return internet.pedir(Pedido("GET", url, mapOf("User-Agent" to NAVEGADOR, "Accept-Language" to "es"), seguir = false), leer)
    } catch (e: IOException) {
      throw NoSePudo(Motivo.SIN_INTERNET, e)
    }
  }

  private fun Respuesta.texto(maximo: Long): String = if (cuerpo.request(maximo + 1)) throw NoSePudo(Motivo.CAMBIO) else cuerpo.readUtf8()

  private companion object {
    const val SALTOS = 6

    /** Una lista de 100 pesa unos 160 KB. */
    const val MAXIMO_DE_PAGINA = 3L * 1024 * 1024
    const val MAXIMO_CORTO = 512L * 1024
    const val NAVEGADOR = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

    /** El servidor de una dirección https, o null: ni otros protocolos, ni con usuario o puerto adentro. */
    fun servidorDe(url: String): String? = SERVIDOR.find(url)?.groupValues?.get(1)?.lowercase()

    private val SERVIDOR = Regex("^https://([A-Za-z0-9.-]+)(?:[/?#]|$)")
  }
}
