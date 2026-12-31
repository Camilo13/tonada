package io.github.camilo13.tonada.importar

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.parecida
import io.github.camilo13.tonada.reglas.CONEXION_LENTA_SIGO
import io.github.camilo13.tonada.reglas.DesdeNombre
import io.github.camilo13.tonada.reglas.ESPERANDO_TURNO
import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.reglas.Formato
import io.github.camilo13.tonada.reglas.TipoDeSpotify
import io.github.camilo13.tonada.reglas.buscandoEnYouTube
import io.github.camilo13.tonada.reglas.duracionesDeTramas
import io.github.camilo13.tonada.reglas.enlaceDeVideo
import io.github.camilo13.tonada.reglas.nombreDeVideo
import io.github.camilo13.tonada.reglas.nombreParaGuardar
import io.github.camilo13.tonada.reglas.porcentaje
import io.github.camilo13.tonada.reglas.textoBajando
import io.github.camilo13.tonada.reglas.textoEnPausa
import io.github.camilo13.tonada.reglas.tituloParaBuscar
import io.github.camilo13.tonada.youtube.BajadaPorPartes
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.ConexionHttp
import io.github.camilo13.tonada.youtube.DeSpotify
import io.github.camilo13.tonada.youtube.DireccionesDeAudio
import io.github.camilo13.tonada.youtube.LectorDeYouTube
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.Paciencia
import io.github.camilo13.tonada.youtube.Pista
import io.github.camilo13.tonada.youtube.Prioridad
import io.github.camilo13.tonada.youtube.SpotifyEnYouTube
import io.github.camilo13.tonada.youtube.Trozo
import io.github.camilo13.tonada.youtube.Video
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Cómo va lo que se está bajando de YouTube, para la tarjeta de arriba del reproductor. [nota] va
 * debajo si pasa algo («La conexión está lenta, sigo intentando…»).
 */
data class Bajada(val texto: String, val fraccion: Float?, val nota: String? = null)

/** Lo que pasó con un video: guardado, ya estaba, o por qué no se pudo. */
sealed interface Resultado {
  /** [esEsta] la reconoce en la biblioteca, ya leída otra vez. [video] es de dónde salió. */
  class Guardada(val esEsta: (Cancion) -> Boolean, val titulo: String, val video: String) : Resultado

  /** Ya hay una con el mismo audio: se pregunta antes de bajarla. [titulo] es el del video. */
  data class Tenia(val cancion: Cancion, val titulo: String) : Resultado

  /**
   * [sigueEnPausa]: YouTube pidió otra pausa después de esperar dos; ahí se deja. [deSpotify]: lo
   * que falló fue leer la canción en Spotify, no YouTube.
   */
  data class Fallo(val motivo: Motivo, val titulo: String?, val sigueEnPausa: Boolean = false, val deSpotify: Boolean = false) : Resultado

  /** La canción de Spotify no está en YouTube Music (ninguna se llama igual y dura lo mismo). */
  data class NoEsta(val titulo: String) : Resultado

  data object SinEspacio : Resultado
}

/**
 * Guarda en la carpeta «Tonada» la canción de un video de YouTube: pregunta por el video, baja el
 * audio (Opus, el mejor que da YouTube) y lo escribe en un .opus con el nombre, el artista y la
 * imagen del video como carátula. Sin volver a codificar: sale igual que en YouTube. Las de Spotify
 * se buscan primero en YouTube Music. Lo propio de cada aparato está en [DondeGuardar].
 */
class DesdeYouTube(
  private val aparato: DondeGuardar,
  /** Las mismas lecturas que usa escuchar en línea: bajar la que suena no le pregunta a YouTube. */
  private val direcciones: DireccionesDeAudio,
  private val leerDeSpotify: (EnlaceDeSpotify) -> DeSpotify,
  private val enYouTube: SpotifyEnYouTube,
  /** Lo que se le pide a internet; en las pruebas, de mentiras. */
  private val trozo: (url: String, desde: Long, hasta: Long) -> Trozo = ConexionHttp()::trozo,
  private val imagen: (Video) -> ByteArray? = LectorDeYouTube()::imagen,
  private val avance: (Bajada?) -> Unit,
) {
  private val partes by lazy {
    BajadaPorPartes(
      abrir = trozo,
      renovar = { renovar() },
      hayRed = aparato::hayRed,
    )
  }

  /** El video que baja ahora: la dirección nueva tras un 403 es de este. */
  @Volatile private var bajando: String? = null

  /**
   * Si YouTube pide una pausa, se espera a que termine y se sigue sola (hasta dos pausas: la de 10
   * y la de 30 minutos). La tarjeta dice a qué hora.
   */
  suspend fun guardar(id: String, conocidas: List<Cancion>, forzar: Boolean, nombre: DesdeNombre? = null): Resultado {
    var pausas = 0
    while (true) {
      val r = intentar(id, conocidas, forzar, nombre)
      val hasta = direcciones.guardia.pausaHasta()
      if (r !is Resultado.Fallo || r.motivo != Motivo.ROBOT || hasta == null) return r
      if (++pausas > PAUSAS) return Resultado.Fallo(Motivo.ROBOT, r.titulo, sigueEnPausa = true)
      avance(Bajada(textoEnPausa(r.titulo, aparato.hora(hasta)), null))
      // Un poco después de la hora, para no llegar justo antes.
      delay(hasta - System.currentTimeMillis() + 3_000)
    }
  }

  /**
   * Lo que se le pide a YouTube con [pedir] (buscar la de Spotify): si YouTube pidió una pausa, se
   * espera como en [guardar], hasta dos, en vez de fallar enseguida.
   *
   * @throws NoSePudo lo de [pedir], si no es una pausa o si ya fueron dos.
   */
  private suspend fun <T> esperandoLasPausas(titulo: String?, pedir: suspend () -> T): T {
    var pausas = 0
    while (true) {
      try {
        return pedir()
      } catch (e: NoSePudo) {
        val hasta = direcciones.guardia.pausaHasta()
        if (e.motivo != Motivo.ROBOT || hasta == null || ++pausas > PAUSAS) throw e
        avance(Bajada(textoEnPausa(titulo, aparato.hora(hasta)), null))
        delay(hasta - System.currentTimeMillis() + 3_000)
      }
    }
  }

  /**
   * Una canción de Spotify: su nombre, artista y duración (de [ya], o de la página de Spotify si
   * llegó por su enlace), si ya la tienes, la misma en YouTube Music y la bajada de esa.
   */
  suspend fun guardarDeSpotify(id: String, ya: CancionDeSpotify?, conocidas: List<Cancion>, forzar: Boolean): Resultado {
    val c =
      ya?.takeIf { it.duracionMs > 0 }
        ?: try {
          runInterruptible(Dispatchers.IO) { leerDeSpotify(EnlaceDeSpotify(TipoDeSpotify.CANCION, id)) }.canciones.first()
        } catch (e: NoSePudo) {
          return Resultado.Fallo(e.motivo, null, deSpotify = true)
        }
    // En toda la música, como con los videos: antes de gastar una búsqueda en YouTube.
    if (!forzar) parecida(conocidas, tituloParaBuscar(c.titulo), c.duracionMs)?.let { return Resultado.Tenia(it, c.titulo) }
    avance(Bajada(buscandoEnYouTube(c.titulo), null))
    val e =
      try {
        esperandoLasPausas(c.titulo) { enYouTube.video(c) }
      } catch (x: NoSePudo) {
        return Resultado.Fallo(x.motivo, c.titulo, sigueEnPausa = x.motivo == Motivo.ROBOT && direcciones.guardia.pausaHasta() != null)
      } ?: return Resultado.NoEsta(c.titulo)
    return guardar(e.id, conocidas, forzar, DesdeNombre(c.titulo, c.artista))
  }

  /** [nombre]: el que trae Spotify, si la canción llegó de ahí; si no, el que dice el video. */
  private suspend fun intentar(id: String, conocidas: List<Cancion>, forzar: Boolean, nombre: DesdeNombre?): Resultado {
    avance(Bajada(textoBajando(null, null), null))
    val video =
      try {
        leer(id)
      } catch (e: NoSePudo) {
        aparato.anotar("No se pudo leer el video: ${e.motivo} ${e.cause?.javaClass?.simpleName}")
        return Resultado.Fallo(e.motivo, null)
      }
    val (titulo, artista) = nombre ?: nombreDeVideo(video.titulo, video.canal)
    // Casi todos traen Opus; los que no, AAC, que se guarda en un .m4a.
    val formato = if (video.audio.opus) Formato.OPUS else Formato.M4A
    val destino = nombreParaGuardar(if (artista != null) "$artista - $titulo" else titulo, formato)
    // En toda la música, no solo en la carpeta «Tonada»: la de Snaptube se llama distinto.
    if (!forzar) parecida(conocidas, titulo, video.duracionMs)?.let { return Resultado.Tenia(it, titulo) }
    // El audio de paso y lo que queda guardado.
    if (!aparato.hayEspacioPara((video.audio.bytes ?: 0) * 2)) return Resultado.SinEspacio
    avance(Bajada(textoBajando(titulo, 0), 0f))
    val temporal = File(aparato.temporales, "youtube-$id.${if (formato == Formato.OPUS) "webm" else "m4a"}")
    try {
      bajando = id
      val trabajo = currentCoroutineContext()
      val comoVa = { f: Float -> avance(Bajada(textoBajando(titulo, (f * 100).toInt()), f)) }
      val deLoQueSono = runInterruptible { aparato.copiarLoQueSono(id, video.audio.bytes, temporal, comoVa) { trabajo.isActive } }
      if (!deLoQueSono) bajar(video, temporal, titulo)
      currentCoroutineContext().ensureActive()
      avance(Bajada("Guardando «$titulo»…", null))
      val caratula = runInterruptible { imagen(video) }?.let(aparato::caratula)
      // PURL: de qué video salió (como lo deja yt-dlp), para verlo en los detalles. El .m4a no la lleva.
      val etiquetas = listOfNotNull("TITLE" to titulo, artista?.let { "ARTIST" to it }, "PURL" to enlaceDeVideo(id))
      val esEsta =
        try {
          aparato.guardar(destino, formato) { salida ->
            if (formato == Formato.OPUS) pasarAOpus(temporal, salida, etiquetas, caratula) else pasarAM4a(temporal, salida, etiquetas, caratula, video.audio.kbps)
          }
        } catch (e: IllegalStateException) {
          return noSePudoArmar(formato, titulo, e)
        } catch (e: IllegalArgumentException) {
          return noSePudoArmar(formato, titulo, e)
        } catch (e: IOException) {
          return noSePudoArmar(formato, titulo, e)
        }
      return Resultado.Guardada(esEsta, titulo, id)
    } catch (e: NoSePudo) {
      aparato.anotar("No se pudo bajar el audio: ${e.motivo} ${e.cause?.javaClass?.simpleName}")
      return Resultado.Fallo(e.motivo, titulo)
    } catch (e: InterruptedIOException) {
      // Si fue porque cancelaron, esto lanza la cancelación; si no, fue la red.
      currentCoroutineContext().ensureActive()
      return Resultado.Fallo(if (aparato.hayRed()) Motivo.LENTA else Motivo.SIN_INTERNET, titulo)
    } finally {
      bajando = null
      temporal.delete()
    }
  }

  /** Sin el nombre ni la dirección: solo qué clase de falla fue. La cancelación no cuenta como falla. */
  private fun noSePudoArmar(formato: Formato, titulo: String, e: Exception): Resultado {
    if (e is CancellationException) throw e
    aparato.anotar("No se pudo armar el .${formato.extension}: ${e.javaClass.simpleName}")
    return Resultado.Fallo(Motivo.CAMBIO, titulo)
  }

  /**
   * La lectura, de lo guardado o de YouTube. Si falla la red: sin red, se espera hasta 20 s a que
   * vuelva; con red, se intenta hasta 3 veces («La conexión está lenta, sigo intentando…»).
   */
  private suspend fun leer(id: String): Video {
    var intentos = 0
    while (true) {
      try {
        return runInterruptible {
          direcciones.video(id, Prioridad.BAJAR) { avance(Bajada(textoBajando(null, null), null, ESPERANDO_TURNO)) }
        }
      } catch (e: NoSePudo) {
        if (e.motivo != Motivo.SIN_INTERNET) throw e
        if (!aparato.hayRed()) {
          if (withTimeoutOrNull(Paciencia.ESPERA_RED_MS) { while (!aparato.hayRed()) delay(500) } == null) throw e
        } else {
          if (++intentos >= INTENTOS_DE_LEER) throw NoSePudo(Motivo.LENTA, e)
          avance(Bajada(textoBajando(null, null), null, CONEXION_LENTA_SIGO))
          delay(2_000L * intentos)
        }
      }
    }
  }

  /** YouTube rechazó la dirección a la mitad de la bajada: se lee otra vez el video. */
  private fun renovar(): Pista {
    val id = bajando ?: throw NoSePudo(Motivo.CAMBIO)
    direcciones.olvidar(id)
    return direcciones.video(id, Prioridad.BAJAR).audio
  }

  private suspend fun bajar(video: Video, temporal: File, titulo: String) {
    var ultimo = -1
    var cuando = 0L
    val trabajo = currentCoroutineContext()
    var lenta = false
    var ultimaFraccion: Float? = 0f
    runInterruptible {
      partes.bajar(
        video.audio,
        temporal,
        seguir = { trabajo.isActive },
        alAvanzar = { hechos, total ->
          val p = porcentaje(hechos, total)
          val ahora = System.currentTimeMillis()
          // Cada punto, y no más de cuatro veces por segundo: la tarjeta y la notificación no se atoran.
          if (p != ultimo && ahora - cuando >= 250) {
            ultimo = p ?: -1
            cuando = ahora
            ultimaFraccion = p?.let { it / 100f }
            avance(Bajada(textoBajando(titulo, p), ultimaFraccion, if (lenta) CONEXION_LENTA_SIGO else null))
          }
        },
        alTardar = { si ->
          lenta = si
          avance(Bajada(textoBajando(titulo, ultimo.takeIf { it >= 0 }), ultimaFraccion, if (si) CONEXION_LENTA_SIGO else null))
        },
      )
    }
  }

  /** El Opus del WebM, paquete por paquete, al .opus con las etiquetas. */
  private fun pasarAOpus(origen: File, salida: OutputStream, etiquetas: List<Pair<String, String>>, caratula: ImagenDeCaratula?) =
    aparato.conPista(origen, Formato.OPUS) { pista ->
      val cabecera = checkNotNull(pista.configuracion) { "Sin cabecera" }
      EscritorOpus(salida, cabecera, etiquetas, caratula).use { escritor -> pista.cadaPaquete { paquete, _ -> escritor.escribir(paquete) } }
    }

  /**
   * El AAC del M4A de YouTube (que viene por fragmentos) a un .m4a de los de siempre, con las
   * etiquetas. Se lee dos veces: la primera para medir cada trama, que el índice va adelante.
   */
  private fun pasarAM4a(origen: File, salida: OutputStream, etiquetas: List<Pair<String, String>>, caratula: ImagenDeCaratula?, kbps: Int) {
    val tamanos = ArrayList<Int>(16_384)
    val tiempos = ArrayList<Long>(16_384)
    aparato.conPista(origen, Formato.M4A) { pista ->
      pista.cadaPaquete { trama, tiempoUs ->
        tamanos += trama.size
        tiempos += tiempoUs()
      }
    }
    check(tamanos.isNotEmpty()) { "No llegó audio" }
    aparato.conPista(origen, Formato.M4A) { pista ->
      val configuracion = checkNotNull(pista.configuracion) { "Sin configuración" }
      val duraciones = duracionesDeTramas(tiempos, pista.frecuencia)
      EscritorM4a(salida, configuracion, pista.frecuencia, pista.canales, tamanos.toIntArray(), duraciones, etiquetas, caratula, kbps).use { escritor ->
        pista.cadaPaquete { trama, _ -> escritor.escribir(trama) }
      }
    }
  }

  private companion object {
    const val PAUSAS = 2
    const val INTENTOS_DE_LEER = 3
  }
}
