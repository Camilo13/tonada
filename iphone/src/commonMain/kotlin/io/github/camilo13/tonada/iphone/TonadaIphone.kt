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
import io.github.camilo13.tonada.iphone.audio.Etiquetas
import io.github.camilo13.tonada.reglas.avisoDeLlegada
import io.github.camilo13.tonada.reproductor.Aviso
import io.github.camilo13.tonada.reproductor.Reproductor
import io.github.camilo13.tonada.reproductor.Sonido
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
  /** El reproductor: [Carpeta] dice dónde está cada canción, y los avisos son para la cola. */
  val sonido: (Carpeta, (Aviso) -> Unit) -> Sonido,
  /** La versión de la app, para Ajustes. */
  val version: String = "",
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

  // Todavía no hay canciones de internet en el iPhone: de esa pausa no hay nada que decir.
  val reproductor = Reproductor(biblioteca, preferencias, alcance, textoDePausa = { "" }) { avisar -> apple.sonido(carpeta, avisar) }

  val papelera = Papelera(disco, lugares.datos / "papelera", carpeta, biblioteca) { reproductor.sacar(it.id).join() }

  private val deAfuera = DeAfuera(disco, lugares.deRepuesto / "de-paso", carpeta, biblioteca)
  private val buzon = lugares.musica / Carpeta.BUZON
  private val _avisos = Channel<AvisoDeLoQueLlego>(Channel.BUFFERED)

  /** Espera a que la pantalla esté para decirlo. */
  val avisos = _avisos.receiveAsFlow()

  /** Se llama una vez, al abrir la app. */
  @OptIn(FlowPreview::class)
  fun empezar() {
    reproductor.recuperar()
    cuenta.empezar()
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
