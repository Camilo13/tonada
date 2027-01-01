package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.reglas.venceDireccion
import java.io.File
import java.io.IOException

/**
 * Lo que YouTube dijo de cada video (el nombre, el canal, las imágenes y la dirección del audio),
 * mientras sirve: YouTube da la dirección por unas 6 horas. Escuchar, bajar y dejar lista la
 * siguiente usan la misma lectura, así que bajar la que está sonando no le pregunta nada a
 * YouTube. Queda guardada en [carpeta], así que tampoco si Android cerró Tonada entretanto.
 *
 * Toda lectura nueva pasa por la [guardia], y si YouTube pide comprobar que no es un robot, se lo
 * cuenta. Bloquea: se llama fuera del hilo principal. Sin Android, para probarlo en el computador.
 */
class DireccionesDeAudio(
  private val leer: (String) -> Video,
  val guardia: Guardia = Guardia(),
  private val carpeta: File? = null,
  private val reloj: () -> Long = System::currentTimeMillis,
) {
  private class Guardada(val video: Video, val vence: Long)

  private val guardadas =
    object : LinkedHashMap<String, Guardada>(16, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Guardada>?) = size > GUARDADAS
    }

  /** Una por video a la vez: si escuchar y bajar piden la misma juntas, la segunda espera a la primera. */
  private val llaves = Array(16) { Any() }

  /** El video, de lo guardado o preguntándole a YouTube. Lanza NoSePudo como LectorDeYouTube, y SinTurno. */
  fun video(id: String, prioridad: Prioridad = Prioridad.ESCUCHAR, alEsperar: (Long) -> Unit = {}): Video {
    synchronized(llaves[Math.floorMod(id.hashCode(), llaves.size)]) {
      guardado(id)?.let { return it }
      val marca = guardia.turno(prioridad, alEsperar)
      val v =
        try {
          leer(id)
        } catch (e: NoSePudo) {
          when (e.motivo) {
            Motivo.ROBOT -> guardia.pidioComprobar()
            // Sin red el pedido casi siempre se queda en el celular: no gasta el turno.
            Motivo.SIN_INTERNET -> guardia.devolver(marca)
            else -> Unit
          }
          throw e
        }
      guardar(v)
      return v
    }
  }

  /** La pista de audio del video. */
  fun de(id: String, prioridad: Prioridad = Prioridad.ESCUCHAR): Pista = video(id, prioridad).audio

  /** YouTube ya no acepta la dirección que había: la próxima vez se pide otra. */
  fun olvidar(id: String) {
    synchronized(this) { guardadas.remove(id) }
    archivoDe(id)?.delete()
  }

  /** Lo guardado que todavía sirve, en la memoria o en el celular. */
  private fun guardado(id: String): Video? {
    val ahora = reloj()
    synchronized(this) { guardadas[id]?.takeIf { ahora < it.vence }?.let { return it.video } }
    val g = leerArchivo(id)?.takeIf { ahora < it.vence } ?: return null
    synchronized(this) { guardadas[id] = g }
    return g.video
  }

  private fun guardar(v: Video) {
    val g = Guardada(v, venceDireccion(v.audio.url, reloj()))
    synchronized(this) { guardadas[v.id] = g }
    escribirArchivo(g)
  }

  // ---------- En el celular: un archivo pequeño por video ----------

  private fun archivoDe(id: String): File? = carpeta?.let { File(it, id) }

  private fun escribirArchivo(g: Guardada) {
    val archivo = archivoDe(g.video.id) ?: return
    try {
      carpeta?.mkdirs()
      val temporal = File(archivo.path + ".tmp")
      temporal.writeText(lecturaComoTexto(g.video, g.vence))
      if (!temporal.renameTo(archivo)) temporal.delete()
      podar()
    } catch (_: IOException) {
      // Sin guardar en el celular sigue sirviendo en la memoria.
    } catch (_: SecurityException) {}
  }

  private fun leerArchivo(id: String): Guardada? {
    val archivo = archivoDe(id)?.takeIf { it.isFile } ?: return null
    return try {
      lecturaDeTexto(id, archivo.readText())?.let { (v, vence) -> Guardada(v, vence) }
    } catch (_: IOException) {
      null
    }
  }

  /** Se borran las vencidas y, si quedan demasiadas, las más viejas. */
  private fun podar() {
    val archivos = carpeta?.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: return
    if (archivos.size <= EN_EL_CELULAR) return
    val ahora = reloj()
    archivos.sortedBy { it.lastModified() }.forEachIndexed { i, f ->
      if (i < archivos.size - EN_EL_CELULAR || ahora - f.lastModified() > COMO_MUCHO_MS) f.delete()
    }
  }

  companion object {
    /** Una cola larga de «En internet» cabe de sobra. */
    private const val GUARDADAS = 100
    private const val EN_EL_CELULAR = 200
    private const val COMO_MUCHO_MS = 7 * 60 * 60 * 1000L
  }
}
