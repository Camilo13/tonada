package io.github.camilo13.tonada.avisos

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import io.github.camilo13.tonada.R
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.importar.Pregunta
import io.github.camilo13.tonada.reglas.DETALLE_VERSION_LISTA
import io.github.camilo13.tonada.reglas.detalleYaLaTienes
import io.github.camilo13.tonada.reglas.enlaceSeguro
import io.github.camilo13.tonada.reglas.textoVersionLista
import io.github.camilo13.tonada.reglas.textoVersionNueva
import io.github.camilo13.tonada.reglas.textoYaLaTienes
import io.github.camilo13.tonada.ui.MainActivity

/**
 * Las notificaciones que no son de la música ni del avance de una bajada: cómo terminó lo que
 * se bajaba de YouTube (solo si ya no se ve Tonada; si se ve, lo dice la app) y las versiones
 * nuevas. Sin el permiso de avisos no sale ninguna, y dentro de la app todo sigue igual.
 */
class Avisos(private val contexto: Context) {
  /** Si se ve Tonada (MainActivity entre onStart y onStop): lo de YouTube lo dice la app. */
  @Volatile var enPantalla = false

  /** La canción del último «Agregada a tu música»: solo esa suena con su «Escuchar». */
  @Volatile private var paraEscuchar: String? = null

  private val gestor = NotificationManagerCompat.from(contexto)

  fun crearCanales() {
    gestor.createNotificationChannelsCompat(
      listOf(
        NotificationChannelCompat.Builder(CANAL_YOUTUBE, NotificationManagerCompat.IMPORTANCE_DEFAULT)
          .setName("Canciones de YouTube")
          .setDescription("Cuando termina de bajar una, si ya la tenías o si no se pudo")
          .build(),
        NotificationChannelCompat.Builder(CANAL_VERSIONES, NotificationManagerCompat.IMPORTANCE_DEFAULT)
          .setName("Versiones nuevas")
          .setDescription("Cuando hay una versión nueva de Tonada para instalar")
          .build(),
      )
    )
  }

  /** Si Android las deja mostrar: el permiso (Android 13 o más nuevo) y que no estén apagadas. */
  fun permitidos(): Boolean = gestor.areNotificationsEnabled() && conPermiso()

  private fun conPermiso() =
    Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(contexto, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

  /** «Agregada a tu música: «X»», con «Escuchar» si se sabe cuál es. */
  fun agregada(texto: String, cancionId: String?) {
    if (enPantalla) return
    paraEscuchar = cancionId
    val n = base(CANAL_YOUTUBE, texto).setContentText("De YouTube")
    if (cancionId != null) {
      val escuchar =
        Intent(contexto, MainActivity::class.java)
          .setAction(ESCUCHAR)
          .putExtra(CANCION, cancionId)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      n.addAction(0, "Escuchar", PendingIntent.getActivity(contexto, PEDIDO_ESCUCHAR, escuchar, BANDERAS))
    }
    mostrar(ID_RESULTADO, n.build())
  }

  /** La canción del «Escuchar» de la notificación, si es la que se avisó (y no otra). */
  fun tomarParaEscuchar(cancionId: String?): Boolean {
    if (cancionId == null || cancionId != paraEscuchar) return false
    paraEscuchar = null
    return true
  }

  /** «Ya tienes «X»»: lo mismo de la tarjeta, con «No» y «Bajarla igual». */
  fun yaLaTienes(p: Pregunta) {
    if (enPantalla) return
    val c = p.cancion
    val detalle = detalleYaLaTienes(c.artista, c.carpeta, c.nombreArchivo, c.agregada)
    val n =
      base(CANAL_YOUTUBE, textoYaLaTienes(c.titulo))
        .setContentText(detalle)
        .setStyle(NotificationCompat.BigTextStyle().bigText(detalle))
        .addAction(0, "No", respuesta(NO_BAJAR, p.enlace))
        .addAction(0, "Bajarla igual", respuesta(BAJAR_IGUAL, p.enlace))
        .build()
    mostrar(ID_PREGUNTA, n)
  }

  /** Por qué no se pudo bajar (sin internet, video privado, YouTube cambió, sin espacio). */
  fun noSePudo(texto: String) {
    if (enPantalla) return
    val n =
      base(CANAL_YOUTUBE, "No se pudo bajar la canción")
        .setContentText(texto)
        .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
        .build()
    mostrar(ID_RESULTADO, n)
  }

  fun quitarPregunta() = gestor.cancel(ID_PREGUNTA)

  /** Al abrir Tonada: lo que digan esas notificaciones ya lo muestra la app. */
  fun quitarDeYouTube() {
    gestor.cancel(ID_RESULTADO)
    gestor.cancel(ID_PREGUNTA)
  }

  /** La versión nueva ya se bajó y se revisó: un toque abre el instalador de Android. */
  fun versionLista(version: String, instalar: Intent) {
    val alTocar = PendingIntent.getActivity(contexto, PEDIDO_INSTALAR, instalar, BANDERAS)
    val n =
      base(CANAL_VERSIONES, textoVersionLista(version))
        .setContentText(DETALLE_VERSION_LISTA)
        .setStyle(NotificationCompat.BigTextStyle().bigText(DETALLE_VERSION_LISTA))
        .setContentIntent(alTocar)
        .addAction(0, "Instalar", alTocar)
        .build()
    mostrar(ID_VERSION, n)
  }

  /** Hay una nueva pero no se pudo bajar sola: el toque abre su página de GitHub. */
  fun versionNueva(version: String, enlace: String) {
    if (!enlaceSeguro(enlace)) return
    val abrir = Intent(Intent.ACTION_VIEW, enlace.toUri()).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val n =
      base(CANAL_VERSIONES, textoVersionNueva(version))
        .setContentText("Toca para bajarla de GitHub")
        .setContentIntent(PendingIntent.getActivity(contexto, PEDIDO_VERSION, abrir, BANDERAS))
        .build()
    mostrar(ID_VERSION, n)
  }

  private fun base(canal: String, titulo: String): NotificationCompat.Builder {
    val abrir = Intent(contexto, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    return NotificationCompat.Builder(contexto, canal)
      .setSmallIcon(R.drawable.aviso)
      .setColor(contexto.contenedor.acento.claro.toInt())
      .setContentTitle(titulo)
      .setAutoCancel(true)
      .setContentIntent(PendingIntent.getActivity(contexto, PEDIDO_ABRIR, abrir, BANDERAS))
  }

  private fun respuesta(accion: String, enlace: String): PendingIntent {
    val intent = Intent(contexto, RespuestaDeAviso::class.java).setAction(accion).putExtra(ENLACE, enlace)
    return PendingIntent.getBroadcast(contexto, if (accion == BAJAR_IGUAL) PEDIDO_BAJAR else PEDIDO_NO, intent, BANDERAS)
  }

  private fun mostrar(id: Int, n: Notification) {
    if (!conPermiso()) return
    try {
      gestor.notify(id, n)
    } catch (e: SecurityException) {
      Log.w(TAG, "Sin permiso para avisar")
    }
  }

  companion object {
    private const val TAG = "TonadaAvisos"
    private const val CANAL_YOUTUBE = "youtube"
    private const val CANAL_VERSIONES = "versiones"
    // La 7 es la del avance (youtube/ServicioDeBajada.kt).
    private const val ID_RESULTADO = 21
    private const val ID_PREGUNTA = 22
    private const val ID_VERSION = 23
    private const val PEDIDO_ABRIR = 30
    private const val PEDIDO_ESCUCHAR = 31
    private const val PEDIDO_BAJAR = 32
    private const val PEDIDO_NO = 33
    private const val PEDIDO_INSTALAR = 34
    private const val PEDIDO_VERSION = 35
    private const val BANDERAS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    const val ESCUCHAR = "io.github.camilo13.tonada.ESCUCHAR"
    const val CANCION = "cancion"
    const val BAJAR_IGUAL = "io.github.camilo13.tonada.BAJAR_IGUAL"
    const val NO_BAJAR = "io.github.camilo13.tonada.NO_BAJAR"
    const val ENLACE = "enlace"
  }
}
