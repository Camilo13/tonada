package io.github.camilo13.tonada.cuenta.google

import io.github.camilo13.tonada.cuenta.Almacen
import io.github.camilo13.tonada.cuenta.Aparato
import io.github.camilo13.tonada.cuenta.Clase
import io.github.camilo13.tonada.cuenta.Cuerpo
import io.github.camilo13.tonada.cuenta.FallaDeCuenta
import io.github.camilo13.tonada.cuenta.Guardado
import io.github.camilo13.tonada.cuenta.Internet
import io.github.camilo13.tonada.cuenta.Motivo
import io.github.camilo13.tonada.cuenta.Pedido
import io.github.camilo13.tonada.cuenta.PorSubir
import io.github.camilo13.tonada.cuenta.Respuesta
import io.github.camilo13.tonada.cuenta.parametros
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.Buffer
import okio.BufferedSink
import okio.BufferedSource
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.IOException
import okio.buffer
import okio.use

/** De quién es la cuenta y cuánto le cabe. [limite] es null si no tiene tope. */
@Serializable data class DuenoDeCuenta(val nombre: String = "", val correo: String = "", val limite: Long? = null, val usado: Long = 0)

/**
 * La cuenta en Google Drive: una carpeta «Tonada» con las canciones, que se pueden oír y descargar
 * desde la página de Drive, y un cuaderno por aparato.
 *
 * Qué es cada archivo va en sus `appProperties`, que solo ve Tonada: así da igual que la persona les
 * cambie el nombre o los mueva de carpeta. Se habla con la API directamente, sin librerías.
 */
class GoogleDrive(
  private val internet: Internet,
  private val permiso: PermisoDeGoogle,
  private val direcciones: DireccionesDeGoogle,
  /** Cuánto se espera la primera vez que algo falla; después, el doble. */
  private val esperaMs: Long = 1_000,
) : Almacen {
  private var carpeta: String? = null

  suspend fun dueno(): DuenoDeCuenta {
    val a = pedir<AcercaDe>("GET", "$ARCHIVOS_V3/about?" + parametros("fields" to "user(displayName,emailAddress),storageQuota(limit,usage)"))
    return DuenoDeCuenta(a.user.displayName, a.user.emailAddress, a.storageQuota.limit?.toLongOrNull(), a.storageQuota.usage.toLongOrNull() ?: 0)
  }

  override suspend fun listar(): List<Guardado> {
    val todos = mutableListOf<ArchivoDeDrive>()
    var pagina: String? = null
    do {
      val sigue = pagina?.let { arrayOf("pageToken" to it) }.orEmpty()
      val p = pedir<Pagina>("GET", "$ARCHIVOS?" + parametros("pageSize" to "1000", "spaces" to "drive", "fields" to "nextPageToken,files($CAMPOS)", *sigue))
      todos += p.files
      pagina = p.nextPageToken
    } while (pagina != null)
    carpeta = todos.filter { it.appProperties[QUE_ES] == CARPETA && !it.trashed }.minOfOrNull { it.id }
    return todos.mapNotNull { it.comoGuardado() }
  }

  override suspend fun subir(cancion: PorSubir, avance: (Long) -> Unit): Guardado {
    val datos =
      ArchivoNuevo(cancion.nombre, parents = listOf(carpeta()), appProperties = mapOf(QUE_ES to CANCION, SU_ID to cancion.id, SU_HUELLA to cancion.huella))
    val texto = JSON.encodeToString(datos).encodeUtf8()
    val tipo = tipoDe(cancion.nombre)
    var fallas = 0
    while (true) {
      val sesion =
        pedirCon("POST", "$SUBIDAS?" + parametros("uploadType" to "resumable", "fields" to CAMPOS), json(texto), mapOf("X-Upload-Content-Type" to tipo, "X-Upload-Content-Length" to "${cancion.tamano}")) { r ->
          r.cabeceras["location"] ?: throw FallaDeCuenta(Motivo.ESPERAR, "Google no dijo a dónde subir la canción.")
        }
      subirEn(sesion, cancion, tipo, avance)?.let { return it }
      // La sesión se perdió: otra, desde el principio.
      if (++fallas == INTENTOS) throw FallaDeCuenta(Motivo.ESPERAR, "Google no recibió la canción.")
      delay(esperaMs shl fallas)
    }
  }

  /** null si Google ya no reconoce la [sesion]. */
  private suspend fun subirEn(sesion: String, c: PorSubir, tipo: String, avance: (Long) -> Unit): Guardado? {
    var desde = 0L
    var fallas = 0
    while (true) {
      try {
        val cuerpo =
          Cuerpo(tipo, c.tamano - desde) { a ->
            c.abrir().buffer().use { fuente ->
              fuente.skip(desde)
              fuente.pasarA(a, c.tamano - desde) { van -> avance(desde + van) }
            }
          }
        val rango = if (desde == 0L) emptyMap() else mapOf("Content-Range" to "bytes $desde-${c.tamano - 1}/${c.tamano}")
        val (codigo, guardado) = conLlave("PUT", sesion, rango, cuerpo) { r -> r.codigo to r.takeIf { it.bien }?.let { leer<ArchivoDeDrive>(it.cuerpo) } }
        if (guardado != null) return guardado.comoGuardado(c.huella)
        if (codigo in 400..499 && codigo != 429) return null
      } catch (e: IOException) {
        if (fallas + 1 >= INTENTOS) throw FallaDeCuenta(Motivo.SIN_INTERNET, "Sin internet.", e)
      }
      if (++fallas == INTENTOS) throw FallaDeCuenta(Motivo.ESPERAR, "Google no recibió la canción.")
      delay(esperaMs shl fallas)
      // ¿Hasta dónde llegó?
      try {
        val (codigo, llego, guardado) =
          conLlave("PUT", sesion, mapOf("Content-Range" to "bytes */${c.tamano}"), Cuerpo(tipo, 0) {}) { r ->
            Triple(r.codigo, r.cabeceras["range"]?.substringAfterLast('-')?.toLongOrNull()?.plus(1) ?: 0L, r.takeIf { it.bien }?.let { leer<ArchivoDeDrive>(it.cuerpo) })
          }
        if (guardado != null) return guardado.comoGuardado(c.huella)
        if (codigo in 400..499 && codigo != 429) return null
        if (codigo == 308) desde = llego
      } catch (_: IOException) {
        // Todavía sin internet: se intenta otra vez.
      }
    }
  }

  override suspend fun bajar(g: Guardado, desde: Long, a: BufferedSink, avance: (Long) -> Unit) {
    var van = desde
    var fallas = 0
    while (van < g.tamano) {
      val antes = van
      try {
        pedirCon("GET", "$ARCHIVOS/${g.ref}?alt=media", null, if (van > 0) mapOf("Range" to "bytes=$van-") else emptyMap()) { r ->
          if (van > 0 && r.codigo == 200) r.cuerpo.skip(van)
          val pedazo = Buffer()
          while (true) {
            // Leer es de internet y se repite; escribir es del disco, y si falla no es lo mismo.
            val n = r.cuerpo.read(pedazo, PEDAZO)
            if (n < 0) break
            try {
              a.write(pedazo, n)
            } catch (e: IOException) {
              throw FallaDeCuenta(Motivo.OTRO, "No se pudo guardar en este aparato.", e)
            }
            van += n
            avance(van)
          }
        }
        if (van < g.tamano) throw IOException("Llegó incompleta")
      } catch (e: IOException) {
        if (van > antes) fallas = 0
        if (++fallas == INTENTOS) throw FallaDeCuenta(Motivo.SIN_INTERNET, "Sin internet.", e)
        delay(esperaMs shl fallas)
      }
    }
  }

  override suspend fun quitar(g: Guardado) = ponerEnPapelera(g, true)

  override suspend fun recuperar(g: Guardado) = ponerEnPapelera(g, false)

  private suspend fun ponerEnPapelera(g: Guardado, si: Boolean) {
    try {
      pedir<ArchivoDeDrive>("PATCH", "$ARCHIVOS/${g.ref}?" + parametros("fields" to "id"), json("{\"trashed\":$si}".encodeUtf8()))
    } catch (e: YaNoEsta) {
      // Ya la borraron del todo.
      if (!si) throw FallaDeCuenta(Motivo.OTRO, "Esa canción ya no está en Drive.", e)
    }
  }

  override suspend fun leerCuaderno(g: Guardado): String =
    repitiendo { pedirCon("GET", "$ARCHIVOS/${g.ref}?alt=media", null) { it.cuerpo.readUtf8() } }

  override suspend fun escribirCuaderno(aparato: Aparato, anterior: Guardado?, texto: String): Guardado {
    val contenido = texto.encodeUtf8()
    if (anterior != null) {
      try {
        val url = "$SUBIDAS/${anterior.ref}?" + parametros("uploadType" to "media", "fields" to CAMPOS)
        return pedir<ArchivoDeDrive>("PATCH", url, json(contenido)).comoGuardado(contenido.sha256().hex()) ?: error("sin id")
      } catch (_: YaNoEsta) {
        // Lo borraron: se hace otro.
      }
    }
    val datos =
      ArchivoNuevo("Cuaderno de ${aparato.nombre} (no borrar).json", parents = listOf(carpeta()), appProperties = mapOf(QUE_ES to CUADERNO, SU_ID to aparato.id))
    val juntos = Buffer()
    for (parte in listOf(JSON.encodeToString(datos).encodeUtf8(), contenido)) {
      juntos.writeUtf8("--$RAYA\r\nContent-Type: $DE_JSON\r\n\r\n").write(parte).writeUtf8("\r\n")
    }
    val todo = juntos.writeUtf8("--$RAYA--").readByteString()
    val cuerpo = Cuerpo("multipart/related; boundary=$RAYA", todo.size.toLong()) { it.write(todo) }
    return pedir<ArchivoDeDrive>("POST", "$SUBIDAS?" + parametros("uploadType" to "multipart", "fields" to CAMPOS), cuerpo).comoGuardado(contenido.sha256().hex())
      ?: error("sin id")
  }

  /** La carpeta «Tonada», creada la primera vez. [listar] ya la buscó. */
  private suspend fun carpeta(): String =
    carpeta
      ?: pedir<ArchivoDeDrive>("POST", "$ARCHIVOS?fields=id", json(JSON.encodeToString(ArchivoNuevo("Tonada", TIPO_CARPETA, null, mapOf(QUE_ES to CARPETA))).encodeUtf8()))
        .id
        .also { carpeta = it }

  // ---------- Hablar con Google ----------

  private suspend inline fun <reified T> pedir(metodo: String, url: String, cuerpo: Cuerpo? = null): T = repitiendo { pedirCon(metodo, url, cuerpo) { leer<T>(it.cuerpo) } }

  /** Si se corta el internet, se intenta otra vez: ninguno de estos pedidos hace daño repetido. */
  private suspend fun <T> repitiendo(hacer: suspend () -> T): T {
    var fallas = 0
    while (true) {
      try {
        return hacer()
      } catch (e: IOException) {
        if (++fallas == INTENTOS) throw FallaDeCuenta(Motivo.SIN_INTERNET, "Sin internet.", e)
        delay(esperaMs shl fallas)
      }
    }
  }

  /** Un pedido con el permiso puesto, que espera si Google lo pide. Lo que no salga bien sale como falla. */
  private suspend fun <T> pedirCon(metodo: String, url: String, cuerpo: Cuerpo?, cabeceras: Map<String, String> = emptyMap(), leer: suspend (Respuesta) -> T): T {
    // Java no sabe mandar PATCH: Google lo acepta así.
    val (deVerdad, extra) = if (metodo == "PATCH") "POST" to mapOf("X-HTTP-Method-Override" to "PATCH") else metodo to emptyMap()
    val completa = if (url.startsWith("/")) direcciones.drive + url else url
    var fallas = 0
    while (true) {
      val r = conLlave(deVerdad, completa, cabeceras + extra, cuerpo) { r -> if (r.bien) Result.success(leer(r)) else Result.failure(fallaDe(r.codigo, r.cuerpo.readUtf8())) }
      val falla = r.exceptionOrNull() ?: return r.getOrThrow()
      if ((falla as? FallaDeCuenta)?.motivo != Motivo.ESPERAR || ++fallas == INTENTOS) throw falla
      delay(esperaMs shl fallas)
    }
  }

  /** Si la llave venció antes de tiempo, con otra. */
  private suspend fun <T> conLlave(metodo: String, url: String, cabeceras: Map<String, String>, cuerpo: Cuerpo?, leer: suspend (Respuesta) -> T): T {
    var llave = permiso.llave()
    repeat(2) { vez ->
      var sirvio = true
      val r =
        internet.pedir(Pedido(metodo, url, cabeceras + ("Authorization" to "Bearer $llave"), cuerpo)) { r ->
          if (r.codigo == 401 && vez == 0) null.also { sirvio = false } else leer(r)
        }
      @Suppress("UNCHECKED_CAST") if (sirvio) return r as T
      llave = permiso.llave(otra = llave)
    }
    error("nunca llega")
  }

  private fun fallaDe(codigo: Int, texto: String): Exception {
    val error = runCatching { JSON.decodeFromString<ErrorDeDrive>(texto).error }.getOrNull()
    val razon = error?.errors?.firstOrNull()?.reason.orEmpty()
    return when {
      codigo == 401 -> FallaDeCuenta(Motivo.SIN_PERMISO, "El permiso de Google venció o se quitó. Entra otra vez.")
      codigo == 404 -> YaNoEsta()
      razon == "storageQuotaExceeded" -> FallaDeCuenta(Motivo.CUENTA_LLENA, "Tu Google Drive está lleno.")
      codigo == 429 || codigo >= 500 || "ateLimitExceeded" in razon -> FallaDeCuenta(Motivo.ESPERAR, "Google pidió esperar un poco ($codigo).")
      razon == "accessNotConfigured" -> FallaDeCuenta(Motivo.OTRO, "Falta prender «Google Drive API» en el proyecto de Google.")
      razon == "insufficientPermissions" -> FallaDeCuenta(Motivo.SIN_PERMISO, "Faltó darle permiso a Tonada para guardar su música en Drive.")
      else -> FallaDeCuenta(Motivo.OTRO, "Google respondió $codigo${if (razon.isEmpty()) "" else " ($razon)"}.")
    }
  }

  /** 404. No es una falla de internet: no se repite. */
  private class YaNoEsta : Exception("Ya no está en Drive")

  private fun ArchivoDeDrive.comoGuardado(huellaSabida: String? = null): Guardado? {
    val clase =
      when (appProperties[QUE_ES]) {
        CANCION -> Clase.CANCION
        CUADERNO -> Clase.CUADERNO
        else -> return null
      }
    val huella = sha256Checksum ?: huellaSabida ?: appProperties[SU_HUELLA] ?: return null
    return Guardado(id, clase, appProperties[SU_ID] ?: return null, name, size?.toLongOrNull() ?: 0, huella, trashed)
  }

  private companion object {
    const val ARCHIVOS_V3 = "/drive/v3"
    const val ARCHIVOS = "$ARCHIVOS_V3/files"
    const val SUBIDAS = "/upload/drive/v3/files"
    const val CAMPOS = "id,name,size,sha256Checksum,trashed,appProperties"
    const val TIPO_CARPETA = "application/vnd.google-apps.folder"
    const val DE_JSON = "application/json; charset=UTF-8"
    const val RAYA = "tonada-b1f0c7"
    const val INTENTOS = 4
    const val PEDAZO = 64L * 1024

    // En appProperties. No se cambian: así se reconoce lo que ya está en Drive.
    const val QUE_ES = "tonada"
    const val SU_ID = "id"
    const val SU_HUELLA = "huella"
    const val CARPETA = "carpeta"
    const val CANCION = "cancion"
    const val CUADERNO = "cuaderno"

    val JSON = Json {
      ignoreUnknownKeys = true
      explicitNulls = false
    }

    fun json(texto: ByteString) = Cuerpo(DE_JSON, texto.size.toLong()) { it.write(texto) }

    inline fun <reified T> leer(cuerpo: BufferedSource): T {
      val texto = cuerpo.readUtf8()
      try {
        return JSON.decodeFromString(texto)
      } catch (e: IllegalArgumentException) {
        throw FallaDeCuenta(Motivo.ESPERAR, "Google respondió algo que no se entiende.", e)
      }
    }

    /** Para que Drive la reconozca como música y se pueda oír en su página. */
    fun tipoDe(nombre: String): String =
      when (nombre.substringAfterLast('.', "").lowercase()) {
        "mp3" -> "audio/mpeg"
        "m4a",
        "aac" -> "audio/mp4"
        "opus",
        "ogg",
        "oga" -> "audio/ogg"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        else -> "application/octet-stream"
      }
  }
}

@Serializable private class ArchivoNuevo(val name: String, val mimeType: String? = null, val parents: List<String>? = null, val appProperties: Map<String, String>)

@Serializable
private class ArchivoDeDrive(
  val id: String,
  val name: String = "",
  val size: String? = null,
  val sha256Checksum: String? = null,
  val trashed: Boolean = false,
  val appProperties: Map<String, String> = emptyMap(),
)

@Serializable private class Pagina(val nextPageToken: String? = null, val files: List<ArchivoDeDrive> = emptyList())

@Serializable private class AcercaDe(val user: Usuario = Usuario(), val storageQuota: Cupo = Cupo())

@Serializable private class Usuario(val displayName: String = "", val emailAddress: String = "")

@Serializable private class Cupo(val limit: String? = null, val usage: String = "0")

@Serializable private class ErrorDeDrive(val error: Detalle) {
  @Serializable class Detalle(val errors: List<Razon> = emptyList())

  @Serializable class Razon(val reason: String = "")
}

/** Pasa hasta [cuantos] bytes, contando. */
private fun BufferedSource.pasarA(a: BufferedSink, cuantos: Long, avance: (Long) -> Unit) {
  var van = 0L
  val pedazo = Buffer()
  while (van < cuantos) {
    val n = read(pedazo, minOf(64L * 1024, cuantos - van))
    if (n < 0) throw IOException("El archivo se acortó mientras subía")
    a.write(pedazo, n)
    van += n
    avance(van)
  }
}
