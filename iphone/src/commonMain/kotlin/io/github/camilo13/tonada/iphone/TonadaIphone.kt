package io.github.camilo13.tonada.iphone

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import io.github.camilo13.tonada.cuenta.Caja
import io.github.camilo13.tonada.cuenta.Cuenta
import io.github.camilo13.tonada.cuenta.DelAparato
import io.github.camilo13.tonada.cuenta.Internet
import io.github.camilo13.tonada.cuenta.Puerta
import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.datos.BaseTonada
import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Preferencias
import io.github.camilo13.tonada.importar.Bajadas
import io.github.camilo13.tonada.inicio.Explorar
import io.github.camilo13.tonada.inicio.FuentesDeYouTube
import io.github.camilo13.tonada.inicio.IdsEnLaBase
import io.github.camilo13.tonada.inicio.InicioEnLinea
import io.github.camilo13.tonada.inicio.RESPIRO_MS
import io.github.camilo13.tonada.inicio.Recomendador
import io.github.camilo13.tonada.iphone.audio.Etiquetas
import io.github.camilo13.tonada.iphone.internet.EnEsteIphone
import io.github.camilo13.tonada.iphone.internet.GuardarEnIphone
import io.github.camilo13.tonada.iphone.internet.Lecturas
import io.github.camilo13.tonada.iphone.internet.OirEnLinea
import io.github.camilo13.tonada.iphone.internet.Spotify
import io.github.camilo13.tonada.iphone.internet.YouTube
import io.github.camilo13.tonada.reglas.avisoDeLlegada
import io.github.camilo13.tonada.reglas.horaDe
import io.github.camilo13.tonada.reglas.imagenGrande
import io.github.camilo13.tonada.reglas.textoDePausa
import io.github.camilo13.tonada.reproductor.Aviso
import io.github.camilo13.tonada.reproductor.EnLaCola
import io.github.camilo13.tonada.reproductor.Reproductor
import io.github.camilo13.tonada.reproductor.Sonido
import io.github.camilo13.tonada.youtube.EstadoDeGuardia
import io.github.camilo13.tonada.youtube.SpotifyEnYouTube
import io.github.camilo13.tonada.youtube.TipoDeBusqueda
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.IOException
import okio.Path

/** Los lugares de Tonada en el iPhone. */
class Lugares(
  /** La música: lo que se ve en Archivos. */
  val musica: Path,
  /** Lo que no se puede perder y no se ve: la papelera. */
  val datos: Path,
  /** Lo que se puede volver a hacer: el iPhone lo borra si le falta espacio. */
  val deRepuesto: Path,
)

/** Lo que solo se puede hacer con lo de Apple. En las pruebas, de mentira. */
class DeApple(
  val disco: FileSystem,
  val lugares: Lugares,
  val base: BaseTonada,
  val ajustes: DataStore<Preferences>,
  val clave: ClaveDeGoogle,
  val caja: Caja,
  val puerta: Puerta,
  val internet: Internet,
  val red: () -> Red,
  val libre: () -> Long,
  val etiquetas: (Path) -> Etiquetas?,
  /** El reproductor: [Carpeta] dice dónde está cada canción, [OirEnLinea] lleva las de internet y los avisos son para la cola. */
  val sonido: (Carpeta, OirEnLinea, (Aviso) -> Unit) -> Sonido,
  /** La versión de la app, para Ajustes. */
  val version: String = "",
  /** Entre un pedido y otro al armar las mezclas. En las pruebas, nada. */
  val respiroMs: Long = RESPIRO_MS,
  /** Que la persona elija audios en Archivos. */
  val elegirAudios: () -> Unit = {},
)

/** Lo que hay que decirle a la persona de lo que llegó de otra app. [escuchar]: las que puede poner a sonar. */
class AvisoDeLoQueLlego(val texto: String, val ms: Long, val escuchar: List<String>)

/** El contenedor de dependencias de la app de iPhone, hecho a mano: una sola base, una biblioteca y un reproductor. */
class TonadaIphone(val apple: DeApple, private val alcance: CoroutineScope) {
  private val disco = apple.disco
  private val lugares = apple.lugares
  val preferencias = Preferencias(apple.ajustes)
  val carpeta = Carpeta(disco, lugares.musica, apple.libre, lugares.deRepuesto / "ya-leido.json", apple.etiquetas)
  val biblioteca = Biblioteca(carpeta, apple.base, alcance)

  val cuenta =
    Cuenta(
      apple.clave,
      DelAparato("iPhone", carpeta, apple.caja, apple.puerta, apple.internet, apple.red, disco, lugares.deRepuesto / "de-la-cuenta", cadaMs = null),
      biblioteca,
      apple.base.cuenta(),
      preferencias,
      alcance,
    )

  val youtube = YouTube(apple.internet)
  val spotify = Spotify(apple.internet)

  /** Lo que se lee de YouTube para oír o guardar: una vez por canción, mientras sirve, y sin pedir más seguidas de las que aguanta. */
  val lecturas = Lecturas(disco, lugares.deRepuesto / "lecturas", alPausar = { e -> alcance.launch { preferencias.guardarGuardia(e.comoTexto()) } }, leer = youtube::video)

  /** El video de YouTube de tus canciones y de las de Spotify. */
  private val idsDeYouTube = IdsEnLaBase(apple.base.enYouTube())

  private fun enPausa() = lecturas.pausaHasta() != null

  /** Cada canción de Spotify en YouTube Music, buscada una vez y recordada. */
  val spotifyEnYouTube = SpotifyEnYouTube({ youtube.buscar(it, TipoDeBusqueda.CANCIONES).canciones }, idsDeYouTube, enPausa = ::enPausa)

  /** Las páginas de Explorar, guardadas un día en la memoria. */
  val explorar = Explorar(youtube, youtube, enPausa = ::enPausa)

  /** «Para ti» en el Inicio: lo de la última vez al abrir, y se renueva con Wi-Fi cada 12 horas. */
  val inicioEnLinea by lazy {
    InicioEnLinea(disco, lugares.deRepuesto / "inicio.json", Recomendador(FuentesDeYouTube(youtube, youtube), idsDeYouTube, respiro = { delay(apple.respiroMs) }), alcance, enPausa = ::enPausa)
  }

  /** null mientras se leen. */
  val ajustesEnLinea = preferencias.ajustesEnLinea.stateIn(alcance, SharingStarted.Eagerly, null)

  private val enLinea = OirEnLinea(lecturas, apple.red) { ajustesEnLinea.filterNotNull().first().conDatos }

  val reproductor = Reproductor(biblioteca, preferencias, alcance, { textoDePausa(lecturas.pausaHasta()) }) { avisar -> apple.sonido(carpeta, enLinea, avisar) }

  /** La carátula de una de la cola: la que trae el archivo, o la de internet. null si no hay o no llegó. */
  suspend fun caratulaDe(c: EnLaCola): ByteArray? =
    withContext(Dispatchers.IO) {
      c.archivo?.let { return@withContext carpeta.etiquetas(carpeta.rutaDe(it))?.caratula }
      try {
        c.deInternet?.imagen?.let { youtube.caratula(imagenGrande(it)) }
      } catch (_: IOException) {
        null
      }
    }

  /** Lo que se guarda de internet en tu música. */
  val bajadas =
    Bajadas(biblioteca, preferencias, EnEsteIphone(carpeta), alcance) { avance ->
      GuardarEnIphone(disco, carpeta, lugares.deRepuesto / "bajando", apple.internet, apple.red, youtube, lecturas, spotify, spotifyEnYouTube, ::horaDe, avance)
    }

  val papelera = Papelera(disco, lugares.datos / "papelera", carpeta, biblioteca) { reproductor.sacar(it.id).join() }

  private val deAfuera = DeAfuera(disco, lugares.deRepuesto / "de-paso", carpeta, biblioteca)
  private val buzon = lugares.musica / Carpeta.BUZON
  private val _avisos = Channel<AvisoDeLoQueLlego>(Channel.BUFFERED)

  /** Espera a que la pantalla esté para decirlo. */
  val avisos = _avisos.receiveAsFlow()

  private val _enlaces = Channel<String>(Channel.CONFLATED)

  /** Lo que otra app mandó con «Compartir»; si fueron varios, el último. También espera a la pantalla. */
  val enlaces = _enlaces.receiveAsFlow()

  fun llegoUnEnlace(texto: String) {
    _enlaces.trySend(texto)
  }

  /** Se llama una vez, al abrir la app. */
  @OptIn(FlowPreview::class)
  fun empezar() {
    reproductor.recuperar()
    cuenta.empezar()
    alcance.launch {
      lecturas.cargar(EstadoDeGuardia.deTexto(preferencias.leerGuardia()))
      // Lo que quedó a medias si Tonada se cerró: se baja desde el principio.
      disco.deleteRecursively(lugares.deRepuesto / "bajando")
      bajadas.empezar()
    }
    alcance.launch { papelera.purgar() }
    alcance.launch { biblioteca.cambios().debounce(ESPERAR_MS).collect { sincronizar() } }
    alcance.launch { sincronizar() }
  }

  /** Al volver a Tonada: pudo llegar música por Archivos, o de la cuenta. */
  fun volvio() {
    carpeta.mirar()
    cuenta.pedir()
  }

  private suspend fun sincronizar() {
    biblioteca.sincronizar()
    limpiarBuzon()
  }

  private val recibiendo = Mutex()

  /** Los audios de otra app. [alTerminar] se llama siempre, para devolver los que prestó. */
  fun llegaron(rutas: List<Path>, alTerminar: () -> Unit = {}) {
    alcance.launch {
      try {
        recibiendo.withLock { recibir(rutas) }
      } finally {
        alTerminar()
      }
    }
  }

  private suspend fun recibir(rutas: List<Path>) {
    // Los del buzón pueden llegar dos veces: porque los manda el iPhone y porque Tonada los ve ahí.
    val estan = rutas.filter { it.parent != buzon || disco.exists(it) }
    if (estan.isEmpty()) return
    val r = deAfuera.guardar(estan)
    val a = avisoDeLlegada(r.llegadas, "iPhone")
    _avisos.send(AvisoDeLoQueLlego(a.texto, a.ms, if (a.escuchar) r.canciones.map { it.id } else emptyList()))
    estan.filter { it.parent == buzon }.forEach(::borrar)
  }

  /** Lo que quedó en el buzón porque Tonada se cerró a la mitad. */
  private fun limpiarBuzon() = llegaron(disco.listOrNull(buzon).orEmpty())

  private fun borrar(ruta: Path) {
    try {
      disco.delete(ruta)
    } catch (_: IOException) {
      // Ya no estaba.
    }
  }

  private companion object {
    const val ESPERAR_MS = 300L
  }
}
