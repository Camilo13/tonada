package io.github.camilo13.tonada.youtube

import java.io.InterruptedIOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Para qué se lee una canción de YouTube. La que pide la persona pasa antes que una bajada, y la
 * bajada antes que dejar lista la siguiente.
 */
enum class Prioridad {
  ESCUCHAR,
  BAJAR,

  /** Dejar lista la siguiente mientras suena otra: si no hay lugar, no se hace. */
  PREVIA,
}

/** Lo que la guardia recuerda entre aperturas: hasta cuándo dura la pausa y cuántas van seguidas. */
data class EstadoDeGuardia(val pausaHasta: Long = 0L, val pausas: Int = 0, val ultimaPausa: Long = 0L)

/** YouTube pidió una pausa: hasta [hasta] (la hora del celular, en ms) no se le pide ninguna canción. */
class EnPausa(val hasta: Long) : Exception("YouTube pidió una pausa")

/** Dejar lista la siguiente tendría que esperar: mejor no. */
class SinTurno : Exception("Sin turno para leer")

/**
 * Cuida que Tonada no le pida a YouTube canciones más rápido de lo que aguanta. El 27 dic 2026,
 * unas 8 canciones leídas en 6 minutos desde una IP bastaron para que YouTube pidiera comprobar
 * que no es un robot. Por eso:
 * - entre dos lecturas pasan al menos [ESPACIO_MS] (si se toca «Siguiente» muchas veces seguidas,
 *   solo se lee aquella en que se quedan);
 * - hay un tope cada 2 minutos y otro cada 10, más bajos para bajar y para dejar lista la siguiente,
 *   para que siempre quede lugar para lo que la persona pide;
 * - si YouTube igual lo pide, no se le pregunta nada por 10 minutos (30 y 60 si se repite).
 *
 * Solo cuenta las lecturas de canciones (las que YouTube vigila); las búsquedas no. Sin Android,
 * para probarla en el computador.
 *
 * El ritmo se mide con [monotono], que no cambia si se corrige la hora del celular; la pausa, con
 * [reloj], porque se guarda y se dice a qué hora termina.
 */
class Guardia(
  private val reloj: () -> Long = System::currentTimeMillis,
  private val monotono: () -> Long = { System.nanoTime() / 1_000_000 },
  private val dormir: (Long) -> Unit = Thread::sleep,
) {
  private val estadoAhora = MutableStateFlow(EstadoDeGuardia())

  /** La pausa de ahora (o la última que hubo): la pantalla dice hasta qué hora. */
  val estado: StateFlow<EstadoDeGuardia> = estadoAhora

  /** Se llama con cada pausa nueva, para guardarla y que siga aunque se cierre Tonada. */
  @Volatile var alCambiar: (EstadoDeGuardia) -> Unit = {}

  private val lecturas = ArrayDeque<Long>()

  /** Lo que se guardó la vez anterior. Si entretanto ya hubo una pausa nueva, gana la nueva. */
  fun cargar(e: EstadoDeGuardia) {
    synchronized(this) { if (e.ultimaPausa >= estadoAhora.value.ultimaPausa) estadoAhora.value = e }
  }

  /** Hasta cuándo va la pausa, o null si no hay. */
  fun pausaHasta(): Long? = estadoAhora.value.pausaHasta.takeIf { it > reloj() }

  /**
   * Espera el turno para leer una canción y lo cuenta. Bloquea: se llama fuera del hilo principal.
   * Con pausa lanza NoSePudo(ROBOT) con [EnPausa] adentro; con [Prioridad.PREVIA] y sin lugar,
   * [SinTurno]. [alEsperar] se llama una vez, si toca esperar, con cuánto falta. Da la marca del
   * turno, para [devolver] si el pedido no llegó a YouTube.
   */
  fun turno(prioridad: Prioridad, alEsperar: (Long) -> Unit = {}): Long {
    var avisado = false
    while (true) {
      val espera =
        synchronized(this) {
          val pausa = estadoAhora.value.pausaHasta
          if (reloj() < pausa) throw NoSePudo(Motivo.ROBOT, EnPausa(pausa))
          val ahora = monotono()
          val e = esperaPara(prioridad, ahora)
          if (e <= 0L) {
            lecturas.addLast(ahora)
            return ahora
          }
          if (prioridad == Prioridad.PREVIA) throw SinTurno()
          e
        }
      if (!avisado) {
        avisado = true
        alEsperar(espera)
      }
      try {
        dormir(minOf(espera, PASO_MS))
      } catch (e: InterruptedException) {
        // Cancelaron (tocaron otra canción, o «Cancelar»): se deja la marca y se sale.
        Thread.currentThread().interrupt()
        throw InterruptedIOException("Cancelado")
      }
    }
  }

  /** El pedido no llegó a YouTube (no había red): ese turno no cuenta. */
  fun devolver(marca: Long) {
    synchronized(this) { lecturas.remove(marca) }
  }

  /** YouTube pidió comprobar que no es un robot: empieza una pausa, o sigue la que había. Da hasta cuándo. */
  fun pidioComprobar(): Long =
    synchronized(this) {
      val ahora = reloj()
      val e = estadoAhora.value
      if (ahora < e.pausaHasta) return e.pausaHasta
      val seguidas = if (ahora - e.ultimaPausa > OLVIDO_MS) 1 else e.pausas + 1
      val nuevo = EstadoDeGuardia(ahora + PAUSAS_MS[minOf(seguidas, PAUSAS_MS.size) - 1], seguidas, ahora)
      estadoAhora.value = nuevo
      alCambiar(nuevo)
      nuevo.pausaHasta
    }

  /** Cuánto falta para poder leer, en ms; 0 si ya. */
  private fun esperaPara(p: Prioridad, ahora: Long): Long {
    while (lecturas.isNotEmpty() && ahora - lecturas.first() >= VENTANA_LARGA_MS) lecturas.removeFirst()
    val ultima = lecturas.lastOrNull()
    var espera = if (ultima != null) ESPACIO_MS - (ahora - ultima) else 0L
    espera = maxOf(espera, esperaEnVentana(ahora, VENTANA_CORTA_MS, topeCorto(p)))
    espera = maxOf(espera, esperaEnVentana(ahora, VENTANA_LARGA_MS, topeLargo(p)))
    return espera
  }

  /** Si en los últimos [ventana] ms ya van [tope], cuánto falta para que la más vieja salga. */
  private fun esperaEnVentana(ahora: Long, ventana: Long, tope: Int): Long {
    val dentro = lecturas.filter { ahora - it < ventana }
    if (dentro.size < tope) return 0L
    return dentro[dentro.size - tope] + ventana - ahora
  }

  private fun topeCorto(p: Prioridad) =
    when (p) {
      Prioridad.ESCUCHAR -> 5
      Prioridad.BAJAR -> 4
      Prioridad.PREVIA -> 2
    }

  private fun topeLargo(p: Prioridad) =
    when (p) {
      Prioridad.ESCUCHAR -> 12
      Prioridad.BAJAR -> 9
      Prioridad.PREVIA -> 7
    }

  companion object {
    const val ESPACIO_MS = 1_500L
    const val VENTANA_CORTA_MS = 2 * 60_000L
    const val VENTANA_LARGA_MS = 10 * 60_000L

    /** 10, 30 y 60 minutos. */
    val PAUSAS_MS = listOf(10 * 60_000L, 30 * 60_000L, 60 * 60_000L)

    /** Si pasan 6 horas sin pausas, la siguiente vuelve a ser de 10 minutos. */
    const val OLVIDO_MS = 6 * 60 * 60_000L

    /** Se revisa cada segundo, para que cancelar no tarde. */
    private const val PASO_MS = 1_000L

    /** Para guardarlo con los ajustes: «hasta,pausas,última». */
    fun comoTexto(e: EstadoDeGuardia): String = "${e.pausaHasta},${e.pausas},${e.ultimaPausa}"

    fun deTexto(texto: String?): EstadoDeGuardia {
      val partes = texto?.split(',')?.map { it.trim().toLongOrNull() } ?: return EstadoDeGuardia()
      if (partes.size != 3 || partes.any { it == null || it < 0 }) return EstadoDeGuardia()
      return EstadoDeGuardia(partes[0]!!, partes[1]!!.toInt().coerceAtMost(PAUSAS_MS.size + 1), partes[2]!!)
    }
  }
}
