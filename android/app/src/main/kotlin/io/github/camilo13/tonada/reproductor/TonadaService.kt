package io.github.camilo13.tonada.reproductor

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.ContentMetadataMutations
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.ConnectionResult
import androidx.media3.session.MediaSession.ConnectionResult.AcceptedResultBuilder
import androidx.media3.session.MediaSession.ControllerInfo
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.datos.DondeIba
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.UsoDeLaRed
import io.github.camilo13.tonada.reglas.direccionEnLinea
import io.github.camilo13.tonada.reglas.esEnLinea
import io.github.camilo13.tonada.reglas.idEnLinea
import io.github.camilo13.tonada.reglas.puedeUsarLaRed
import io.github.camilo13.tonada.reglas.tramoDeLaCola
import io.github.camilo13.tonada.reglas.videoEnLinea
import io.github.camilo13.tonada.ui.MainActivity
import io.github.camilo13.tonada.youtube.FuenteDeYouTube
import io.github.camilo13.tonada.youtube.Prioridad
import io.github.camilo13.tonada.youtube.conDatosMoviles
import io.github.camilo13.tonada.youtube.hayRed
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible

/**
 * El reproductor de Tonada. Vive en un servicio en primer plano, aparte de la pantalla: si
 * Android cierra la ventana, la música sigue y pasa sola a la siguiente. La notificación, la
 * pantalla bloqueada, los audífonos y el carro le hablan a este servicio.
 */
@OptIn(UnstableApi::class)
class TonadaService : MediaLibraryService() {
  private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private val biblioteca by lazy { contenedor.biblioteca }
  private val preferencias by lazy { contenedor.preferencias }

  private var sesion: MediaLibrarySession? = null
  private lateinit var jugador: ExoPlayer
  private lateinit var reglas: ReglasDeReproduccion
  private lateinit var contador: ContadorDeEscuchas
  private lateinit var temporizador: Temporizador
  private var favoritas: Set<String> = emptySet()
  /** El ♥ (null si suena una en línea, que no lo tiene) y el modo que muestran ahora los botones. */
  private var botonesPuestos: Pair<Boolean?, Modo>? = null

  /**
   * «Escuchar en línea con datos móviles», al día con los ajustes; null hasta que llegan. Lo lee
   * el hilo que carga el audio.
   */
  @Volatile private var enLineaConDatos: Boolean? = null
  private var guardadoPeriodico: Job? = null
  private var dejarLista: Job? = null
  private var traerElComienzo: Job? = null

  override fun onCreate() {
    super.onCreate()
    jugador =
      ExoPlayer.Builder(this)
        .setAudioAttributes(
          AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
          /* handleAudioFocus= */ true, // pausa en las llamadas y cuando otra app suena
        )
        .setHandleAudioBecomingNoisy(true) // pausa al desconectar los audífonos
        .setWakeMode(C.WAKE_MODE_LOCAL) // el celular no se duerme a mitad de canción
        // 2 minutos por delante en vez de 50 s: un Wi-Fi que falla a ratos no corta la canción en
        // línea. Empieza a sonar con 1 s cargado. Las del celular leen del archivo: no cambia nada.
        .setLoadControl(
          DefaultLoadControl.Builder()
            .setBufferDurationsMs(POR_DELANTE_MS, POR_DELANTE_MS, PARA_EMPEZAR_MS, PARA_SEGUIR_MS)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        )
        // Los archivos del celular como siempre; tonada-yt:// (en línea) lo lee FuenteDeYouTube.
        // Cualquier otra dirección de internet va también ahí, y esa no la abre.
        .setMediaSourceFactory(
          DefaultMediaSourceFactory(DefaultDataSource.Factory(this, enLineaConCache()))
            .setLoadErrorHandlingPolicy(FuenteDeYouTube.Reintentos())
        )
        .build()
    reglas =
      ReglasDeReproduccion(
        jugador,
        yaHayWifi = { conDatosMoviles(applicationContext) == false || enLineaConDatos == true },
        pausaHasta = { contenedor.guardia.pausaHasta() },
      ) {
        alCambiar()
      }
    contador =
      ContadorDeEscuchas(jugador, alcance, duracionDe = { biblioteca.cancion(it)?.duracionMs ?: 0 }) { id ->
        // Las que suenan en línea no cuentan: empiezan a contar cuando la guardas.
        if (!esEnLinea(id)) contenedor.alcance.launch { biblioteca.registrarReproduccion(id) }
      }
    temporizador = Temporizador(jugador, alcance) { a -> sesion?.setSessionExtras(Comandos.extrasDe(a)) }
    jugador.addListener(
      object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
          if (isPlaying) empezarGuardado() else detenerGuardado()
          if (isPlaying) programarLaSiguiente()
        }

        // Mientras suena una en línea, el Wi-Fi tampoco se duerme con la pantalla apagada. Con
        // las del celular no hace falta, y así no gasta batería de más.
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
          jugador.setWakeMode(if (esEnLinea(mediaItem?.mediaId)) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
          programarLaSiguiente()
        }
      }
    )
    sesion =
      MediaLibrarySession.Builder(this, jugador, Llamadas())
        .setSessionActivity(abrirApp())
        .setMediaButtonPreferences(botones())
        .build()
    alcance.launch { contenedor.preferencias.ajustesEnLinea.collect { enLineaConDatos = it.conDatos } }
    alcance.launch {
      biblioteca.vista.collect { v ->
        favoritas = v?.favoritas?.mapTo(HashSet()) { it.id }.orEmpty()
        refrescarBotones()
        if (v != null) ponerAlDia(v)
      }
    }
  }

  /**
   * Si la persona le cambió el nombre a una canción que está en la cola, la notificación, la
   * pantalla bloqueada y la cola lo muestran ya. Es el mismo archivo, así que sigue sonando.
   */
  private fun ponerAlDia(v: Vista) {
    for (i in 0 until jugador.mediaItemCount) {
      val item = jugador.getMediaItemAt(i)
      val c = v.cancion(item.mediaId) ?: continue
      val m = item.mediaMetadata
      if (m.title?.toString() != c.titulo || m.artist?.toString() != c.artista || m.albumTitle?.toString() != c.album) {
        reglas.sinTocarElOrden { jugador.replaceMediaItem(i, c.comoItem()) }
      }
    }
  }

  override fun onGetSession(controllerInfo: ControllerInfo): MediaLibrarySession? = sesion

  override fun onTaskRemoved(rootIntent: Intent?) {
    // Deslizar Tonada fuera de Recientes: si suena, sigue sonando (Media3 se encarga).
    guardar()
    super.onTaskRemoved(rootIntent)
  }

  override fun onDestroy() {
    guardar()
    detenerGuardado()
    contador.soltar()
    temporizador.soltar()
    reglas.soltar()
    sesion?.run {
      player.release()
      release()
    }
    sesion = null
    traerElComienzo?.cancel()
    alcance.cancel()
    super.onDestroy()
  }

  // ---------- Notificación ----------

  private fun idActual(): String? = jugador.currentMediaItem?.mediaId

  /**
   * Lo en línea pasa primero por lo que ya sonó (CacheEnLinea): si está, suena de ahí sin
   * internet; lo que falta se le pide a YouTube y queda guardado.
   */
  private fun enLineaConCache(): CacheDataSource.Factory {
    val cache = contenedor.cacheEnLinea.cache
    val youtube = FuenteDeYouTube.Factory(contenedor.direcciones, puedeUsarLaRed = ::redPermitida, hayRed = { hayRed(applicationContext) }, cache = cache)
    return CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(youtube).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
  }

  /** Antes de cada pedido de audio en línea: con datos móviles, solo si el ajuste lo deja. */
  private fun redPermitida(): UsoDeLaRed {
    val conDatos = conDatosMoviles(applicationContext)
    if (conDatos == false) return UsoDeLaRed.PUEDE
    // Si los ajustes todavía no han llegado (el servicio recién empieza), se leen aquí mismo: este
    // es el hilo que carga el audio, no el de la pantalla.
    val permitido = enLineaConDatos ?: runBlocking { contenedor.preferencias.ajustesEnLinea.first().conDatos }
    return puedeUsarLaRed(conDatos, permitido)
  }

  /** Una en línea no está en tu música: no puede tener ♥ hasta que la guardes. */
  private fun meGustaActual(): Boolean? = idActual().let { if (esEnLinea(it)) null else it in favoritas }

  private fun botones(): List<CommandButton> = listOfNotNull(meGustaActual()?.let(::botonMeGusta), botonModo(reglas.modo))

  /** Solo se cambian si cambió algo: cambiarlos de más hace parpadear la notificación. */
  private fun refrescarBotones() {
    val ahora = meGustaActual() to reglas.modo
    if (ahora == botonesPuestos) return
    botonesPuestos = ahora
    sesion?.setMediaButtonPreferences(botones())
  }

  private fun alCambiar() {
    refrescarBotones()
    guardar()
  }

  private fun abrirApp(): PendingIntent =
    PendingIntent.getActivity(
      this,
      0,
      Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

  // ---------- Dónde iba ----------

  private fun guardar() {
    if (!::jugador.isInitialized) return
    val n = jugador.mediaItemCount
    if (n == 0) return
    val items = (0 until n).map { jugador.getMediaItemAt(it) }
    val cola = items.map { it.mediaId }
    val enLinea = items.mapNotNull { it.enInternet() }.distinctBy { it.id }
    val d = DondeIba(cola, jugador.currentMediaItemIndex.coerceIn(0, n - 1), jugador.currentPosition, reglas.modo, enLinea)
    // En el alcance de la app, para que termine aunque el servicio se esté cerrando.
    contenedor.alcance.launch { preferencias.guardarDondeIba(d) }
  }

  private fun empezarGuardado() {
    if (guardadoPeriodico?.isActive == true) return
    guardadoPeriodico =
      alcance.launch {
        while (isActive) {
          delay(15_000)
          guardar()
        }
      }
  }

  private fun detenerGuardado() {
    guardadoPeriodico?.cancel()
    guardadoPeriodico = null
    guardar()
  }

  /**
   * A los 20 s de sonar una canción, si la siguiente es en línea, se deja lista: se le pregunta ya
   * a YouTube por ella y se traen sus primeros 30 s a lo que ya sonó. Así «Siguiente» suena de ahí
   * al instante, sin esperar la lectura ni los saltos del servidor del audio, y el resto llega
   * mientras tanto. Solo si la red se puede usar (Wi-Fi, o datos si se dejaron) y si la guardia
   * tiene lugar; si no, se lee al llegar, como antes.
   */
  private fun programarLaSiguiente() {
    dejarLista?.cancel()
    // Si ya está sonando la que se estaba trayendo, sigue el reproductor por su cuenta.
    traerElComienzo?.cancel()
    val indice = jugador.currentMediaItemIndex
    dejarLista =
      alcance.launch {
        delay(DEJAR_LISTA_MS)
        if (!jugador.isPlaying || jugador.currentMediaItemIndex != indice) return@launch
        val siguiente = jugador.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET } ?: return@launch
        val video = videoEnLinea(jugador.getMediaItemAt(siguiente).mediaId) ?: return@launch
        traerElComienzo = alcance.launch(Dispatchers.IO) { traerLaSiguiente(video) }
      }
  }

  private suspend fun traerLaSiguiente(video: String) {
    if (redPermitida() != UsoDeLaRed.PUEDE) return
    val cache = contenedor.cacheEnLinea.cache
    val clave = direccionEnLinea(video)
    if (cache.isCached(clave, 0, COMIENZO_BYTES)) return
    try {
      // Si ya se leyó, sale de lo guardado sin preguntarle nada a YouTube.
      val audio = contenedor.direcciones.video(video, Prioridad.PREVIA).audio
      val largo = audio.bytes?.let { minOf(it, COMIENZO_BYTES) } ?: COMIENZO_BYTES
      val pedazo = DataSpec.Builder().setUri(clave).setLength(largo).build()
      runInterruptible { CacheWriter(enLineaConCache().createDataSource(), pedazo, null, null).cache() }
      // Cuánto pesa entero: si al sonar YouTube diera otro archivo, se nota y no se mezclan.
      audio.bytes?.let { bytes ->
        val cambios = ContentMetadataMutations()
        ContentMetadataMutations.setContentLength(cambios, bytes)
        cache.applyContentMetadataMutations(clave, cambios)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      // Sin turno, sin internet o lo que sea: se lee al llegar, como antes.
    }
  }

  /**
   * Arma la cola guardada, en pausa. Devuelve false si no había nada o ya no existe ninguna
   * canción. Si mientras la buscaba ya se puso otra cola (tocaron una canción), deja esa.
   */
  private suspend fun restaurar(): Boolean {
    val d = preferencias.leerDondeIba() ?: return false
    val items = itemsDe(d) ?: return false
    if (jugador.mediaItemCount > 0) return true
    reglas.colaNueva()
    jugador.setMediaItems(items.mediaItems, items.startIndex, items.startPositionMs)
    reglas.ponerModo(d.modo)
    return true
  }

  private suspend fun itemsDe(d: DondeIba): MediaItemsWithStartPosition? {
    biblioteca.sincronizarSiHaceFalta()
    // Las en línea vuelven con su nombre y su imagen; la dirección del audio se pide al sonar.
    val enLinea = d.enLinea.associateBy { idEnLinea(it.id) }
    val items = d.cola.mapNotNull { id -> if (esEnLinea(id)) enLinea[id]?.comoItem() else biblioteca.cancion(id)?.comoItem() }
    if (items.isEmpty()) return null
    val sonaba = d.cola[d.indice]
    val idQueSonaba = if (esEnLinea(sonaba)) sonaba else biblioteca.cancion(sonaba)?.id
    val indice = items.indexOfFirst { it.mediaId == idQueSonaba }
    // Si la que sonaba ya no está, se empieza la cola desde el principio.
    return if (indice >= 0) MediaItemsWithStartPosition(items, indice, d.posicionMs)
    else MediaItemsWithStartPosition(items, 0, 0)
  }

  private suspend fun mezclarTodo(): Boolean {
    val todas = biblioteca.sincronizarSiHaceFalta().canciones
    if (todas.isEmpty()) return false
    reglas.colaNueva()
    jugador.setMediaItems(todas.map { it.comoItem() }, todas.indices.random(), 0)
    reglas.ponerModo(Modo.ALEATORIO)
    return true
  }

  /** «Que suene después» y «Añadir a la cola». Si no suena nada, suenan esas, desde la primera. */
  private suspend fun meter(ids: List<String>, despues: Boolean): Boolean {
    biblioteca.sincronizarSiHaceFalta()
    val items = ids.mapNotNull { biblioteca.cancion(it)?.comoItem() }
    if (items.isEmpty()) return false
    if (jugador.mediaItemCount == 0) {
      reglas.colaNueva()
      jugador.setMediaItems(items, 0, 0)
      jugador.prepare()
      jugador.play()
    } else {
      reglas.insertar(items, despues)
    }
    return true
  }

  // ---------- Lo que piden los controles ----------

  private inner class Llamadas : MediaLibrarySession.Callback {
    // Cualquier app puede conectarse al reproductor. Las órdenes propias de Tonada (♥, modo,
    // mezclar) solo las reciben Android (notificación, pantalla bloqueada, Bluetooth), las apps
    // con permiso de controlar música y la propia Tonada. Las demás solo play, pausa y demás.
    override fun onConnectAsync(session: MediaSession, controller: ControllerInfo): ListenableFuture<ConnectionResult> {
      val base = ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
      val comandos = if (controller.isTrusted) base.buildUpon().apply { Comandos.todos.forEach { add(it) } }.build() else base
      val resultado = AcceptedResultBuilder(session, controller).setAvailableSessionCommands(comandos)
      // Quien se conecta ya sabe si hay un temporizador puesto.
      if (controller.isTrusted) resultado.setSessionExtras(Comandos.extrasDe(temporizador.estado))
      return Futures.immediateFuture(resultado.build())
    }

    // Al abrir Tonada, la canción donde iba aparece en el reproductor (en pausa), como en la
    // web. No suena hasta que toquen play.
    override fun onPostConnect(session: MediaSession, controller: ControllerInfo) {
      val esLaPantalla = controller.packageName == packageName && controller.connectionHints.getBoolean(Comandos.PISTA_PANTALLA)
      if (esLaPantalla && jugador.mediaItemCount == 0) alcance.launch { restaurar() }
    }

    override fun onCustomCommand(
      session: MediaSession,
      controller: ControllerInfo,
      customCommand: SessionCommand,
      args: Bundle,
    ): ListenableFuture<SessionResult> =
      when (customCommand.customAction) {
        Comandos.ME_GUSTA -> {
          // Una en línea no está en tu música: no puede tener ♥ hasta que la guardes.
          val id = idActual()?.takeUnless(::esEnLinea)
          if (id != null) contenedor.alcance.launch { biblioteca.alternarFavorita(id) }
          listo()
        }
        Comandos.MODO -> {
          reglas.ponerModo(reglas.modo.siguienteEnBoton())
          listo()
        }
        Comandos.PONER_MODO -> {
          reglas.ponerModo(Modo.leer(args.getString(Comandos.ARG_MODO)))
          listo()
        }
        Comandos.APAGAR -> {
          val minutos = args.getInt(Comandos.ARG_MINUTOS).coerceIn(0, 24 * 60)
          if (minutos > 0) temporizador.programar(minutos) else temporizador.alTerminarLaCancion()
          listo()
        }
        Comandos.QUITAR_APAGADO -> {
          temporizador.quitar()
          listo()
        }
        Comandos.REANUDAR ->
          alcance.future {
            if (jugador.mediaItemCount == 0 && !restaurar() && !mezclarTodo()) {
              SessionResult(SessionError.ERROR_INVALID_STATE)
            } else {
              jugador.prepare()
              jugador.play()
              SessionResult(SessionResult.RESULT_SUCCESS)
            }
          }
        Comandos.MEZCLAR_TODO ->
          alcance.future {
            if (!mezclarTodo()) {
              SessionResult(SessionError.ERROR_INVALID_STATE)
            } else {
              jugador.prepare()
              jugador.play()
              SessionResult(SessionResult.RESULT_SUCCESS)
            }
          }
        Comandos.SONAR_DESPUES,
        Comandos.A_LA_COLA ->
          alcance.future {
            val ids = args.getStringArray(Comandos.ARG_IDS)?.toList().orEmpty().take(MAXIMO_A_LA_VEZ)
            if (meter(ids, despues = customCommand.customAction == Comandos.SONAR_DESPUES)) SessionResult(SessionResult.RESULT_SUCCESS)
            else SessionResult(SessionError.ERROR_BAD_VALUE)
          }
        else -> Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
      }

    private fun listo() = Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))

    /** La canción de verdad para lo que mandó el control, o null si no es de Tonada. */
    private fun resolver(item: MediaItem, controller: ControllerInfo): MediaItem? =
      if (esEnLinea(item.mediaId)) {
        if (controller.packageName == packageName) item.enInternet()?.comoItem() else null
      } else {
        biblioteca.cancion(item.mediaId)?.comoItem()
      }

    // Cada canción se busca por su número en la biblioteca y el archivo lo pone Tonada. Nunca se
    // usa la dirección que mande el control: así otra app no puede hacer que Tonada abra
    // archivos que no son canciones del celular, con el permiso de música de Tonada. Las en
    // línea solo las acepta de la propia Tonada, y la dirección también la pone Tonada.
    override fun onAddMediaItems(
      mediaSession: MediaSession,
      controller: ControllerInfo,
      mediaItems: MutableList<MediaItem>,
    ): ListenableFuture<MutableList<MediaItem>> =
      alcance.future {
        biblioteca.sincronizarSiHaceFalta()
        // Las pantallas de Tonada mandan listas enteras. De otra app, como mucho MAXIMO_A_LA_VEZ:
        // una cola enorme trabaría a Tonada.
        (if (controller.packageName == packageName) mediaItems else mediaItems.take(MAXIMO_A_LA_VEZ))
          .mapNotNull { resolver(it, controller) }
          .toMutableList()
      }

    // Una cola entera nueva (tocar una canción en la pantalla): en aleatorio se mezcla empezando
    // por la elegida. Las que no se encuentren se saltan sin correr cuál empieza.
    override fun onSetMediaItems(
      mediaSession: MediaSession,
      controller: ControllerInfo,
      mediaItems: MutableList<MediaItem>,
      startIndex: Int,
      startPositionMs: Long,
    ): ListenableFuture<MediaItemsWithStartPosition> =
      alcance.future {
        biblioteca.sincronizarSiHaceFalta()
        val elegida = mediaItems.getOrNull(startIndex)?.mediaId
        // Las pantallas de Tonada mandan la lista entera (tocar la 5.500 de 6.000 canciones): esa
        // no se corta. De otra app, como mucho un tramo con la elegida en el medio.
        val tramo = if (controller.packageName == packageName) mediaItems.indices else tramoDeLaCola(mediaItems.size, startIndex, MAXIMO_A_LA_VEZ)
        val items = mediaItems.slice(tramo).mapNotNull { resolver(it, controller) }
        val hallada = items.indexOfFirst { it.mediaId == elegida }
        reglas.colaNueva()
        when {
          startIndex == C.INDEX_UNSET -> MediaItemsWithStartPosition(items, C.INDEX_UNSET, C.TIME_UNSET)
          hallada >= 0 -> MediaItemsWithStartPosition(items, hallada, startPositionMs)
          else -> MediaItemsWithStartPosition(items, 0, C.TIME_UNSET)
        }
      }

    // Reanudar desde el panel de música o los audífonos, con Tonada cerrada o tras reiniciar.
    override fun onPlaybackResumption(
      mediaSession: MediaSession,
      controller: ControllerInfo,
      isForPlayback: Boolean,
    ): ListenableFuture<MediaItemsWithStartPosition> =
      alcance.future {
        val d = preferencias.leerDondeIba()
        val items = d?.let { itemsDe(it) }
        reglas.colaNueva()
        if (d != null && items != null) {
          reglas.ponerModo(d.modo)
          items
        } else {
          val todas = biblioteca.sincronizarSiHaceFalta().canciones
          if (todas.isEmpty()) throw IllegalStateException("No hay canciones para reanudar")
          MediaItemsWithStartPosition(todas.map { it.comoItem() }, 0, 0)
        }
      }

    // Para el carro y otros controles que recorren la música: por ahora, todas las canciones.
    override fun onGetLibraryRoot(
      session: MediaLibrarySession,
      browser: ControllerInfo,
      params: LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(LibraryResult.ofItem(raiz(), params))

    override fun onGetChildren(
      session: MediaLibrarySession,
      browser: ControllerInfo,
      parentId: String,
      page: Int,
      pageSize: Int,
      params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
      alcance.future {
        if (parentId != RAIZ) return@future LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        val todas = biblioteca.sincronizarSiHaceFalta().porTitulo
        val desde = (page.toLong() * pageSize).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        LibraryResult.ofItemList(todas.drop(desde).take(pageSize).map { it.comoItem() }, params)
      }

    override fun onGetItem(
      session: MediaLibrarySession,
      browser: ControllerInfo,
      mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> =
      alcance.future {
        biblioteca.sincronizarSiHaceFalta()
        val cancion = biblioteca.cancion(mediaId)
        if (cancion != null) LibraryResult.ofItem(cancion.comoItem(), null)
        else LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
      }
  }

  private fun raiz(): MediaItem =
    MediaItem.Builder()
      .setMediaId(RAIZ)
      .setMediaMetadata(
        MediaMetadata.Builder()
          .setTitle("Toda tu música")
          .setIsBrowsable(true)
          .setIsPlayable(false)
          .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
          .build()
      )
      .build()

  private companion object {
    const val RAIZ = "raiz"
    /** Ningún control necesita meter más de esto de una vez (un álbum, una lista larga). */
    const val MAXIMO_A_LA_VEZ = 5_000

    const val POR_DELANTE_MS = 120_000
    const val PARA_EMPEZAR_MS = 1_000
    const val PARA_SEGUIR_MS = 3_000

    /** Cuánto suena una antes de preguntar por la siguiente: si la saltan antes, no se gasta. */
    const val DEJAR_LISTA_MS = 20_000L

    /** Lo que se trae de la siguiente: unos 30 s de audio (un poco menos de 1 MB por minuto). */
    const val COMIENZO_BYTES = 512L * 1024
  }
}
