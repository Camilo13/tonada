package io.github.camilo13.tonada.iphone

import io.github.camilo13.tonada.cuenta.ArchivosDelAparato
import io.github.camilo13.tonada.cuenta.FallaDeCuenta
import io.github.camilo13.tonada.cuenta.Motivo
import io.github.camilo13.tonada.datos.Archivo
import io.github.camilo13.tonada.datos.ArchivoDeCancion
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.MusicaDelAparato
import io.github.camilo13.tonada.datos.limpio
import io.github.camilo13.tonada.datos.nombreYArtista
import io.github.camilo13.tonada.iphone.audio.Etiquetas
import io.github.camilo13.tonada.iphone.audio.etiquetasDeOpus
import io.github.camilo13.tonada.reglas.nombreLibre
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Source

internal val DE_AUDIO = setOf("mp3", "m4a", "aac", "opus", "ogg", "oga", "flac", "wav", "aif", "aiff", "caf", "amr", "m4b")

/**
 * La carpeta de Tonada en el iPhone: la que se ve en Archivos → En mi iPhone → Tonada. Aquí las apps no
 * ven los audios de las demás, así que toda la música está en ella: la que baja de la cuenta y la
 * que la persona pone.
 *
 * El iPhone le cambia la dirección a la carpeta con cada versión de la app. Por eso en la base queda
 * «Tonada/…», que es como se muestra, y la de verdad se arma al usarla ([rutaDe]).
 */
class Carpeta(
  private val disco: FileSystem,
  private val raiz: Path,
  /** Los bytes que quedan libres. */
  private val libre: () -> Long,
  /** Lo que ya se leyó de cada archivo, para no abrirlos todos cada vez. */
  private val yaLeido: Path?,
  /** Las etiquetas de lo que el iPhone sabe abrir solo. */
  private val etiquetasDelSistema: (Path) -> Etiquetas?,
) : MusicaDelAparato, ArchivosDelAparato {
  private val cambio = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

  fun rutaDe(c: Cancion): Path = rutaDe(c.rutaRelativa, c.nombreArchivo)

  internal fun rutaDe(rutaRelativa: String, nombre: String): Path = raiz / rutaRelativa.removePrefix(NOMBRE).trim('/') / nombre

  private fun relativa(carpeta: Path): String = if (carpeta == raiz) NOMBRE else "$NOMBRE${carpeta.relativeTo(raiz)}/"

  // ---------- Lo que hay ----------

  override suspend fun leer(): List<Archivo> =
    withContext(Dispatchers.IO) {
      disco.createDirectories(raiz)
      val antes = leidosAntes()
      val ahora = HashMap<String, Leido>()
      val archivos = mutableListOf<Archivo>()
      recorrer(raiz) { ruta ->
        val m = disco.metadataOrNull(ruta) ?: return@recorrer
        val donde = relativa(ruta.parent!!)
        val fecha = m.lastModifiedAtMillis ?: 0
        val tamano = m.size ?: 0
        val l = antes[donde + ruta.name]?.takeIf { it.tamano == tamano && it.fecha == fecha } ?: leer(ruta, tamano, fecha, m.createdAtMillis ?: fecha)
        ahora[donde + ruta.name] = l
        archivos += Archivo(null, donde, ruta.name, tamano, l.titulo, l.artista, l.album, 0, l.pista, l.duracionMs, l.agregada)
      }
      if (ahora != antes) recordar(ahora)
      archivos
    }

  override fun cambios(): Flow<Unit> = cambio

  /** Que se vuelva a mirar la carpeta: al volver a Tonada, o si llegó algo. */
  fun mirar() {
    cambio.tryEmit(Unit)
  }

  private fun recorrer(carpeta: Path, conCada: (Path) -> Unit) {
    for (r in disco.listOrNull(carpeta).orEmpty()) {
      // Lo que empieza por punto está a medias, o es del sistema.
      if (r.name.startsWith(".") || r == raiz / BUZON) continue
      if (disco.metadataOrNull(r)?.isDirectory == true) recorrer(r, conCada) else if (r.extension() in DE_AUDIO) conCada(r)
    }
  }

  /** Lo que diga el archivo o, si no se puede abrir, su nombre: que se vea, y que al tocarlo Tonada diga que no suena. */
  private fun leer(ruta: Path, tamano: Long, fecha: Long, creada: Long): Leido {
    val e = etiquetas(ruta) ?: Etiquetas()
    val (titulo, artista) = nombreYArtista(e.titulo, e.artista, ruta.name)
    return Leido(tamano, fecha, titulo, artista, e.album.limpio(), e.pista, e.duracionMs, minOf(creada, fecha))
  }

  fun etiquetas(ruta: Path): Etiquetas? = if (ruta.extension() in DE_OGG) disco.etiquetasDeOpus(ruta) else etiquetasDelSistema(ruta)

  @Serializable
  private data class Leido(
    val tamano: Long,
    val fecha: Long,
    val titulo: String,
    val artista: String,
    val album: String?,
    val pista: Int?,
    val duracionMs: Long,
    val agregada: Long,
  )

  private fun leidosAntes(): Map<String, Leido> =
    try {
      if (yaLeido != null && disco.exists(yaLeido)) Json.decodeFromString<Map<String, Leido>>(disco.read(yaLeido) { readUtf8() }) else emptyMap()
    } catch (_: IOException) {
      emptyMap()
    } catch (_: IllegalArgumentException) {
      emptyMap()
    }

  private fun recordar(leidos: Map<String, Leido>) {
    val donde = yaLeido ?: return
    try {
      disco.createDirectories(donde.parent!!)
      disco.write(donde) { writeUtf8(Json.encodeToString(leidos)) }
    } catch (_: IOException) {
      // Sin espacio: la próxima vez se leen de nuevo.
    }
  }

  // ---------- Lo que llega ----------

  fun caben(bytes: Long): Boolean = libre() >= bytes + RESERVA

  /** Pasa [de] a la carpeta con ese nombre o, si ya hay otro que se llama así, con un número. [en]: la carpeta donde estaba, si sigue. */
  fun meter(de: Path, nombre: String, en: String = NOMBRE): Path {
    val carpeta = rutaDe(en, "x").parent!!.takeIf(disco::exists) ?: raiz.also(disco::createDirectories)
    val libre = carpeta / nombreLibre(nombre.trimStart('.')) { disco.exists(carpeta / it) }
    disco.atomicMove(de, libre)
    return libre
  }

  /** Dónde quedó [ruta], para apuntarlo en la base. */
  fun archivoDe(cancionId: String, ruta: Path) = ArchivoDeCancion(cancionId, null, relativa(ruta.parent!!), ruta.name, disco.metadata(ruta).size ?: 0, 0, true)

  // ---------- Para la cuenta ----------

  /** Aquí todo es de Tonada. */
  override suspend fun esDeTonada(c: Cancion) = true

  override fun abrir(c: Cancion): Source? = rutaDe(c).takeIf(disco::exists)?.let(disco::source)

  override suspend fun comprobarQueCaben(bytes: Long) {
    if (!caben(bytes)) throw FallaDeCuenta(Motivo.APARATO_LLENO, "No hay espacio en el iPhone para bajar más música.")
  }

  override suspend fun guardar(cancionId: String, nombre: String, bajado: Path): ArchivoDeCancion =
    withContext(Dispatchers.IO) { archivoDe(cancionId, meter(bajado, nombre)) }

  companion object {
    const val NOMBRE = "Tonada/"

    /** Donde el iPhone deja lo que manda otra app. De ahí lo saca Tonada. */
    const val BUZON = "Inbox"
    private val DE_OGG = setOf("opus", "ogg", "oga")

    /** Lo que se le deja libre al resto del iPhone. */
    private const val RESERVA = 300L * 1024 * 1024
  }
}

internal fun Path.extension(): String = name.substringAfterLast('.', "").lowercase()
