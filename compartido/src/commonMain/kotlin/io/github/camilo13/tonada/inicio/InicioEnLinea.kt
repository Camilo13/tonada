package io.github.camilo13.tonada.inicio

import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import kotlin.concurrent.Volatile
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import okio.FileSystem
import okio.IOException
import okio.Path

/**
 * «Para ti» en el Inicio: lo de la última vez se muestra al abrir, sin esperar a internet. Se
 * renueva por detrás con Wi-Fi cada 12 horas, o cuando lo piden (en el celular, bajando el dedo). Si falla, se queda lo
 * que había y no se vuelve a probar solo hasta dentro de un rato.
 */
class InicioEnLinea(
  private val disco: FileSystem,
  private val archivo: Path,
  private val recomendador: Recomendador,
  private val alcance: CoroutineScope,
  /** Si YouTube pidió una pausa (la guardia): entonces no se le pide nada. */
  private val enPausa: () -> Boolean,
  private val reloj: () -> Long = ::ahoraMs,
) {
  private val ahora = MutableStateFlow<ParaTi?>(null)
  val paraTi: StateFlow<ParaTi?> = ahora

  private val renovandoAhora = MutableStateFlow(false)
  val renovando: StateFlow<Boolean> = renovandoAhora

  private val cargado = CompletableDeferred<Unit>()

  /** Una renovación a la vez. */
  private val turno = Mutex()
  @Volatile private var fallo = 0L

  init {
    alcance.launch(Dispatchers.IO) {
      ahora.value = leer()
      cargado.complete(Unit)
    }
  }

  /** Al ver el Inicio: si toca (con Wi-Fi, cada 12 horas), se renueva por detrás. */
  fun siToca(conWifi: Boolean, tuyas: () -> Tuyas) {
    alcance.launch {
      cargado.await()
      val t = reloj()
      if (t - fallo in 0 until ESPERA_TRAS_FALLA_MS) return@launch
      if (debeRenovar(ahora.value?.cuando, t, conWifi)) renovar(tuyas())
    }
  }

  /** Renueva ya. [alTerminar] recibe por qué no se pudo, o null si salió bien. */
  fun renovar(tuyas: Tuyas, alTerminar: (Motivo?) -> Unit = {}) {
    if (enPausa()) return alTerminar(Motivo.ROBOT)
    if (!turno.tryLock()) return
    alcance
      .launch(Dispatchers.IO) {
        renovandoAhora.value = true
        try {
          val nuevo = recomendador.traer(tuyas)
          // Con música en el celular, no traer nada es que algo falló: mejor lo de antes.
          if (nuevo.vacio && tuyas.canciones.isNotEmpty() && ahora.value?.vacio == false) throw NoSePudo(Motivo.CAMBIO)
          ahora.value = nuevo
          escribir(nuevo)
          fallo = 0
          alTerminar(null)
        } catch (e: NoSePudo) {
          fallo = reloj()
          alTerminar(e.motivo)
        } catch (e: CancellationException) {
          throw e
        } catch (_: RuntimeException) {
          // NewPipe puede romperse de formas raras cuando YouTube cambia: el Inicio sigue con lo de antes.
          fallo = reloj()
          alTerminar(Motivo.CAMBIO)
        } finally {
          renovandoAhora.value = false
        }
      }
      // Aunque la cancelen antes de empezar.
      .invokeOnCompletion { turno.unlock() }
  }

  private fun leer(): ParaTi? =
    try {
      disco.read(archivo) { readUtf8() }.let(::paraTiDeJson)
    } catch (_: IOException) {
      // La primera vez no está.
      null
    }

  private fun escribir(p: ParaTi) {
    try {
      val carpeta = archivo.parent!!
      disco.createDirectories(carpeta)
      // Al lado y de una vez: si se corta a la mitad, queda lo de antes.
      val temporal = carpeta / "${archivo.name}.tmp"
      disco.write(temporal) { writeUtf8(p.comoJson()) }
      disco.atomicMove(temporal, archivo)
    } catch (_: IOException) {
      // Sin guardarlo, igual se ve mientras la app está abierta.
    }
  }

  private companion object {
    const val ESPERA_TRAS_FALLA_MS = 30 * 60 * 1000L
  }
}
