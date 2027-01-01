package io.github.camilo13.tonada.iphone.internet

import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.venceDireccion
import io.github.camilo13.tonada.youtube.EstadoDeGuardia
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.Prioridad
import io.github.camilo13.tonada.youtube.RitmoDeLecturas
import io.github.camilo13.tonada.youtube.Video
import io.github.camilo13.tonada.youtube.lecturaComoTexto
import io.github.camilo13.tonada.youtube.lecturaDeTexto
import kotlin.concurrent.Volatile
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okio.FileSystem
import okio.IOException
import okio.Path

/**
 * Lo que YouTube dijo de cada video, mientras sirve: unas 6 horas. Oír, guardar y dejar lista la que
 * sigue usan la misma lectura. Las nuevas esperan su turno ([RitmoDeLecturas]), y si YouTube pide
 * comprobar que no es un robot, empieza la pausa. Es `DireccionesDeAudio` y `Guardia` sin hilos.
 */
class Lecturas(
  private val disco: FileSystem,
  private val carpeta: Path,
  private val reloj: () -> Long = ::ahoraMs,
  /** Con cada pausa nueva, para guardarla y que siga aunque se cierre Tonada. */
  private val alPausar: (EstadoDeGuardia) -> Unit = {},
  private val ritmo: RitmoDeLecturas = RitmoDeLecturas(reloj),
  private val leer: suspend (String) -> Video,
) {
  private val candado = Mutex()

  /** Una por video a la vez: si oír y guardar piden la misma juntas, la segunda espera a la primera. */
  private val porVideo = List(16) { Mutex() }

  @Volatile private var pausa = EstadoDeGuardia()

  /** La pausa que quedó de la vez anterior. */
  suspend fun cargar(e: EstadoDeGuardia) = candado.withLock {
    ritmo.cargar(e)
    pausa = ritmo.estado
  }

  /** Hasta cuándo va la pausa, o null si no hay. */
  fun pausaHasta(): Long? = pausa.pausaHasta.takeIf { it > reloj() }

  /** De lo guardado o preguntándole a YouTube. Lanza NoSePudo y, con [Prioridad.PREVIA], SinTurno. [alEsperar]: toca esperar el turno. */
  suspend fun video(id: String, prioridad: Prioridad, alEsperar: () -> Unit = {}): Video =
    porVideo[id.hashCode().mod(porVideo.size)].withLock {
      guardado(id)?.let { return it }
      val marca = turno(prioridad, alEsperar)
      val v =
        try {
          leer(id)
        } catch (e: NoSePudo) {
          candado.withLock {
            when (e.motivo) {
              Motivo.ROBOT -> ritmo.pidioComprobar()?.let(alPausar)
              // Sin red el pedido casi siempre se queda en el iPhone: no gasta el turno.
              Motivo.SIN_INTERNET -> ritmo.devolver(marca)
              else -> Unit
            }
            pausa = ritmo.estado
          }
          throw e
        }
      guardar(v)
      v
    }

  private suspend fun turno(prioridad: Prioridad, alEsperar: () -> Unit): Long {
    var avisado = false
    while (true) {
      val t = candado.withLock { ritmo.pedir(prioridad) }
      if (t.espera == 0L) return t.marca
      if (!avisado) alEsperar()
      avisado = true
      delay(minOf(t.espera, RitmoDeLecturas.PASO_MS))
    }
  }

  /** La dirección ya no sirve: venció, o el iPhone cambió de red. La próxima vez se pide otra. */
  fun olvidar(id: String) {
    try {
      disco.delete(carpeta / id)
    } catch (_: IOException) {
      // No estaba.
    }
  }

  private fun guardado(id: String): Video? =
    try {
      lecturaDeTexto(id, disco.read(carpeta / id) { readUtf8() })?.takeIf { (_, vence) -> reloj() < vence }?.first
    } catch (_: IOException) {
      null
    }

  private fun guardar(v: Video) {
    try {
      disco.createDirectories(carpeta)
      disco.list(carpeta).sortedByDescending { disco.metadata(it).lastModifiedAtMillis ?: 0 }.drop(CUANTAS).forEach(disco::delete)
      disco.write(carpeta / v.id) { writeUtf8(lecturaComoTexto(v, venceDireccion(v.audio.url, reloj()))) }
    } catch (_: IOException) {
      // Sin espacio: se vuelve a preguntar cuando haga falta.
    }
  }

  private companion object {
    const val CUANTAS = 200
  }
}
