package io.github.camilo13.tonada.inicio

import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.normalizar
import io.github.camilo13.tonada.youtube.ArtistaEnInternet
import io.github.camilo13.tonada.youtube.Busquedas
import io.github.camilo13.tonada.youtube.Descubridor
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.ListaCompartida
import io.github.camilo13.tonada.youtube.ListaEnInternet
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.TipoDeBusqueda
import io.github.camilo13.tonada.youtube.mezclaDe
import kotlin.coroutines.cancellation.CancellationException

/** Un género o un momento: sus canciones de muchos artistas y las listas que armó la gente. */
data class PaginaDeRincon(val canciones: List<EnInternet>, val listas: List<ListaEnInternet>) {
  /** Los artistas de sus canciones, sin repetir, en el orden en que salen. */
  val artistas: List<String> get() = canciones.mapNotNull { it.artista?.trim() }.filter { it.isNotEmpty() }.distinctBy(::normalizar)
}

/** Un artista de YouTube Music: él (si salió), sus canciones, sus álbumes y los parecidos. */
data class PaginaDeArtista(val artista: ArtistaEnInternet?, val canciones: List<EnInternet>, val albumes: List<ListaEnInternet>, val parecidos: List<ArtistaEnInternet>)

/**
 * Lo de las páginas de Explorar. Cada página se guarda en la memoria un día: volver a ella no le
 * pide nada a YouTube. Cada una son 1 a 3 búsquedas. Lanzan NoSePudo. Solo se usa desde el hilo de la
 * pantalla: lo que tarda espera en otro.
 */
class Explorar(
  private val buscador: Busquedas,
  private val descubrir: Descubridor,
  /** Si YouTube pidió una pausa (la guardia): entonces no se le pide nada. */
  private val enPausa: () -> Boolean = { false },
  private val reloj: () -> Long = ::ahoraMs,
) {
  private class Guardado(val valor: Any, val cuando: Long)

  private val memoria = LinkedHashMap<String, Guardado>()

  /** Lo ya traído de [llave], si es de hoy: para mostrarlo sin esperar. */
  fun yaTraido(llave: String): Any? {
    val g = memoria.remove(llave)?.takeIf { reloj() - it.cuando in 0 until VIGENCIA_MS } ?: return null
    // Queda como la última que se vio.
    memoria[llave] = g
    return g.valor
  }

  private suspend fun <T : Any> recordado(llave: String, traer: suspend () -> T): T {
    @Suppress("UNCHECKED_CAST")
    (yaTraido(llave) as T?)?.let { return it }
    if (enPausa()) throw NoSePudo(Motivo.ROBOT)
    val valor = traer()
    memoria[llave] = Guardado(valor, reloj())
    if (memoria.size > CUANTAS) memoria.remove(memoria.keys.first())
    return valor
  }

  suspend fun rincon(r: Rincon): PaginaDeRincon =
    recordado(llaveDeRincon(r)) { PaginaDeRincon(canciones(r.consulta), descubrir.listasDeLaGente(r.consulta)) }

  suspend fun artista(nombre: String): PaginaDeArtista =
    recordado(llaveDeArtista(nombre)) {
      val canciones = canciones(nombre)
      val artistas = descubrir.artistas(nombre)
      val el = artistas.firstOrNull { normalizar(it.nombre) == normalizar(nombre) }
      val albumes = descubrir.albumes(nombre).filter { it.de == null || normalizar(it.de) == normalizar(el?.nombre ?: nombre) }
      PaginaDeArtista(el, canciones, albumes, artistas.filter { it != el && normalizar(it.nombre) != normalizar(nombre) && !soloElNombre(nombre, it.nombre) })
    }

  /** Solo las canciones (para Sorpréndeme): una búsqueda, o ninguna si ya se abrió esa página hoy. */
  suspend fun canciones(r: Rincon): List<EnInternet> =
    (yaTraido(llaveDeRincon(r)) as? PaginaDeRincon)?.canciones
      ?: if (enPausa()) throw NoSePudo(Motivo.ROBOT) else canciones(r.consulta)

  private suspend fun canciones(texto: String) = buscador.buscar(texto, TipoDeBusqueda.CANCIONES).canciones

  private var antes = emptyList<String>()

  /** Sorpréndeme: algo que no haya salido en las últimas veces, de los géneros, los momentos y [artistas]. */
  fun sorprender(artistas: List<String>): Rincon {
    val r = sorpresa(opcionesDeSorpresa(artistas), antes)
    antes = recordarSorpresa(antes, r.nombre)
    return r
  }

  suspend fun lista(url: String): List<EnInternet> = recordado(llaveDeLista(url)) { descubrir.deLista(url) }

  /** Una lista compartida desde YouTube, con su nombre. */
  suspend fun listaCompartida(url: String): ListaCompartida = recordado(llaveDeCompartida(url)) { descubrir.listaCompartida(url) }

  suspend fun mezcla(video: String): List<EnInternet> = recordado(llaveDeMezcla(video)) { descubrir.mezclaDe(video) }

  /** La mezcla de [semilla] o, si no se puede traer (sin internet, el robot, YouTube cambió algo), [canciones] al azar. */
  suspend fun mezclaAlAzar(canciones: List<EnInternet>, semilla: EnInternet = canciones.random()): List<EnInternet> =
    try {
      mezcla(semilla.id)
    } catch (e: CancellationException) {
      throw e
    } catch (_: RuntimeException) {
      emptyList()
    } catch (_: NoSePudo) {
      emptyList()
    }.ifEmpty { canciones.shuffled() }

  companion object {
    fun llaveDeMezcla(video: String) = "mezcla:$video"

    fun llaveDeRincon(r: Rincon) = "rincon:" + normalizar(r.consulta)

    fun llaveDeArtista(nombre: String) = "artista:" + normalizar(nombre)

    fun llaveDeLista(url: String) = "lista:$url"

    fun llaveDeCompartida(url: String) = "compartida:$url"

    private const val CUANTAS = 40
    private const val VIGENCIA_MS = 24 * 60 * 60 * 1000L
  }
}
