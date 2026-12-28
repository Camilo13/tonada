package io.github.camilo13.tonada.youtube

import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

/**
 * Cómo habla con internet la librería de NewPipe, y cómo se baja el audio: con lo que ya trae
 * Java, sin librerías de más. Solo se conecta a lo que la librería pide (YouTube) y a las
 * direcciones del audio y de la imagen que YouTube devuelve.
 *
 * Lo que se lee entero no se desconecta: Android guarda la conexión unos minutos y el próximo
 * pedido al mismo servidor se ahorra el saludo seguro, que en un Wi-Fi que pierde paquetes cuesta
 * segundos. Solo se desconecta lo que se deja a la mitad.
 */
class ConexionHttp : Downloader() {
  /** A veces la conexión se corta de una (en las pruebas pasó): se intenta hasta tres veces. */
  override fun execute(request: Request): Response {
    var falla: IOException? = null
    repeat(INTENTOS) { intento ->
      try {
        return una(request)
      } catch (e: ReCaptchaException) {
        throw e
      } catch (e: IOException) {
        // Si lo cortaron a propósito (Cancelar), no se vuelve a intentar. Un tiempo agotado sí.
        if (cortado(e)) throw e
        falla = e
        if (intento < INTENTOS - 1) {
          try {
            Thread.sleep(700L * (intento + 1))
          } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("Cancelado")
          }
        }
      }
    }
    throw falla ?: IOException("Sin respuesta")
  }

  private fun cortado(e: IOException) = Thread.currentThread().isInterrupted || (e is InterruptedIOException && e !is SocketTimeoutException)

  private fun una(request: Request): Response {
    val conexion = abrir(request.url(), request.httpMethod(), request.headers())
    var entera = false
    try {
      val datos = request.dataToSend()
      if (datos != null) {
        conexion.doOutput = true
        conexion.setFixedLengthStreamingMode(datos.size)
        conexion.outputStream.use { it.write(datos) }
      }
      val codigo = conexion.responseCode
      // YouTube manda a esta página cuando sospecha de un robot: la librería lo entiende así.
      if (codigo == 429) throw ReCaptchaException("YouTube pidió comprobar que no es un robot", request.url())
      val cuerpo = (if (codigo >= 400) conexion.errorStream else conexion.inputStream)?.use { it.readBytes().decodeToString() }.orEmpty()
      entera = true
      val cabeceras = conexion.headerFields.filterKeys { it != null }
      return Response(codigo, conexion.responseMessage, cabeceras, cuerpo, conexion.url.toString())
    } finally {
      if (!entera) conexion.disconnect()
    }
  }

  /**
   * Un pedazo de un archivo: [desde] y [hasta] incluidos. YouTube baja lento los archivos de
   * una sola vez, así que el audio se pide por trozos, como hacen NewPipe y yt-dlp.
   *
   * El servidor del audio casi siempre manda a otro (una o dos veces) antes de responder, y en un
   * Wi-Fi que pierde paquetes cada salto cuesta un segundo o más. Por eso se recuerda a cuál se
   * llegó y los pedazos siguientes van directo. Si ese ya no lo acepta, se vuelve una vez a la
   * dirección de YouTube; si se cortó la red, la próxima vez también.
   */
  fun trozo(url: String, desde: Long, hasta: Long): Pedazo {
    val directa = desvios.donde(url) ?: return trozoEn(url, url, desde, hasta)
    try {
      return trozoEn(directa, url, desde, hasta)
    } catch (e: CodigoHttp) {
      desvios.olvidar(url)
    } catch (e: IOException) {
      desvios.olvidar(url)
      throw e
    }
    return trozoEn(url, url, desde, hasta)
  }

  private fun trozoEn(direccion: String, original: String, desde: Long, hasta: Long): Pedazo {
    val conexion = abrir(direccion, "GET", mapOf("Range" to listOf("bytes=$desde-$hasta")))
    val codigo = conexion.responseCode
    // Un 200 a un pedido desde la mitad manda el archivo desde el principio: se tomaría como si
    // empezara en [desde] y el audio saldría revuelto.
    if (codigo != 206 && (codigo != 200 || desde > 0)) {
      conexion.disconnect()
      throw CodigoHttp(codigo)
    }
    val llegada = conexion.url.toString()
    if (llegada != direccion) desvios.recordar(original, llegada)
    return try {
      Pedazo(conexion)
    } catch (e: IOException) {
      conexion.disconnect()
      throw e
    }
  }

  /** Un archivo pequeño entero, como la imagen del video. */
  fun todo(url: String, maximo: Int): ByteArray {
    val conexion = abrir(url, "GET", emptyMap())
    var entera = false
    try {
      if (conexion.responseCode != 200) throw IOException("Respondió ${conexion.responseCode}")
      return conexion.inputStream.use { it.leerHasta(maximo, "Es demasiado grande").also { entera = true } }
    } finally {
      if (!entera) conexion.disconnect()
    }
  }

  /** YouTube no dio el pedazo: 403 suele ser que la dirección del audio ya venció. */
  class CodigoHttp(val codigo: Int) : IOException("YouTube respondió $codigo al pedir el audio")

  /**
   * Lo que llega de un trozo; hay que cerrarlo. Si se leyó entero, la conexión queda para el
   * siguiente; si se dejó a la mitad (adelantaron, tocaron «Siguiente»), se corta.
   */
  class Pedazo(private val conexion: HttpURLConnection) : Trozo {
    private val esperados = conexion.contentLengthLong
    private val entrada = conexion.inputStream
    private var leidos = 0L
    private var alFinal = false

    override val datos: InputStream =
      object : FilterInputStream(entrada) {
        override fun read(): Int = super.read().also { if (it < 0) alFinal = true else leidos++ }

        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it < 0) alFinal = true else leidos += it }
      }

    /** «bytes 0-1048575/3456789»: el total, si YouTube lo dijo. */
    override val total: Long? = conexion.getHeaderField("Content-Range")?.substringAfterLast('/')?.toLongOrNull()

    override fun close() {
      val entero = alFinal || (esperados >= 0 && leidos >= esperados)
      try {
        entrada.close()
      } finally {
        if (!entero) conexion.disconnect()
      }
    }
  }

  private fun abrir(url: String, metodo: String, cabeceras: Map<String, List<String>>): HttpURLConnection {
    val direccion = URL(url)
    if (direccion.protocol != "https") throw IOException("Solo se usan direcciones seguras")
    val conexion = direccion.openConnection() as HttpURLConnection
    conexion.requestMethod = metodo
    conexion.connectTimeout = ESPERA_MS
    conexion.readTimeout = ESPERA_MS
    conexion.instanceFollowRedirects = true
    var conAgente = false
    for ((nombre, valores) in cabeceras) {
      if (nombre.equals("User-Agent", ignoreCase = true)) conAgente = true
      conexion.setRequestProperty(nombre, valores.joinToString(", "))
    }
    if (!conAgente) conexion.setRequestProperty("User-Agent", AGENTE)
    return conexion
  }

  private companion object {
    const val ESPERA_MS = 30_000
    const val INTENTOS = 3

    /** Para todas las conexiones: el reproductor y la bajada piden lo mismo. */
    val desvios = Desvios()

    /** El mismo navegador que dice ser NewPipe cuando la librería no pide otro. */
    const val AGENTE = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
  }
}

/** Todo lo que trae, si no pasa de [maximo] bytes; si pasa, IOException con [demasiado]. */
internal fun InputStream.leerHasta(maximo: Int, demasiado: String = "La respuesta es demasiado grande"): ByteArray {
  val salida = ByteArrayOutputStream()
  val pedazo = ByteArray(16 * 1024)
  while (true) {
    val n = read(pedazo)
    if (n < 0) return salida.toByteArray()
    if (salida.size() + n > maximo) throw IOException(demasiado)
    salida.write(pedazo, 0, n)
  }
}
