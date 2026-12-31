package io.github.camilo13.tonada.inicio

import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * «Para ti» en el Inicio: lo de la última vez se muestra al abrir, sin esperar a internet. Se
 * renueva por detrás con Wi-Fi cada 12 horas, o cuando lo piden (en el celular, bajando el dedo). Si falla, se queda lo
 * que había y no se vuelve a probar solo hasta dentro de un rato.
 */
class InicioEnLinea(
  private val archivo: File,
  private val recomendador: Recomendador,
  private val alcance: CoroutineScope,
  /** Si YouTube pidió una pausa (la guardia): entonces no se le pide nada. */
  private val enPausa: () -> Boolean,
  private val reloj: () -> Long = System::currentTimeMillis,
) {
  private val ahora = MutableStateFlow<ParaTi?>(null)
  val paraTi: StateFlow<ParaTi?> = ahora

  private val renovandoAhora = MutableStateFlow(false)
  val renovando: StateFlow<Boolean> = renovandoAhora

  private val cargado = CompletableDeferred<Unit>()
  private var trabajo: Job? = null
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
    synchronized(this) {
      if (trabajo?.isActive == true) return
      if (enPausa()) {
        alTerminar(Motivo.ROBOT)
        return
      }
      trabajo =
        alcance.launch(Dispatchers.IO) {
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
          } catch (e: RuntimeException) {
            // NewPipe puede romperse de formas raras cuando YouTube cambia: el Inicio sigue con lo de antes.
            fallo = reloj()
            alTerminar(Motivo.CAMBIO)
          } finally {
            renovandoAhora.value = false
          }
        }
    }
  }

  private fun leer(): ParaTi? =
    try {
      archivo.takeIf { it.isFile }?.readText()?.let(::paraTiDeJson)
    } catch (_: IOException) {
      null
    }

  private fun escribir(p: ParaTi) {
    try {
      archivo.parentFile?.mkdirs()
      val temporal = File(archivo.path + ".tmp")
      temporal.writeText(p.comoJson())
      // renameTo no reemplaza en Windows: con él, allá solo se guardaría la primera vez.
      Files.move(temporal.toPath(), archivo.toPath(), StandardCopyOption.REPLACE_EXISTING)
    } catch (_: IOException) {
      // Sin guardarlo, igual se ve mientras la app está abierta.
    }
  }

  private companion object {
    const val ESPERA_TRAS_FALLA_MS = 30 * 60 * 1000L
  }
}
