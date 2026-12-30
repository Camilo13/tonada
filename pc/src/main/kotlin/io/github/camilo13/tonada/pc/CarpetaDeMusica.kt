package io.github.camilo13.tonada.pc

import io.github.camilo13.tonada.datos.Archivo
import io.github.camilo13.tonada.datos.MusicaDelAparato
import io.github.camilo13.tonada.datos.limpio
import io.github.camilo13.tonada.datos.nombreYArtista
import io.github.camilo13.tonada.pc.audio.leerEtiquetas
import java.io.IOException
import java.nio.file.ClosedWatchServiceException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardWatchEventKinds.ENTRY_CREATE
import java.nio.file.StandardWatchEventKinds.ENTRY_DELETE
import java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY
import java.nio.file.WatchService
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.name
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.withContext

private val DE_AUDIO = setOf("mp3", "m4a", "aac", "opus", "ogg", "oga", "flac", "wav", "wma", "aif", "aiff", "ape", "wv", "amr", "mka")

/** Una carpeta del computador con todo lo que tiene adentro. [carpeta] cambia si se elige otra en Ajustes. */
class CarpetaDeMusica(private val carpeta: Flow<Path>) : MusicaDelAparato {
  private class Leido(val tamano: Long, val fecha: Long, val archivo: Archivo?)

  /** Lo que ya se leyó: abrir otra vez cada archivo tarda, y casi nunca cambian. */
  private val leidos = ConcurrentHashMap<Path, Leido>()

  override suspend fun leer(): List<Archivo>? {
    val raiz = carpeta.first()
    return withContext(Dispatchers.IO) {
      // Un disco desconectado no es que se hayan borrado todas: no se toca nada.
      if (!raiz.isDirectory()) return@withContext null
      val hay = audiosEn(raiz)
      val archivos = hay.map { (ruta, datos) -> async(LECTORES) { leido(ruta, datos) } }.awaitAll().filterNotNull()
      leidos.keys.retainAll(hay.map { it.first }.toSet())
      archivos
    }
  }

  private fun leido(ruta: Path, datos: BasicFileAttributes): Archivo? {
    val fecha = datos.lastModifiedTime().toMillis()
    leidos[ruta]?.takeIf { it.tamano == datos.size() && it.fecha == fecha }?.let { return it.archivo }
    val e = leerEtiquetas(ruta)
    val archivo =
      e?.let {
        val (titulo, artista) = nombreYArtista(e.titulo, e.artista, ruta.name)
        Archivo(
          numero = null,
          rutaRelativa = ruta.parent.toString().replace('\\', '/') + "/",
          nombreArchivo = ruta.name,
          tamano = datos.size(),
          titulo = titulo,
          artista = artista,
          album = e.album.limpio(),
          albumId = 0,
          pista = e.pista,
          duracionMs = e.duracionMs,
          agregada = minOf(datos.creationTime().toMillis(), fecha),
        )
      }
    leidos[ruta] = Leido(datos.size(), fecha, archivo)
    return archivo
  }

  @OptIn(ExperimentalCoroutinesApi::class) override fun cambios(): Flow<Unit> = carpeta.distinctUntilChanged().flatMapLatest(::vigilar)

  /** Mira la carpeta y las de adentro. */
  private fun vigilar(raiz: Path): Flow<Unit> =
    callbackFlow {
        trySend(Unit)
        val vigia: WatchService = raiz.fileSystem.newWatchService()
        fun mirar(desde: Path) {
          recorrer(desde) { d ->
            try {
              d.register(vigia, ENTRY_CREATE, ENTRY_DELETE, ENTRY_MODIFY)
            } catch (_: IOException) {
              // Linux tiene un tope de carpetas vigiladas: las que no quepan se ven al abrir.
            }
          }
        }
        thread(name = "Tonada: carpeta", isDaemon = true) {
          try {
            mirar(raiz)
            while (true) {
              val llave = vigia.take()
              // Al copiar un álbum llegan muchos avisos juntos: se espera a que se calmen.
              Thread.sleep(1_500)
              for (evento in llave.pollEvents()) {
                val nueva = (evento.context() as? Path)?.let { (llave.watchable() as Path).resolve(it) }
                if (evento.kind() == ENTRY_CREATE && nueva != null && nueva.isDirectory()) mirar(nueva)
              }
              llave.reset()
              trySend(Unit)
            }
          } catch (_: ClosedWatchServiceException) {
            // Se eligió otra carpeta o se cerró Tonada.
          } catch (_: InterruptedException) {}
        }
        awaitClose { vigia.close() }
      }
      .conflate()

  private companion object {
    val LECTORES = Dispatchers.IO.limitedParallelism(4)
  }
}

/** Dónde está el archivo de una canción en este computador. */
fun rutaDe(rutaRelativa: String, nombreArchivo: String): Path = Path.of(rutaRelativa, nombreArchivo)

private fun audiosEn(raiz: Path): List<Pair<Path, BasicFileAttributes>> = buildList {
  Files.walkFileTree(
    raiz,
    object : SimpleFileVisitor<Path>() {
      override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes) = if (dir != raiz && oculta(dir)) FileVisitResult.SKIP_SUBTREE else FileVisitResult.CONTINUE

      override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
        if (attrs.isRegularFile && file.extension.lowercase() in DE_AUDIO && !oculta(file)) add(file to attrs)
        return FileVisitResult.CONTINUE
      }

      // Una carpeta sin permiso no impide ver las demás.
      override fun visitFileFailed(file: Path, exc: IOException) = FileVisitResult.CONTINUE

      override fun postVisitDirectory(dir: Path, exc: IOException?) = FileVisitResult.CONTINUE
    },
  )
}

private fun recorrer(desde: Path, hacer: (Path) -> Unit) {
  Files.walkFileTree(
    desde,
    object : SimpleFileVisitor<Path>() {
      override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
        if (dir != desde && oculta(dir)) return FileVisitResult.SKIP_SUBTREE
        hacer(dir)
        return FileVisitResult.CONTINUE
      }

      override fun visitFileFailed(file: Path, exc: IOException) = FileVisitResult.CONTINUE

      override fun postVisitDirectory(dir: Path, exc: IOException?) = FileVisitResult.CONTINUE
    },
  )
}

private fun oculta(p: Path) = p.name.startsWith(".")
