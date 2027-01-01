package io.github.camilo13.tonada.iphone.sistema

import io.github.camilo13.tonada.importar.Bajadas
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIBackgroundTaskInvalid

/**
 * Al salir de Tonada con algo en la fila, le pide al iPhone un rato más para terminar la que baja: da
 * cerca de medio minuto. Si suena música no lo necesita, y lo que falte sigue al volver.
 */
@OptIn(ExperimentalForeignApi::class)
class GuardarAlSalir(private val bajadas: Bajadas, private val alcance: CoroutineScope) {
  private var rato = UIBackgroundTaskInvalid

  fun empezar() {
    al(UIApplicationDidEnterBackgroundNotification) { if (bajadas.fila.value.isNotEmpty()) pedir() }
    al(UIApplicationDidBecomeActiveNotification) { devolver() }
    // Terminó antes: no se le quita al iPhone más de lo que hace falta.
    alcance.launch(Dispatchers.Main) { bajadas.fila.collect { if (it.isEmpty()) devolver() } }
  }

  private fun al(cual: String?, que: () -> Unit) {
    NSNotificationCenter.defaultCenter.addObserverForName(cual, null, NSOperationQueue.mainQueue) { que() }
  }

  private fun pedir() {
    devolver()
    rato = UIApplication.sharedApplication.beginBackgroundTaskWithExpirationHandler { devolver() }
  }

  private fun devolver() {
    if (rato == UIBackgroundTaskInvalid) return
    UIApplication.sharedApplication.endBackgroundTask(rato)
    rato = UIBackgroundTaskInvalid
  }
}
