package io.github.camilo13.tonada.iphone.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.camilo13.tonada.inicio.Rincon
import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.ui.Iconos

/** Las pantallas de Tonada en el iPhone. */
sealed interface Ruta {
  data object Inicio : Ruta

  data object Buscar : Ruta

  data object Biblioteca : Ruta

  data object Ajustes : Ruta

  data class Artista(val nombre: String) : Ruta

  data class Album(val nombre: String) : Ruta

  data class Carpeta(val ruta: String) : Ruta

  /** Una lista: las de la persona por su id, y las tres que arma Tonada sola. */
  data class Lista(val id: String) : Ruta

  /** Una lista o un álbum de YouTube, por su id. */
  data class DeYouTube(val lista: String) : Ruta

  data class DeSpotify(val enlace: EnlaceDeSpotify) : Ruta

  /** La mezcla de una canción, por el video. */
  data class DeMezcla(val video: String) : Ruta

  /** Un género o un momento de Explorar. */
  data class DeRincon(val rincon: Rincon) : Ruta

  /** Un artista de YouTube Music, por su nombre. */
  data class ArtistaDeInternet(val nombre: String) : Ruta

  companion object {
    const val FAVORITAS = "favoritas"
    const val RECIENTES = "recientes"
    const val MAS = "mas"
  }
}

/** Las de abajo. */
enum class Pestana(val nombre: String, val icono: ImageVector, val ruta: Ruta) {
  INICIO("Inicio", Iconos.inicio, Ruta.Inicio),
  BUSCAR("Buscar", Iconos.buscar, Ruta.Buscar),
  BIBLIOTECA("Biblioteca", Iconos.biblioteca, Ruta.Biblioteca),
}

/** Las de arriba en Biblioteca. */
enum class EnBiblioteca(val nombre: String) {
  RECIENTES("Recientes"),
  CANCIONES("Canciones"),
  ARTISTAS("Artistas"),
  ALBUMES("Álbumes"),
  LISTAS("Listas"),
  CARPETAS("Carpetas"),
}

/** Dónde está la persona. [hondo]: cuántas pantallas hay debajo de esta en su pestaña. */
data class Lugar(val pestana: Pestana, val hondo: Int, val ruta: Ruta)

/** Ir y volver. Cada pestaña de abajo tiene su propio camino, y se vuelve siempre por Inicio. */
class Navegador {
  private val caminos = Pestana.entries.associateWith { mutableStateListOf(it.ruta) }
  var pestana by mutableStateOf(Pestana.INICIO)
    private set

  /** La de arriba que está abierta en Biblioteca (la cambia «Ver todas» en Inicio). */
  var enBiblioteca by mutableStateOf(EnBiblioteca.RECIENTES)

  private val camino
    get() = caminos.getValue(pestana)

  val lugar: Lugar
    get() = Lugar(pestana, camino.lastIndex, camino.last())

  val puedeVolver: Boolean
    get() = camino.size > 1 || pestana != Pestana.INICIO

  fun ir(ruta: Ruta) {
    if (camino.last() != ruta) camino.add(ruta)
  }

  /** Tocar la pestaña donde ya se está vuelve al principio de ella. */
  fun tocar(p: Pestana) {
    if (p == pestana) while (camino.size > 1) camino.removeAt(camino.lastIndex) else pestana = p
  }

  fun volver() {
    if (camino.size > 1) camino.removeAt(camino.lastIndex) else pestana = Pestana.INICIO
  }

  /** A una pestaña, al principio de ella. */
  fun abrir(p: Pestana) {
    pestana = p
    while (camino.size > 1) camino.removeAt(camino.lastIndex)
  }

  fun abrirBiblioteca(cual: EnBiblioteca) {
    enBiblioteca = cual
    abrir(Pestana.BIBLIOTECA)
  }
}
