package io.github.camilo13.tonada.pc.sistema

import java.io.Closeable
import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import java.nio.file.InvalidPathException
import java.nio.file.Path
import kotlin.concurrent.thread
import kotlin.io.path.deleteIfExists

/**
 * Por donde una segunda Tonada le pasa a la que ya está abierta lo que le pidieron abrir, y se
 * cierra. Es un archivo en la carpeta de datos: solo lo puede usar la misma persona.
 */
class Puerta(datos: Path) : Closeable {
  private val archivo = datos.resolve("abierta.sock")
  private var servidor: ServerSocketChannel? = null

  /** La que tiene el candado escucha: lo que haya quedado de otra vez ya no es de nadie. */
  fun escuchar(alLlegar: (List<Path>) -> Unit) {
    archivo.deleteIfExists()
    val s = ServerSocketChannel.open(StandardProtocolFamily.UNIX).also { servidor = it }
    try {
      s.bind(UnixDomainSocketAddress.of(archivo))
    } catch (e: Exception) {
      s.close()
      throw e as? IOException ?: IOException(e)
    }
    thread(name = "Tonada: puerta", isDaemon = true) {
      while (s.isOpen) {
        try {
          s.accept().use { c ->
            val rutas = Channels.newInputStream(c).readNBytes(MAXIMO).decodeToString().split(ENTRE).filter { it.isNotEmpty() }
            alLlegar(rutas.mapNotNull(::comoRuta))
            c.write(ByteBuffer.wrap(byteArrayOf(1)))
          }
        } catch (_: IOException) {
          // Se cerró Tonada, o la otra se fue a la mitad.
        }
      }
    }
  }

  /** false si la abierta no contesta. */
  fun tocar(rutas: List<Path>): Boolean =
    try {
      SocketChannel.open(StandardProtocolFamily.UNIX).use { c ->
        c.connect(UnixDomainSocketAddress.of(archivo))
        val b = ByteBuffer.wrap(rutas.joinToString(ENTRE).encodeToByteArray())
        while (b.hasRemaining()) c.write(b)
        c.shutdownOutput()
        c.read(ByteBuffer.allocate(1)) == 1
      }
    } catch (_: IOException) {
      false
    } catch (_: IllegalArgumentException) {
      false
    }

  override fun close() {
    servidor?.close()
    archivo.deleteIfExists()
  }

  private companion object {
    /** Lo único que no puede ir en el nombre de un archivo. */
    const val ENTRE = "\u0000"
    const val MAXIMO = 1 shl 20
  }
}

/** Lo que manda el sistema: una dirección normal, o una file://… */
fun comoRuta(texto: String): Path? =
  try {
    (if (texto.startsWith("file:")) Path.of(java.net.URI(texto)) else Path.of(texto)).toAbsolutePath().normalize()
  } catch (_: InvalidPathException) {
    null
  } catch (_: IllegalArgumentException) {
    null
  } catch (_: java.net.URISyntaxException) {
    null
  }
