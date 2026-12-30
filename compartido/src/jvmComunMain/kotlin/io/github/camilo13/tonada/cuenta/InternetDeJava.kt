package io.github.camilo13.tonada.cuenta

import java.net.HttpURLConnection
import java.net.URI
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.ForwardingSink
import okio.ForwardingSource
import okio.IOException
import okio.buffer
import okio.sink
import okio.source

/** Con lo que ya trae Java, en Android y en PC. Al cancelar, se corta en el siguiente pedazo. */
class InternetDeJava(private val esperaMs: Int = 30_000) : Internet {
  override suspend fun <T> pedir(pedido: Pedido, leer: suspend (Respuesta) -> T): T =
    withContext(Dispatchers.IO) {
      val trabajo = coroutineContext.job
      val conexion = URI(pedido.url).toURL().openConnection() as HttpURLConnection
      var entera = false
      try {
        conexion.requestMethod = pedido.metodo
        conexion.connectTimeout = esperaMs
        conexion.readTimeout = esperaMs
        // Al subir, Google contesta 308 para decir «sigue»: no es ir a otra dirección.
        conexion.instanceFollowRedirects = pedido.metodo == "GET"
        pedido.cabeceras.forEach(conexion::setRequestProperty)
        pedido.cuerpo?.let { c ->
          conexion.doOutput = true
          conexion.setRequestProperty("Content-Type", c.tipo)
          conexion.setFixedLengthStreamingMode(c.tamano)
          val salida =
            object : ForwardingSink(conexion.outputStream.sink()) {
              override fun write(source: Buffer, byteCount: Long) {
                trabajo.ensureActive()
                super.write(source, byteCount)
              }
            }
          salida.buffer().let {
            c.escribir(it)
            it.close()
          }
        }
        val codigo = conexion.responseCode
        if (codigo < 0) throw IOException("Respuesta sin sentido")
        val cabeceras = conexion.headerFields.entries.filter { it.key != null }.associate { it.key.lowercase() to it.value.last() }
        val entrada = (if (codigo >= 400) conexion.errorStream else conexion.inputStream)?.source() ?: Buffer()
        val cuerpo =
          object : ForwardingSource(entrada) {
              override fun read(sink: Buffer, byteCount: Long): Long {
                trabajo.ensureActive()
                return super.read(sink, byteCount)
              }
            }
            .buffer()
        leer(Respuesta(codigo, cabeceras, cuerpo)).also { entera = cuerpo.exhausted() }
      } finally {
        // La que se leyó entera queda abierta para el próximo pedido.
        if (!entera) conexion.disconnect()
      }
    }
}
