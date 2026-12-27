package io.github.camilo13.tonada.youtube

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import io.github.camilo13.tonada.reglas.direccionEnLinea
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException

/**
 * Lo que sonó en línea queda guardado un tiempo en el celular, hasta [MAXIMO] bytes: volver a
 * oírla no gasta internet ni le pregunta nada a YouTube, y ⬇ en una que sonó entera la guarda al
 * momento. Lo que menos se oyó hace más tiempo se borra solo. En Ajustes → Internet se ve cuánto
 * ocupa, con «Borrar». No es tu música: Android puede borrarlo si se queda sin espacio.
 */
@OptIn(UnstableApi::class)
class CacheEnLinea(contexto: Context) {
  val cache: Cache = SimpleCache(File(contexto.cacheDir, "en-linea"), LeastRecentlyUsedCacheEvictor(MAXIMO), StandaloneDatabaseProvider(contexto))

  /** Cuánto ocupa ahora, en bytes. */
  fun ocupa(): Long = cache.cacheSpace

  /** «Borrar» en Ajustes. Lo que está sonando sigue: ya lo cargó. */
  fun borrar() {
    for (clave in cache.keys) {
      try {
        cache.removeResource(clave)
      } catch (_: RuntimeException) {}
    }
  }

  /**
   * Si la canción del video sonó entera (y es del tamaño [bytes], si se sabe), la copia a
   * [destino] y da true. Si no, false: hay que bajarla.
   */
  fun copiar(video: String, bytes: Long?, destino: File, seguir: () -> Boolean): Boolean {
    val clave = direccionEnLinea(video)
    val largo = ContentMetadata.getContentLength(cache.getContentMetadata(clave))
    if (largo <= 0 || (bytes != null && bytes != largo) || !cache.isCached(clave, 0, largo)) return false
    // Sin nada detrás: si falta un pedazo, falla y se baja como siempre.
    val fuente = CacheDataSource(cache, null)
    return try {
      fuente.open(DataSpec.Builder().setUri(clave).setKey(clave).build())
      destino.outputStream().use { salida ->
        val buffer = ByteArray(64 * 1024)
        var copiados = 0L
        while (true) {
          if (!seguir()) throw InterruptedIOException("Cancelado")
          val n = fuente.read(buffer, 0, buffer.size)
          if (n == C.RESULT_END_OF_INPUT) break
          salida.write(buffer, 0, n)
          copiados += n
        }
        copiados == largo
      }
    } catch (e: InterruptedIOException) {
      throw e
    } catch (_: IOException) {
      false
    } finally {
      try {
        fuente.close()
      } catch (_: IOException) {}
    }
  }

  companion object {
    /** Unas 35 canciones de 4 minutos. */
    const val MAXIMO = 150L * 1024 * 1024
  }
}
