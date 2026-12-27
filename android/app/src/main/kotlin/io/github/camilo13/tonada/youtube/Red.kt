package io.github.camilo13.tonada.youtube

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Si la conexión cobra por lo que se gasta: los datos móviles (o un Wi-Fi compartido desde otro
 * celular, que Android marca igual). Es lo que Android llama «medida».
 */
fun cobraPorLoQueGasta(c: NetworkCapabilities): Boolean = !c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)

/** Si ahora mismo se está con datos móviles; null si no hay ninguna red activa. */
fun conDatosMoviles(contexto: Context): Boolean? {
  val conexiones = contexto.getSystemService(ConnectivityManager::class.java) ?: return null
  val capacidades = conexiones.getNetworkCapabilities(conexiones.activeNetwork) ?: return null
  return cobraPorLoQueGasta(capacidades)
}
