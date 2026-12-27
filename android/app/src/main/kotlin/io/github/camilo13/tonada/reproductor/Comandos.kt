package io.github.camilo13.tonada.reproductor

import android.content.ContentUris
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.uriDe
import io.github.camilo13.tonada.reglas.Apagado
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.direccionEnLinea
import io.github.camilo13.tonada.reglas.enLineaRevisada
import io.github.camilo13.tonada.reglas.idEnLinea
import io.github.camilo13.tonada.reglas.videoEnLinea
import io.github.camilo13.tonada.youtube.EnInternet

/** Las órdenes propias de Tonada que entiende el servicio, además de las de Media3. */
object Comandos {
  const val ME_GUSTA = "tonada.ME_GUSTA"
  /** El botón de modo: pasa al siguiente (en orden → aleatorio → repetir esta). */
  const val MODO = "tonada.MODO"
  /** Pone un modo exacto. Lleva el nombre del modo en [ARG_MODO]. */
  const val PONER_MODO = "tonada.PONER_MODO"
  /** Play con la cola vacía: sigue donde iba o, si no hay nada guardado, mezcla toda la música. */
  const val REANUDAR = "tonada.REANUDAR"
  /** Toda la música, en aleatorio, empezando por una canción al azar. */
  const val MEZCLAR_TODO = "tonada.MEZCLAR_TODO"
  /** «Que suene después de la actual». Lleva los ids en [ARG_IDS]. */
  const val SONAR_DESPUES = "tonada.SONAR_DESPUES"
  /** «Añadir a la cola»: al final de lo que falta por sonar. Lleva los ids en [ARG_IDS]. */
  const val A_LA_COLA = "tonada.A_LA_COLA"
  /** El temporizador: apaga la música en [ARG_MINUTOS] minutos, o al terminar la canción si es 0. */
  const val APAGAR = "tonada.APAGAR"
  const val QUITAR_APAGADO = "tonada.QUITAR_APAGADO"
  const val ARG_MINUTOS = "minutos"
  const val ARG_MODO = "modo"
  /** Lo manda la pantalla de Tonada al conectarse, para que el reproductor muestre dónde iba. */
  const val PISTA_PANTALLA = "tonada.PANTALLA"
  const val ARG_IDS = "ids"

  val meGusta = SessionCommand(ME_GUSTA, Bundle.EMPTY)
  val modo = SessionCommand(MODO, Bundle.EMPTY)
  val ponerModo = SessionCommand(PONER_MODO, Bundle.EMPTY)
  val reanudar = SessionCommand(REANUDAR, Bundle.EMPTY)
  val mezclarTodo = SessionCommand(MEZCLAR_TODO, Bundle.EMPTY)
  val sonarDespues = SessionCommand(SONAR_DESPUES, Bundle.EMPTY)
  val aLaCola = SessionCommand(A_LA_COLA, Bundle.EMPTY)
  val apagar = SessionCommand(APAGAR, Bundle.EMPTY)
  val quitarApagado = SessionCommand(QUITAR_APAGADO, Bundle.EMPTY)
  val todos = listOf(meGusta, modo, ponerModo, reanudar, mezclarTodo, sonarDespues, aLaCola, apagar, quitarApagado)

  fun argumentosModo(m: Modo) = Bundle().apply { putString(ARG_MODO, m.name) }

  fun argumentosIds(ids: List<String>) = Bundle().apply { putStringArray(ARG_IDS, ids.toTypedArray()) }

  /** [minutos] en 0: al terminar la canción. */
  fun argumentosApagar(minutos: Int) = Bundle().apply { putInt(ARG_MINUTOS, minutos) }

  // El servicio le cuenta a la pantalla cómo va el temporizador en los «extras» de la sesión.
  private const val EXTRA_FIN = "tonada.apagado.fin"
  private const val EXTRA_AL_TERMINAR = "tonada.apagado.alTerminar"

  fun extrasDe(a: Apagado) = Bundle().apply {
    putLong(EXTRA_FIN, a.finMs)
    putBoolean(EXTRA_AL_TERMINAR, a.alTerminar)
  }

  fun apagadoDe(extras: Bundle) = Apagado(extras.getLong(EXTRA_FIN), extras.getBoolean(EXTRA_AL_TERMINAR))
}

/**
 * Los dos botones propios de la notificación y la pantalla bloqueada, además de anterior,
 * play y siguiente. Van en el espacio «extra» (overflow): Android 13 o más nuevo los muestra
 * a la derecha de los tres de siempre.
 */
@OptIn(UnstableApi::class) // setSlots: los espacios de la notificación todavía son «inestables»
fun botonMeGusta(activo: Boolean): CommandButton =
  CommandButton.Builder(if (activo) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
    .setDisplayName(if (activo) "Quitar de Me gusta" else "Me gusta")
    .setSessionCommand(Comandos.meGusta)
    .setSlots(CommandButton.SLOT_OVERFLOW)
    .build()

@OptIn(UnstableApi::class)
fun botonModo(modo: Modo): CommandButton =
  CommandButton.Builder(
      when (modo) {
        Modo.EN_ORDEN -> CommandButton.ICON_SHUFFLE_OFF
        Modo.ALEATORIO -> CommandButton.ICON_SHUFFLE_ON
        Modo.REPETIR_TODO -> CommandButton.ICON_REPEAT_ALL
        Modo.REPETIR_UNA -> CommandButton.ICON_REPEAT_ONE
      }
    )
    .setDisplayName("Modo: ${modo.nombre}")
    .setSessionCommand(Comandos.modo)
    .setSlots(CommandButton.SLOT_OVERFLOW)
    .build()

/** Cómo se ve cada modo en el reproductor de Media3. */
fun Modo.aleatorio(): Boolean = this == Modo.ALEATORIO

fun Modo.repeticion(): Int =
  when (this) {
    // En orden se para al final de la cola, como en la web.
    Modo.EN_ORDEN -> Player.REPEAT_MODE_OFF
    // El aleatorio nunca se acaba: al terminar la vuelta se mezcla otra (ver ReglasDeReproduccion).
    Modo.ALEATORIO -> Player.REPEAT_MODE_ALL
    Modo.REPETIR_TODO -> Player.REPEAT_MODE_ALL
    Modo.REPETIR_UNA -> Player.REPEAT_MODE_ONE
  }

/** El modo que muestra un reproductor (también un MediaController, desde la pantalla). */
fun Player.modo(): Modo =
  when {
    shuffleModeEnabled -> Modo.ALEATORIO
    repeatMode == Player.REPEAT_MODE_ONE -> Modo.REPETIR_UNA
    repeatMode == Player.REPEAT_MODE_ALL -> Modo.REPETIR_TODO
    else -> Modo.EN_ORDEN
  }

private val CARATULAS: Uri = "content://media/external/audio/albumart".toUri()

/** La canción como la entiende Media3. El mediaId es el id de Tonada; el archivo, el de MediaStore. */
fun Cancion.comoItem(): MediaItem =
  MediaItem.Builder()
    .setMediaId(id)
    .setUri(uriDe(requireNotNull(mediaStoreId) { "La canción $id no tiene archivo" }))
    .setMediaMetadata(
      MediaMetadata.Builder()
        .setTitle(titulo)
        .setArtist(artista)
        .setAlbumTitle(album)
        // Si el archivo trae su propia carátula, Media3 la prefiere a esta.
        .setArtworkUri(ContentUris.withAppendedId(CARATULAS, albumId))
        .setDurationMs(duracionMs)
        .setIsPlayable(true)
        .setIsBrowsable(false)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .build()
    )
    .build()

/**
 * Una canción de «En internet» como la entiende Media3: el id «yt:…» y la dirección tonada-yt://,
 * que solo abre FuenteDeYouTube. Al sonar se pide el audio a YouTube; no se guarda nada.
 */
fun EnInternet.comoItem(): MediaItem =
  MediaItem.Builder()
    .setMediaId(idEnLinea(id))
    .setUri(direccionEnLinea(id))
    .setMediaMetadata(
      MediaMetadata.Builder()
        .setTitle(titulo)
        .setArtist(artista)
        .setArtworkUri(imagen?.toUri())
        .setDurationMs(duracionMs.takeIf { it > 0 })
        .setIsPlayable(true)
        .setIsBrowsable(false)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .build()
    )
    .build()

/** Si es una canción en línea, sus datos ya revisados (lo que manda la pantalla no se cree tal cual). */
fun MediaItem.enInternet(): EnInternet? {
  val video = videoEnLinea(mediaId) ?: return null
  val m = mediaMetadata
  return enLineaRevisada(video, m.title, m.artist, m.durationMs, m.artworkUri?.toString())
}
