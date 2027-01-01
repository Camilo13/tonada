package io.github.camilo13.tonada.iphone.internet

import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import okio.IOException

/** Espera hasta [ESPERA_RED_MS] a que vuelva la red, que a veces se cae un momento. */
suspend fun hayOVuelve(red: () -> Red): Boolean {
  repeat((ESPERA_RED_MS / PASO_MS).toInt()) {
    if (red() != Red.NINGUNA) return true
    delay(PASO_MS)
  }
  return red() != Red.NINGUNA
}

/**
 * Qué hacer cuando un pedido falla a la mitad, con las cuentas de `Paciencia` en Android y en el
 * computador: sin red se espera un momento a que vuelva; con red se intenta otra vez, cada vez con más
 * calma, hasta que pasen 2 minutos sin que llegue nada.
 */
class Insistir(private val red: () -> Red, private val ahora: () -> Long = desdeQueEmpezo()) {
  private var seguidas = 0
  private var desde: Long? = null

  /** Llegó algo: se vuelve a contar desde cero. */
  fun avanzo() {
    seguidas = 0
    desde = null
  }

  /** Vuelve cuando vale la pena intentar otra vez, o lanza NoSePudo. [alTardar]: hay red, pero está lenta. */
  suspend fun trasFalla(e: IOException, alTardar: () -> Unit = {}) {
    if (red() == Red.NINGUNA) {
      if (!hayOVuelve(red)) throw NoSePudo(Motivo.SIN_INTERNET, e)
      return
    }
    val t = ahora()
    if (t - (desde ?: t.also { desde = it }) >= SIN_AVANZAR_MS) throw NoSePudo(Motivo.LENTA, e)
    alTardar()
    delay(minOf(1_000L shl minOf(seguidas++, 3), 8_000L))
  }
}

private fun desdeQueEmpezo(): () -> Long {
  val inicio = TimeSource.Monotonic.markNow()
  return { inicio.elapsedNow().inWholeMilliseconds }
}

internal const val ESPERA_RED_MS = 20_000L
internal const val SIN_AVANZAR_MS = 2 * 60_000L
private const val PASO_MS = 500L
