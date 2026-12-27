package io.github.camilo13.tonada.actualizar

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
import kotlinx.coroutines.launch

/**
 * Una vez al día, con internet, Android despierta a Tonada un momento para ver si hay versión
 * nueva (Actualizador.deFondo) y borrar del todo lo que ya cumplió la semana en la papelera.
 * Lo programa la app al abrirse y sigue después de reiniciar.
 * Si hay una y no hay Wi-Fi, se programa otra vuelta para cuando lo haya.
 */
class RevisorDiario : JobService() {
  private var trabajo: Job? = null

  override fun onStartJob(params: JobParameters): Boolean {
    trabajo =
      contenedor.alcance.launch {
        try {
          // De paso, lo de la papelera que ya cumplió la semana, aunque no abran Tonada.
          contenedor.papelera.purgar()
          contenedor.actualizador.deFondo()
        } catch (e: Exception) {
          Log.w(TAG, "No se pudo revisar la versión: ${e.javaClass.simpleName}")
        } finally {
          jobFinished(params, false)
        }
      }
    return true
  }

  /** Android lo para (se fue el internet, poca batería): que lo repita después. */
  override fun onStopJob(params: JobParameters): Boolean {
    trabajo?.cancel()
    return true
  }

  companion object {
    private const val TAG = "TonadaVersiones"
    private const val DIARIO = 41
    private const val CON_WIFI = 42

    /** La revisión de cada día. Si ya estaba programada no se toca (no se corre el reloj). */
    fun programar(contexto: Context) {
      val js = contexto.getSystemService(JobScheduler::class.java) ?: return
      if (js.getPendingJob(DIARIO) != null) return
      val trabajo =
        JobInfo.Builder(DIARIO, ComponentName(contexto, RevisorDiario::class.java))
          .setPeriodic(TimeUnit.DAYS.toMillis(1), TimeUnit.HOURS.toMillis(6))
          .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
          .setPersisted(true)
          .build()
      runCatching { js.schedule(trabajo) }.onFailure { Log.w(TAG, "No se pudo programar: ${it.javaClass.simpleName}") }
    }

    /**
     * Otra vuelta en cuanto haya Wi-Fi, para bajarla sin gastar datos. Si se cortó a la mitad,
     * con [esperaMs]: que no lo intente una y otra vez seguido con GitHub caído.
     */
    fun conWifi(contexto: Context, esperaMs: Long = 0) {
      val js = contexto.getSystemService(JobScheduler::class.java) ?: return
      val trabajo =
        JobInfo.Builder(CON_WIFI, ComponentName(contexto, RevisorDiario::class.java))
          .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
          .setMinimumLatency(esperaMs)
          .setPersisted(true)
          .build()
      runCatching { js.schedule(trabajo) }.onFailure { Log.w(TAG, "No se pudo programar: ${it.javaClass.simpleName}") }
    }
  }
}
