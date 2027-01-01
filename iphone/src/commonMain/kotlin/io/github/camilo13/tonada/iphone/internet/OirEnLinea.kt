package io.github.camilo13.tonada.iphone.internet

import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.reglas.TEXTO_SOLO_CON_WIFI
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.Prioridad
import io.github.camilo13.tonada.youtube.SinTurno
import kotlinx.coroutines.delay

/** Un audio de internet abierto. En el iPhone es un AVPlayer; en las pruebas, uno de mentira. */
interface Pieza {
  val posicionMs: Long
  val como: ComoVa

  /** Ya no se usa. */
  fun soltar()
}

enum class ComoVa {
  /** Debería sonar, pero no ha llegado lo que sigue. */
  ESPERANDO,
  SONANDO,
  EN_PAUSA,
  TERMINO,
  FALLO,
}

/** Por qué se paró. [texto]: qué decir, si no es lo de siempre para ese motivo. */
data class SeParo(val motivo: Motivo, val texto: String? = null)

/**
 * Oír una canción de YouTube en el iPhone. El audio lo trae y lo suena lo de Apple; aquí va lo que se
 * decide: con qué dirección se abre, cuándo vale la pena pedir otra y cuándo se deja.
 */
class OirEnLinea(
  private val lecturas: Lecturas,
  private val red: () -> Red,
  /** El ajuste de «Escuchar en línea con datos móviles». */
  private val permitidoConDatos: suspend () -> Boolean = { true },
) {
  /**
   * Oye [video] hasta que termina, y entonces devuelve null; si no, por qué se paró. [abrir] lo pone
   * desde esa parte. Se corta cancelando, y quien la corta suelta la pieza.
   */
  suspend fun oir(video: String, desdeMs: Long, abrir: (direccion: String, desdeMs: Long) -> Pieza): SeParo? {
    var desde = desdeMs
    var seguidas = 0
    while (true) {
      if (!puede()) return SOLO_CON_WIFI
      try {
        val p = abrir(lecturas.video(video, Prioridad.ESCUCHAR).audio.url, desde)
        when (val falla = vigilar(p) { seguidas = 0 }) {
          null -> return null
          Falla.NO_LLEGA -> {
            desde = p.posicionMs
            p.soltar()
            return SeParo(if (red() == Red.NINGUNA) Motivo.SIN_INTERNET else Motivo.LENTA)
          }
          Falla.CON_DATOS -> {
            p.soltar()
            return SOLO_CON_WIFI
          }
          Falla.NO_ABRE -> {
            desde = p.posicionMs
            p.soltar()
            if (!hayOVuelve(red)) return SeParo(Motivo.SIN_INTERNET)
            // La dirección pudo vencer, o ser de otra red. Con una nueva tampoco: esta no sale.
            if (++seguidas > INTENTOS) return SeParo(Motivo.NO_SE_PUEDE)
            lecturas.olvidar(video)
          }
        }
      } catch (e: NoSePudo) {
        if (e.motivo != Motivo.SIN_INTERNET) return SeParo(e.motivo)
        if (!hayOVuelve(red)) return SeParo(Motivo.SIN_INTERNET)
        if (++seguidas > INTENTOS) return SeParo(Motivo.LENTA)
      }
    }
  }

  /** Si salió del Wi-Fi a los datos con el ajuste apagado, no se gasta ni a mitad de canción. */
  private suspend fun puede() = red() != Red.COBRA || permitidoConDatos()

  private enum class Falla { NO_ABRE, NO_LLEGA, CON_DATOS }

  /** Mira cómo va hasta que termina (null) o deja de servir. */
  private suspend fun vigilar(p: Pieza, alSonar: () -> Unit): Falla? {
    var sinLlegar = 0L
    while (true) {
      val como = p.como
      if (como != ComoVa.TERMINO && como != ComoVa.EN_PAUSA && !puede()) return Falla.CON_DATOS
      when (como) {
        ComoVa.TERMINO -> return null
        ComoVa.FALLO -> return Falla.NO_ABRE
        ComoVa.SONANDO -> {
          alSonar()
          sinLlegar = 0
        }
        // En pausa no se espera nada.
        ComoVa.EN_PAUSA -> sinLlegar = 0
        ComoVa.ESPERANDO -> {
          sinLlegar += MIRAR_CADA_MS
          if (sinLlegar >= if (red() == Red.NINGUNA) ESPERA_RED_MS else SIN_AVANZAR_MS) return Falla.NO_LLEGA
        }
      }
      delay(MIRAR_CADA_MS)
    }
  }

  /** Pregunta desde ya por la que sigue, para que empiece sin esperar. Si no se puede, no pasa nada. */
  suspend fun preparar(video: String) {
    try {
      lecturas.video(video, Prioridad.PREVIA)
    } catch (_: NoSePudo) {
      // Se pedirá cuando le toque.
    } catch (_: SinTurno) {
      // No hay lugar: el que hay es para lo que pida la persona.
    }
  }

  private companion object {
    val SOLO_CON_WIFI = SeParo(Motivo.SIN_INTERNET, TEXTO_SOLO_CON_WIFI)
    const val INTENTOS = 2
    const val MIRAR_CADA_MS = 250L
  }
}
