package io.github.camilo13.tonada.youtube

import kotlinx.coroutines.delay

/** Un artista de YouTube Music. [url] abre su canal; [oyentes]: los que lo siguen o los que lo oyen al mes, lo que YouTube diga. */
data class ArtistaEnInternet(val nombre: String, val url: String, val imagen: String?, val oyentes: Long?)

/** Un álbum o una lista de YouTube Music. [de] es el artista o quien la armó. */
data class ListaEnInternet(val nombre: String, val url: String, val de: String?, val imagen: String?, val canciones: Int?)

/**
 * Lo que hay en YouTube Music para el Inicio y Explorar, sin cuenta. Son búsquedas, no lecturas de
 * canciones: no cuentan para la pausa. Cada aparato pregunta a su manera (con NewPipe donde hay Java);
 * esperar la respuesta no detiene la pantalla. Todo lanza NoSePudo.
 */
interface Descubridor {
  /** La mezcla de YouTube Music de una canción (la «radio»): la canción y unas 25 parecidas, de muchos artistas. */
  suspend fun mezcla(video: String): List<EnInternet>

  /** Las canciones de un álbum o una lista, por su dirección. */
  suspend fun deLista(lista: String): List<EnInternet>

  /** Una lista o un álbum compartido, por su dirección: su nombre y hasta [MAXIMO_DE_LISTA] canciones. */
  suspend fun listaCompartida(lista: String): ListaCompartida

  /** Artistas: al buscar uno, YouTube Music lo trae primero y después a los parecidos. */
  suspend fun artistas(texto: String): List<ArtistaEnInternet>

  suspend fun albumes(texto: String): List<ListaEnInternet>

  /** Las listas que armó la gente en YouTube Music. */
  suspend fun listasDeLaGente(texto: String): List<ListaEnInternet>
}

/** La mezcla, con paciencia: a veces YouTube contesta sin la de una canción que sí la tiene, y a la segunda la da. */
suspend fun Descubridor.mezclaDe(video: String): List<EnInternet> =
  try {
    mezcla(video)
  } catch (e: NoSePudo) {
    if (e.motivo != Motivo.NO_SE_PUEDE) throw e
    delay(OTRA_VEZ_MS)
    mezcla(video)
  }

private const val OTRA_VEZ_MS = 1_000L
