package io.github.camilo13.tonada.cuenta

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import io.github.camilo13.tonada.contenedor
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * La cuenta al día aunque no se abra Tonada: Android la despierta un momento cada seis horas, y
 * otra vez poco después de salir de ella, por si quedó algo a medias. Solo con Wi-Fi, a menos que
 * se elija usar datos. Si Android lo corta, la próxima sigue desde donde iba.
 */
class AlDia : JobService() {
  private var trabajo: Job? = null

  override fun onStartJob(params: JobParameters): Boolean {
    trabajo =
      contenedor.alcance.launch {
        val cuenta = contenedor.cuenta
        val listo = cuenta.sincronizar()
        jobFinished(params, !listo && cuenta.estado.value.aviso?.motivo?.seRepiteSolo == true)
      }
    return true
  }

  override fun onStopJob(params: JobParameters): Boolean {
    trabajo?.cancel()
    return true
  }

  companion object {
    private const val TAG = "TonadaCuenta"
    private const val CADA_TANTO = 51
    private const val AL_SALIR = 52

    /** Al dejar de ver Tonada. Si no hay cuenta, quita lo programado. */
    suspend fun programar(contexto: Context) {
      val js = contexto.getSystemService(JobScheduler::class.java) ?: return
      if (contexto.contenedor.cuenta.estado.value.fase != Fase.ADENTRO) {
        js.cancel(CADA_TANTO)
        js.cancel(AL_SALIR)
        return
      }
      val conDatos = contexto.contenedor.preferencias.reglasDeCuenta.first().conDatos
      fun trabajo(id: Int) =
        JobInfo.Builder(id, ComponentName(contexto, AlDia::class.java))
          .setRequiredNetworkType(if (conDatos) JobInfo.NETWORK_TYPE_ANY else JobInfo.NETWORK_TYPE_UNMETERED)
          .setRequiresBatteryNotLow(true)
          .setPersisted(true)
      runCatching {
          js.schedule(trabajo(CADA_TANTO).setPeriodic(TimeUnit.HOURS.toMillis(6)).build())
          js.schedule(trabajo(AL_SALIR).setMinimumLatency(TimeUnit.MINUTES.toMillis(1)).build())
        }
        .onFailure { Log.w(TAG, "No se pudo programar: ${it.javaClass.simpleName}") }
    }
  }
}
