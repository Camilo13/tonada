package io.github.camilo13.tonada.importar

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.BadParcelableException
import android.util.Log
import androidx.core.content.IntentCompat
import io.github.camilo13.tonada.reglas.direccionAceptable

/**
 * Lo que llegó de otra app, ya revisado: los archivos y si era «Abrir con» (suena enseguida), o
 * el [texto] que mandó la app de YouTube con el enlace del video. Con [forzar] se baja aunque
 * ya la tengan (tocaron «Bajarla igual»). [desdeBuscar]: lo pidieron con ⬇ en Buscar, así que va
 * en la fila de bajadas y la pantalla se queda donde está.
 */
data class Pedido(val uris: List<Uri>, val abrir: Boolean, val texto: String? = null, val forzar: Boolean = false, val desdeBuscar: Boolean = false)

/** Más que esto de una vez no se guarda: nadie comparte 50 canciones a mano. */
const val MAXIMO_POR_VEZ = 50

/** Un enlace con su título cabe de sobra; lo demás no se lee. */
private const val MAXIMO_TEXTO = 2_000

private const val TAG = "TonadaEntrada"

/**
 * Lee lo que trae la ventana cuando la abren desde Compartir (SEND, SEND_MULTIPLE) o desde
 * Abrir con (VIEW). Da null si no es nada de eso, por ejemplo al tocar el ícono.
 *
 * Todo lo que trae viene de otra app, así que no se le cree: solo se aceptan direcciones
 * content:// que no sean de Tonada, y cualquier extra raro se ignora sin cerrar la app.
 */
fun pedidoDe(contexto: Context, intent: Intent): Pedido? {
  // «Volver a Tonada», de la página donde se entra a la cuenta: solo trae la app al frente.
  if (intent.data?.scheme == contexto.packageName) return null
  val abrir =
    when (intent.action) {
      Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> false
      Intent.ACTION_VIEW -> true
      else -> return null
    }
  // Compartir un enlace (la app de YouTube manda texto): lo que diga se revisa después.
  if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
    val texto =
      try {
        intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
      } catch (e: RuntimeException) {
        Log.w(TAG, "El texto compartido no se pudo leer")
        null
      }
    return Pedido(emptyList(), abrir = false, texto = texto.orEmpty().take(MAXIMO_TEXTO))
  }
  val llegaron =
    try {
      val principales =
        when (intent.action) {
          Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
          Intent.ACTION_SEND_MULTIPLE ->
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty().filterNotNull()
          else -> listOfNotNull(intent.data)
        }
      // Android copia los archivos también al ClipData; algunas apps los mandan solo ahí.
      val clip = intent.clipData
      val delClip = if (clip == null) emptyList() else (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
      principales + delClip
    } catch (e: BadParcelableException) {
      Log.w(TAG, "Lo compartido traía datos que no se pueden leer")
      emptyList()
    } catch (e: RuntimeException) {
      Log.w(TAG, "Lo compartido no se pudo leer", e)
      emptyList()
    }
  val buenas = llegaron.distinct().filter { aceptable(contexto, it) }.take(MAXIMO_POR_VEZ)
  if (buenas.size < llegaron.distinct().size) Log.w(TAG, "Se descartaron direcciones que no son de otra app")
  return Pedido(buenas, abrir)
}

private fun aceptable(contexto: Context, uri: Uri): Boolean =
  direccionAceptable(uri.scheme, uri.authority) { autoridad ->
    // Un proveedor de Tonada (aunque sea de una librería) nunca es fuente de lo compartido.
    val proveedor =
      try {
        contexto.packageManager.resolveContentProvider(autoridad, 0)
      } catch (e: RuntimeException) {
        null
      }
    proveedor?.packageName == contexto.packageName || autoridad.startsWith(contexto.packageName)
  }
