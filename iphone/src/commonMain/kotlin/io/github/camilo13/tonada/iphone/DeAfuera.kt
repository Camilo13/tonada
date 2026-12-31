package io.github.camilo13.tonada.iphone

import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.reglas.Llegada
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.FileSystem
import okio.HashingSource
import okio.IOException
import okio.Path
import okio.blackholeSink
import okio.buffer
import okio.use

/** Lo que pasó con los que llegaron, y las canciones que quedaron en tu música (o que ya estaban). */
class LoQueLlego(val llegadas: List<Llegada>, val canciones: List<Cancion>)

/** Los audios que manda otra app («Abrir con Tonada», «Compartir») o que se eligen en Archivos: se copian a tu música. */
class DeAfuera(private val disco: FileSystem, private val dePaso: Path, private val carpeta: Carpeta, private val biblioteca: Biblioteca) {
  suspend fun guardar(rutas: List<Path>): LoQueLlego {
    val vista = biblioteca.vistaLista()
    val puestas = mutableListOf<Path>()
    val yaEstaban = mutableListOf<Cancion>()
    val llegadas =
      withContext(Dispatchers.IO) {
        rutas.map { ruta ->
          try {
            val tamano = disco.metadata(ruta).size ?: 0
            val igual = vista.canciones.firstOrNull { it.tamano == tamano && iguales(ruta, carpeta.rutaDe(it)) }
            val e = if (ruta.extension() in DE_AUDIO) carpeta.etiquetas(ruta) else null
            when {
              igual != null -> Llegada.YaEstaba(igual.titulo).also { yaEstaban += igual }
              ruta.extension() !in DE_AUDIO -> Llegada.NoEsAudio
              e == null -> Llegada.NoSeReproduce
              !carpeta.caben(tamano) -> Llegada.SinEspacio
              else -> {
                disco.createDirectories(dePaso)
                val copia = dePaso / ruta.name
                disco.copy(ruta, copia)
                val puesta = carpeta.meter(copia, ruta.name)
                puestas += puesta
                Llegada.Nueva(e.titulo ?: puesta.name.substringBeforeLast('.'))
              }
            }
          } catch (_: IOException) {
            Llegada.NoLlego
          }
        }
      }
    if (puestas.isEmpty()) return LoQueLlego(llegadas, yaEstaban)
    biblioteca.sincronizar()
    // La biblioteca las muestra un instante después de anotarlas.
    val nuevas =
      withTimeoutOrNull(ESPERA_MS) {
        val v = biblioteca.vista.first { v -> v != null && puestas.all { p -> v.canciones.any { carpeta.rutaDe(it) == p } } }!!
        puestas.map { p -> v.canciones.first { carpeta.rutaDe(it) == p } }
      }
    // El nombre que quedó: sale de las etiquetas o, si no trae, del archivo.
    var i = 0
    return LoQueLlego(llegadas.map { l -> if (l is Llegada.Nueva) Llegada.Nueva(nuevas?.getOrNull(i++)?.titulo ?: l.titulo) else l }, nuevas.orEmpty() + yaEstaban)
  }

  private fun iguales(una: Path, otra: Path): Boolean = disco.exists(otra) && huella(una) == huella(otra)

  private fun huella(ruta: Path): String =
    HashingSource.sha256(disco.source(ruta)).let { h ->
      h.buffer().use { it.readAll(blackholeSink()) }
      h.hash.hex()
    }

  private companion object {
    const val ESPERA_MS = 5_000L
  }
}
