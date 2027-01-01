package io.github.camilo13.tonada.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import kotlin.coroutines.cancellation.CancellationException

/** Cómo va lo que se trae para una página de internet. */
sealed interface Traido<out T> {
  data object Cargando : Traido<Nothing>

  data class Listo<T>(val valor: T) : Traido<T>

  data class Fallo(val motivo: Motivo) : Traido<Nothing>
}

/**
 * Lo de una página: lo de hoy sin esperar, o se trae (y se vuelve a traer al tocar Reintentar o
 * al volver el internet). Devuelve también cómo reintentar.
 */
@Composable
fun <T : Any> rememberTraido(llave: String, hayInternet: Boolean, ya: () -> T?, traer: suspend () -> T): Pair<Traido<T>, () -> Unit> {
  var intento by remember { mutableIntStateOf(0) }
  var estado by remember(llave) { mutableStateOf<Traido<T>>(ya()?.let { Traido.Listo(it) } ?: Traido.Cargando) }
  LaunchedEffect(llave, intento, hayInternet) {
    if (estado is Traido.Listo) return@LaunchedEffect
    if (!hayInternet) {
      estado = Traido.Fallo(Motivo.SIN_INTERNET)
      return@LaunchedEffect
    }
    estado = Traido.Cargando
    estado =
      try {
        Traido.Listo(traer())
      } catch (e: NoSePudo) {
        Traido.Fallo(e.motivo)
      } catch (e: CancellationException) {
        throw e
      } catch (_: RuntimeException) {
        Traido.Fallo(Motivo.CAMBIO)
      }
  }
  return estado to { intento++ }
}
