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

/**
 * Si Android dice que hay una red que llega a internet (Wi-Fi o datos, y ya comprobó que sale,
 * como Buscar). No es que ande rápido: es lo que separa «se fue el internet» de «la conexión está
 * lenta». Un Wi-Fi conectado a un router sin internet cuenta como sin red.
 */
fun hayRed(contexto: Context): Boolean {
  val conexiones = contexto.getSystemService(ConnectivityManager::class.java) ?: return true
  val capacidades = conexiones.getNetworkCapabilities(conexiones.activeNetwork) ?: return false
  return capacidades.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && capacidades.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
