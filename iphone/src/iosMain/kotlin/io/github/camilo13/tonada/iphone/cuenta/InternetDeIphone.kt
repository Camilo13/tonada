package io.github.camilo13.tonada.iphone.cuenta

import io.github.camilo13.tonada.cuenta.Internet
import io.github.camilo13.tonada.cuenta.Pedido
import io.github.camilo13.tonada.cuenta.Respuesta
import io.github.camilo13.tonada.iphone.enBytes
import io.github.camilo13.tonada.iphone.url
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Source
import okio.Timeout
import okio.buffer
import okio.use
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSLock
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData
import platform.Foundation.NSURLResponse
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionDataDelegateProtocol
import platform.Foundation.NSURLSessionDataTask
import platform.Foundation.NSURLSessionResponseAllow
import platform.Foundation.NSURLSessionResponseDisposition
import platform.Foundation.NSURLSessionTask
import platform.Foundation.NSUUID
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.Foundation.uploadTaskWithRequest
import platform.darwin.NSObject

/** Con lo que ya trae el iPhone. Lo que se sube pasa por un archivo de [dePaso]: así Apple sabe cuánto mide y lo puede repetir. */
class InternetDeIphone(private val disco: FileSystem, private val dePaso: Path, esperaS: Double = 30.0) : Internet {
  private val oyente = Oyente()
  private val sesion =
    NSURLSession.sessionWithConfiguration(
      NSURLSessionConfiguration.ephemeralSessionConfiguration().apply {
        timeoutIntervalForRequest = esperaS
        requestCachePolicy = NSURLRequestReloadIgnoringLocalCacheData
        HTTPShouldSetCookies = false
      },
      oyente,
      null,
    )

  override suspend fun <T> pedir(pedido: Pedido, leer: suspend (Respuesta) -> T): T =
    withContext(Dispatchers.IO) {
      val direccion = NSURL.URLWithString(pedido.url) ?: throw IOException("Esa dirección no sirve")
      val r = NSMutableURLRequest(uRL = direccion)
      r.setHTTPMethod(pedido.metodo)
      pedido.cabeceras.forEach { (nombre, valor) -> r.setValue(valor, forHTTPHeaderField = nombre) }
      val cuerpo =
        pedido.cuerpo?.let { c ->
          r.setValue(c.tipo, forHTTPHeaderField = "Content-Type")
          disco.createDirectories(dePaso)
          (dePaso / NSUUID().UUIDString).also { a ->
            try {
              disco.sink(a).buffer().use(c.escribir)
            } catch (e: Throwable) {
              disco.delete(a)
              throw e
            }
          }
        }
      val tarea = if (cuerpo == null) sesion.dataTaskWithRequest(r) else sesion.uploadTaskWithRequest(r, fromFile = cuerpo.url)
      val linea = Linea(sigueSiLoMandan = pedido.metodo == "GET", currentCoroutineContext().job)
      oyente.poner(tarea, linea)
      try {
        conLaTarea(tarea) {
          val respuesta = linea.respuesta.await()
          val cabeceras = respuesta.allHeaderFields.entries.associate { "${it.key}".lowercase() to "${it.value}" }
          leer(Respuesta(respuesta.statusCode.toInt(), cabeceras, linea.buffer()))
        }
      } catch (e: IOException) {
        // Si fue por cancelar, no es que se haya ido el internet.
        currentCoroutineContext().ensureActive()
        throw e
      } finally {
        oyente.quitar(tarea)
        cuerpo?.let { disco.delete(it) }
      }
    }

  /** Al cancelar, o al terminar sin leerlo todo, la descarga se corta en vez de seguir gastando. */
  private suspend fun <T> conLaTarea(tarea: NSURLSessionTask, que: suspend () -> T): T = coroutineScope {
    val vigila =
      launch(start = CoroutineStart.UNDISPATCHED) {
        try {
          awaitCancellation()
        } finally {
          tarea.cancel()
        }
      }
    try {
      tarea.resume()
      que()
    } finally {
      vigila.cancel()
    }
  }
}

/** Lo que va llegando de un pedido. */
private class Linea(val sigueSiLoMandan: Boolean, private val trabajo: Job) : Source {
  val respuesta = CompletableDeferred<NSHTTPURLResponse>()
  val pedazos = Channel<NSData>(Channel.UNLIMITED)
  private val sobra = Buffer()

  fun terminar(error: NSError?) {
    val e = error?.let { IOException(it.localizedDescription) }
    respuesta.completeExceptionally(e ?: IOException("No contestó"))
    pedazos.close(e)
  }

  override fun read(sink: Buffer, byteCount: Long): Long {
    if (byteCount == 0L) return 0
    while (sobra.exhausted()) {
      val r = runBlocking { pedazos.receiveCatching() }
      val d = r.getOrNull()
      if (d != null) {
        sobra.write(d.enBytes())
        continue
      }
      trabajo.ensureActive()
      r.exceptionOrNull()?.let { throw it }
      return -1
    }
    return sobra.read(sink, byteCount)
  }

  override fun timeout() = Timeout.NONE

  override fun close() = Unit
}

private class Oyente : NSObject(), NSURLSessionDataDelegateProtocol {
  private val candado = NSLock()
  private val lineas = HashMap<ULong, Linea>()

  fun poner(t: NSURLSessionTask, l: Linea) = conCandado { lineas[t.taskIdentifier] = l }

  fun quitar(t: NSURLSessionTask) = conCandado { lineas.remove(t.taskIdentifier) }

  private fun de(t: NSURLSessionTask): Linea? = conCandado { lineas[t.taskIdentifier] }

  private fun <T> conCandado(que: () -> T): T {
    candado.lock()
    try {
      return que()
    } finally {
      candado.unlock()
    }
  }

  override fun URLSession(session: NSURLSession, dataTask: NSURLSessionDataTask, didReceiveResponse: NSURLResponse, completionHandler: (NSURLSessionResponseDisposition) -> Unit) {
    (didReceiveResponse as? NSHTTPURLResponse)?.let { de(dataTask)?.respuesta?.complete(it) }
    completionHandler(NSURLSessionResponseAllow)
  }

  override fun URLSession(session: NSURLSession, dataTask: NSURLSessionDataTask, didReceiveData: NSData) {
    de(dataTask)?.pedazos?.trySend(didReceiveData)
  }

  override fun URLSession(session: NSURLSession, task: NSURLSessionTask, didCompleteWithError: NSError?) {
    de(task)?.terminar(didCompleteWithError)
  }

  // Al subir, Google contesta 308 para decir «sigue»: no es ir a otra dirección.
  override fun URLSession(session: NSURLSession, task: NSURLSessionTask, willPerformHTTPRedirection: NSHTTPURLResponse, newRequest: NSURLRequest, completionHandler: (NSURLRequest?) -> Unit) {
    completionHandler(newRequest.takeIf { de(task)?.sigueSiLoMandan == true })
  }
}
