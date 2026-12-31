package io.github.camilo13.tonada.pc

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.camilo13.tonada.cuenta.Cuenta
import io.github.camilo13.tonada.cuenta.DelAparato
import io.github.camilo13.tonada.cuenta.InternetDeJava
import io.github.camilo13.tonada.cuenta.PuertaDelNavegador
import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.datos.BaseTonada
import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Preferencias
import io.github.camilo13.tonada.datos.abrir
import io.github.camilo13.tonada.importar.DesdeYouTube
import io.github.camilo13.tonada.inicio.Explorar
import io.github.camilo13.tonada.inicio.FuentesDeYouTube
import io.github.camilo13.tonada.inicio.IdsEnLaBase
import io.github.camilo13.tonada.inicio.InicioEnLinea
import io.github.camilo13.tonada.inicio.Recomendador
import io.github.camilo13.tonada.pc.audio.Parlantes
import io.github.camilo13.tonada.pc.audio.Salida
import io.github.camilo13.tonada.pc.audio.SonidoDePc
import io.github.camilo13.tonada.pc.internet.AudiosEnLinea
import io.github.camilo13.tonada.pc.internet.Bajadas
import io.github.camilo13.tonada.pc.internet.GuardarEnPc
import io.github.camilo13.tonada.pc.internet.InternetDeVerdad
import io.github.camilo13.tonada.pc.internet.MusicaDeInternet
import io.github.camilo13.tonada.pc.internet.horaDe
import io.github.camilo13.tonada.reglas.VersionNueva
import io.github.camilo13.tonada.reglas.YOUTUBE_PIDE_COMPROBAR
import io.github.camilo13.tonada.reproductor.Reproductor
import io.github.camilo13.tonada.reproductor.esSuelta
import io.github.camilo13.tonada.youtube.DireccionesDeAudio
import io.github.camilo13.tonada.youtube.Guardia
import io.github.camilo13.tonada.youtube.SpotifyEnYouTube
import java.nio.file.Path
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okio.FileSystem
import okio.Path.Companion.toOkioPath

/** El contenedor de dependencias de la app de PC, hecho a mano: una sola base, una biblioteca y un reproductor. */
class TonadaPc(
  datos: Path = Lugares.datos,
  musicaDelSistema: Path = Lugares.musica(),
  clave: ClaveDeGoogle = claveDeGoogle(),
  val internet: MusicaDeInternet = InternetDeVerdad(),
  abrirSalida: () -> Salida = ::Parlantes,
) {
  private val trabajo = SupervisorJob()
  private val alcance = CoroutineScope(trabajo + Dispatchers.Default)

  private val base =
    Room.databaseBuilder<BaseTonada>(datos.resolve("tonada.db").toString()).setQueryCoroutineContext(Dispatchers.IO).abrir(BundledSQLiteDriver())

  val preferencias =
    Preferencias(PreferenceDataStoreFactory.create(scope = CoroutineScope(trabajo + Dispatchers.IO)) { datos.resolve("ajustes.preferences_pb").toFile() })

  /** De dónde sale la música: la que se eligió en Ajustes o, si no, la del sistema. */
  val carpeta = preferencias.carpeta.map { it?.let(Path::of) ?: musicaDelSistema }

  /** La carpeta «Tonada» de adentro: ahí queda lo que se baja. */
  private val nuestra = CarpetaTonada(carpeta, musicaDelSistema)

  val biblioteca = Biblioteca(CarpetaDeMusica(carpeta, LoYaLeido(datos.resolve("ya-leido"))), base, alcance)

  val cuenta =
    Cuenta(
      clave,
      DelAparato(
        nombre = if (Lugares.enWindows) "PC con Windows" else "PC con Linux",
        archivos = ArchivosDePc(nuestra),
        caja = CajaEnArchivo(datos.resolve("cuenta")),
        puerta = PuertaDelNavegador(::abrirEnElNavegador),
        internet = InternetDeJava(),
        red = { Red.LIBRE },
        disco = FileSystem.SYSTEM,
        carpeta = datos.resolve("de-la-cuenta").toOkioPath(),
        cadaMs = 10 * 60_000L,
      ),
      biblioteca,
      base.cuenta(),
      preferencias,
      alcance,
    )

  /** Cuida que no se le pidan a YouTube más canciones seguidas de las que aguanta. La pausa sigue aunque se cierre Tonada. */
  private val guardia =
    Guardia().also { g ->
      g.alCambiar = { e -> alcance.launch { preferencias.guardarGuardia(Guardia.comoTexto(e)) } }
      alcance.launch { g.cargar(Guardia.deTexto(preferencias.leerGuardia())) }
    }

  /** Lo que se lee de YouTube para escuchar o bajar: una sola vez por canción, mientras sirve. */
  val direcciones = DireccionesDeAudio(internet::video, guardia, datos.resolve("lecturas").toFile())

  /** Lo que se oye de internet. */
  val audios = AudiosEnLinea(datos.resolve("en-linea"), direcciones, internet::trozo, internet::hayRed)

  /** Cuál video de YouTube es cada canción tuya y cada una de Spotify. */
  private val idsDeYouTube = IdsEnLaBase(base.enYouTube())

  private fun enPausa() = guardia.pausaHasta() != null

  /** Cada canción de Spotify en YouTube Music, buscada una vez y recordada. */
  val spotifyEnYouTube = SpotifyEnYouTube({ internet.buscador.buscar(it).canciones }, idsDeYouTube, enPausa = ::enPausa)

  /** Las páginas de Explorar, guardadas un día en la memoria. */
  val explorar by lazy { Explorar(internet.buscador, internet.descubrir, enPausa = ::enPausa) }

  /** «Para ti» en el Inicio: lo de la última vez al abrir, y se renueva cada 12 horas. */
  val inicioEnLinea by lazy {
    val recomendador = Recomendador(FuentesDeYouTube(internet.buscador, internet.descubrir), idsDeYouTube)
    InicioEnLinea(datos.resolve("inicio.json").toFile(), recomendador, alcance, enPausa = ::enPausa)
  }

  val reproductor = Reproductor(biblioteca, preferencias, alcance, { textoDePausa(guardia.pausaHasta()) }) { avisar -> SonidoDePc(audios, abrirSalida, avisar) }

  /** Lo que se guarda de internet en tu música. */
  val bajadas =
    Bajadas(biblioteca, preferencias, nuestra, alcance) { avance ->
      val aqui = GuardarEnPc(nuestra, audios, internet::hayRed, datos.resolve("de-paso"))
      DesdeYouTube(aqui, direcciones, internet::deSpotify, spotifyEnYouTube, internet::trozo, internet::imagen, avance)
    }

  /** Lo que se teclea y le toca a la ventana. */
  val teclas = MutableSharedFlow<Tecla>(extraBufferCapacity = 4)

  private val deAfuera = DeAfuera(biblioteca, nuestra)
  private val _avisos = Channel<AvisoDeAfuera>(Channel.BUFFERED)

  /** Lo que pasó con los archivos que llegaron de otra parte. Espera a que la ventana esté para decirlo. */
  val avisos = _avisos.receiveAsFlow()

  /** Que la ventana pase adelante. */
  val alFrente = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

  private val _versionNueva = MutableStateFlow<VersionNueva?>(null)
  val versionNueva: StateFlow<VersionNueva?> = _versionNueva.asStateFlow()

  /** Lo que se elimina, una semana. */
  val papelera = Papelera(datos.resolve("papelera"), nuestra, biblioteca) { reproductor.sacar(it.id).join() }

  /** Lee la carpeta ahora y cada vez que cambie, y deja lista la canción donde iba. */
  @OptIn(FlowPreview::class)
  fun empezar() {
    reproductor.recuperar()
    cuenta.empezar()
    bajadas.empezar()
    alcance.launch {
      while (true) {
        papelera.purgar()
        delay(UN_DIA_MS)
      }
    }
    alcance.launch { biblioteca.cambios().debounce(ESPERAR_MS).collect { biblioteca.sincronizar() } }
  }

  fun traerAlFrente() {
    alFrente.tryEmit(Unit)
  }

  /** «Abrir con Tonada»: suenan de una vez, y no se guardan si no lo piden. */
  fun abrirDeAfuera(rutas: List<Path>) {
    traerAlFrente()
    if (rutas.isEmpty()) return
    alcance.launch {
      val canciones = deAfuera.leer(rutas)
      if (canciones.isEmpty()) {
        _avisos.send(AvisoDeAfuera(NO_ES_UN_AUDIO))
        return@launch
      }
      reproductor.tocar(canciones, 0, canciones.singleOrNull()?.carpeta?.substringAfterLast('/') ?: "Lo que abriste")
      val sueltas = canciones.filter { it.esSuelta }
      if (sueltas.isEmpty()) return@launch
      val cuales = if (sueltas.size == 1) "«${sueltas.single().titulo}» no está en tu música." else "${sueltas.size} canciones no están en tu música."
      _avisos.send(AvisoDeAfuera(cuales, porGuardar = sueltas.map { rutaDe(it.rutaRelativa, it.nombreArchivo) }))
    }
  }

  /** A la carpeta de Tonada: lo que se arrastra a la ventana, o una que se abrió y gustó. */
  fun guardarDeAfuera(rutas: List<Path>) {
    alcance.launch {
      if (rutas.size > 1) _avisos.send(AvisoDeAfuera("Guardando en tu música…"))
      val g = deAfuera.guardar(rutas)
      for ((ruta, c) in g.canciones) reproductor.estado.value.sueltas.values.firstOrNull { rutaDe(it.rutaRelativa, it.nombreArchivo) == ruta }?.let { reproductor.yaEsTuya(it.id, c) }
      _avisos.send(AvisoDeAfuera(g.texto))
    }
  }

  /** Al abrir y una vez al día. [consultar]: null si no hay o si no se pudo saber. */
  fun mirarVersiones(consultar: suspend () -> VersionNueva?) {
    alcance.launch {
      while (true) {
        consultar()?.let { _versionNueva.value = it }
        delay(UN_DIA_MS)
      }
    }
  }

  suspend fun terminar() {
    reproductor.terminar()
    // Suelta los archivos de los ajustes y de la base antes de salir.
    // Una bajada a la mitad puede tardar en soltar la conexión: no se espera por ella.
    withTimeoutOrNull(CERRAR_EN_MS) { trabajo.cancelAndJoin() }
    base.close()
  }

  private companion object {
    const val ESPERAR_MS = 300L
    const val UN_DIA_MS = 24 * 60 * 60_000L
    const val CERRAR_EN_MS = 3_000L
  }
}

/** [porGuardar]: con un botón para guardarlas en tu música. */
class AvisoDeAfuera(val texto: String, val porGuardar: List<Path> = emptyList())

/** Las palabras del aviso del celular, sin nombrar el celular. */
private fun textoDePausa(hasta: Long?): String =
  if (hasta == null) YOUTUBE_PIDE_COMPROBAR else "YouTube pidió una pausa por muchas canciones seguidas. Prueba otra vez a las ${horaDe(hasta)} Tu música suena normal."
