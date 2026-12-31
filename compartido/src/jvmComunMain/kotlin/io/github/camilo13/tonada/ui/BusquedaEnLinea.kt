package io.github.camilo13.tonada.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.reglas.ESPERA_PARA_BUSCAR_MS
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.debeBuscarEnInternet
import io.github.camilo13.tonada.youtube.Buscador
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.PaginaEnInternet
import io.github.camilo13.tonada.youtube.TipoDeBusqueda
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

/** Cómo va «En internet» para lo que se escribió. */
sealed interface EnLinea {
  data object Nada : EnLinea

  data object Buscando : EnLinea

  data class Listo(
    val consulta: String,
    val pagina: PaginaEnInternet,
    val trayendoMas: Boolean = false,
    val falloMas: Boolean = false,
    val tipo: TipoDeBusqueda = TipoDeBusqueda.CANCIONES,
  ) : EnLinea

  data class Fallo(val motivo: Motivo) : EnLinea
}

/** Lo que pasa en «En internet»: buscar cuando dejan de escribir, «Reintentar» y «Ver más». */
@Stable
class BusquedaEnLinea(
  private val buscador: Buscador,
  private val alcance: CoroutineScope,
  /** Lo que dice el aparato justo antes de cada pedido: sin red no se le pregunta nada a YouTube. */
  private val hayRed: () -> Boolean = { true },
) {
  var estado by mutableStateOf<EnLinea>(EnLinea.Nada)
    private set

  /** Cambia con «Reintentar», para que la búsqueda vuelva a correr con lo mismo escrito. */
  var intento by mutableIntStateOf(0)
    private set

  fun reintentar() {
    intento++
  }

  /** Corre dentro de un LaunchedEffect: si cambian lo escrito, se cancela y empieza otra. */
  suspend fun buscar(consulta: String, hayInternet: Boolean, t: TipoDeBusqueda) {
    if (!hayInternet || !debeBuscarEnInternet(consulta)) {
      estado = EnLinea.Nada
      return
    }
    buscador.yaBuscado(consulta, t)?.let {
      estado = EnLinea.Listo(consulta, it, tipo = t)
      return
    }
    estado = EnLinea.Buscando
    // Buscar ya esperó un poco por las de tu música; aquí se espera el resto.
    delay(ESPERA_PARA_BUSCAR_MS - ESPERA_LOCAL_MS)
    // La red pudo irse mientras escribían (el aviso llega con un poco de atraso).
    if (!hayRed()) {
      estado = EnLinea.Fallo(Motivo.SIN_INTERNET)
      return
    }
    estado =
      try {
        EnLinea.Listo(consulta, runInterruptible(Dispatchers.IO) { buscador.buscar(consulta, t) }, tipo = t)
      } catch (e: NoSePudo) {
        EnLinea.Fallo(e.motivo)
      }
  }

  fun verMas() {
    val e = estado as? EnLinea.Listo ?: return
    if (e.trayendoMas || !e.pagina.hayMas) return
    if (!hayRed()) {
      estado = e.copy(falloMas = true)
      return
    }
    estado = e.copy(trayendoMas = true, falloMas = false)
    alcance.launch {
      val despues =
        try {
          e.copy(pagina = runInterruptible(Dispatchers.IO) { buscador.masDe(e.consulta, e.pagina, e.tipo) }, trayendoMas = false)
        } catch (x: NoSePudo) {
          e.copy(trayendoMas = false, falloMas = true)
        }
      // Si entretanto escribieron otra cosa, esto ya no va.
      if ((estado as? EnLinea.Listo)?.let { it.consulta == e.consulta && it.tipo == e.tipo } == true) estado = despues
    }
  }

  companion object {
    /** Lo que Buscar espera antes de buscar en tu música. */
    const val ESPERA_LOCAL_MS = 150L
  }
}

/**
 * Lo que se ve de cada canción de internet, ya decidido en la pantalla. [otra]: tu otra versión
 * (la del video, por ejemplo), si no tienes la misma; suena esa y el ⬇ sigue para la de álbum.
 */
@Immutable
data class FilaDeInternet(val cancion: EnInternet, val estado: EstadoEnInternet, val tuya: Cancion?, val otra: Cancion? = null)
