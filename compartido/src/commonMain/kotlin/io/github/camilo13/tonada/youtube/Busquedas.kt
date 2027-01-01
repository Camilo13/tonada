package io.github.camilo13.tonada.youtube

/**
 * Qué se busca en «En internet». Las canciones de YouTube Music traen el audio oficial con el
 * nombre y el artista limpios, pero los mixes de DJ casi nunca están ahí: son videos de YouTube.
 */
enum class TipoDeBusqueda {
  CANCIONES,
  /** Videos de YouTube, sin directos ni «shorts»: ahí están los mixes («mix de cumbias»). */
  VIDEOS,
}

/** Por dónde sigue una búsqueda. Cada buscador tiene el suyo, y solo él lo entiende. */
interface PorDondeSigue

/** Lo que salió para una búsqueda, y por dónde seguir con «Ver más» (null: no hay más). */
class PaginaEnInternet(val canciones: List<EnInternet>, val siguiente: PorDondeSigue?) {
  val hayMas: Boolean
    get() = siguiente != null
}

/** Buscar en internet desde una pantalla: esperar la respuesta no la detiene, y se puede cancelar. */
interface Busquedas {
  /** Lo que ya se buscó hace poco, o null. Sirve para mostrarlo sin esperar. */
  fun yaBuscado(texto: String, tipo: TipoDeBusqueda): PaginaEnInternet?

  /** Lanza NoSePudo. */
  suspend fun buscar(texto: String, tipo: TipoDeBusqueda): PaginaEnInternet

  /** Las siguientes de [antes], sin repetir ninguna de las que ya se ven. Lanza NoSePudo. */
  suspend fun masDe(texto: String, antes: PaginaEnInternet, tipo: TipoDeBusqueda): PaginaEnInternet
}

/** Las últimas búsquedas, un rato: volver atrás no gasta internet. Sin candado: lo pone quien la use desde varios hilos. */
class BusquedasRecientes(private val reloj: () -> Long) {
  private class Guardada(val pagina: PaginaEnInternet, val cuando: Long)

  private val todas = LinkedHashMap<String, Guardada>()

  fun de(texto: String, tipo: TipoDeBusqueda): PaginaEnInternet? {
    val llave = llave(texto, tipo)
    val g = todas.remove(llave)?.takeIf { reloj() - it.cuando <= VIGENCIA_MS } ?: return null
    // Queda como la última que se usó.
    todas[llave] = g
    return g.pagina
  }

  fun guardar(texto: String, tipo: TipoDeBusqueda, pagina: PaginaEnInternet) {
    val llave = llave(texto, tipo)
    todas.remove(llave)
    todas[llave] = Guardada(pagina, reloj())
    if (todas.size > CUANTAS) todas.remove(todas.keys.first())
  }

  private fun llave(texto: String, tipo: TipoDeBusqueda) = tipo.name + ":" + texto.trim().lowercase()

  private companion object {
    const val CUANTAS = 12

    /** Las direcciones de las imágenes de YouTube no duran para siempre: con 30 minutos basta. */
    const val VIGENCIA_MS = 30 * 60 * 1000L
  }
}
