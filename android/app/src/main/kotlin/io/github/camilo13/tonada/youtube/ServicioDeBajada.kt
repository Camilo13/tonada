package io.github.camilo13.tonada.youtube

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
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.importar.Bajada
import io.github.camilo13.tonada.reglas.textoBajando
import io.github.camilo13.tonada.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch

/**
 * Mientras baja una canción de YouTube, Tonada queda «en primer plano» con una notificación:
 * así Android (y HiOS) no la cierra si la persona se va a otra app. Se apaga sola al terminar.
 * Lo que se baja lo hace el importador; esto solo lo muestra y lo deja cancelar.
 */
class ServicioDeBajada : Service() {
  private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var mirando: Job? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val importador = contenedor.importador
    if (intent?.action == CANCELAR) {
      importador.cancelarBajada()
      return START_NOT_STICKY
    }
    val ahora = importador.bajada.value
    if (!mostrar(ahora ?: Bajada("Bajando de YouTube…", null))) return START_NOT_STICKY
    if (mirando == null) {
      mirando =
        alcance.launch {
          // Una vez por segundo basta para la notificación. Entre una canción de la fila y la
          // siguiente no hay bajada por un instante: el servicio sigue, para que Android no lo corte.
          combine(importador.bajada, importador.fila) { b, fila -> b ?: if (fila.isEmpty()) null else Bajada(textoBajando(null, null), null) }
            .sample(1_000)
            .collect { b -> if (b == null) terminar() else mostrar(b) }
        }
    }
    if (ahora == null) terminar()
    return START_NOT_STICKY
  }

  /** Android 15 corta estos servicios a las 6 horas del día: se cancela lo que iba. */
  override fun onTimeout(startId: Int, fgsType: Int) {
    contenedor.importador.cancelarBajada()
    terminar()
  }

  override fun onDestroy() {
    alcance.cancel()
    super.onDestroy()
  }

  private fun terminar() {
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  /** Pone o cambia la notificación. Da false si Android no dejó (la app ya no estaba al frente). */
  private fun mostrar(b: Bajada): Boolean {
    val abrir =
      PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
    val cancelar =
      PendingIntent.getService(this, 1, Intent(this, ServicioDeBajada::class.java).setAction(CANCELAR), PendingIntent.FLAG_IMMUTABLE)
    val aviso =
      NotificationCompat.Builder(this, CANAL)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setColor(contenedor.acento.claro.toInt())
        .setContentTitle(b.texto)
        .setContentText(b.nota ?: "Sigue aunque salgas de Tonada")
        .setProgress(100, ((b.fraccion ?: 0f) * 100).toInt(), b.fraccion == null)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setContentIntent(abrir)
        .addAction(0, "Cancelar", cancelar)
        .build()
    return try {
      // Antes de Android 10 no había tipos: se manda 0.
      val tipo = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
      ServiceCompat.startForeground(this, ID, aviso, tipo)
      true
    } catch (e: RuntimeException) {
      // Desde el fondo Android no deja: la canción se baja igual mientras la app siga viva.
      Log.w(TAG, "Sin primer plano: ${e.javaClass.simpleName}")
      stopSelf()
      false
    }
  }

  companion object {
    private const val TAG = "TonadaBajada"
    private const val CANAL = "bajadas"
    private const val ID = 7
    private const val CANCELAR = "io.github.camilo13.tonada.CANCELAR_BAJADA"

    /** Lo llama el importador al empezar. Si Android no deja, se sigue sin notificación. */
    fun empezar(contexto: Context) {
      NotificationManagerCompat.from(contexto)
        .createNotificationChannel(
          NotificationChannelCompat.Builder(CANAL, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName("Bajando de YouTube")
            .setDescription("El avance y «Cancelar» mientras baja una canción")
            .setShowBadge(false)
            .build()
        )
      try {
        ContextCompat.startForegroundService(contexto, Intent(contexto, ServicioDeBajada::class.java))
      } catch (e: RuntimeException) {
        Log.w(TAG, "No se pudo empezar el servicio: ${e.javaClass.simpleName}")
      }
    }
  }
}
