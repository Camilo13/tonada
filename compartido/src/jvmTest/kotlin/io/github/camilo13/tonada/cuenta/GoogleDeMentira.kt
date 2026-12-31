package io.github.camilo13.tonada.cuenta

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.github.camilo13.tonada.cuenta.google.DireccionesDeGoogle
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.Executors
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.addJsonObject
import okio.ByteString.Companion.toByteString

/** Las partes de Google que usa Tonada, como las describe su documentación, en un servidor de este computador. */
class GoogleDeMentira : AutoCloseable {
  class Archivo(val id: String, var datos: JsonObject, var contenido: ByteArray, var enPapelera: Boolean = false)

  val archivos = LinkedHashMap<String, Archivo>()
  val pedidos = mutableListOf<String>()
  private val sesiones = HashMap<String, Pair<JsonObject, ByteArrayOutputStream>>()
  private var numero = 0

  // Lo que se puede dañar.
  /** Cierra la conexión después de recibir (o mandar) estos bytes de una canción, tantas veces. */
  var cortarTras = 0
  var cortes = 0
  var responder: Pair<Int, String>? = null
  var vecesQueResponde = 0
  var olvidarSesiones = false
  var llavesQueSirven = mutableSetOf<String>()
  var permisoQuitado = false

  /** Con quién habla: la clave de Tonada que Google conoce y la llave que le dio a la persona. */
  var cliente = "cliente"
    private set

  val larga
    get() = "larga de $cliente".takeIf { cliente != "cliente" } ?: "larga"
  var porPagina = 1000

  /** Lo que mandó Tonada al abrir el navegador. */
  var reto: String? = null

  private val servidor =
    HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
      executor = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
      createContext("/") { x ->
        try {
          synchronized(this@GoogleDeMentira) { atender(x) }
        } catch (e: Cortado) {
          // Sin responder: del otro lado se ve como si se hubiera ido el internet.
        } finally {
          x.close()
        }
      }
      start()
    }

  private class Cortado : Exception()

  private val base = "http://127.0.0.1:${servidor.address.port}"
  val direcciones = DireccionesDeGoogle("$base/entrar", "$base/token", base)

  override fun close() = servidor.stop(0)

  /** Tonada estrena otra clave: las llaves de la anterior no sirven, y lo que guardó con ella no se ve. */
  fun otraClave(nueva: String) =
    synchronized(this) {
      cliente = nueva
      archivos.clear()
      sesiones.clear()
      llavesQueSirven.clear()
    }

  private fun datosDe(texto: String?) =
    texto.orEmpty().split('&').filter { it.isNotEmpty() }.associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }

  private fun atender(x: HttpExchange) {
    val metodo = x.requestHeaders.getFirst("X-HTTP-Method-Override") ?: x.requestMethod
    val ruta = x.requestURI.path
    val q = datosDe(x.requestURI.rawQuery)
    pedidos += "$metodo $ruta"
    if (ruta == "/token") return token(x)
    if (x.requestHeaders.getFirst("Authorization")?.removePrefix("Bearer ") !in llavesQueSirven) return x.error(401, "authError")
    responder?.let { (codigo, razon) ->
      if (vecesQueResponde-- > 0) return x.error(codigo, razon)
      responder = null
    }
    val id = ruta.substringAfterLast("/files", "").removePrefix("/")
    when {
      ruta == "/drive/v3/about" ->
        x.json("""{"user":{"displayName":"Ana","emailAddress":"ana@ejemplo.com"},"storageQuota":{"limit":"16106127360","usage":"1024"}}""")
      ruta == "/subida" -> subida(x, q.getValue("sesion"))
      ruta.startsWith("/upload/") && metodo == "POST" && q["uploadType"] == "resumable" -> {
        val sesion = "s${++numero}"
        sesiones[sesion] = JSON.parseToJsonElement(x.texto()).jsonObject to ByteArrayOutputStream()
        x.responseHeaders["Location"] = "$base/subida?sesion=$sesion"
        x.sendResponseHeaders(200, -1)
      }
      ruta.startsWith("/upload/") && metodo == "POST" && q["uploadType"] == "multipart" -> {
        val raya = x.requestHeaders.getFirst("Content-Type").substringAfter("boundary=")
        val partes = x.texto().split("--$raya").drop(1).dropLast(1).map { it.substringAfter("\r\n\r\n").removeSuffix("\r\n") }
        x.json(crear(JSON.parseToJsonElement(partes[0]).jsonObject, partes[1].encodeToByteArray()))
      }
      ruta.startsWith("/upload/") && metodo == "PATCH" -> {
        val a = archivos[id] ?: return x.error(404, "notFound")
        a.contenido = x.requestBody.readBytes()
        x.json(a)
      }
      metodo == "POST" -> x.json(crear(JSON.parseToJsonElement(x.texto()).jsonObject, ByteArray(0)))
      metodo == "PATCH" -> {
        val a = archivos[id] ?: return x.error(404, "notFound")
        a.enPapelera = JSON.parseToJsonElement(x.texto()).jsonObject.getValue("trashed").jsonPrimitive.content == "true"
        x.json(a)
      }
      id.isEmpty() -> listar(x, q["pageToken"]?.toInt() ?: 0)
      q["alt"] == "media" -> entregar(x, archivos[id] ?: return x.error(404, "notFound"))
      else -> x.error(400, "badRequest")
    }
  }

  private fun crear(datos: JsonObject, contenido: ByteArray) = Archivo("f${++numero}", datos, contenido).also { archivos[it.id] = it }

  private fun listar(x: HttpExchange, desde: Int) {
    val todos = archivos.values.toList()
    val hasta = minOf(desde + porPagina, todos.size)
    x.json(
      buildJsonObject {
          if (hasta < todos.size) put("nextPageToken", "$hasta")
          putJsonArray("files") { todos.subList(desde, hasta).forEach { a -> add(comoJson(a)) } }
        }
        .toString()
    )
  }

  private fun comoJson(a: Archivo) = buildJsonObject {
    put("id", a.id)
    put("name", a.datos.getValue("name"))
    put("trashed", a.enPapelera)
    a.datos["appProperties"]?.let { put("appProperties", it) }
    // Drive no da tamaño ni huella de las carpetas.
    if (a.datos["mimeType"] == null) {
      put("size", "${a.contenido.size}")
      put("sha256Checksum", a.contenido.toByteString().sha256().hex())
    }
  }

  private fun HttpExchange.json(a: Archivo) = json(comoJson(a).toString())

  private fun subida(x: HttpExchange, sesion: String) {
    if (olvidarSesiones) {
      olvidarSesiones = false
      sesiones.clear()
    }
    val (datos, llego) = sesiones[sesion] ?: return x.error(404, "notFound")
    val rango = x.requestHeaders.getFirst("Content-Range")
    val largo = x.requestHeaders.getFirst("Content-Length").toLong()
    val total = rango?.substringAfter('/')?.toLong() ?: largo
    if (rango != null && !rango.startsWith("bytes */")) check(rango.substringAfter("bytes ").substringBefore('-').toInt() == llego.size()) { "empezó donde no era: $rango" }
    if (cortes > 0 && largo > cortarTras) {
      cortes--
      llego.write(x.requestBody.readNBytes(cortarTras))
      throw Cortado()
    }
    llego.write(x.requestBody.readBytes())
    if (llego.size().toLong() < total) {
      if (llego.size() > 0) x.responseHeaders["Range"] = "bytes=0-${llego.size() - 1}"
      x.sendResponseHeaders(308, -1)
    } else {
      sesiones.remove(sesion)
      x.json(crear(datos, llego.toByteArray()))
    }
  }

  private fun entregar(x: HttpExchange, a: Archivo) {
    val desde = x.requestHeaders.getFirst("Range")?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
    val pedazo = a.contenido.copyOfRange(desde, a.contenido.size)
    x.sendResponseHeaders(if (desde > 0) 206 else 200, pedazo.size.toLong().takeIf { it > 0 } ?: -1)
    if (cortes > 0 && pedazo.size > cortarTras) {
      cortes--
      x.responseBody.write(pedazo, 0, cortarTras)
      x.responseBody.flush()
      throw Cortado()
    }
    x.responseBody.write(pedazo)
  }

  private fun token(x: HttpExchange) {
    val d = datosDe(x.texto())
    if (d["client_id"] != cliente || d["client_secret"] != "secreto") return x.json("""{"error":"invalid_client","error_description":"The OAuth client was not found."}""", 401)
    if (d["refresh_token"].let { it != null && it != larga }) return x.json("""{"error":"unauthorized_client","error_description":"Unauthorized"}""", 401)
    val bien =
      when (d["grant_type"]) {
        "authorization_code" -> d["code"] == "el/código" && d.getValue("code_verifier").encodeToByteArray().toByteString().sha256().base64Url().trimEnd('=') == reto
        else -> !permisoQuitado
      }
    if (!bien) return x.json("""{"error":"invalid_grant"}""", 400)
    val corta = "corta${++numero}"
    llavesQueSirven += corta
    val larga = if (d["grant_type"] == "authorization_code") ""","refresh_token":"$larga"""" else ""
    x.json("""{"access_token":"$corta","expires_in":3599,"scope":"https://www.googleapis.com/auth/drive.file","token_type":"Bearer"$larga}""")
  }

  private fun HttpExchange.texto() = requestBody.readBytes().decodeToString()

  private fun HttpExchange.json(texto: String, codigo: Int = 200) {
    val b = texto.encodeToByteArray()
    responseHeaders["Content-Type"] = "application/json; charset=UTF-8"
    sendResponseHeaders(codigo, b.size.toLong())
    responseBody.write(b)
  }

  private fun HttpExchange.error(codigo: Int, razon: String) {
    requestBody.transferTo(java.io.OutputStream.nullOutputStream())
    json(buildJsonObject { putJsonObject("error") { putJsonArray("errors") { addJsonObject { put("reason", razon) } } } }.toString(), codigo)
  }

  private companion object {
    val JSON = Json
  }
}
