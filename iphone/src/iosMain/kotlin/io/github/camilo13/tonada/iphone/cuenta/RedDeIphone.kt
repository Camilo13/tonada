package io.github.camilo13.tonada.iphone.cuenta

import io.github.camilo13.tonada.cuenta.Red
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import platform.Network.nw_path_get_status
import platform.Network.nw_path_is_constrained
import platform.Network.nw_path_is_expensive
import platform.Network.nw_path_monitor_create
import platform.Network.nw_path_monitor_set_queue
import platform.Network.nw_path_monitor_set_update_handler
import platform.Network.nw_path_monitor_start
import platform.Network.nw_path_status_satisfied
import platform.darwin.dispatch_queue_create

/** Qué internet hay. [alMejorar]: llegó el Wi-Fi, o volvió el internet. */
class RedDeIphone(private val alMejorar: () -> Unit) {
  @Volatile private var ahora: Red? = null
  private val primera = CompletableDeferred<Unit>()
  private val vigia = nw_path_monitor_create()

  init {
    nw_path_monitor_set_queue(vigia, dispatch_queue_create("io.github.camilo13.tonada.red", null))
    nw_path_monitor_set_update_handler(vigia) { camino ->
      val antes = ahora
      val nueva =
        when {
          nw_path_get_status(camino) != nw_path_status_satisfied -> Red.NINGUNA
          // Datos móviles, el internet que comparte otro celular, o el ahorro de datos.
          nw_path_is_expensive(camino) || nw_path_is_constrained(camino) -> Red.COBRA
          else -> Red.LIBRE
        }
      ahora = nueva
      primera.complete(Unit)
      if (antes != null && nueva.ordinal < antes.ordinal) alMejorar()
    }
    nw_path_monitor_start(vigia)
  }

  /** Recién abierta la app el iPhone tarda un momento en decirlo: se le espera, para no gastar datos sin permiso. */
  fun mirar(): Red {
    if (ahora == null) runBlocking { withTimeoutOrNull(1_000) { primera.await() } }
    return ahora ?: Red.NINGUNA
  }
}
