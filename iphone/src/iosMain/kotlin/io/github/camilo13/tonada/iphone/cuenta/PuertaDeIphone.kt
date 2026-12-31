package io.github.camilo13.tonada.iphone.cuenta

import io.github.camilo13.tonada.cuenta.FallaDeCuenta
import io.github.camilo13.tonada.cuenta.Motivo
import io.github.camilo13.tonada.cuenta.NO_DIO_PERMISO
import io.github.camilo13.tonada.cuenta.Puerta
import io.github.camilo13.tonada.cuenta.PuertaDelNavegador
import io.github.camilo13.tonada.cuenta.google.PermisoDeGoogle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import okio.IOException
import platform.Foundation.NSURL
import platform.SafariServices.SFSafariViewController
import platform.SafariServices.SFSafariViewControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.darwin.NSObject

/** Safari dentro de Tonada: así la app sigue despierta para recibir la respuesta, y Google sabe que es un navegador de verdad. */
class PuertaDeIphone(private val pantalla: () -> UIViewController?) : Puerta {
  override suspend fun entrar(permiso: PermisoDeGoogle): String = coroutineScope {
    val cerrada = CompletableDeferred<Unit>()
    var safari: SFSafariViewController? = null
    // Safari no lo guarda: hay que tenerlo aquí.
    val oyente = AlCerrar { cerrada.complete(Unit) }
    val navegador =
      PuertaDelNavegador(
        abrir = { url ->
          withContext(Dispatchers.Main) {
            val direccion = NSURL.URLWithString(url) ?: throw IOException("Esa dirección no sirve")
            val donde = pantalla() ?: throw IOException("No hay dónde abrirlo")
            safari = SFSafariViewController(uRL = direccion).also { it.delegate = oyente }.also { donde.presentViewController(it, animated = true, completion = null) }
          }
        },
        ventanilla = ::VentanillaDeIphone,
      )
    val entra = async { navegador.entrar(permiso) }
    try {
      select {
        entra.onAwait { it }
        cerrada.onAwait { throw FallaDeCuenta(Motivo.SIN_PERMISO, NO_DIO_PERMISO) }
      }
    } finally {
      entra.cancel()
      withContext(NonCancellable + Dispatchers.Main) { safari?.dismissViewControllerAnimated(true, completion = null) }
    }
  }
}

private class AlCerrar(private val que: () -> Unit) : NSObject(), SFSafariViewControllerDelegateProtocol {
  override fun safariViewControllerDidFinish(controller: SFSafariViewController) = que()
}
