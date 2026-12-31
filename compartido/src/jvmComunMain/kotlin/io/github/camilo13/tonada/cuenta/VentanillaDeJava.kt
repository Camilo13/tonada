package io.github.camilo13.tonada.cuenta

import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okio.IOException

/** [volver] es a dónde lleva el botón «Volver a Tonada» de la página final, si hace falta. */
fun PuertaDelNavegador(abrir: suspend (String) -> Unit, volver: String? = null) = PuertaDelNavegador(abrir) { VentanillaDeJava(volver) }

internal class VentanillaDeJava(private val volver: String?) : Ventanilla {
  private val puerta = ServerSocket(0, 8, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))).apply { soTimeout = 500 }

  override val direccion = "http://127.0.0.1:${puerta.localPort}"

  override suspend fun esperar(estado: String): String =
    withContext(Dispatchers.IO) {
      while (true) {
        coroutineContext.ensureActive()
        val quien =
          try {
            puerta.accept()
          } catch (_: SocketTimeoutException) {
            continue
          }
        val codigo =
          try {
            quien.use { atender(it, estado) }
          } catch (_: IOException) {
            // Un navegador que abre la conexión y no pregunta nada.
            null
          }
        if (codigo != null) return@withContext codigo
      }
      @Suppress("UNREACHABLE_CODE") error("nunca llega")
    }

  private fun atender(quien: Socket, estado: String): String? {
    quien.soTimeout = 3_000
    val c = contestar(quien.getInputStream().primeraLinea(), estado, volver)
    try {
      quien.getOutputStream().apply {
        write(c.http)
        flush()
      }
      // Cerrar sin leer lo que falta del pedido puede cortar la página antes de que llegue.
      quien.shutdownOutput()
      quien.getInputStream().let { e -> for (i in 1..64) if (e.read(ByteArray(1024)) < 0) break }
    } catch (_: SocketException) {} catch (_: SocketTimeoutException) {}
    c.falla?.let { throw it }
    return c.codigo
  }

  private fun java.io.InputStream.primeraLinea(): String = buildString {
    while (length < 8_192) {
      val b = read()
      if (b < 0 || b == '\n'.code) break
      if (b != '\r'.code) append(b.toChar())
    }
  }

  override fun close() = puerta.close()
}
