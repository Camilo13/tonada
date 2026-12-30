package io.github.camilo13.tonada.pc

import io.github.camilo13.tonada.datos.Archivo
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.nio.file.Path
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.concurrent.ConcurrentHashMap
import kotlin.io.path.exists
import kotlin.io.path.inputStream
import kotlin.io.path.moveTo
import kotlin.io.path.outputStream

/**
 * Lo que decía cada archivo la última vez que se abrió. Abrirlos todos otra vez al prender la app
 * tarda, sobre todo en un disco viejo, y casi nunca cambian: si tiene el mismo tamaño y la misma
 * fecha, vale lo guardado. Si este archivo se daña o se borra, se vuelven a leer y ya.
 */
class LoYaLeido(private val donde: Path?) {
  /** [archivo] es null si ya se sabe que ese no se puede oír. */
  private class Leido(val tamano: Long, val fecha: Long, val archivo: Archivo?)

  private val leidos = ConcurrentHashMap<Path, Leido>()
  @Volatile private var cambio = false

  init {
    if (donde != null && donde.exists()) {
      try {
        DataInputStream(donde.inputStream().buffered()).use(::cargar)
      } catch (_: IOException) {
        leidos.clear()
      }
    }
  }

  fun oLeer(ruta: Path, tamano: Long, fecha: Long, leer: () -> Archivo?): Archivo? {
    leidos[ruta]?.takeIf { it.tamano == tamano && it.fecha == fecha }?.let { return it.archivo }
    return leer().also {
      leidos[ruta] = Leido(tamano, fecha, it)
      cambio = true
    }
  }

  /** Olvida las que ya no están y, si algo cambió, lo guarda. */
  fun quedarseCon(rutas: Set<Path>) {
    if (leidos.keys.retainAll(rutas)) cambio = true
    if (!cambio || donde == null) return
    cambio = false
    try {
      val nuevo = donde.resolveSibling("${donde.fileName}.nuevo")
      DataOutputStream(nuevo.outputStream().buffered()).use(::escribir)
      nuevo.moveTo(donde, REPLACE_EXISTING)
    } catch (_: IOException) {
      // Disco lleno: la próxima vez se leen de nuevo.
    }
  }

  private fun escribir(s: DataOutputStream) {
    s.writeInt(FORMATO)
    val todos = leidos.toMap()
    s.writeInt(todos.size)
    for ((ruta, l) in todos) {
      s.writeUTF(ruta.toString())
      s.writeLong(l.tamano)
      s.writeLong(l.fecha)
      s.writeBoolean(l.archivo != null)
      val a = l.archivo ?: continue
      s.writeUTF(a.titulo)
      s.writeUTF(a.artista)
      s.writeUTF(a.album.orEmpty())
      s.writeInt(a.pista ?: 0)
      s.writeLong(a.duracionMs)
      s.writeLong(a.agregada)
    }
  }

  private fun cargar(e: DataInputStream) {
    if (e.readInt() != FORMATO) return
    repeat(e.readInt()) {
      val ruta = Path.of(e.readUTF())
      val tamano = e.readLong()
      val fecha = e.readLong()
      val archivo =
        if (e.readBoolean()) {
          archivoEn(
            ruta,
            tamano,
            titulo = e.readUTF(),
            artista = e.readUTF(),
            album = e.readUTF().ifEmpty { null },
            pista = e.readInt().takeIf { it > 0 },
            duracionMs = e.readLong(),
            agregada = e.readLong(),
          )
        } else null
      leidos[ruta] = Leido(tamano, fecha, archivo)
    }
  }

  private companion object {
    const val FORMATO = 1
  }
}
