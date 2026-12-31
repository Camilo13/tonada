package io.github.camilo13.tonada.cuenta

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.camilo13.tonada.R
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Mientras la persona entra a su cuenta en el navegador, Tonada queda detrás esperando la
 * respuesta. Android congela a los pocos segundos las apps que no se ven: con esta notificación, en
 * casi todos los celulares, no. Es el respaldo de [PuertaDeAndroid], para cuando el navegador la tapa
 * del todo. Se apaga sola apenas entra o se arrepiente.
 */
class ServicioDeEntrada : Service() {
  private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var esperando: Job? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val abrir = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
    val aviso =
      NotificationCompat.Builder(this, CANAL)
        .setSmallIcon(R.drawable.aviso)
        .setColor(contenedor.acento.claro.toInt())
        .setContentTitle("Esperando a que entres a tu cuenta")
        .setContentText("Termina en el navegador y vuelve a Tonada")
        .setOngoing(true)
        .setSilent(true)
        .setContentIntent(abrir)
        .build()
    try {
      val tipo = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
      ServiceCompat.startForeground(this, ID, aviso, tipo)
    } catch (e: RuntimeException) {
      // Sin esto igual se puede entrar: la respuesta espera a que la persona vuelva a Tonada.
      Log.w(TAG, "Sin primer plano: ${e.javaClass.simpleName}")
      stopSelf()
      return START_NOT_STICKY
    }
    if (esperando == null) {
      esperando =
        alcance.launch {
          contenedor.cuenta.estado.first { it.fase != Fase.ENTRANDO }
          terminar()
        }
    }
    return START_NOT_STICKY
  }

  override fun onTimeout(startId: Int, fgsType: Int) = terminar()

  override fun onDestroy() {
    alcance.cancel()
    super.onDestroy()
  }

  private fun terminar() {
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  companion object {
    private const val TAG = "TonadaCuenta"
    private const val CANAL = "cuenta"
    private const val ID = 8

    fun empezar(contexto: Context) {
      NotificationManagerCompat.from(contexto)
        .createNotificationChannel(
          NotificationChannelCompat.Builder(CANAL, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName("Tu cuenta")
            .setDescription("Mientras entras a tu cuenta en el navegador")
            .setShowBadge(false)
            .build()
        )
      try {
        ContextCompat.startForegroundService(contexto, Intent(contexto, ServicioDeEntrada::class.java))
      } catch (e: RuntimeException) {
        Log.w(TAG, "No se pudo empezar el servicio: ${e.javaClass.simpleName}")
      }
    }
  }
}
