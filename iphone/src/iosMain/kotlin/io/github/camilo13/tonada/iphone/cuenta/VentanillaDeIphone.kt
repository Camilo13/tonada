package io.github.camilo13.tonada.iphone.cuenta

import io.github.camilo13.tonada.cuenta.Ventanilla
import io.github.camilo13.tonada.cuenta.contestar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okio.IOException
import platform.posix.AF_INET
import platform.posix.POLLIN
import platform.posix.SHUT_WR
import platform.posix.SOCK_STREAM
import platform.posix.SOL_SOCKET
import platform.posix.SO_NOSIGPIPE
import platform.posix.accept
import platform.posix.bind
import platform.posix.close
import platform.posix.getsockname
import platform.posix.listen
import platform.posix.poll
import platform.posix.pollfd
import platform.posix.recv
import platform.posix.send
import platform.posix.setsockopt
import platform.posix.shutdown
import platform.posix.sockaddr_in
import platform.posix.socket
import platform.posix.socklen_tVar

/** La ventanilla con los sockets del iPhone. Solo oye en 127.0.0.1. */
@OptIn(ExperimentalForeignApi::class)
class VentanillaDeIphone : Ventanilla {
  private val puerta: Int = socket(AF_INET, SOCK_STREAM, 0).also { if (it < 0) throw IOException("El iPhone no dejó abrir la ventanilla") }

  override val direccion: String =
    try {
      memScoped {
        val a = alloc<sockaddr_in>()
        a.sin_len = sizeOf<sockaddr_in>().convert()
        a.sin_family = AF_INET.convert()
        a.sin_addr.s_addr = LOCAL
        if (bind(puerta, a.ptr.reinterpret(), sizeOf<sockaddr_in>().convert()) != 0 || listen(puerta, 8) != 0) throw IOException("El iPhone no dejó abrir la ventanilla")
        val cuanto = alloc<socklen_tVar>().apply { value = sizeOf<sockaddr_in>().convert() }
        if (getsockname(puerta, a.ptr.reinterpret(), cuanto.ptr) != 0) throw IOException("El iPhone no dijo cuál es la ventanilla")
        // Viene con los dos bytes al revés.
        val p = a.sin_port.toInt()
        "http://127.0.0.1:${((p and 0xff) shl 8) or (p shr 8)}"
      }
    } catch (e: IOException) {
      close(puerta)
      throw e
    }

  override suspend fun esperar(estado: String): String =
    withContext(Dispatchers.IO) {
      while (true) {
        currentCoroutineContext().ensureActive()
        if (!hayAlgo(puerta, 500)) continue
        val quien = accept(puerta, null, null)
        if (quien < 0) continue
        val codigo =
          try {
            atender(quien, estado)
          } finally {
            close(quien)
          }
        if (codigo != null) return@withContext codigo
      }
      @Suppress("UNREACHABLE_CODE") error("nunca llega")
    }

  private fun atender(quien: Int, estado: String): String? {
    // Sin esto, escribirle a uno que ya se fue cerraría la app.
    memScoped {
      val si = alloc<kotlinx.cinterop.IntVar>().apply { value = 1 }
      setsockopt(quien, SOL_SOCKET, SO_NOSIGPIPE, si.ptr, sizeOf<kotlinx.cinterop.IntVar>().convert())
    }
    val c = contestar(primeraLinea(quien), estado)
    c.http.usePinned { p ->
      var van = 0
      while (van < c.http.size) {
        val n = send(quien, p.addressOf(van), (c.http.size - van).convert(), 0)
        if (n <= 0) break
        van += n.toInt()
      }
    }
    // Cerrar sin leer lo que falta del pedido puede cortar la página antes de que llegue.
    shutdown(quien, SHUT_WR)
    for (i in 1..64) if (leer(quien, ByteArray(1024)) <= 0) break
    c.falla?.let { throw it }
    return c.codigo
  }

  private fun primeraLinea(quien: Int): String = buildString {
    val uno = ByteArray(1)
    while (length < 8_192) {
      if (leer(quien, uno) <= 0 || uno[0] == '\n'.code.toByte()) break
      if (uno[0] != '\r'.code.toByte()) append(uno[0].toInt().toChar())
    }
  }

  private fun leer(quien: Int, en: ByteArray): Int = if (hayAlgo(quien, 3_000)) en.usePinned { recv(quien, it.addressOf(0), en.size.convert(), 0).toInt() } else 0

  private fun hayAlgo(donde: Int, esperaMs: Int): Boolean = memScoped {
    val p = alloc<pollfd>()
    p.fd = donde
    p.events = POLLIN.convert()
    poll(p.ptr, 1u, esperaMs) > 0
  }

  override fun close() {
    close(puerta)
  }

  private companion object {
    /** 127.0.0.1, en el orden de la red. */
    const val LOCAL = 0x0100007Fu
  }
}
