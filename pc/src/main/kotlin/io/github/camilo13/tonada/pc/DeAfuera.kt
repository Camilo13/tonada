package io.github.camilo13.tonada.pc

import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.reglas.Llegada
import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.avisoDeLlegada
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.fileSize
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Una canción que se abrió con Tonada sin estar en la música: suena desde donde está. */
private const val PREFIJO_SUELTA = "archivo:"

val Cancion.esSuelta: Boolean
  get() = id.startsWith(PREFIJO_SUELTA)

/** Lo que pasó al guardar. [canciones]: por la ruta de donde vino, la que quedó (o ya estaba) en tu música. */
class Guardadas(val texto: String, val canciones: Map<Path, Cancion>)

/** Los archivos que llegan de otra parte: «Abrir con Tonada», o arrastrados a la ventana. */
class DeAfuera(private val biblioteca: Biblioteca, private val nuestra: CarpetaTonada) {
  /** Para oírlos. Los que ya son de tu música, son esos mismos; los demás van sueltos. */
  suspend fun leer(rutas: List<Path>): List<Cancion> {
    val vista = biblioteca.vistaLista()
    return withContext(Dispatchers.IO) { audiosDe(rutas).take(MAXIMO).mapNotNull { deTuMusica(it, vista) ?: suelta(it) } }
  }

  /** Copia a la carpeta de Tonada los que falten. */
  suspend fun guardar(rutas: List<Path>): Guardadas {
    if (!nuestra.esta()) return Guardadas(NO_APARECE_LA_CARPETA, emptyMap())
    val vista = biblioteca.vistaLista()
    val copiadas = mutableMapOf<Path, Path>()
    val quedaron = mutableMapOf<Path, Cancion>()
    val llegadas =
      withContext(Dispatchers.IO) { audiosDe(rutas) }
        .map { ruta ->
          val ya = withContext(Dispatchers.IO) { deTuMusica(ruta, vista) ?: igualA(ruta, vista) }
          val suelta = if (ya == null) withContext(Dispatchers.IO) { suelta(ruta) } else null
          when {
            ya != null -> Llegada.YaEstaba(ya.titulo).also { quedaron[ruta] = ya }
            suelta == null -> Llegada.NoEsAudio
            !nuestra.cabe(suelta.tamano) -> Llegada.SinEspacio
            else ->
              try {
                val a = nuestra.guardar(ruta.name.trimStart('.')) { Files.copy(ruta, it) }
                copiadas[ruta] = rutaDe(a.rutaRelativa, a.nombreArchivo)
                Llegada.Nueva(suelta.titulo)
              } catch (_: IOException) {
                Llegada.NoLlego
              }
          }
        }
    if (copiadas.isNotEmpty()) {
      biblioteca.sincronizar()
      // La biblioteca las muestra un instante después de anotarlas.
      withTimeoutOrNull(ESPERA_MS) { biblioteca.vista.first { v -> v != null && copiadas.values.all { deTuMusica(it, v) != null } } }
        ?.let { ahora -> for ((de, a) in copiadas) deTuMusica(a, ahora)?.let { quedaron[de] = it } }
    }
    return Guardadas(textoDeLlegada(llegadas), quedaron)
  }

  /** De una carpeta, todos los de adentro. De lo demás, lo que se dio: si no es un audio, se dice. */
  private fun audiosDe(rutas: List<Path>): List<Path> = rutas.flatMap { r -> if (r.isDirectory()) audiosEn(r).map { it.first }.sorted() else listOf(r) }.distinct()

  private fun deTuMusica(ruta: Path, vista: Vista): Cancion? {
    val real = runCatching { ruta.toRealPath() }.getOrDefault(ruta)
    return vista.canciones.firstOrNull { it.nombreArchivo == ruta.name && rutaDe(it.rutaRelativa, it.nombreArchivo).let { suya -> suya == ruta || suya == real } }
  }

  /** La misma, byte por byte, aunque se llame distinto. */
  private fun igualA(ruta: Path, vista: Vista): Cancion? =
    try {
      val tamano = ruta.fileSize()
      vista.canciones.firstOrNull { it.tamano == tamano && rutaDe(it.rutaRelativa, it.nombreArchivo).let { suya -> suya.isRegularFile() && Files.mismatch(ruta, suya) < 0 } }
    } catch (_: IOException) {
      null
    }

  private fun suelta(ruta: Path): Cancion? {
    if (!ruta.isRegularFile()) return null
    val a = leerArchivo(ruta, ruta.fileSize(), agregada = ahoraMs()) ?: return null
    return Cancion(
      id = PREFIJO_SUELTA + ruta,
      numero = null,
      rutaRelativa = a.rutaRelativa,
      nombreArchivo = a.nombreArchivo,
      tamano = a.tamano,
      titulo = a.titulo,
      artista = a.artista,
      album = a.album,
      albumId = 0,
      pista = a.pista,
      duracionMs = a.duracionMs,
      agregada = a.agregada,
    )
  }

  private companion object {
    const val MAXIMO = 1_000
    const val ESPERA_MS = 5_000L
  }
}

const val NO_ES_UN_AUDIO = "Eso no es un audio que Tonada pueda oír."

/** Las palabras del celular, menos las que hablan de compartir o del celular. */
internal fun textoDeLlegada(llegadas: List<Llegada>): String {
  val sinEspacio = llegadas.count { it == Llegada.SinEspacio }
  return when {
    llegadas.all { it == Llegada.NoEsAudio } -> if (llegadas.size > 1) "Ninguno de esos archivos es un audio que Tonada pueda oír." else NO_ES_UN_AUDIO
    llegadas.all { it == Llegada.NoLlego } -> "No se pudo copiar a tu música."
    sinEspacio > 0 -> "No queda espacio en el disco: ${if (sinEspacio == 1) "1 canción no cupo" else "$sinEspacio canciones no cupieron"}."
    else -> avisoDeLlegada(llegadas).texto
  }
}
