package io.github.camilo13.tonada.reglas

import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.Motivo

/*
 * Lo que se decide en «En internet», la parte de Buscar que trae canciones de YouTube Music: cuándo
 * buscar, cómo se ve cada canción y los textos. Sin Android, para probarlo en el computador.
 */

/** Con una sola letra salen cosas al azar y se gasta internet: desde dos. */
fun debeBuscarEnInternet(consulta: String): Boolean = consulta.trim().length >= 2

/**
 * Lo que espera Tonada después de la última letra antes de preguntarle a YouTube: si se escribe
 * despacio (o se corrige), no sale un pedido por cada letra.
 */
const val ESPERA_PARA_BUSCAR_MS = 800L

private val TOPIC = Regex("\\s+-\\s+topic$", RegexOption.IGNORE_CASE)

/** «Los Fantasmas del Caribe - Topic» (los canales que hace YouTube solo) → «Los Fantasmas del Caribe». */
fun artistaDeCanal(canal: String?): String? = canal?.trim()?.replace(TOPIC, "")?.trim()?.takeIf { it.isNotEmpty() }

private val TAMANO_DE_GOOGLE = Regex("=w\\d+-h\\d+")

/**
 * Las carátulas de YouTube Music llegan de 60 o 120 px, borrosas en una pantalla de verdad. El
 * mismo enlace con otro tamaño da la de 240, que se ve bien en la fila sin gastar de más.
 */
fun imagenMediana(url: String): String = if ("googleusercontent.com" in url) TAMANO_DE_GOOGLE.replaceFirst(url, "=w240-h240") else url

/** La de 544 px, para el reproductor grande (la de 240 se ve borrosa a todo lo ancho). */
fun imagenGrande(url: String): String = if ("googleusercontent.com" in url) TAMANO_DE_GOOGLE.replaceFirst(url, "=w544-h544") else url

/** Cómo va una canción de internet en la lista de Buscar. */
enum class EstadoEnInternet {
  /** Con su botón ⬇. */
  PARA_GUARDAR,
  EN_FILA,
  BAJANDO,
  /** Recién guardada desde Buscar. */
  GUARDADA,
  /** Ya estaba en el celular (el mismo audio, aunque se llame un poco distinto). */
  YA_LA_TIENES,
}

/** Lo que se ve de una canción: lo que pasa con ella ahora gana sobre lo que ya había. */
fun estadoEnInternet(id: String, tieneCopia: Boolean, guardadas: Set<String>, bajando: String?, enFila: Set<String>): EstadoEnInternet =
  when {
    id == bajando -> EstadoEnInternet.BAJANDO
    id in guardadas -> EstadoEnInternet.GUARDADA
    tieneCopia -> EstadoEnInternet.YA_LA_TIENES
    id in enFila -> EstadoEnInternet.EN_FILA
    else -> EstadoEnInternet.PARA_GUARDAR
  }

/**
 * Una canción que espera su turno para bajar: [id] del video y su nombre. Las de Spotify llevan
 * «sp:» y su id, lo que hace falta para buscarlas en YouTube ([spotify]) y, si se pidió
 * «Guardar las que no tengo», la [lista] de Tonada donde van quedando en orden; con [usar] (una de
 * las tuyas, en otra versión) no se baja: esa va a la lista.
 */
data class EnFila(val id: String, val titulo: String, val spotify: CancionDeSpotify? = null, val lista: String? = null, val usar: String? = null)

private val SEPARADORES = Regex("[\\t\\r\\n\\u001F]+")

/** Entre los artistas de una de Spotify, en la fila guardada. */
private const val ENTRE_ARTISTAS = '\u001F'

private fun limpio(t: String) = t.replace(SEPARADORES, " ").trim()

/**
 * La fila, como se guarda con los ajustes: una por línea, el id y el nombre separados por un tab.
 * Las de Spotify agregan sus artistas, su duración y la lista.
 */
fun filaComoTexto(fila: List<EnFila>): String =
  fila.joinToString("\n") { f ->
    val base = "${f.id}\t${limpio(f.titulo)}"
    val enLista = "${f.lista?.let(::limpio).orEmpty()}\t${f.usar?.let(::limpio).orEmpty()}"
    // Una de YouTube sin lista va como antes; con lista, sin artistas ni duración.
    val s = f.spotify ?: return@joinToString if (f.lista == null && f.usar == null) base else "$base\t\t\t$enLista"
    "$base\t${s.artistas.joinToString(ENTRE_ARTISTAS.toString(), transform = ::limpio)}\t${s.duracionMs}\t$enLista"
  }

/** Lo que [filaComoTexto] guardó. Lo que no tenga la forma de siempre se descarta. */
fun filaDeTexto(texto: String?): List<EnFila> =
  texto.orEmpty().lines().mapNotNull { linea ->
    val partes = linea.split('\t')
    val id = partes[0]
    val titulo = partes.getOrNull(1)?.trim().orEmpty()
    if (titulo.isEmpty()) return@mapNotNull null
    val deSpotify = cancionDeSpotify(id)
    when {
      idDeVideo(enlaceDeVideo(id)) == id -> EnFila(id, titulo, lista = partes.getOrNull(4)?.trim()?.ifEmpty { null }, usar = partes.getOrNull(5)?.trim()?.ifEmpty { null })
      deSpotify != null -> {
        val artistas = partes.getOrNull(2).orEmpty().split(ENTRE_ARTISTAS).map { it.trim() }.filter { it.isNotEmpty() }
        val duracion = partes.getOrNull(3)?.toLongOrNull() ?: 0
        EnFila(id, titulo, CancionDeSpotify(deSpotify, titulo, artistas, duracion), partes.getOrNull(4)?.trim()?.ifEmpty { null }, partes.getOrNull(5)?.trim()?.ifEmpty { null })
      }
      else -> null
    }
  }.distinctBy { it.id }

/** Los de YouTube y, para lo que llega de Spotify, los de sus carátulas. */
private val HOSTS_DE_IMAGENES = listOf("ytimg.com", "googleusercontent.com", "ggpht.com", "scdn.co", "spotifycdn.com")

/** Tonada solo baja imágenes de los servidores de YouTube (y de las carátulas de Spotify), y solo por https. */
fun esImagenDeInternet(url: String): Boolean {
  val host = enlaceHttps(url)?.servidor ?: return false
  return HOSTS_DE_IMAGENES.any { host == it || host.endsWith(".$it") }
}

/** La segunda línea de la tarjeta de bajada cuando hay más en la fila: «Después: «X» y 2 más». */
fun textoDespues(siguientes: List<String>): String? {
  val primera = siguientes.firstOrNull() ?: return null
  return if (siguientes.size == 1) "Después: «$primera»" else "Después: «$primera» y ${siguientes.size - 1} más"
}

/** Por qué no salió nada de internet, con las mismas palabras de los otros avisos de YouTube. */
fun textoNoSeBusco(motivo: Motivo): String =
  when (motivo) {
    Motivo.SIN_INTERNET -> "No se pudo buscar en internet. Revisa la conexión."
    Motivo.LENTA -> "La conexión está muy lenta y no se pudo buscar. Prueba otra vez."
    Motivo.ROBOT -> YOUTUBE_PIDE_COMPROBAR
    Motivo.CAMBIO,
    Motivo.NO_SE_PUEDE -> "YouTube cambió algo y esta Tonada no pudo buscar. Puede haber una versión nueva."
  }

fun textoNadaEnInternet(consulta: String) = "No salió nada en internet para «${consulta.trim()}»."

/** En canciones no salió nada: puede estar en los videos (los mixes casi siempre). */
fun textoNadaEnCanciones(consulta: String) = "No salió nada en canciones para «${consulta.trim()}»."

const val BUSCAR_EN_VIDEOS = "Buscar en videos y mixes"

const val SIN_INTERNET_TITULO = "Sin internet"
const val SIN_INTERNET_TEXTO = "Buscas solo en tu música. Cuando vuelva la conexión, aparece «En internet» otra vez."

/** Lo que dice la página de una lista compartida si no se pudo traer. */
fun textoDeListaCompartida(motivo: Motivo): String = if (motivo == Motivo.NO_SE_PUEDE) LISTA_QUE_NO_SE_VE else textoNoSeBusco(motivo)

/** Lo que dice la página si no se pudo leer en Spotify. */
fun textoDeSpotify(motivo: Motivo): String =
  when (motivo) {
    Motivo.NO_SE_PUEDE -> SPOTIFY_NO_LA_TIENE
    Motivo.CAMBIO -> SPOTIFY_CAMBIO
    else -> textoNoSeBusco(motivo)
  }

/** Lo que trae un enlace pegado o compartido de YouTube o de Spotify. */
sealed interface DeUnEnlace {
  data class UnVideo(val id: String) : DeUnEnlace

  /** Una lista o un álbum de YouTube, sin un video elegido. */
  data class UnaLista(val id: String) : DeUnEnlace

  data class DeSpotify(val enlace: EnlaceDeSpotify) : DeUnEnlace

  /** Un enlace corto de Spotify: hay que seguirlo para saber qué es. */
  data class CortoDeSpotify(val url: String) : DeUnEnlace
}

/** null si el texto no trae ningún enlace de YouTube ni de Spotify. */
fun loQueTraeElEnlace(texto: String): DeUnEnlace? =
  idDeVideo(texto)?.let(DeUnEnlace::UnVideo)
    ?: listaDeYouTube(texto)?.let(DeUnEnlace::UnaLista)
    ?: enlaceDeSpotify(texto)?.let(DeUnEnlace::DeSpotify)
    ?: enlaceCortoDeSpotify(texto)?.let(DeUnEnlace::CortoDeSpotify)
