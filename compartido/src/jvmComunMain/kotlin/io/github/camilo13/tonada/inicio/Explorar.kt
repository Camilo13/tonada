package io.github.camilo13.tonada.inicio

import io.github.camilo13.tonada.reglas.normalizar
import io.github.camilo13.tonada.youtube.ArtistaEnInternet
import io.github.camilo13.tonada.youtube.Buscador
import io.github.camilo13.tonada.youtube.Descubridor
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.ListaCompartida
import io.github.camilo13.tonada.youtube.ListaEnInternet
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/** Un género o un momento: sus canciones de muchos artistas y las listas que armó la gente. */
data class PaginaDeRincon(val canciones: List<EnInternet>, val listas: List<ListaEnInternet>) {
  /** Los artistas de sus canciones, sin repetir, en el orden en que salen. */
  val artistas: List<String> get() = canciones.mapNotNull { it.artista?.trim() }.filter { it.isNotEmpty() }.distinctBy(::normalizar)
}

/** Un artista de YouTube Music: él (si salió), sus canciones, sus álbumes y los parecidos. */
data class PaginaDeArtista(val artista: ArtistaEnInternet?, val canciones: List<EnInternet>, val albumes: List<ListaEnInternet>, val parecidos: List<ArtistaEnInternet>)

/**
 * Lo de las páginas de Explorar. Cada página se guarda en la memoria un día: volver a ella no le
 * pide nada a YouTube. Cada una son 1 a 3 búsquedas. Lanzan NoSePudo.
 */
class Explorar(
  private val buscador: Buscador,
  private val descubrir: Descubridor,
  /** Si YouTube pidió una pausa (la guardia): entonces no se le pide nada. */
  private val enPausa: () -> Boolean = { false },
  private val reloj: () -> Long = System::currentTimeMillis,
) {
  private class Guardado(val valor: Any, val cuando: Long)

  private val memoria =
    object : LinkedHashMap<String, Guardado>(16, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Guardado>?) = size > CUANTAS
    }

  /** Lo ya traído de [llave], si es de hoy: para mostrarlo sin esperar. */
  fun yaTraido(llave: String): Any? =
    synchronized(memoria) {
      val g = memoria[llave] ?: return null
      if (reloj() - g.cuando !in 0 until VIGENCIA_MS) null else g.valor
    }

  private suspend fun <T : Any> recordado(llave: String, traer: () -> T): T {
    @Suppress("UNCHECKED_CAST")
    (yaTraido(llave) as T?)?.let { return it }
    if (enPausa()) throw NoSePudo(Motivo.ROBOT)
    val valor = runInterruptible(Dispatchers.IO) { traer() }
    synchronized(memoria) { memoria[llave] = Guardado(valor, reloj()) }
    return valor
  }

  suspend fun rincon(r: Rincon): PaginaDeRincon =
    recordado(llaveDeRincon(r)) { PaginaDeRincon(buscador.buscar(r.consulta).canciones, descubrir.listasDeLaGente(r.consulta)) }

  suspend fun artista(nombre: String): PaginaDeArtista =
    recordado(llaveDeArtista(nombre)) {
      val canciones = buscador.buscar(nombre).canciones
      val artistas = descubrir.artistas(nombre)
      val el = artistas.firstOrNull { normalizar(it.nombre) == normalizar(nombre) }
      val albumes = descubrir.albumes(nombre).filter { it.de == null || normalizar(it.de) == normalizar(el?.nombre ?: nombre) }
      PaginaDeArtista(el, canciones, albumes, artistas.filter { it != el && normalizar(it.nombre) != normalizar(nombre) && !soloElNombre(nombre, it.nombre) })
    }

  /** Solo las canciones (para Sorpréndeme): una búsqueda, o ninguna si ya se abrió esa página hoy. */
  suspend fun canciones(r: Rincon): List<EnInternet> =
    (yaTraido(llaveDeRincon(r)) as? PaginaDeRincon)?.canciones
      ?: if (enPausa()) throw NoSePudo(Motivo.ROBOT) else runInterruptible(Dispatchers.IO) { buscador.buscar(r.consulta).canciones }

  private var antes = emptyList<String>()

  /** Sorpréndeme: algo que no haya salido en las últimas veces, de los géneros, los momentos y [artistas]. */
  @Synchronized
  fun sorprender(artistas: List<String>): Rincon {
    val r = sorpresa(opcionesDeSorpresa(artistas), antes)
    antes = recordarSorpresa(antes, r.nombre)
    return r
  }

  suspend fun lista(url: String): List<EnInternet> = recordado(llaveDeLista(url)) { descubrir.deLista(url) }

  /** Una lista compartida desde YouTube, con su nombre. */
  suspend fun listaCompartida(url: String): ListaCompartida = recordado(llaveDeCompartida(url)) { descubrir.listaCompartida(url) }

  suspend fun mezcla(video: String): List<EnInternet> = recordado(llaveDeMezcla(video)) { descubrir.mezcla(video) }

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
