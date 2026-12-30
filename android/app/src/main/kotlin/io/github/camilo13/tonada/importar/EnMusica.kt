package io.github.camilo13.tonada.importar

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import io.github.camilo13.tonada.datos.CARPETA_TONADA
import io.github.camilo13.tonada.reglas.Formato
import io.github.camilo13.tonada.reglas.nombreLibre
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Lo que se deja libre para que el celular no se quede sin espacio por una canción. */
private const val RESERVA = 50L * 1024 * 1024

/** Si caben [bytes] en el celular y todavía queda la reserva. */
fun hayEspacioPara(bytes: Long): Boolean {
  val libre =
    try {
      StatFs(Environment.getDataDirectory().path).availableBytes
    } catch (e: IllegalArgumentException) {
      return true
    }
  return libre > bytes + RESERVA
}

/**
 * Guarda un audio en Música/Tonada y da su número de MediaStore. Lo usan lo compartido, lo de
 * YouTube y la papelera, al recuperar una canción.
 */
suspend fun guardarEnMusica(contexto: Context, nombre: String, mime: String, llenar: (ParcelFileDescriptor) -> Unit): Long =
  if (Build.VERSION.SDK_INT >= 29) escribirEnMediaStore(contexto, nombre, mime, llenar) else escribirEnCarpeta(contexto, nombre, mime, llenar)

/** Cómo quedó un archivo en MediaStore: el nombre (Android le pone « (1)» si ya había otro) y cuánto pesa. */
fun nombreYTamano(contexto: Context, uri: Uri): Pair<String, Long>? =
  try {
    contexto.contentResolver.query(uri, arrayOf(MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.SIZE), null, null, null)?.use { c ->
      if (c.moveToFirst() && !c.isNull(0)) c.getString(0) to c.getLong(1) else null
    }
  } catch (e: RuntimeException) {
    null
  }

/** El tipo de un audio según la extensión de su nombre. */
fun tipoDeAudio(nombreArchivo: String): String {
  val extension = nombreArchivo.substringAfterLast('.', "").lowercase(Locale.ROOT)
  return Formato.entries.firstOrNull { it.extension == extension }?.mime ?: "audio/mpeg"
}

/** Android 10 en adelante: Tonada puede poner sus archivos en Música sin pedir permiso. */
@RequiresApi(29)
private fun escribirEnMediaStore(contexto: Context, nombre: String, mime: String, llenar: (ParcelFileDescriptor) -> Unit): Long {
  val resolver = contexto.contentResolver
  val valores =
    ContentValues().apply {
      put(MediaStore.Audio.Media.DISPLAY_NAME, nombre)
      put(MediaStore.Audio.Media.MIME_TYPE, mime)
      put(MediaStore.Audio.Media.RELATIVE_PATH, "$CARPETA_TONADA/")
      // Mientras se copia nadie lo ve: ni Tonada ni otras apps lo encuentran a medias.
      put(MediaStore.Audio.Media.IS_PENDING, 1)
    }
  val coleccion = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
  val destino = resolver.insert(coleccion, valores) ?: throw IOException("Android no dio dónde guardar")
  try {
    val pfd = resolver.openFileDescriptor(destino, "rw") ?: throw IOException("No se pudo abrir el archivo nuevo")
    pfd.use(llenar)
    resolver.update(destino, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
    return ContentUris.parseId(destino)
  } catch (e: Throwable) {
    try {
      resolver.delete(destino, null, null)
    } catch (borrar: RuntimeException) {
      e.addSuppressed(borrar)
    }
    throw e
  }
}

/** Android 8 y 9: se escribe en la carpeta Música y se le avisa a Android para que lo vea. */
@Suppress("DEPRECATION")
private suspend fun escribirEnCarpeta(contexto: Context, nombre: String, mime: String, llenar: (ParcelFileDescriptor) -> Unit): Long {
  val musica = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
  val carpeta = File(musica, CARPETA_TONADA.substringAfter('/'))
  if (!carpeta.isDirectory && !carpeta.mkdirs()) throw IOException("No se pudo crear la carpeta")
  val archivo = File(carpeta, nombreLibre(nombre) { File(carpeta, it).exists() })
  try {
    ParcelFileDescriptor.open(
        archivo,
        ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE,
      )
      .use(llenar)
  } catch (e: Throwable) {
    archivo.delete()
    throw e
  }
  val uri =
    suspendCancellableCoroutine<Uri?> { c ->
      MediaScannerConnection.scanFile(contexto, arrayOf(archivo.path), arrayOf(mime)) { _, u -> c.resume(u) }
    }
  return uri?.let(ContentUris::parseId) ?: throw IOException("Android no encontró el archivo guardado")
}
