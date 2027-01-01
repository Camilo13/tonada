package io.github.camilo13.tonada.ui

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.camilo13.tonada.reglas.imagenGrande
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.cobraPorLoQueGasta

/** La conexión de ahora: si sirve para internet y si es con datos móviles. */
data class Red(val hayInternet: Boolean = false, val conDatos: Boolean = false)

/**
 * Si el celular tiene internet que sirve (Android ya comprobó que llega a algún lado) y si es con
 * datos móviles. Cambia solo cuando se va o vuelve la conexión, o pasa del Wi-Fi a los datos.
 */
@Composable
fun rememberRed(): Red {
  val contexto = LocalContext.current
  val conexiones = remember { contexto.getSystemService(ConnectivityManager::class.java) }
  var red by remember { mutableStateOf(conexiones?.let { c -> c.getNetworkCapabilities(c.activeNetwork)?.let(::redDe) } ?: Red()) }
  DisposableEffect(conexiones) {
    val llamada =
      object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capacidades: NetworkCapabilities) {
          red = redDe(capacidades)
        }

        override fun onLost(network: Network) {
          red = Red()
        }
      }
    val puesta = conexiones != null && runCatching { conexiones.registerDefaultNetworkCallback(llamada, Handler(Looper.getMainLooper())) }.isSuccess
    onDispose { if (puesta) runCatching { conexiones?.unregisterNetworkCallback(llamada) } }
  }
  return red
}

private fun redDe(c: NetworkCapabilities) =
  Red(
    hayInternet = c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
    conDatos = cobraPorLoQueGasta(c),
  )

/** La carátula que trae YouTube Music. [grande] la pide de 544 px, para el reproductor grande. */
@Composable
fun CaratulaDeInternet(c: EnInternet, modifier: Modifier, forma: Shape = RoundedCornerShape(4.dp), grande: Boolean = false) {
  MarcoDeInternet(c, modifier, forma) { url ->
    AsyncImage(
      model = ImagenDeInternet(if (grande) imagenGrande(url) else url),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize(),
    )
  }
}
