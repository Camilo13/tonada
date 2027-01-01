package io.github.camilo13.tonada.youtube

import java.io.InterruptedIOException

/**
 * Hace cumplir [RitmoDeLecturas] en Android y en el computador, donde las lecturas van en varios
 * hilos y cada uno espera su turno dormido. Sin Android, para probarla en el computador.
 */
class Guardia(
  reloj: () -> Long = System::currentTimeMillis,
  monotono: () -> Long = { System.nanoTime() / 1_000_000 },
  private val dormir: (Long) -> Unit = Thread::sleep,
) {
  /** Solo se toca dentro de synchronized. */
  private val ritmo = RitmoDeLecturas(reloj, monotono)

  /** La pausa de ahora (o la última que hubo). */
  val estado: EstadoDeGuardia
    get() = synchronized(this) { ritmo.estado }

  /** Se llama con cada pausa nueva, para guardarla y que siga aunque se cierre Tonada. */
  @Volatile var alCambiar: (EstadoDeGuardia) -> Unit = {}

  /** Lo que se guardó la vez anterior. Si entretanto ya hubo una pausa nueva, gana la nueva. */
  fun cargar(e: EstadoDeGuardia) = synchronized(this) { ritmo.cargar(e) }

  /** Hasta cuándo va la pausa, o null si no hay. */
  fun pausaHasta(): Long? = synchronized(this) { ritmo.pausaHasta() }

  /**
   * Espera el turno para leer una canción y lo cuenta. Bloquea: se llama fuera del hilo principal.
   * Lanza lo mismo que [RitmoDeLecturas.pedir]. [alEsperar] se llama una vez, si toca esperar, con
   * cuánto falta. Da la marca del turno, para [devolver] si el pedido no llegó a YouTube.
   */
  fun turno(prioridad: Prioridad, alEsperar: (Long) -> Unit = {}): Long {
    var avisado = false
    while (true) {
      val t = synchronized(this) { ritmo.pedir(prioridad) }
      if (t.espera == 0L) return t.marca
      if (!avisado) {
        avisado = true
        alEsperar(t.espera)
      }
      try {
        dormir(minOf(t.espera, RitmoDeLecturas.PASO_MS))
      } catch (e: InterruptedException) {
        // Cancelaron (tocaron otra canción, o «Cancelar»): se deja la marca y se sale.
        Thread.currentThread().interrupt()
        throw InterruptedIOException("Cancelado")
      }
    }
  }

  /** El pedido no llegó a YouTube (no había red): ese turno no cuenta. */
  fun devolver(marca: Long) = synchronized(this) { ritmo.devolver(marca) }

  /** YouTube pidió comprobar que no es un robot: empieza una pausa, o sigue la que había. Da hasta cuándo. */
  fun pidioComprobar(): Long =
    synchronized(this) {
      ritmo.pidioComprobar()?.let(alCambiar)
      ritmo.estado.pausaHasta
    }
}
