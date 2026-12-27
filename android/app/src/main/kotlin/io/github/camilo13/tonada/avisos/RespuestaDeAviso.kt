package io.github.camilo13.tonada.avisos

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.camilo13.tonada.contenedor

/**
 * «No» y «Bajarla igual» en la notificación de «Ya tienes…», sin abrir Tonada. No va
 * exportado: solo llegan los toques de las notificaciones de Tonada.
 */
class RespuestaDeAviso : BroadcastReceiver() {
  override fun onReceive(contexto: Context, intent: Intent) {
    val enlace = intent.getStringExtra(Avisos.ENLACE) ?: return
    val c = contexto.contenedor
    c.avisos.quitarPregunta()
    when (intent.action) {
      Avisos.BAJAR_IGUAL -> c.importador.responderAviso(enlace, bajar = true)
      Avisos.NO_BAJAR -> c.importador.responderAviso(enlace, bajar = false)
    }
  }
}
