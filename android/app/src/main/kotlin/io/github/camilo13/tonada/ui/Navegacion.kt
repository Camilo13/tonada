package io.github.camilo13.tonada.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import kotlinx.serialization.Serializable

/** Las pantallas de Tonada. Cada pestaña de abajo tiene su propio camino de atrás. */
object Ruta {
  @Serializable data object Inicio : NavKey

  @Serializable data object Buscar : NavKey

  @Serializable data object Biblioteca : NavKey

  @Serializable data class Artista(val nombre: String) : NavKey

  @Serializable data class Album(val nombre: String) : NavKey

  @Serializable data class Carpeta(val ruta: String) : NavKey

  /** Una lista: las de la persona por su id, y las tres que arma Tonada sola. */
  @Serializable data class Lista(val id: String) : NavKey

  /** Modo, color y lo demás. Se abre desde el botón de arriba de Inicio, como en la web. */
  @Serializable data object Ajustes : NavKey

  /** Una de «Tus mezclas» del Inicio, por el video de donde sale. */
  @Serializable data class Mezcla(val video: String) : NavKey

  /** Un género o un momento de Explorar: [consulta] es lo que se busca en YouTube Music. */
  @Serializable data class Rincon(val nombre: String, val consulta: String) : NavKey

  /** Un artista de YouTube Music (los tuyos, del celular, son [Artista]). */
  @Serializable data class ArtistaDeInternet(val nombre: String) : NavKey

  /** Un álbum o una lista de YouTube Music. [tipo] es «Álbum» o «Lista». */
  @Serializable data class ListaDeInternet(val url: String, val nombre: String, val de: String?, val tipo: String) : NavKey

  /** Lo que compartieron desde Spotify: [tipo] es el nombre de un TipoDeSpotify y [id], el de Spotify. */
  @Serializable data class DeSpotify(val tipo: String, val id: String) : NavKey

  const val FAVORITAS = "favoritas"
  const val RECIENTES = "recientes"
  const val MAS = "mas"
}

/** Las pestañas de Biblioteca, como en la web. */
enum class Pestana(val nombre: String) {
  RECIENTES("Recientes"),
  CANCIONES("Canciones"),
  ARTISTAS("Artistas"),
  ALBUMES("Álbumes"),
  LISTAS("Listas"),
  CARPETAS("Carpetas"),
}

val PESTANAS_DE_ABAJO: List<NavKey> = listOf(Ruta.Inicio, Ruta.Buscar, Ruta.Biblioteca)

/**
 * Dónde está la persona: la pestaña de abajo y el camino dentro de cada una. Sobrevive a girar
 * el celular y a que Android cierre la app por falta de memoria. Se sale siempre por Inicio
 * (la receta de varias pilas de Navigation 3).
 */
class EstadoNavegacion(pestana: MutableState<NavKey>, val pilas: Map<NavKey, NavBackStack<NavKey>>) {
  var pestana: NavKey by pestana

  @Composable
  fun entradas(proveedor: (NavKey) -> NavEntry<NavKey>): List<NavEntry<NavKey>> {
    val decoradas =
      pilas.mapValues { (_, pila) ->
        rememberDecoratedNavEntries(
          backStack = pila,
          entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator<NavKey>()),
          entryProvider = proveedor,
        )
      }
    val enUso = if (pestana == Ruta.Inicio) listOf(Ruta.Inicio) else listOf(Ruta.Inicio, pestana)
    return enUso.flatMap { decoradas[it].orEmpty() }
  }
}

@Composable
fun rememberEstadoNavegacion(): EstadoNavegacion {
  val pestana = rememberSaveable(saver = NavKeyGuardado) { mutableStateOf<NavKey>(Ruta.Inicio) }
  val pilas = PESTANAS_DE_ABAJO.associateWith { rememberNavBackStack(it) }
  return remember { EstadoNavegacion(pestana, pilas) }
}

/** Ir y volver. */
class Navegador(private val estado: EstadoNavegacion) {
  /** La pestaña de Biblioteca que se abre (la cambia «Ver todas» en Inicio). */
  var pestanaBiblioteca by mutableStateOf(Pestana.RECIENTES)

  fun ir(destino: NavKey) {
    if (destino in estado.pilas.keys) estado.pestana = destino else estado.pilas.getValue(estado.pestana).add(destino)
  }

  /** Tocar la pestaña de abajo donde ya se está: vuelve al principio de esa pestaña. */
  fun tocarPestana(destino: NavKey) {
    if (estado.pestana == destino) {
      val pila = estado.pilas.getValue(destino)
      while (pila.size > 1) pila.removeAt(pila.lastIndex)
    } else {
      estado.pestana = destino
    }
  }

  /** Al llegar algo compartido: a Inicio, al principio, como la web. */
  fun alInicio() {
    estado.pestana = Ruta.Inicio
    val pila = estado.pilas.getValue(Ruta.Inicio)
    while (pila.size > 1) pila.removeAt(pila.lastIndex)
  }

  fun volver() {
    val pila = estado.pilas.getValue(estado.pestana)
    if (pila.last() == estado.pestana) estado.pestana = Ruta.Inicio else pila.removeAt(pila.lastIndex)
  }

  fun abrirBiblioteca(p: Pestana) {
    pestanaBiblioteca = p
    tocarPestana(Ruta.Biblioteca)
    val pila = estado.pilas.getValue(Ruta.Biblioteca)
    while (pila.size > 1) pila.removeAt(pila.lastIndex)
  }
}

/** Guarda la pestaña actual como el nombre de la pestaña (son solo tres). */
private val NavKeyGuardado =
  androidx.compose.runtime.saveable.Saver<MutableState<NavKey>, String>(
    save = {
      when (it.value) {
        Ruta.Buscar -> "buscar"
        Ruta.Biblioteca -> "biblioteca"
        else -> "inicio"
      }
    },
    restore = {
      mutableStateOf(
        when (it) {
          "buscar" -> Ruta.Buscar
          "biblioteca" -> Ruta.Biblioteca
          else -> Ruta.Inicio
        }
      )
    },
  )
