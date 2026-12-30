package io.github.camilo13.tonada.cuenta

import io.github.camilo13.tonada.cuenta.google.PermisoDeGoogle
import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URLDecoder
import kotlin.coroutines.coroutineContext
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.IOException

/** Cómo se da el permiso en este aparato. Devuelve la llave que dura. */
interface Puerta {
  suspend fun entrar(permiso: PermisoDeGoogle): String
}

/**
 * Se entra en el navegador de siempre, donde la persona ya tiene su cuenta: Tonada nunca ve la
 * clave. Google devuelve el resultado a una dirección que solo existe dentro del aparato
 * (127.0.0.1) y mientras se espera.
 *
 * [volver] es a dónde lleva el botón «Volver a Tonada» de la página final, si hace falta.
 */
class PuertaDelNavegador(private val abrir: (String) -> Unit, private val volver: String? = null) : Puerta {
  override suspend fun entrar(permiso: PermisoDeGoogle): String =
    Ventanilla(volver).use { v ->
      val pedido = permiso.pedido(v.direccion)
      abrir(pedido.url)
      val codigo =
        try {
          withTimeout(ESPERA) { v.esperar(pedido.estado) }
        } catch (_: TimeoutCancellationException) {
          throw FallaDeCuenta(Motivo.OTRO, "Se acabó el tiempo para entrar. Prueba otra vez.")
        }
      permiso.canjear(codigo, pedido)
    }

  private companion object {
    val ESPERA = 10.minutes
  }
}

/** Un servidor diminuto que solo oye a este mismo aparato y solo espera una respuesta. */
internal class Ventanilla(private val volver: String?) : Closeable {
  private val puerta = ServerSocket(0, 8, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))).apply { soTimeout = 500 }

  val direccion = "http://127.0.0.1:${puerta.localPort}"

  /** El código que trae la respuesta con ese [estado]. Lo demás que llegue no se tiene en cuenta. */
  suspend fun esperar(estado: String): String =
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
    val linea = quien.getInputStream().primeraLinea()
    val datos = Regex("GET /\\?(\\S+) HTTP/1\\.[01]").matchEntire(linea)?.groupValues?.get(1)?.let(::datosDe).orEmpty()
    // Otra página abierta en el navegador podría llamar aquí: solo vale quien sabe el estado.
    if (datos["state"] != estado) {
      responder(quien, "404 Not Found", "Aquí no hay nada.", null)
      return null
    }
    val codigo = datos["code"]
    if (codigo == null) {
      responder(quien, "200 OK", "No se conectó.", "Tonada no recibió el permiso. Puedes cerrar esta página e intentarlo otra vez.")
      throw FallaDeCuenta(Motivo.SIN_PERMISO, "No se dio el permiso.")
    }
    responder(quien, "200 OK", "¡Listo!", "Tonada ya puede guardar tu música en tu cuenta. Puedes cerrar esta página.")
    return codigo
  }

  private fun java.io.InputStream.primeraLinea(): String = buildString {
    while (length < 8_192) {
      val b = read()
      if (b < 0 || b == '\n'.code) break
      if (b != '\r'.code) append(b.toChar())
    }
  }

  private fun datosDe(texto: String): Map<String, String> =
    texto.split('&').associate { it.substringBefore('=') to runCatching { URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") }.getOrDefault("") }

  private fun responder(quien: Socket, estado: String, titulo: String, texto: String?) {
    val boton = volver?.takeIf { texto != null }?.let { "<p><a href=\"$it\">Volver a Tonada</a></p>" }.orEmpty()
    val pagina =
      """<!doctype html><html lang="es"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>Tonada</title>
<style>body{background:#0f1115;color:#fff;font:18px system-ui,sans-serif;display:grid;place-content:center;min-height:90vh;margin:24px;text-align:center}
p{color:#b6bac4;max-width:28em}a{background:#4f8dfd;color:#08122b;padding:12px 24px;border-radius:99px;text-decoration:none;font-weight:700}</style>
<h1>$titulo</h1><p>${texto.orEmpty()}</p>$boton</html>"""
        .encodeToByteArray()
    val cabeza = "HTTP/1.1 $estado\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${pagina.size}\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n"
    try {
      quien.getOutputStream().apply {
        write(cabeza.encodeToByteArray())
        write(pagina)
        flush()
      }
      // Cerrar sin leer lo que falta del pedido puede cortar la página antes de que llegue.
      quien.shutdownOutput()
      quien.getInputStream().let { e -> repeat(64) { if (e.read(ByteArray(1024)) < 0) return } }
    } catch (_: SocketException) {} catch (_: SocketTimeoutException) {}
  }

  override fun close() = puerta.close()
}
