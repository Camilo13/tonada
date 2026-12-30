package io.github.camilo13.tonada.datos

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

private val COLECCION: Uri
  get() = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

/** El permiso para ver la música del celular: «Música y audio» desde Android 13. */
val PERMISO_MUSICA: String =
  if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

fun puedeLeerMusica(c: Context): Boolean =
  ContextCompat.checkSelfPermission(c, PERMISO_MUSICA) == PackageManager.PERMISSION_GRANTED

/** La música del celular: lo que Android ya tiene indexado (WhatsApp, Bluetooth, Snaptube, Descargas, la SD). */
class MusicaDelCelular(private val contexto: Context) : MusicaDelAparato {
  override suspend fun leer(): List<Archivo>? =
    withContext(Dispatchers.IO) {
      try {
        leerMediaStore(contexto)
      } catch (e: SecurityException) {
        Log.w("Biblioteca", "Sin permiso para leer la música", e)
        null
      }
    }

  override fun cambios(): Flow<Unit> = callbackFlow {
    val observador =
      object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) {
          trySend(Unit)
        }
      }
    contexto.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observador)
    awaitClose { contexto.contentResolver.unregisterContentObserver(observador) }
  }
}

/** La dirección del archivo para que suene. */
fun uriDe(numero: Long): Uri = ContentUris.withAppendedId(COLECCION, numero)

/**
 * Lee lo que Android ya tiene indexado: lo que marca como música y dura 30 s o más. En el TECNO
 * deja por fuera tonos de llamada, grabaciones de voz y respaldos de otras apps sin duración.
 * Lo que está en Música/Tonada entra siempre: es lo que la persona compartió con Tonada, aunque
 * sea una nota de voz de 10 segundos.
 */
private fun leerMediaStore(contexto: Context): List<Archivo> {
  val nueva = Build.VERSION.SDK_INT >= 29
  val columnas =
    listOfNotNull(
      MediaStore.Audio.Media._ID,
      MediaStore.Audio.Media.TITLE,
      MediaStore.Audio.Media.ARTIST,
      MediaStore.Audio.Media.ALBUM,
      MediaStore.Audio.Media.ALBUM_ID,
      MediaStore.Audio.Media.DURATION,
      MediaStore.Audio.Media.DISPLAY_NAME,
      MediaStore.Audio.Media.SIZE,
      MediaStore.Audio.Media.TRACK,
      MediaStore.Audio.Media.DATE_ADDED,
      if (nueva) MediaStore.Audio.Media.RELATIVE_PATH else @Suppress("DEPRECATION") MediaStore.Audio.Media.DATA,
    )
  val enTonada =
    if (nueva) "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?" else "${@Suppress("DEPRECATION") MediaStore.Audio.Media.DATA} LIKE ?"
  val filtro = "(${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?) OR $enTonada"
  val valores = arrayOf(DURACION_MINIMA_MS.toString(), if (nueva) "$CARPETA_TONADA/%" else "%/$CARPETA_TONADA/%")
  val lista = mutableListOf<Archivo>()
  val raiz = @Suppress("DEPRECATION") Environment.getExternalStorageDirectory().absolutePath.trimEnd('/') + "/"
  contexto.contentResolver
    .query(COLECCION, columnas.toTypedArray(), filtro, valores, null)
    ?.use { c ->
      val id = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
      val titulo = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
      val artista = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
      val album = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
      val albumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
      val duracion = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
      val nombre = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
      val tamano = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
      val pista = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
      val agregada = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
      val ruta = c.getColumnIndexOrThrow(columnas.last())
      while (c.moveToNext()) {
        val archivo = c.getString(nombre).orEmpty()
        val rutaRelativa =
          if (nueva) c.getString(ruta).orEmpty()
          else c.getString(ruta).orEmpty().removePrefix(raiz).substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        val datos = nombreYArtista(c.getString(titulo), c.getString(artista), archivo)
        lista +=
          Archivo(
            numero = c.getLong(id),
            rutaRelativa = rutaRelativa,
            nombreArchivo = archivo,
            tamano = c.getLong(tamano),
            titulo = datos.first,
            artista = datos.second,
            album = c.getString(album).limpio(),
            albumId = c.getLong(albumId),
            pista = (c.getInt(pista) % 1000).takeIf { it > 0 }, // MediaStore guarda disco×1000 + pista
            duracionMs = c.getLong(duracion),
            agregada = c.getLong(agregada) * 1000,
          )
      }
    }
  return lista
}
