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
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import io.github.camilo13.tonada.reglas.Apagado
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reproductor.Comandos
import io.github.camilo13.tonada.reproductor.TonadaService
import io.github.camilo13.tonada.reproductor.modo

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
) {
  val aleatorio: Boolean
    get() = modo == Modo.ALEATORIO
}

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
