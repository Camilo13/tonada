package io.github.camilo13.tonada.iphone

import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.vencida
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.IOException
import okio.Path

/** Una canción eliminada que todavía se puede recuperar. */
@Serializable
data class Eliminada(val cancionId: String, val titulo: String, val artista: String, val nombreArchivo: String, val carpeta: String, val eliminadaEn: Long)

/**
 * La papelera de Tonada en el iPhone, con las reglas de la de Android y la del PC: el audio pasa a
 * [raiz], donde no se ve en Archivos, y a la semana se borra del todo. Al recuperarlo vuelve a donde
 * estaba y su fila de la base se apunta a él: conserva el ♥, las escuchas y sus puestos en las listas.
 */
class Papelera(
  private val disco: FileSystem,
  private val raiz: Path,
  private val carpeta: Carpeta,
  private val biblioteca: Biblioteca,
  private val ahora: () -> Long = ::ahoraMs,
  private val soltar: suspend (Cancion) -> Unit,
) {
  private val _eliminadas = MutableStateFlow<List<Eliminada>>(emptyList())

  /** Las que se pueden recuperar, la más reciente primero. */
  val eliminadas: StateFlow<List<Eliminada>> = _eliminadas.asStateFlow()

  /** Al abrir Tonada: borra del todo las de hace una semana. */
  suspend fun purgar() =
    withContext(Dispatchers.IO) {
      todas().filter { vencida(it.eliminadaEn, ahora()) }.forEach { disco.deleteRecursively(raiz / it.cancionId) }
      _eliminadas.value = todas()
    }

  /** Sale de la cola y va a la papelera. false si no se pudo: entonces todo sigue como estaba. */
  suspend fun eliminar(c: Cancion): Boolean {
    soltar(c)
    val listo =
      withContext(Dispatchers.IO) {
        val suya = raiz / c.id
        try {
          disco.deleteRecursively(suya)
          disco.createDirectories(suya)
          // Primero de quién es: si algo se corta en la mitad, el audio sigue en su sitio.
          disco.write(suya / DATOS) { writeUtf8(Json.encodeToString(Eliminada(c.id, c.titulo, c.artista, c.nombreArchivo, c.rutaRelativa, ahora()))) }
          // Es el mismo disco: no se copia nada.
          disco.atomicMove(carpeta.rutaDe(c), suya / AUDIO)
          true
        } catch (_: IOException) {
          borrar(suya)
          false
        } finally {
          _eliminadas.value = todas()
        }
      }
    biblioteca.sincronizar()
    return listo
  }

  /** Vuelve a donde estaba o, si esa carpeta ya no está, a la de Tonada. Su título, o null si no se pudo. */
  suspend fun recuperar(cancionId: String): String? {
    val e = _eliminadas.value.firstOrNull { it.cancionId == cancionId } ?: return null
    val listo =
      withContext(Dispatchers.IO) {
        try {
          // Sin sincronizar mientras tanto: si no, el archivo entraría como otra canción.
          biblioteca.sinSincronizar {
            val a = carpeta.archivoDe(e.cancionId, carpeta.meter(raiz / e.cancionId / AUDIO, e.nombreArchivo, e.carpeta))
            biblioteca.apuntar(e.cancionId, null, a.rutaRelativa, a.nombreArchivo, a.tamano)
          }
          borrar(raiz / e.cancionId)
          true
        } catch (_: IOException) {
          false
        } finally {
          _eliminadas.value = todas()
        }
      }
    biblioteca.sincronizar()
    return e.titulo.takeIf { listo }
  }

  private fun borrar(suya: Path) {
    try {
      disco.deleteRecursively(suya)
    } catch (_: IOException) {
      // Queda sin audio o sin datos: no se muestra, y no estorba.
    }
  }

  private fun todas(): List<Eliminada> = disco.listOrNull(raiz).orEmpty().mapNotNull(::leer).sortedByDescending { it.eliminadaEn }

  private fun leer(suya: Path): Eliminada? {
    if (!disco.exists(suya / DATOS) || !disco.exists(suya / AUDIO)) return null
    return try {
      Json.decodeFromString<Eliminada>(disco.read(suya / DATOS) { readUtf8() })
    } catch (_: IOException) {
      null
    } catch (_: IllegalArgumentException) {
      null
    }
  }

  private companion object {
    const val AUDIO = "audio"
    const val DATOS = "datos.json"
  }
}
