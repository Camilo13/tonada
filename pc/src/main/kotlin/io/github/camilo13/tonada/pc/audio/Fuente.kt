package io.github.camilo13.tonada.pc.audio

import io.github.camilo13.tonada.youtube.NoSePudo
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Path
import java.nio.file.StandardOpenOption

/** Los bytes de un audio que no está (o todavía no está entero) en la carpeta de la música. */
interface Fuente : Closeable {
  /** Por qué dejó de llegar, si dejó de llegar. */
  val falla: NoSePudo?

  /** Cuánto pesa. Espera a saberlo. */
  @Throws(IOException::class) fun total(): Long

  /** Pone en [destino] lo que hay desde el byte [desde], hasta [cuantos]. Espera a que llegue algo. -1 si ya se acabó. */
  @Throws(IOException::class) fun leer(desde: Long, destino: ByteArray, cuantos: Int): Int

  /** Si los [bytes] que siguen a lo último que se leyó ya están: leerlos no hace esperar. */
  fun alcanza(bytes: Int): Boolean

  /** Se puede cerrar desde otro hilo: lo que esté esperando deja de esperar. */
  override fun close()
}

/** Un audio de internet que ya está entero en el disco. */
class ArchivoEntero(archivo: Path) : Fuente {
  private val canal = FileChannel.open(archivo, StandardOpenOption.READ)
  override val falla: NoSePudo? = null

  override fun total(): Long = canal.size()

  override fun leer(desde: Long, destino: ByteArray, cuantos: Int): Int = canal.read(ByteBuffer.wrap(destino, 0, cuantos), desde)

  override fun alcanza(bytes: Int) = true

  override fun close() = canal.close()
}
