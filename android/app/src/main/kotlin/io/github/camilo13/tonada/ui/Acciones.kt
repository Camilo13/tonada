package io.github.camilo13.tonada.ui

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.navigation3.runtime.NavKey
import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Lista
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.avisoAgregadas
import io.github.camilo13.tonada.reproductor.Comandos
import io.github.camilo13.tonada.reproductor.comoItem
import io.github.camilo13.tonada.youtube.NoSePudo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Lo que se abre encima de la pantalla para escribir, confirmar o elegir. */
sealed interface Capa {
  /** El nombre de una lista nueva. Las [ids] entran en ella; con [abrir] se muestra al crearla. */
  data class NuevaLista(val ids: List<String> = emptyList(), val abrir: Boolean = false) : Capa

  data class RenombrarLista(val lista: Lista) : Capa

  data class EliminarLista(val lista: Lista) : Capa

  /** «Cambiar nombre o artista». */
  data class EditarCancion(val cancion: Cancion) : Capa

  /** «Agregar a una lista»: a cuál van estas canciones. */
  data class ElegirLista(val ids: List<String>) : Capa

  /** Buscar canciones y agregarlas (o quitarlas) de una lista. */
  data class AgregarCanciones(val listaId: String) : Capa

  /** «Detalles»: cuándo llegó, dónde está, en qué formato y si hay otras copias. */
  data class Detalles(val cancion: Cancion) : Capa

  /** «Eliminar», con confirmación y una semana en la papelera. */
  data class Eliminar(val cancion: Cancion) : Capa

  /** Biblioteca → Listas → Eliminadas: las de la papelera, con «Recuperar». */
  data object Eliminadas : Capa
}

/**
 * Lo que se puede hacer desde cualquier pantalla: poner a sonar, mezclar, la cola, el ♥ e ir
 * a otra pantalla. La pantalla no reproduce nada: le pide al servicio por el control remoto.
 */
class Acciones(
  private val controlador: () -> MediaController?,
  private val biblioteca: Biblioteca,
  private val alcance: CoroutineScope,
  val navegador: Navegador,
  /** Muestra un aviso abajo por tantos milisegundos, con un botón si hay. */
  private val avisar: (String, Long, String?, () -> Unit) -> Unit,
) {
  fun decir(texto: String, ms: Long = 3_500, boton: String? = null, alTocar: () -> Unit = {}) = avisar(texto, ms, boton, alTocar)

  /** La canción ya no está en el celular: sale de la cola (si sonaba, sigue la siguiente). */
  fun sacarDeLaCola(id: String) {
    val c = controlador() ?: return
    for (i in c.mediaItemCount - 1 downTo 0) {
      if (c.getMediaItemAt(i).mediaId == id) c.removeMediaItem(i)
    }
  }

  /** La canción cuyo menú (⋮) está abierto. */
  var menu by mutableStateOf<Cancion?>(null)

  /** La lista de la persona desde donde se abrió el menú, para «Quitar de esta lista». */
  var menuEnLista by mutableStateOf<String?>(null)
    private set

  fun abrirMenu(c: Cancion, enLista: String? = null) {
    menuEnLista = enLista
    menu = c
  }

  /** La ventana abierta encima (escribir un nombre, confirmar, elegir una lista). */
  var capa by mutableStateOf<Capa?>(null)

  /** El reproductor grande, abierto encima de todo. */
  var reproductorAbierto by mutableStateOf(false)

  /** Ir a otra pantalla desde un menú o desde el reproductor grande, que se cierra. */
  fun ir(destino: NavKey) {
    reproductorAbierto = false
    navegador.ir(destino)
  }

  /** El botón de play del mini reproductor y del grande. */
  fun playPausa(sonando: Boolean, hayCola: Boolean) {
    val c = controlador() ?: return
    when {
      sonando -> c.pause()
      // Sin cola: sigue donde iba, o mezcla toda la música si es la primera vez.
      !hayCola -> c.sendCustomCommand(Comandos.reanudar, Bundle.EMPTY)
      else -> {
        c.prepare()
        c.play()
      }
    }
  }

  /** Como en la web: si van más de 3 segundos vuelve al principio; si no, a la anterior. */
  fun anterior() {
    controlador()?.seekToPrevious()
  }

  fun siguiente() {
    controlador()?.seekToNext()
  }

  /** Los botones de aleatorio y repetir del reproductor grande: el modo nuevo y qué decir. */
  fun ponerModo(cambio: Pair<Modo, String>) {
    val c = controlador() ?: return
    c.sendCustomCommand(Comandos.ponerModo, Comandos.argumentosModo(cambio.first))
    // Como en la web: los avisos de los modos duran menos.
    decir(cambio.second, if (cambio.first == Modo.EN_ORDEN) 1_600 else 2_000)
  }

  /** El temporizador: en [minutos], o al terminar la canción si es 0. */
  fun apagarEn(minutos: Int) {
    val c = controlador() ?: return
    c.sendCustomCommand(Comandos.apagar, Comandos.argumentosApagar(minutos))
    decir(if (minutos > 0) "La música se apagará en $minutos minutos" else "Se detendrá al terminar esta canción")
  }

  fun quitarApagado() {
    val c = controlador() ?: return
    c.sendCustomCommand(Comandos.quitarApagado, Bundle.EMPTY)
    decir("Temporizador quitado")
  }

  /** De dónde viene lo que suena («Me gusta», un álbum…). Lo muestra el botón de mezclar. */
  fun origen(): String? = controlador()?.playlistMetadata?.title?.toString()

  fun reproducir(canciones: List<Cancion>, desde: Int, origen: String) = reproducirItems(canciones.map { it.comoItem() }, desde, origen)

  /** Como [reproducir], con canciones que pueden ser en línea (las de «En internet»). */
  fun reproducirItems(items: List<MediaItem>, desde: Int, origen: String) {
    val c = controlador() ?: return
    if (items.isEmpty()) return
    c.setPlaylistMetadata(MediaMetadata.Builder().setTitle(origen).build())
    c.setMediaItems(items, desde.coerceIn(0, items.lastIndex), 0)
    c.prepare()
    c.play()
  }

  @Volatile private var armando: Job? = null

  /**
   * Lo de una lista de Spotify: cada canción hay que buscarla en YouTube Music, así que suena la
   * primera que se encuentra y las demás se van buscando mientras suena, siempre [POR_DELANTE] por
   * delante y no las 100 de una vez. Si ponen otra cosa a sonar, se deja de buscar. [pasos] da cada
   * canción lista para la cola, o null si no se encontró.
   */
  fun sonarArmando(pasos: List<suspend () -> MediaItem?>, origen: String, alFallar: (NoSePudo) -> Unit) {
    armando?.cancel()
    armando =
      alcance.launch {
        var i = 0
        var primero: String? = null
        try {
          while (i < pasos.size && primero == null) {
            val item = pasos[i++]() ?: continue
            reproducirItems(listOf(item), 0, origen)
            primero = item.mediaId
          }
          if (primero == null) {
            decir(NINGUNA_EN_YOUTUBE, 6_000)
            return@launch
          }
          while (i < pasos.size) {
            val faltan = faltanPorSonar(origen, primero) ?: return@launch
            if (faltan >= POR_DELANTE) {
              delay(2_000)
              continue
            }
            val item = pasos[i++]() ?: continue
            if (!seguirCon(item, origen, primero)) return@launch
          }
        } catch (e: NoSePudo) {
          alFallar(e)
        }
      }
  }

  /** Si lo que suena es todavía lo que empezó [sonarArmando] (el mismo origen y la misma primera). */
  private fun esLaMisma(c: MediaController, origen: String, primero: String) =
    c.mediaItemCount > 0 && c.playlistMetadata.title?.toString() == origen && c.getMediaItemAt(0).mediaId == primero

  private fun faltanPorSonar(origen: String, primero: String): Int? {
    val c = controlador() ?: return null
    if (!esLaMisma(c, origen, primero)) return null
    return c.mediaItemCount - 1 - c.currentMediaItemIndex
  }

  private fun seguirCon(item: MediaItem, origen: String, primero: String): Boolean {
    val c = controlador() ?: return false
    if (!esLaMisma(c, origen, primero)) return false
    c.addMediaItem(item)
    return true
  }

  /**
   * El botón de mezclar: si ya suena esto mismo en aleatorio, lo pasa a en orden; si no, pone
   * a sonar todo esto mezclado, empezando por una al azar.
   */
  fun mezclar(canciones: List<Cancion>, origen: String) {
    val c = controlador() ?: return
    if (canciones.isEmpty()) return
    if (c.shuffleModeEnabled && c.mediaItemCount > 0 && origen() == origen) {
      c.sendCustomCommand(Comandos.ponerModo, Comandos.argumentosModo(Modo.EN_ORDEN))
      decir("En orden", 1_600)
      return
    }
    c.setPlaylistMetadata(MediaMetadata.Builder().setTitle(origen).build())
    c.setMediaItems(canciones.map { it.comoItem() }, canciones.indices.random(), 0)
    c.sendCustomCommand(Comandos.ponerModo, Comandos.argumentosModo(Modo.ALEATORIO))
    c.prepare()
    c.play()
  }

  fun sonarDespues(canciones: List<Cancion>) {
    val c = controlador() ?: return
    c.sendCustomCommand(Comandos.sonarDespues, Comandos.argumentosIds(canciones.map { it.id }))
    decir(if (canciones.size == 1) "Suena después de la actual" else "${canciones.size} suenan después de la actual")
  }

  fun aLaCola(canciones: List<Cancion>) {
    val c = controlador() ?: return
    c.sendCustomCommand(Comandos.aLaCola, Comandos.argumentosIds(canciones.map { it.id }))
    decir(if (canciones.size == 1) "Añadida a la cola" else "${canciones.size} añadidas a la cola")
  }

  // ---------- Listas y nombres, como en js/componentes.js ----------

  /** Crea la lista, mete las [ids] y, si se pidió, la abre cuando ya aparece en la biblioteca. */
  fun crearLista(nombre: String, ids: List<String>, abrir: Boolean) {
    alcance.launch {
      val l = biblioteca.crearLista(nombre)
      if (ids.isNotEmpty()) decir(avisoAgregadas(ids.size, biblioteca.agregarALista(l.id, ids), l.nombre))
      if (abrir) {
        withTimeoutOrNull(2_000) { biblioteca.vista.first { v -> v?.listas?.any { it.lista.id == l.id } == true } }
        navegador.ir(Ruta.Lista(l.id))
      }
    }
  }

  fun renombrarLista(l: Lista, nombre: String) {
    alcance.launch { biblioteca.renombrarLista(l.id, nombre) }
  }

  /** Se llama desde la pantalla de la lista: primero se sale de ella y después se borra. */
  fun eliminarLista(l: Lista) {
    navegador.volver()
    alcance.launch {
      biblioteca.eliminarLista(l.id)
      decir("Lista eliminada")
    }
  }

  fun agregarALista(l: Lista, ids: List<String>) {
    alcance.launch { decir(avisoAgregadas(ids.size, biblioteca.agregarALista(l.id, ids), l.nombre)) }
  }

  /** El botón de cada canción en «Agregar canciones»: la mete o la saca, sin aviso. */
  fun alternarEnLista(listaId: String, cancionId: String, yaEsta: Boolean) {
    alcance.launch {
      if (yaEsta) biblioteca.quitarDeLista(listaId, cancionId) else biblioteca.agregarALista(listaId, listOf(cancionId))
    }
  }

  fun quitarDeLista(listaId: String, c: Cancion) {
    alcance.launch {
      biblioteca.quitarDeLista(listaId, c.id)
      decir("Quitada de la lista")
    }
  }

  fun editarCancion(c: Cancion, titulo: String, artista: String, album: String?) {
    alcance.launch {
      biblioteca.editarCancion(c.id, titulo, artista, album)
      decir("Cambios guardados")
    }
  }

  fun alternarFavorita(c: Cancion) {
    alcance.launch {
      val quedo = biblioteca.alternarFavorita(c.id)
      decir(if (quedo) "Añadida a Me gusta" else "Quitada de Me gusta")
    }
  }
}

val LocalAcciones = staticCompositionLocalOf<Acciones> { error("Sin acciones") }

/** Las que se buscan en YouTube Music antes de que les toque sonar. */
private const val POR_DELANTE = 2

private const val NINGUNA_EN_YOUTUBE = "No encontré esas canciones en YouTube Music."
