package io.github.camilo13.tonada.pc.actualizar

import io.github.camilo13.tonada.reglas.ArchivoPublicado
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.outputStream

/** 416: lo que se pidió desde la mitad no existe. */
private const val RANGO_NO_SIRVE = 416

/**
 * Baja [a] en [destino]; si ya hay un pedazo, pide solo lo que falta. IOException si se cortó: lo que
 * alcanzó a llegar se queda, para seguir desde ahí.
 */
internal fun bajar(a: ArchivoPublicado, destino: Path, avance: (Float) -> Unit) {
  var hay = if (destino.exists()) destino.fileSize() else 0L
  if (hay == a.bytes) return
  if (hay > a.bytes) {
    destino.deleteIfExists()
    hay = 0
  }
  val conexion = URI(a.enlace).toURL().openConnection() as HttpURLConnection
  try {
    conexion.connectTimeout = 15_000
    conexion.readTimeout = 30_000
    conexion.setRequestProperty("User-Agent", "Tonada")
    if (hay > 0) conexion.setRequestProperty("Range", "bytes=$hay-")
    val codigo = conexion.responseCode
    if (codigo == RANGO_NO_SIRVE) destino.deleteIfExists()
    if (codigo != HttpURLConnection.HTTP_OK && codigo != HttpURLConnection.HTTP_PARTIAL) throw IOException("GitHub respondió $codigo")
    // Con 200 lo manda todo desde el comienzo, aunque se le pida desde la mitad.
    val sigue = codigo == HttpURLConnection.HTTP_PARTIAL
    if (!sigue) hay = 0
    val como = if (sigue) StandardOpenOption.APPEND else StandardOpenOption.TRUNCATE_EXISTING
    conexion.inputStream.use { entrada ->
      destino.outputStream(StandardOpenOption.CREATE, StandardOpenOption.WRITE, como).use { salida ->
        val pedazo = ByteArray(1 shl 16)
        while (true) {
          val n = entrada.read(pedazo)
          if (n < 0) break
          hay += n
          if (hay > a.bytes) throw IOException("Llegó más de lo que se publicó")
          salida.write(pedazo, 0, n)
          avance(hay.toFloat() / a.bytes)
        }
      }
    }
    if (hay < a.bytes) throw IOException("Llegaron $hay de ${a.bytes} bytes")
  } finally {
    conexion.disconnect()
  }
}
