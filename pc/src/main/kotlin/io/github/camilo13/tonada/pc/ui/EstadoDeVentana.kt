package io.github.camilo13.tonada.pc.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Lista
import io.github.camilo13.tonada.pc.TonadaPc
import io.github.camilo13.tonada.pc.rutaDe
import io.github.camilo13.tonada.reglas.avisoAgregadas
import io.github.camilo13.tonada.reglas.limpiarNombre
import java.awt.Desktop
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Lo que puede verse en el centro de la ventana. */
sealed interface Pagina {
  data object Inicio : Pagina

  data object Buscar : Pagina

  data object Canciones : Pagina

  data object Artistas : Pagina

  data object Albumes : Pagina

  data object Carpetas : Pagina

  data object Favoritas : Pagina

  data object Recientes : Pagina

  data object MasEscuchadas : Pagina

  data object Ajustes : Pagina

  data class Artista(val nombre: String) : Pagina

  data class Album(val nombre: String) : Pagina

  data class DeCarpeta(val ruta: String) : Pagina

  data class DeLista(val id: String) : Pagina
}

/** La ventanita que está abierta encima. */
sealed interface Dialogo {
  /** Con [canciones], se agregan a la lista apenas se crea. */
  data class CrearLista(val canciones: List<Cancion> = emptyList()) : Dialogo

  data class RenombrarLista(val lista: Lista) : Dialogo

  data class EliminarLista(val lista: Lista) : Dialogo

  data class AgregarALista(val canciones: List<Cancion>) : Dialogo

  data class Editar(val cancion: Cancion) : Dialogo

  data class Detalles(val cancion: Cancion) : Dialogo
}

/** Dónde está la ventana y lo que se puede hacer desde cualquier parte de ella. */
class EstadoDeVentana(val tonada: TonadaPc, private val alcance: CoroutineScope) {
  private val historia = mutableStateListOf<Pagina>(Pagina.Inicio)

  val pagina: Pagina
    get() = historia.last()

  val puedeVolver: Boolean
    get() = historia.size > 1

  var dialogo by mutableStateOf<Dialogo?>(null)
  var colaAbierta by mutableStateOf(false)
  var busqueda by mutableStateOf("")

  val avisos = SnackbarHostState()

  fun ir(p: Pagina) {
    if (p != pagina) historia += p
  }

  fun volver() {
    if (puedeVolver) historia.removeAt(historia.lastIndex)
  }

  suspend fun avisar(texto: String) {
    avisos.currentSnackbarData?.dismiss()
    avisos.showSnackbar(texto)
  }

  private fun hacer(bloque: suspend () -> String?) {
    alcance.launch { bloque()?.let { avisar(it) } }
  }

  fun alternarFavorita(c: Cancion) = hacer { if (tonada.biblioteca.alternarFavorita(c.id)) "Agregada a Me gusta" else "Quitada de Me gusta" }

  fun ponerDespues(c: List<Cancion>) {
    tonada.reproductor.agregar(c, despues = true)
    hacer { "Sonará después de esta" }
  }

  fun agregarALaCola(c: List<Cancion>) {
    tonada.reproductor.agregar(c, despues = false)
    hacer { "Agregada al final de la cola" }
  }

  fun crearLista(nombre: String, canciones: List<Cancion>) = hacer {
    val limpio = limpiarNombre(nombre) ?: return@hacer null
    val lista = tonada.biblioteca.crearLista(limpio)
    if (canciones.isEmpty()) {
      ir(Pagina.DeLista(lista.id))
      "Creaste «$limpio»"
    } else {
      avisoAgregadas(canciones.size, tonada.biblioteca.agregarALista(lista.id, canciones.map { it.id }), limpio)
    }
  }

  fun agregarALista(lista: Lista, canciones: List<Cancion>) = hacer {
    avisoAgregadas(canciones.size, tonada.biblioteca.agregarALista(lista.id, canciones.map { it.id }), lista.nombre)
  }

  fun quitarDeLista(listaId: String, c: Cancion) = hacer {
    tonada.biblioteca.quitarDeLista(listaId, c.id)
    "Quitada de la lista"
  }

  fun renombrarLista(lista: Lista, nombre: String) = hacer {
    limpiarNombre(nombre)?.let { tonada.biblioteca.renombrarLista(lista.id, it) }
    null
  }

  fun eliminarLista(lista: Lista) = hacer {
    historia.removeAll { it == Pagina.DeLista(lista.id) }
    if (historia.isEmpty()) historia += Pagina.Inicio
    tonada.biblioteca.eliminarLista(lista.id)
    "Eliminaste la lista «${lista.nombre}»"
  }

  fun editar(c: Cancion, titulo: String, artista: String, album: String) = hacer {
    val t = limpiarNombre(titulo) ?: return@hacer null
    tonada.biblioteca.editarCancion(c.id, t, limpiarNombre(artista) ?: c.artista, limpiarNombre(album))
    "Guardado"
  }

  /** Abre el administrador de archivos donde está la canción. */
  fun abrirCarpeta(c: Cancion) {
    alcance.launch(Dispatchers.IO) {
      try {
        Desktop.getDesktop().open(rutaDe(c.rutaRelativa, c.nombreArchivo).parent.toFile())
      } catch (_: IOException) {
        avisar("No se pudo abrir la carpeta")
      } catch (_: UnsupportedOperationException) {
        avisar("Está en ${c.rutaRelativa}")
      }
    }
  }
}

val LocalVentana = staticCompositionLocalOf<EstadoDeVentana> { error("Falta la ventana") }
