package io.github.camilo13.tonada.cuenta

import okio.BufferedSink
import okio.BufferedSource

/** Lo que manda un [Pedido]. [escribir] se puede llamar otra vez si hay que repetirlo. */
class Cuerpo(val tipo: String, val tamano: Long, val escribir: (BufferedSink) -> Unit)

/** [seguir]: si el servidor manda a otra dirección, ir a ella. Solo con GET: al subir, el 308 de Google quiere decir «sigue». */
class Pedido(val metodo: String, val url: String, val cabeceras: Map<String, String> = emptyMap(), val cuerpo: Cuerpo? = null, val seguir: Boolean = metodo == "GET")

/** [cabeceras] van con el nombre en minúsculas. */
class Respuesta(val codigo: Int, val cabeceras: Map<String, String>, val cuerpo: BufferedSource) {
  val bien: Boolean
    get() = codigo in 200..299
}

/** Hablar con un servidor. Lo hace Java en Android y en PC, y el iPhone con lo suyo. Sin internet, `okio.IOException`. */
interface Internet {
  /** [leer] recibe la respuesta mientras llega; al terminar se cierra. */
  suspend fun <T> pedir(pedido: Pedido, leer: suspend (Respuesta) -> T): T
}

/** Los datos de un formulario o de una dirección, con lo que haga falta escapado. */
internal fun parametros(vararg p: Pair<String, String>): String = p.joinToString("&") { (k, v) -> "$k=${escapado(v)}" }

private fun escapado(texto: String): String = buildString {
  for (b in texto.encodeToByteArray()) {
    val c = b.toInt().toChar()
    if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~") append(c)
    else append('%').append((b.toInt() and 0xff).toString(16).uppercase().padStart(2, '0'))
  }
}
