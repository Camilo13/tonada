package io.github.camilo13.tonada.iphone.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Lista
import io.github.camilo13.tonada.iphone.TonadaIphone
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.NO_SE_PUDO_ELIMINAR
import io.github.camilo13.tonada.reglas.NO_SE_PUDO_RECUPERAR
import io.github.camilo13.tonada.reglas.avisoAgregadas
import io.github.camilo13.tonada.reglas.textoEliminada
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Lo que se abre encima de la pantalla. */
sealed interface Capa {
  /** El menú de una canción. [enLista]: la lista de la persona desde donde se abrió, para «Quitar de esta lista». */
  data class Menu(val cancion: Cancion, val enLista: String? = null) : Capa

  data class NuevaLista(val ids: List<String> = emptyList(), val abrir: Boolean = false) : Capa

  data class RenombrarLista(val lista: Lista) : Capa

  data class EliminarLista(val lista: Lista) : Capa

  data class ElegirLista(val ids: List<String>) : Capa

  data class AgregarCanciones(val listaId: String) : Capa

  data class EditarCancion(val cancion: Cancion) : Capa

  data class Detalles(val cancion: Cancion) : Capa

  data class Eliminar(val cancion: Cancion) : Capa

  data object Eliminadas : Capa
}

/** Lo que se puede hacer desde cualquier pantalla, con sus avisos. Las mismas palabras que en Android. */
class Acciones(val tonada: TonadaIphone, private val alcance: CoroutineScope) {
  private val biblioteca = tonada.biblioteca
  private val reproductor = tonada.reproductor
  val nav = Navegador()
  val avisos = SnackbarHostState()
  var capa by mutableStateOf<Capa?>(null)
  var reproductorAbierto by mutableStateOf(false)

  private var ultimo: Job? = null

  /** Un aviso nuevo reemplaza al que se ve. */
  fun decir(texto: String, ms: Long = 3_500, boton: String? = null, alTocar: () -> Unit = {}) {
    ultimo?.cancel()
    ultimo =
      alcance.launch {
        val r = withTimeoutOrNull(ms) { avisos.showSnackbar(texto, actionLabel = boton, duration = SnackbarDuration.Indefinite) }
        if (r == SnackbarResult.ActionPerformed) alTocar()
      }
  }

  /** Desde un menú o desde el reproductor grande, que se cierra. */
  fun ir(ruta: Ruta) {
    reproductorAbierto = false
    nav.ir(ruta)
  }

  // ---------- Que suene ----------

  fun reproducir(canciones: List<Cancion>, desde: Int, origen: String) {
    reproductor.tocar(canciones, desde, origen)
  }

  /** Si ya suena esto mismo en aleatorio, lo pasa a en orden; si no, pone a sonar todo mezclado. */
  fun mezclar(canciones: List<Cancion>, origen: String) {
    val e = reproductor.estado.value
    if (e.cola.modo == Modo.ALEATORIO && e.origen == origen) {
      reproductor.ponerModo(Modo.EN_ORDEN)
      decir("En orden", 1_600)
    } else {
      reproductor.mezclar(canciones, origen)
    }
  }

  /** El ▶ del reproductor. Sin nada en la cola, mezcla toda la música. */
  fun playPausa() {
    if (reproductor.estado.value.cola.ids.isEmpty()) reproductor.mezclar(biblioteca.vista.value?.canciones.orEmpty(), TODA) else reproductor.playPausa()
  }

  fun sonarDespues(canciones: List<Cancion>) {
    reproductor.agregar(canciones, despues = true)
    decir(if (canciones.size == 1) "Suena después de la actual" else "${canciones.size} suenan después de la actual")
  }

  fun aLaCola(canciones: List<Cancion>) {
    reproductor.agregar(canciones, despues = false)
    decir(if (canciones.size == 1) "Añadida a la cola" else "${canciones.size} añadidas a la cola")
  }

  fun apagarEn(minutos: Int) {
    if (minutos > 0) reproductor.apagarEn(minutos) else reproductor.apagarAlTerminar()
    decir(if (minutos > 0) "La música se apagará en $minutos minutos" else "Se detendrá al terminar esta canción")
  }

  fun quitarApagado() {
    reproductor.noApagar()
    decir("Temporizador quitado")
  }

  // ---------- Listas y nombres ----------

  /** Crea la lista, mete las [ids] y, si se pidió, la abre cuando ya aparece en la biblioteca. */
  fun crearLista(nombre: String, ids: List<String>, abrir: Boolean) {
    alcance.launch {
      val l = biblioteca.crearLista(nombre)
      if (ids.isNotEmpty()) decir(avisoAgregadas(ids.size, biblioteca.agregarALista(l.id, ids), l.nombre))
      if (abrir) {
        withTimeoutOrNull(2_000) { biblioteca.vista.first { v -> v?.listas?.any { it.lista.id == l.id } == true } }
        nav.ir(Ruta.Lista(l.id))
      }
    }
  }

  fun renombrarLista(l: Lista, nombre: String) {
    alcance.launch { biblioteca.renombrarLista(l.id, nombre) }
  }

  /** Se llama desde la pantalla de la lista: primero se sale de ella y después se borra. */
  fun eliminarLista(l: Lista) {
    nav.volver()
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
    alcance.launch { if (yaEsta) biblioteca.quitarDeLista(listaId, cancionId) else biblioteca.agregarALista(listaId, listOf(cancionId)) }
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
    alcance.launch { decir(if (biblioteca.alternarFavorita(c.id)) "Añadida a Me gusta" else "Quitada de Me gusta") }
  }

  // ---------- Eliminar ----------

  fun eliminar(c: Cancion) {
    alcance.launch {
      if (tonada.papelera.eliminar(c)) decir(textoEliminada(c.titulo), 10_000, "Deshacer") { recuperar(c.id) } else decir(NO_SE_PUDO_ELIMINAR, 6_000)
    }
  }

  fun recuperar(cancionId: String) {
    alcance.launch {
      val titulo = tonada.papelera.recuperar(cancionId)
      decir(if (titulo != null) "«$titulo» volvió a tu música" else NO_SE_PUDO_RECUPERAR, 5_000)
    }
  }

  private companion object {
    const val TODA = "Toda tu música"
  }
}

val LocalAcciones = staticCompositionLocalOf<Acciones> { error("Sin acciones") }

/** Lo que suena, para marcarlo en las listas. */
data class LoQueSuena(val id: String? = null, val origen: String? = null, val aleatorio: Boolean = false)

val LocalSuena = staticCompositionLocalOf { LoQueSuena() }
