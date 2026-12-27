package io.github.camilo13.tonada.importar

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.OsConstants
import android.util.Log
import androidx.core.content.ContextCompat
import io.github.camilo13.tonada.avisos.Avisos
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Preferencias
import io.github.camilo13.tonada.datos.nombreYArtista
import io.github.camilo13.tonada.datos.puedeLeerMusica
import io.github.camilo13.tonada.datos.yaLaConvirtio
import io.github.camilo13.tonada.datos.yaLaTiene
import io.github.camilo13.tonada.reglas.BYTES_PARA_RECONOCER
import io.github.camilo13.tonada.reglas.Caja
import io.github.camilo13.tonada.reglas.Contenido
import io.github.camilo13.tonada.reglas.EnFila
import io.github.camilo13.tonada.reglas.Formato
import io.github.camilo13.tonada.reglas.Llegada
import io.github.camilo13.tonada.reglas.NO_ES_DE_YOUTUBE
import io.github.camilo13.tonada.reglas.NO_HAY_ESPACIO
import io.github.camilo13.tonada.reglas.SE_CANCELO
import io.github.camilo13.tonada.reglas.SIN_PERMISO_PARA_GUARDAR
import io.github.camilo13.tonada.reglas.VIDEO_QUE_NO_SE_PUEDE
import io.github.camilo13.tonada.reglas.YOUTUBE_CAMBIO
import io.github.camilo13.tonada.reglas.YOUTUBE_PIDE_COMPROBAR
import io.github.camilo13.tonada.reglas.YOUTUBE_SIGUE_EN_PAUSA
import io.github.camilo13.tonada.reglas.avisoDeLlegada
import io.github.camilo13.tonada.reglas.enlaceDeVideo
import io.github.camilo13.tonada.reglas.idDeVideo
import io.github.camilo13.tonada.reglas.muyLenta
import io.github.camilo13.tonada.reglas.nombreParaGuardar
import io.github.camilo13.tonada.reglas.reconocer
import io.github.camilo13.tonada.reglas.sinInternet
import io.github.camilo13.tonada.reglas.textoBajando
import io.github.camilo13.tonada.reglas.textoGuardando
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.ServicioDeBajada
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Un video de YouTube que ya estaba: [enlace] para bajarlo igual, [titulo] el del video.
 * [deBuscar]: lo pidieron con ⬇ en Buscar, y si dicen que sí vuelve a la fila.
 */
data class Pregunta(val enlace: String, val titulo: String, val cancion: Cancion, val deBuscar: Boolean = false)

/** Lo que la pantalla tiene que mostrar mientras llega lo compartido y cuando termina. */
sealed interface Evento {
  data class Guardando(val texto: String) : Evento

  /**
   * Empezó a bajar un video de YouTube; cómo va está en [Importador.bajada]. Lo compartido lleva
   * a Inicio ([irAlInicio]); lo de Buscar no saca a la persona de donde está.
   */
  data class Bajando(val irAlInicio: Boolean) : Evento

  /**
   * [cancion] es la que suena con «Escuchar» (o enseguida, si era «Abrir con»). Si se cortó el
   * internet, [reintentar] trae el enlace para el botón «Reintentar» ([reintentarEnFila] si lo
   * pidieron desde Buscar: vuelve a la fila).
   */
  data class Listo(
    val texto: String,
    val ms: Long,
    val cancion: Cancion?,
    val abrir: Boolean,
    val reintentar: String? = null,
    val reintentarEnFila: EnFila? = null,
  ) : Evento

  /** Tocaron «Escuchar» en la notificación: suena enseguida, con el reproductor grande. */
  data class Escuchar(val cancion: Cancion) : Evento
}

/**
 * Guarda en Música/Tonada lo que comparten con Tonada, como hace la web (js/importar.js): los
 * audios tal cual y de los videos solo el sonido. Si ya estaba en la biblioteca no lo copia otra
 * vez. Corre en el alcance de la app, así que termina aunque se gire o se cierre la pantalla.
 */
class Importador(
  private val contexto: Context,
  private val biblioteca: Biblioteca,
  private val preferencias: Preferencias,
  private val alcance: CoroutineScope,
  private val avisos: Avisos,
) {
  private val canal = Channel<Evento>(Channel.UNLIMITED)

  /** Los avisos, en orden. Si la pantalla no está, esperan a que vuelva. */
  val eventos: Flow<Evento> = canal.receiveAsFlow()

  private val turno = Mutex()

  private val bajadaAhora = MutableStateFlow<Bajada?>(null)

  /** Lo que se está bajando de YouTube, o null. La tarjeta y la notificación lo muestran. */
  val bajada: StateFlow<Bajada?> = bajadaAhora

  private val preguntaAhora = MutableStateFlow<Pregunta?>(null)

  /** Un video que ya estaba en la música: la tarjeta pregunta si bajarlo igual. */
  val pregunta: StateFlow<Pregunta?> = preguntaAhora

  private val filaAhora = MutableStateFlow<List<EnFila>>(emptyList())

  /** Lo que se pidió con ⬇ en Buscar y no ha terminado, en orden (la que baja va primero). */
  val fila: StateFlow<List<EnFila>> = filaAhora

  private val bajandoAhora = MutableStateFlow<String?>(null)

  /** El id del video que baja ahora, o null. */
  val bajandoId: StateFlow<String?> = bajandoAhora

  private val guardadasAhora = MutableStateFlow<Set<String>>(emptySet())

  /** Los videos que se guardaron desde que se abrió Tonada: en Buscar dicen «Guardada». */
  val guardadas: StateFlow<Set<String>> = guardadasAhora

  /**
   * ⬇ en Buscar: a la fila, y baja cuando le toque. Si ya estaba en la fila, no pasa nada. Con
   * [forzar] se baja aunque ya la tengan (dijeron «Bajarla igual»).
   */
  fun guardarDeInternet(id: String, titulo: String, forzar: Boolean = false) {
    synchronized(filaAhora) {
      if (filaAhora.value.any { it.id == id }) return
      filaAhora.value = filaAhora.value + EnFila(id, titulo)
    }
    recordarFila()
    recibir(Pedido(emptyList(), abrir = false, texto = enlaceDeVideo(id), forzar = forzar, desdeBuscar = true))
  }

  /** Tocaron la que baja (se cancela) o una que espera (sale de la fila sin bajar). */
  fun quitarDeFila(id: String) {
    if (bajandoAhora.value == id) {
      cancelarBajada()
      return
    }
    sacarDeFila(id)
  }

  private fun sacarDeFila(id: String) {
    synchronized(filaAhora) { filaAhora.value = filaAhora.value.filterNot { it.id == id } }
    recordarFila()
  }

  private val guardandoFila = Mutex()

  /** Siempre la última: si dos cambios llegan juntos, gana el más nuevo. */
  private fun recordarFila() {
    alcance.launch(Dispatchers.IO) { guardandoFila.withLock { preferencias.guardarFila(filaAhora.value) } }
  }

  private val reanudada = AtomicBoolean(false)

  /** Al abrir: lo que quedó en la fila (HiOS cerró Tonada a la mitad) vuelve a bajar. Una vez por proceso. */
  fun reanudarFila() {
    if (!reanudada.compareAndSet(false, true)) return
    alcance.launch(Dispatchers.IO) { preferencias.leerFila().forEach { guardarDeInternet(it.id, it.titulo) } }
  }

  /** «Bajarla igual» o «No» en la tarjeta. */
  fun responder(bajar: Boolean) {
    val p = preguntaAhora.value ?: return
    preguntaAhora.value = null
    avisos.quitarPregunta()
    if (!bajar) return
    val id = idDeVideo(p.enlace)
    if (p.deBuscar && id != null) guardarDeInternet(id, p.titulo, forzar = true) else recibir(Pedido(emptyList(), abrir = false, texto = p.enlace, forzar = true))
  }

  /**
   * Lo mismo desde la notificación. Si Android cerró Tonada entretanto, la pregunta ya no está,
   * pero el enlace llega con el toque y se baja igual.
   */
  fun responderAviso(enlace: String, bajar: Boolean) {
    val p = preguntaAhora.value
    if (p != null && p.enlace == enlace) {
      responder(bajar)
    } else if (bajar) {
      recibir(Pedido(emptyList(), abrir = false, texto = enlace, forzar = true))
    }
  }

  /** «Escuchar» en la notificación de «Agregada a tu música». */
  fun escuchar(cancionId: String) {
    alcance.launch {
      // Recién abierta la app, la biblioteca tarda un instante en cargar.
      val c = withTimeoutOrNull(10_000) { biblioteca.vista.first { it?.cancion(cancionId) != null } }?.cancion(cancionId) ?: return@launch
      canal.trySend(Evento.Escuchar(c))
    }
  }

  private val youtube = DesdeYouTube(contexto, contexto.contenedor.direcciones, contexto.contenedor.cacheEnLinea, ::escribir, ::hayEspacio) { bajadaAhora.value = it }

  @Volatile private var trabajoDeYouTube: Job? = null

  fun recibir(pedido: Pedido) {
    alcance.launch(Dispatchers.IO) { turno.withLock { procesar(pedido) } }
  }

  /** El botón «Cancelar» de la tarjeta y de la notificación. */
  fun cancelarBajada() {
    trabajoDeYouTube?.cancel()
  }

  /** En Android 9 o antes, si la persona no dejó guardar archivos. */
  fun sinPermisoParaGuardar() {
    canal.trySend(Evento.Listo(SIN_PERMISO_PARA_GUARDAR, 10_000, null, false))
  }

  /** Lo que pasó con un archivo, con lo necesario para encontrarlo después en la biblioteca. */
  private sealed interface Paso {
    data class Guardada(val numero: Long, val titulo: String) : Paso

    data class Tenia(val cancion: Cancion) : Paso

    data class Otra(val llegada: Llegada) : Paso
  }

  private suspend fun procesar(p: Pedido) {
    if (Build.VERSION.SDK_INT < 29 && !puedeEscribir()) {
      sinPermisoParaGuardar()
      return
    }
    if (p.texto != null) {
      procesarEnlace(p.texto, p.forzar, p.desdeBuscar)
      return
    }
    // Sin el permiso de la música no se lee la biblioteca: se guarda igual y se verá al darlo.
    val leer = puedeLeerMusica(contexto)
    val conocidas =
      if (leer) {
        biblioteca.sincronizar()
        biblioteca.cancionesAhora()
      } else {
        emptyList()
      }
    val pasos =
      p.uris.mapIndexed { i, uri ->
        canal.trySend(Evento.Guardando(textoGuardando(i + 1, p.uris.size, p.abrir)))
        try {
          guardar(uri, conocidas)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          // Sin el nombre ni la dirección: solo qué clase de falla fue.
          Log.w(TAG, "No se pudo guardar un audio compartido: ${e.javaClass.simpleName}")
          Paso.Otra(if (faltaEspacio(e)) Llegada.SinEspacio else Llegada.NoLlego)
        }
      }
    val numeros = pasos.filterIsInstance<Paso.Guardada>().map { it.numero }.toSet()
    val nuevas =
      if (numeros.isNotEmpty() && leer) {
        biblioteca.sincronizar()
        biblioteca.cancionesAhora().filter { it.mediaStoreId in numeros }.associateBy { it.mediaStoreId }
      } else {
        emptyMap()
      }
    val llegadas =
      pasos.ifEmpty { listOf(Paso.Otra(Llegada.NoLlego)) }.map {
        when (it) {
          is Paso.Guardada -> Llegada.Nueva(nuevas[it.numero]?.titulo ?: it.titulo)
          is Paso.Tenia -> Llegada.YaEstaba(it.cancion.titulo)
          is Paso.Otra -> it.llegada
        }
      }
    val aviso = avisoDeLlegada(llegadas)
    val cancion =
      when (val una = pasos.singleOrNull()) {
        is Paso.Guardada -> nuevas[una.numero]
        is Paso.Tenia -> una.cancion
        else -> null
      }
    canal.trySend(Evento.Listo(aviso.texto, aviso.ms, cancion.takeIf { aviso.escuchar }, p.abrir))
  }

  /**
   * Un enlace compartido (de la app de YouTube) o una canción de Buscar ([desdeBuscar]): se baja
   * la canción y se guarda como las demás.
   */
  private suspend fun procesarEnlace(texto: String, forzar: Boolean, desdeBuscar: Boolean) {
    val id = idDeVideo(texto)
    if (id == null) {
      canal.trySend(Evento.Listo(NO_ES_DE_YOUTUBE, 8_000, null, false))
      return
    }
    // La quitaron de la fila mientras esperaba su turno.
    val enFila = filaAhora.value.firstOrNull { it.id == id }
    if (desdeBuscar && enFila == null) return
    // Compartieron otro: la pregunta de antes ya no aplica. Lo de la fila no la quita.
    if (!desdeBuscar) {
      preguntaAhora.value = null
      avisos.quitarPregunta()
    }
    bajadaAhora.value = Bajada(textoBajando(null, null), null)
    bajandoAhora.value = id
    trabajoDeYouTube = currentCoroutineContext()[Job]
    canal.trySend(Evento.Bajando(irAlInicio = !desdeBuscar))
    // Para que siga aunque salgan de Tonada y Android la mande al fondo.
    ServicioDeBajada.empezar(contexto)
    try {
      val leer = puedeLeerMusica(contexto)
      val conocidas =
        if (leer) {
          biblioteca.sincronizar()
          biblioteca.cancionesAhora()
        } else {
          emptyList()
        }
      val r = youtube.guardar(id, conocidas, forzar)
      // Si tocaron «Cancelar», la falla es por eso y no por el internet: gana el «no se guardó».
      if (r is Resultado.Fallo) currentCoroutineContext().ensureActive()
      val evento: Evento? =
        when (r) {
          is Resultado.Guardada -> {
            guardadasAhora.value = guardadasAhora.value + id
            val nueva =
              if (leer) {
                biblioteca.sincronizar()
                biblioteca.cancionesAhora().firstOrNull { it.mediaStoreId == r.numero }
              } else {
                null
              }
            val aviso = avisoDeLlegada(listOf(Llegada.Nueva(nueva?.titulo ?: r.titulo)))
            Evento.Listo(aviso.texto, aviso.ms, nueva, false)
          }
          is Resultado.Tenia -> {
            preguntaAhora.value = Pregunta(texto, r.titulo, r.cancion, deBuscar = desdeBuscar)
            null
          }
          Resultado.SinEspacio -> Evento.Listo(NO_HAY_ESPACIO, 8_000, null, false)
          is Resultado.Fallo ->
            when (r.motivo) {
              Motivo.SIN_INTERNET,
              Motivo.LENTA -> {
                val aviso = if (r.motivo == Motivo.LENTA) muyLenta(r.titulo) else sinInternet(r.titulo)
                if (enFila != null) {
                  Evento.Listo(aviso, 12_000, null, false, reintentarEnFila = enFila)
                } else {
                  Evento.Listo(aviso, 12_000, null, false, reintentar = texto)
                }
              }
              Motivo.NO_SE_PUEDE -> Evento.Listo(VIDEO_QUE_NO_SE_PUEDE, 10_000, null, false)
              // Sin «Reintentar»: reintentar es lo que alarga la pausa.
              Motivo.ROBOT -> Evento.Listo(if (r.sigueEnPausa) YOUTUBE_SIGUE_EN_PAUSA else YOUTUBE_PIDE_COMPROBAR, 10_000, null, false)
              Motivo.CAMBIO -> Evento.Listo(YOUTUBE_CAMBIO, 12_000, null, false)
            }
        }
      evento?.let { canal.trySend(it) }
      // Si ya no se ve Tonada, también con notificación (si se ve, Avisos no la pone).
      when {
        r is Resultado.Tenia -> preguntaAhora.value?.let(avisos::yaLaTienes)
        r is Resultado.Guardada && evento is Evento.Listo -> avisos.agregada(evento.texto, evento.cancion?.id)
        evento is Evento.Listo -> avisos.noSePudo(evento.texto)
      }
    } catch (e: CancellationException) {
      // «Cancelar» lo tocó la persona: no hace falta notificación.
      canal.trySend(Evento.Listo(SE_CANCELO, 4_000, null, false))
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "No se pudo guardar el video: ${e.javaClass.simpleName}")
      val motivo = if (faltaEspacio(e)) NO_HAY_ESPACIO else YOUTUBE_CAMBIO
      canal.trySend(Evento.Listo(motivo, 10_000, null, false))
      avisos.noSePudo(motivo)
    } finally {
      trabajoDeYouTube = null
      bajadaAhora.value = null
      bajandoAhora.value = null
      if (desdeBuscar) sacarDeFila(id)
    }
  }

  private suspend fun guardar(uri: Uri, conocidas: List<Cancion>): Paso {
    val (nombre, tamano) = datosDe(uri)
    if (tamano != null && tamano > MAXIMO_BYTES) return Paso.Otra(Llegada.NoSeReproduce)
    yaLaTiene(conocidas, tamano, nombre)?.let { return Paso.Tenia(it) }
    val flujo = contexto.contentResolver.openInputStream(uri) ?: return Paso.Otra(Llegada.NoLlego)
    return flujo.use {
      val cabecera = leerCabecera(it)
      if (cabecera.isEmpty()) return@use Paso.Otra(Llegada.NoLlego)
      when (val c = reconocer(cabecera)) {
        Contenido.NoEsAudio -> Paso.Otra(Llegada.NoEsAudio)
        is Contenido.Audio -> guardarAudio(uri, it, cabecera, c.formato, nombre, tamano, conocidas)
        is Contenido.EnCaja -> guardarCaja(it, cabecera, c.caja, nombre, tamano, conocidas)
      }
    }
  }

  /** MP3, AAC, OGG, Opus, FLAC, WAV y AMR: se copian tal cual. */
  private suspend fun guardarAudio(
    uri: Uri,
    flujo: InputStream,
    cabecera: ByteArray,
    formato: Formato,
    nombre: String?,
    tamano: Long?,
    conocidas: List<Cancion>,
  ): Paso {
    val destino = nombreParaGuardar(nombre, formato)
    val (titulo, artista) = etiquetas(destino) { it.setDataSource(contexto, uri) }
    if (tamano != null) yaLaTiene(conocidas, tamano, null, titulo, artista)?.let { return Paso.Tenia(it) }
    if (!hayEspacio(tamano ?: 0)) return Paso.Otra(Llegada.SinEspacio)
    val numero =
      escribir(destino, formato) { pfd ->
        ParcelFileDescriptor.AutoCloseOutputStream(pfd).use { salida ->
          salida.write(cabecera)
          flujo.copiarHasta(salida, MAXIMO_BYTES - cabecera.size)
        }
      }
    return Paso.Guardada(numero, titulo)
  }

  /** MP4, M4A, 3GP, WebM y MKV: si es video se guarda solo el sonido. */
  private suspend fun guardarCaja(
    flujo: InputStream,
    cabecera: ByteArray,
    caja: Caja,
    nombre: String?,
    tamano: Long?,
    conocidas: List<Cancion>,
  ): Paso {
    // El doble: la copia de paso y lo que queda guardado.
    if (!hayEspacio((tamano ?: 0) * 2)) return Paso.Otra(Llegada.SinEspacio)
    val temporal = File.createTempFile("compartido", ".tmp", contexto.cacheDir)
    try {
      temporal.outputStream().use { salida ->
        salida.write(cabecera)
        flujo.copiarHasta(salida, MAXIMO_BYTES - cabecera.size)
      }
      val pistas = mirar(temporal) ?: return Paso.Otra(Llegada.NoSeReproduce)
      val mime = pistas.formato.getString(MediaFormat.KEY_MIME).orEmpty()
      if (!hayDecodificador(mime)) return Paso.Otra(Llegada.NoSeReproduce)
      val esOpus = mime == MediaFormat.MIMETYPE_AUDIO_OPUS
      return when {
        // M4A (o un MP4 que solo trae sonido): se guarda tal cual.
        caja == Caja.MP4 && !pistas.hayVideo -> {
          val destino = nombreParaGuardar(nombre, Formato.M4A)
          val (titulo, artista) = etiquetas(destino) { it.setDataSource(temporal.path) }
          yaLaTiene(conocidas, temporal.length(), null, titulo, artista)?.let { return Paso.Tenia(it) }
          val numero = escribir(destino, Formato.M4A) { pfd -> ParcelFileDescriptor.AutoCloseOutputStream(pfd).use { s -> temporal.inputStream().use { it.copyTo(s) } } }
          Paso.Guardada(numero, titulo)
        }
        caja == Caja.MP4 && mime == MediaFormat.MIMETYPE_AUDIO_AAC ->
          guardarSonido(temporal, pistas, Formato.M4A, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4, nombre, conocidas)
        // El Opus de un WebM queda en .opus; el muxer de Ogg llegó en Android 10.
        esOpus && Build.VERSION.SDK_INT >= 29 ->
          guardarSonido(temporal, pistas, Formato.OPUS, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG, nombre, conocidas)
        else -> Paso.Otra(Llegada.NoSeReproduce)
      }
    } finally {
      temporal.delete()
    }
  }

  /** Saca la pista de sonido sin volver a codificarla: es rápido y no pierde calidad. */
  private suspend fun guardarSonido(
    temporal: File,
    pistas: Pistas,
    formato: Formato,
    salida: Int,
    nombre: String?,
    conocidas: List<Cancion>,
  ): Paso {
    val destino = nombreParaGuardar(nombre, formato)
    yaLaConvirtio(conocidas, destino, pistas.duracionMs)?.let { return Paso.Tenia(it) }
    val numero =
      try {
        escribir(destino, formato) { pfd -> copiarPista(temporal, pistas, pfd, salida) }
      } catch (e: IllegalStateException) {
        return Paso.Otra(Llegada.NoSeReproduce)
      } catch (e: IllegalArgumentException) {
        return Paso.Otra(Llegada.NoSeReproduce)
      }
    val (titulo, _) = etiquetas(destino) { it.setDataSource(temporal.path) }
    return Paso.Guardada(numero, titulo)
  }

  private class Pistas(val indice: Int, val formato: MediaFormat, val hayVideo: Boolean, val duracionMs: Long)

  private fun mirar(archivo: File): Pistas? {
    val extractor = MediaExtractor()
    return try {
      extractor.setDataSource(archivo.path)
      var indice = -1
      var formato: MediaFormat? = null
      var video = false
      for (i in 0 until extractor.trackCount) {
        val f = extractor.getTrackFormat(i)
        val mime = f.getString(MediaFormat.KEY_MIME).orEmpty()
        if (mime.startsWith("audio/") && indice < 0) {
          indice = i
          formato = f
        }
        if (mime.startsWith("video/")) video = true
      }
      val f = formato ?: return null
      val duracion = if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) / 1000 else 0
      Pistas(indice, f, video, duracion)
    } catch (e: IOException) {
      null
    } catch (e: RuntimeException) {
      null
    } finally {
      extractor.release()
    }
  }

  private fun copiarPista(origen: File, pistas: Pistas, destino: ParcelFileDescriptor, salida: Int) {
    val extractor = MediaExtractor()
    val muxer = MediaMuxer(destino.fileDescriptor, salida)
    try {
      extractor.setDataSource(origen.path)
      extractor.selectTrack(pistas.indice)
      val pista = muxer.addTrack(pistas.formato)
      muxer.start()
      val maximo =
        if (pistas.formato.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) pistas.formato.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 0
      val buffer = ByteBuffer.allocateDirect(maxOf(maximo, 256 * 1024))
      val info = MediaCodec.BufferInfo()
      while (true) {
        val n = extractor.readSampleData(buffer, 0)
        if (n < 0) break
        val clave = extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
        info.set(0, n, extractor.sampleTime, if (clave) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
        muxer.writeSampleData(pista, buffer, info)
        extractor.advance()
      }
      muxer.stop()
    } finally {
      try {
        muxer.release()
      } catch (e: RuntimeException) {
        // Ya falló antes; lo que importa es esa falla.
      }
      extractor.release()
    }
  }

  private fun hayDecodificador(mime: String): Boolean =
    MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { info ->
      !info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
    }

  /** El título y el artista como los vería la biblioteca: de las etiquetas o del nombre. */
  private fun etiquetas(nombreArchivo: String, fuente: (MediaMetadataRetriever) -> Unit): Pair<String, String> {
    val r = MediaMetadataRetriever()
    val (titulo, artista) =
      try {
        fuente(r)
        r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE) to r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
      } catch (e: RuntimeException) {
        null to null
      } finally {
        try {
          r.release()
        } catch (e: Exception) {
          // Nada que hacer.
        }
      }
    return nombreYArtista(titulo, artista, nombreArchivo)
  }

  private fun datosDe(uri: Uri): Pair<String?, Long?> =
    try {
      contexto.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
        if (!c.moveToFirst()) return@use null
        val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val t = c.getColumnIndex(OpenableColumns.SIZE)
        val nombre = if (n >= 0) c.getString(n) else null
        val tamano = if (t >= 0 && !c.isNull(t)) c.getLong(t).takeIf { it > 0 } else null
        nombre to tamano
      } ?: (null to null)
    } catch (e: RuntimeException) {
      // Algunas apps no dejan preguntar: se sigue sin nombre ni tamaño.
      null to null
    }

  private suspend fun escribir(nombre: String, formato: Formato, llenar: (ParcelFileDescriptor) -> Unit): Long =
    guardarEnMusica(contexto, nombre, formato.mime, llenar)

  private fun puedeEscribir(): Boolean =
    ContextCompat.checkSelfPermission(contexto, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

  private fun hayEspacio(bytes: Long): Boolean = hayEspacioPara(bytes)

  private companion object {
    const val TAG = "TonadaImportar"

    /** Un mix de tres horas en buena calidad pesa unos 400 MB; 2 GB es más que de sobra. */
    const val MAXIMO_BYTES = 2L * 1024 * 1024 * 1024
  }
}

private fun leerCabecera(flujo: InputStream): ByteArray {
  val b = ByteArray(BYTES_PARA_RECONOCER)
  var n = 0
  while (n < b.size) {
    val leidos = flujo.read(b, n, b.size - n)
    if (leidos < 0) break
    n += leidos
  }
  return b.copyOf(n)
}

private fun InputStream.copiarHasta(salida: OutputStream, maximo: Long) {
  val buffer = ByteArray(256 * 1024)
  var total = 0L
  while (true) {
    val n = read(buffer)
    if (n < 0) break
    total += n
    if (total > maximo) throw IOException("El archivo es demasiado grande")
    salida.write(buffer, 0, n)
  }
}

private fun faltaEspacio(e: Throwable): Boolean =
  generateSequence(e) { it.cause }.any {
    (it is ErrnoException && it.errno == OsConstants.ENOSPC) || it.message?.contains("ENOSPC") == true
  }
