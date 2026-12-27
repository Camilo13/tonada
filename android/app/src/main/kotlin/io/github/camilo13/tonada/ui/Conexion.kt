package io.github.camilo13.tonada.ui

import android.content.ComponentName
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.reglas.Apagado
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.idEnLinea
import io.github.camilo13.tonada.reproductor.Comandos
import io.github.camilo13.tonada.reproductor.TonadaService
import io.github.camilo13.tonada.reproductor.enInternet
import io.github.camilo13.tonada.reproductor.modo
import io.github.camilo13.tonada.youtube.EnInternet

/**
 * El control remoto del reproductor. La pantalla no reproduce nada: le pide al servicio que
 * suene, pare o cambie de canción. Se conecta cuando la pantalla se ve y se suelta cuando no,
 * así el servicio puede seguir solo (o cerrarse si nada suena).
 */
@Composable
fun rememberControlador(alCambiarApagado: (Apagado) -> Unit): MediaController? {
  val contexto = LocalContext.current
  var controlador by remember { mutableStateOf<MediaController?>(null) }
  val avisar by rememberUpdatedState(alCambiarApagado)
  LifecycleStartEffect(Unit) {
    val ficha = SessionToken(contexto, ComponentName(contexto, TonadaService::class.java))
    val futuro =
      MediaController.Builder(contexto, ficha)
        .setConnectionHints(Bundle().apply { putBoolean(Comandos.PISTA_PANTALLA, true) })
        // El temporizador lo lleva el servicio y lo cuenta en los extras de la sesión.
        .setListener(
          object : MediaController.Listener {
            override fun onExtrasChanged(controller: MediaController, extras: Bundle) = avisar(Comandos.apagadoDe(extras))
          }
        )
        .buildAsync()
    futuro.addListener(
      {
        val c = runCatching { futuro.get() }.getOrNull()
        controlador = c
        if (c != null) avisar(Comandos.apagadoDe(c.sessionExtras))
      },
      ContextCompat.getMainExecutor(contexto),
    )
    onStopOrDispose {
      controlador = null
      MediaController.releaseFuture(futuro)
    }
  }
  return controlador
}

/** Lo que la pantalla muestra del reproductor. */
data class Estado(
  val idActual: String? = null,
  val titulo: String? = null,
  val artista: String? = null,
  val sonando: Boolean = false,
  val modo: Modo = Modo.EN_ORDEN,
  val duracionMs: Long = 0,
  val hayCola: Boolean = false,
  /** De dónde viene lo que suena: «Me gusta», un álbum, una búsqueda… */
  val origen: String? = null,
  /** Si lo que suena es una canción en línea (de «En internet»), sus datos. */
  val enLinea: EnInternet? = null,
  /** Le dieron ▶ pero todavía no suena: está trayendo el audio (las en línea tardan unos segundos). */
  val cargando: Boolean = false,
) {
  val aleatorio: Boolean
    get() = modo == Modo.ALEATORIO

  /** Suena o está por sonar: el botón muestra ⏸ (o el círculo de [cargando]) y tocarlo pausa. */
  val quiereSonar: Boolean
    get() = sonando || cargando

  /** Lo que suena, de tu música o en línea; null si no suena nada (o la borraron). */
  fun sonando(vista: Vista?): Sonando? = enLinea?.let(Sonando::EnLinea) ?: idActual?.let { vista?.cancion(it) }?.let(Sonando::Tuya)
}

/** Lo que suena o está en la cola: una canción de tu música o una de internet que suena en línea. */
sealed interface Sonando {
  /** El id en la cola del reproductor. */
  val id: String
  val titulo: String
  val artista: String?

  data class Tuya(val cancion: Cancion) : Sonando {
    override val id: String
      get() = cancion.id

    override val titulo: String
      get() = cancion.titulo

    override val artista: String
      get() = cancion.artista
  }

  data class EnLinea(val cancion: EnInternet) : Sonando {
    override val id: String
      get() = idEnLinea(cancion.id)

    override val titulo: String
      get() = cancion.titulo

    override val artista: String?
      get() = cancion.artista
  }
}

/** Una de la cola: en línea con los datos que trae, o la tuya buscada en la biblioteca. */
fun sonandoDe(item: MediaItem, cancion: (String) -> Cancion?): Sonando? = item.enInternet()?.let(Sonando::EnLinea) ?: cancion(item.mediaId)?.let(Sonando::Tuya)

/** Si va a sonar pero el reproductor todavía está trayendo el audio. Sin cola o con error, no. */
fun cargandoDe(quiereSonar: Boolean, estadoDelJugador: Int): Boolean = quiereSonar && estadoDelJugador == Player.STATE_BUFFERING

val LocalEstado = compositionLocalOf { Estado() }

@Composable
fun rememberEstado(controlador: Player?): Estado {
  var estado by remember { mutableStateOf(Estado()) }
  DisposableEffect(controlador) {
    if (controlador == null) {
      estado = Estado()
      return@DisposableEffect onDispose {}
    }
    fun leer() {
      val m = controlador.mediaMetadata
      estado =
        Estado(
          idActual = controlador.currentMediaItem?.mediaId,
          titulo = m.title?.toString(),
          artista = m.artist?.toString(),
          sonando = controlador.isPlaying,
          modo = controlador.modo(),
          duracionMs = controlador.duration.takeIf { it > 0 } ?: (m.durationMs ?: 0),
          hayCola = controlador.mediaItemCount > 0,
          origen = controlador.playlistMetadata.title?.toString(),
          enLinea = controlador.currentMediaItem?.enInternet(),
          cargando = cargandoDe(controlador.playWhenReady, controlador.playbackState),
        )
    }
    val oyente =
      object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = leer()
      }
    leer()
    controlador.addListener(oyente)
    onDispose { controlador.removeListener(oyente) }
  }
  return estado
}
