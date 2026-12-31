package io.github.camilo13.tonada.pc

import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.reglas.DatosDeEliminada
import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.escribirDatos
import io.github.camilo13.tonada.reglas.leerDatos
import io.github.camilo13.tonada.reglas.vencida
import java.io.IOException
import java.nio.file.FileSystemException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteExisting
import kotlin.io.path.deleteRecursively
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.reader
import kotlin.io.path.writer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** Una canción eliminada que todavía se puede recuperar. */
class Eliminada(val datos: DatosDeEliminada, internal val carpeta: Path) {
  internal val audio: Path
    get() = carpeta.resolve(AUDIO)
}

enum class ComoSeElimino {
  LISTA,
  /** No cabe en la papelera: la persona decide si la elimina del todo. */
  SIN_ESPACIO,
  NO_SE_PUDO,
}

/**
 * La papelera de Tonada en el computador, con las reglas de la del celular: el archivo pasa a [raiz],
 * con lo de Tonada, y a la semana se borra del todo. Al recuperarlo vuelve a donde estaba, y su fila
 * de la base se apunta a él: conserva el ♥, las escuchas y sus puestos en las listas.
 */
@OptIn(ExperimentalPathApi::class)
class Papelera(private val raiz: Path, private val musica: CarpetaTonada, private val biblioteca: Biblioteca, private val soltar: suspend (Cancion) -> Unit) {
  private val _eliminadas = MutableStateFlow<List<Eliminada>>(emptyList())

  /** Las que se pueden recuperar, la más reciente primero. */
  val eliminadas: StateFlow<List<Eliminada>> = _eliminadas.asStateFlow()

  /** Al abrir y una vez al día: borra del todo las de hace una semana. */
  suspend fun purgar() =
    withContext(Dispatchers.IO) {
      todas().filter { vencida(it.datos.eliminadaEn, ahoraMs()) }.forEach { it.carpeta.deleteRecursively() }
      _eliminadas.value = todas()
    }

  /** Sale de la cola y va a la papelera o, con [delTodo], se borra sin guardar nada. */
  suspend fun eliminar(c: Cancion, delTodo: Boolean = false): ComoSeElimino {
    val archivo = rutaDe(c.rutaRelativa, c.nombreArchivo)
    val como =
      try {
        if (!delTodo && !withContext(Dispatchers.IO) { cabe(archivo) }) return ComoSeElimino.SIN_ESPACIO
        // En Windows no se puede mover un archivo que está sonando.
        soltar(c)
        withContext(Dispatchers.IO) { if (delTodo) insistir { archivo.deleteExisting() } else guardar(c, archivo) }
        ComoSeElimino.LISTA
      } catch (_: IOException) {
        ComoSeElimino.NO_SE_PUDO
      }
    withContext(Dispatchers.IO) { _eliminadas.value = todas() }
    biblioteca.sincronizar()
    return como
  }

  /** Vuelve a donde estaba o, si esa carpeta ya no está, a la de Tonada. false si no se pudo. */
  suspend fun recuperar(cancionId: String): Boolean {
    val e = _eliminadas.value.firstOrNull { it.datos.cancionId == cancionId } ?: return false
    val d = e.datos
    val listo =
      try {
        // Sin sincronizar mientras tanto: si no, el archivo entraría como otra canción.
        biblioteca.sinSincronizar {
          val a = musica.guardar(d.nombreArchivo, en = Path.of(d.carpeta)) { Files.move(e.audio, it) }
          biblioteca.apuntar(d.cancionId, null, a.rutaRelativa, a.nombreArchivo, a.tamano)
        }
        withContext(Dispatchers.IO) { e.carpeta.deleteRecursively() }
        true
      } catch (_: IOException) {
        false
      }
    withContext(Dispatchers.IO) { _eliminadas.value = todas() }
    biblioteca.sincronizar()
    return listo
  }

  /** En el mismo disco no se copia nada. En otro, tiene que caber. */
  private fun cabe(archivo: Path): Boolean {
    raiz.createDirectories()
    val aqui = Files.getFileStore(raiz)
    return Files.getFileStore(archivo) == aqui || aqui.usableSpace >= Files.size(archivo) + RESERVA_EN_DISCO
  }

  private fun guardar(c: Cancion, archivo: Path) {
    val carpeta = raiz.resolve(c.id)
    carpeta.deleteRecursively()
    carpeta.createDirectories()
    try {
      // Primero de quién es: si algo se corta en la mitad, el audio sigue en su sitio.
      val d = DatosDeEliminada(c.id, c.titulo, c.artista, c.nombreArchivo, "audio/mpeg", c.rutaRelativa, c.tamano, c.duracionMs, ahoraMs())
      carpeta.resolve(DATOS).writer().use { escribirDatos(d, it) }
      insistir { Files.move(archivo, carpeta.resolve(AUDIO)) }
    } catch (e: IOException) {
      carpeta.deleteRecursively()
      throw e
    }
  }

  /** El reproductor puede tardar un instante en soltar el archivo. */
  private fun insistir(hacer: () -> Unit) {
    repeat(INTENTOS) {
      try {
        return hacer()
      } catch (e: NoSuchFileException) {
        throw e
      } catch (_: FileSystemException) {
        Thread.sleep(ESPERA_MS)
      }
    }
    hacer()
  }

  private fun todas(): List<Eliminada> =
    if (!raiz.isDirectory()) emptyList()
    else raiz.listDirectoryEntries().mapNotNull { carpeta -> leer(carpeta)?.let { Eliminada(it, carpeta) } }.sortedByDescending { it.datos.eliminadaEn }

  private fun leer(carpeta: Path): DatosDeEliminada? {
    if (!carpeta.resolve(DATOS).isRegularFile() || !carpeta.resolve(AUDIO).isRegularFile()) return null
    return try {
      carpeta.resolve(DATOS).reader().use(::leerDatos)
    } catch (_: IOException) {
      null
    }
  }

  private companion object {
    const val INTENTOS = 10
    const val ESPERA_MS = 150L
  }
}

private const val AUDIO = "audio"
private const val DATOS = "datos.properties"
