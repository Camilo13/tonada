package io.github.camilo13.tonada.cuenta

import io.github.camilo13.tonada.cuenta.google.PermisoDeGoogle
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import okio.Buffer

/** Un servidor diminuto que solo oye a este mismo aparato y solo espera una respuesta. Con lo de Java o con lo del iPhone. */
interface Ventanilla : AutoCloseable {
  val direccion: String

  /** El código que trae la respuesta con ese [estado]. Lo demás que llegue no se tiene en cuenta. */
  suspend fun esperar(estado: String): String
}

/**
 * Se entra en el navegador de siempre, donde la persona ya tiene su cuenta: Tonada nunca ve la
 * clave. Google devuelve el resultado a una dirección que solo existe dentro del aparato
 * (127.0.0.1) y mientras se espera.
 */
class PuertaDelNavegador(private val abrir: suspend (String) -> Unit, private val ventanilla: () -> Ventanilla) : Puerta {
  override suspend fun entrar(permiso: PermisoDeGoogle): String =
    ventanilla().use { v ->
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

/** Lo que se le contesta a quien llama a la ventanilla. Sin [codigo] ni [falla], no era lo que se esperaba. */
class Contestacion(val http: ByteArray, val codigo: String?, val falla: FallaDeCuenta?)

/** [linea]: la primera del pedido. [volver]: a dónde lleva el botón «Volver a Tonada», si hace falta. */
fun contestar(linea: String, estado: String, volver: String? = null): Contestacion {
  val datos = Regex("GET /\\?(\\S+) HTTP/1\\.[01]").matchEntire(linea)?.groupValues?.get(1)?.let(::datosDe).orEmpty()
  // Otra página abierta en el navegador podría llamar aquí: solo vale quien sabe el estado.
  if (datos["state"] != estado) return Contestacion(pagina("404 Not Found", "Aquí no hay nada.", "", null), null, null)
  val codigo = datos["code"]
  return if (codigo == null) {
    Contestacion(pagina("200 OK", "No se conectó.", "Tonada no recibió el permiso. Puedes cerrar esta página e intentarlo otra vez.", volver), null, FallaDeCuenta(Motivo.SIN_PERMISO, NO_DIO_PERMISO))
  } else {
    Contestacion(pagina("200 OK", "¡Listo!", "Tonada ya puede guardar tu música en tu cuenta. Puedes cerrar esta página.", volver), codigo, null)
  }
}

const val NO_DIO_PERMISO = "No se dio el permiso."

private fun datosDe(texto: String): Map<String, String> = texto.split('&').associate { it.substringBefore('=') to sinEscapar(it.substringAfter('=', "")) }

private fun sinEscapar(texto: String): String {
  val b = Buffer()
  var i = 0
  while (i < texto.length) {
    val c = texto[i]
    val escapado = if (c == '%') texto.substring(i + 1, minOf(i + 3, texto.length)).takeIf { it.length == 2 }?.toIntOrNull(16) else null
    when {
      escapado != null -> b.writeByte(escapado)
      c == '+' -> b.writeUtf8(" ")
      else -> b.writeUtf8(c.toString())
    }
    i += if (escapado != null) 3 else 1
  }
  return b.readUtf8()
}

private fun pagina(estado: String, titulo: String, texto: String, volver: String?): ByteArray {
  val boton = volver?.let { "<p><a href=\"$it\">Volver a Tonada</a></p>" }.orEmpty()
  val pagina =
    """<!doctype html><html lang="es"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>Tonada</title>
<style>body{background:#0f1115;color:#fff;font:18px system-ui,sans-serif;display:grid;place-content:center;min-height:90vh;margin:24px;text-align:center}
p{color:#b6bac4;max-width:28em}a{background:#4f8dfd;color:#08122b;padding:12px 24px;border-radius:99px;text-decoration:none;font-weight:700}</style>
<h1>$titulo</h1><p>$texto</p>$boton</html>"""
      .encodeToByteArray()
  val cabeza = "HTTP/1.1 $estado\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${pagina.size}\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n"
  return cabeza.encodeToByteArray() + pagina
}
