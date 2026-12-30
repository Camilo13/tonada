package io.github.camilo13.tonada.pc

import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.DondeIba
import io.github.camilo13.tonada.datos.Preferencias
import io.github.camilo13.tonada.pc.audio.Aviso
import io.github.camilo13.tonada.pc.audio.Motor
import io.github.camilo13.tonada.pc.audio.Salida
import io.github.camilo13.tonada.reglas.Apagado
import io.github.camilo13.tonada.reglas.ContadorDeFallas
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.umbralDeEscucha
import io.github.camilo13.tonada.reproductor.ColaDeReproduccion
import java.io.Closeable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Lo que la ventana muestra del reproductor. La posición va aparte: cambia a cada instante. */
data class EstadoDelReproductor(
  val cola: ColaDeReproduccion = ColaDeReproduccion(),
  val sonando: Boolean = false,
  val volumen: Int = 100,
  val apagado: Apagado = Apagado(),
)

/**
 * El reproductor del computador: la cola, los modos, el apagado y los conteos, con las mismas
 * reglas que en el celular. El sonido lo hace [Motor]. Todo pasa por un solo turno, así dos clics
 * seguidos no se cruzan.
 */
class Reproductor(
  private val biblioteca: Biblioteca,
  private val preferencias: Preferencias,
  private val alcance: CoroutineScope,
  abrirSalida: () -> Salida,
) : Closeable {
  private val turno = Dispatchers.Default.limitedParallelism(1)
  private val uno = Mutex()
  private val _estado = MutableStateFlow(EstadoDelReproductor())
  val estado: StateFlow<EstadoDelReproductor> = _estado.asStateFlow()

  private val _mensajes = MutableSharedFlow<String>(extraBufferCapacity = 4)

  /** Lo que hay que decirle a la persona: que una canción no suena, o que no hay parlantes. */
  val mensajes: SharedFlow<String> = _mensajes.asSharedFlow()

  private val motor = Motor(abrirSalida) { a -> hacer { alAvisar(a) } }
  private val fallas = ContadorDeFallas()

  // Solo se tocan en el turno.
  private var abierta = 0
  private var lista: String? = null
  private var oidoMs = 0L
  private var contada = false
  private var latidos = 0
  private var cuenta: Job? = null

  private var guardaVolumen: Job? = null

  val posicionMs: Long
    get() = motor.posicionMs

  private fun hacer(bloque: suspend () -> Unit): Job = alcance.launch(turno) { uno.withLock { bloque() } }

  init {
    alcance.launch(turno) {
      while (true) {
        delay(LATIDO_MS)
        uno.withLock { latir() }
      }
    }
  }

  /** Vuelve a donde iba la última vez, en pausa. */
  fun recuperar() = hacer {
    val volumen = preferencias.leerVolumen()
    motor.volumen = volumen / 100f
    _estado.update { it.copy(volumen = volumen) }
    val d = preferencias.leerDondeIba() ?: return@hacer
    val vista = biblioteca.vistaLista()
    val elegida = d.cola[d.indice]
    val ids = d.cola.filter { vista.cancion(it) != null }
    if (ids.isEmpty() || _estado.value.cola.ids.isNotEmpty()) return@hacer
    val sigue = elegida in ids
    ponerCola(ColaDeReproduccion.de(ids, ids.indexOf(elegida).coerceAtLeast(0), d.modo), sonar = false, desdeMs = if (sigue) d.posicionMs else 0)
  }

  // ---------- Lo que se toca en la ventana ----------

  /** Una cola nueva que empieza por la de [inicio]. Con [modo], cambia el modo («Mezclar»). */
  fun tocar(canciones: List<Cancion>, inicio: Int, modo: Modo? = null) = hacer {
    if (canciones.isEmpty()) return@hacer
    fallas.sono()
    val elegido = modo ?: _estado.value.cola.modo
    ponerCola(ColaDeReproduccion.de(canciones.map { it.id }, inicio, elegido), sonar = true)
  }

  fun mezclar(canciones: List<Cancion>) {
    if (canciones.isNotEmpty()) tocar(canciones, canciones.indices.random(), Modo.ALEATORIO)
  }

  fun playPausa() = hacer { if (_estado.value.sonando) pausar() else sonar() }

  fun siguiente() = hacer {
    val e = _estado.value
    e.cola.siguiente()?.let { ponerCola(it, sonar = e.sonando) }
  }

  /** Si ya va por más de 3 segundos, vuelve al principio; si no, a la de antes. */
  fun anterior() = hacer {
    val e = _estado.value
    val antes = if (motor.posicionMs > VOLVER_AL_PRINCIPIO_MS) null else e.cola.anterior()
    if (antes != null) ponerCola(antes, sonar = e.sonando) else motor.irA(0)
  }

  fun irA(ms: Long) = hacer { motor.irA(ms) }

  fun saltarA(posicion: Int) = hacer {
    val cola = _estado.value.cola
    if (posicion in cola.ids.indices) ponerCola(cola.saltarA(posicion), sonar = true)
  }

  fun alTocarAleatorio() = cambiarModo { it.alTocarAleatorio() }

  fun alTocarRepetir() = cambiarModo { it.alTocarRepetir() }

  private fun cambiarModo(cambio: (Modo) -> Pair<Modo, String>) = hacer {
    val (nuevo, texto) = cambio(_estado.value.cola.modo)
    _estado.update { it.copy(cola = it.cola.conModo(nuevo)) }
    _mensajes.tryEmit(texto)
    guardar()
  }

  fun agregar(canciones: List<Cancion>, despues: Boolean) = hacer {
    val antes = _estado.value.cola
    val nueva = antes.con(canciones.map { it.id }, despues)
    if (antes.ids.isEmpty()) ponerCola(nueva, sonar = false) else _estado.update { it.copy(cola = nueva) }
    guardar()
  }

  fun quitarDeLaCola(posicion: Int) = hacer {
    val e = _estado.value
    val nueva = e.cola.sin(posicion)
    if (posicion == e.cola.actual) ponerCola(nueva, sonar = e.sonando) else _estado.update { it.copy(cola = nueva) }
    guardar()
  }

  fun ponerVolumen(volumen: Int) {
    val v = volumen.coerceIn(0, 100)
    motor.volumen = v / 100f
    _estado.update { it.copy(volumen = v) }
    // Al arrastrar la barra llegan muchos: se guarda cuando se queda quieta.
    guardaVolumen?.cancel()
    guardaVolumen =
      alcance.launch {
        delay(400)
        preferencias.guardarVolumen(v)
      }
  }

  // ---------- El temporizador ----------

  fun apagarEn(minutos: Int) = hacer {
    cuenta?.cancel()
    val ms = minutos * 60_000L
    _estado.update { it.copy(apagado = Apagado(finMs = ahoraMs() + ms)) }
    cuenta =
      alcance.launch {
        delay(ms)
        bajarHastaCallarse()
      }
  }

  fun apagarAlTerminar() = hacer {
    cuenta?.cancel()
    _estado.update { it.copy(apagado = Apagado(alTerminar = true)) }
  }

  fun noApagar() = hacer {
    cuenta?.cancel()
    _estado.update { it.copy(apagado = Apagado()) }
  }

  private suspend fun bajarHastaCallarse() {
    _estado.update { it.copy(apagado = Apagado()) }
    val volumen = _estado.value.volumen / 100f
    for (paso in 1..Apagado.PASOS_AL_BAJAR) {
      delay(Apagado.MS_POR_PASO)
      motor.volumen = volumen * (1 - paso / Apagado.PASOS_AL_BAJAR.toFloat())
    }
    hacer { pausar() }.join()
    delay(300)
    motor.volumen = _estado.value.volumen / 100f
  }

  // ---------- Por dentro ----------

  private suspend fun sonar() {
    val e = _estado.value
    if (e.cola.idActual == null) return
    if (lista != e.cola.idActual) return ponerCola(e.cola, sonar = true)
    motor.seguir()
    _estado.update { it.copy(sonando = true) }
  }

  private suspend fun pausar() {
    motor.pausar()
    _estado.update { it.copy(sonando = false) }
    guardar()
  }

  private suspend fun ponerCola(cola: ColaDeReproduccion, sonar: Boolean, desdeMs: Long = 0) {
    oidoMs = 0
    contada = false
    val c = cola.idActual?.let { biblioteca.vistaLista().cancion(it) }
    lista = c?.id
    if (c != null) {
      abierta = motor.abrir(rutaDe(c.rutaRelativa, c.nombreArchivo), desdeMs, sonar)
    } else {
      abierta = 0
      motor.parar()
    }
    _estado.update { it.copy(cola = cola, sonando = sonar && c != null) }
    // Una que se borró mientras estaba en la cola.
    if (c == null && cola.idActual != null && sonar) saltarLaQueFallo("")
    guardar()
  }

  private suspend fun alAvisar(a: Aviso) {
    when (a) {
      is Aviso.Termino -> {
        if (a.cual != abierta) return
        val paso = _estado.value.cola.alTerminar()
        val apagar = _estado.value.apagado.alTerminar
        if (apagar) _estado.update { it.copy(apagado = Apagado()) }
        ponerCola(paso.cola, sonar = paso.sigue && !apagar)
      }
      is Aviso.NoSuena -> {
        if (a.cual != abierta) return
        val titulo = lista?.let { biblioteca.cancion(it) }?.titulo.orEmpty()
        lista = null
        saltarLaQueFallo(titulo)
      }
      Aviso.SinParlantes -> {
        _estado.update { it.copy(sonando = false) }
        _mensajes.tryEmit("No encontré parlantes ni audífonos en este computador.")
      }
    }
  }

  private suspend fun saltarLaQueFallo(titulo: String) {
    val e = _estado.value
    if (titulo.isNotEmpty()) _mensajes.tryEmit("«$titulo» no se puede reproducir.")
    val otra = if (e.sonando || titulo.isEmpty()) e.cola.siguiente() else null
    if (otra != null && fallas.fallo(e.cola.ids.size)) ponerCola(otra, sonar = true) else _estado.update { it.copy(sonando = false) }
  }

  /** Cada segundo: cuenta lo que se ha oído y, de vez en cuando, guarda dónde va. */
  private suspend fun latir() {
    if (!_estado.value.sonando) return
    if (motor.posicionMs > LATIDO_MS) fallas.sono()
    oidoMs += LATIDO_MS
    val c = lista?.let { biblioteca.cancion(it) }
    if (!contada && c != null && oidoMs >= umbralDeEscucha(c.duracionMs)) {
      contada = true
      biblioteca.registrarReproduccion(c.id)
    }
    if (++latidos % GUARDAR_CADA == 0) guardar()
  }

  private suspend fun guardar() {
    val cola = _estado.value.cola
    if (cola.ids.isEmpty()) return
    preferencias.guardarDondeIba(DondeIba(cola.ids, cola.actual, motor.posicionMs, cola.modo))
  }

  /** Al cerrar la ventana: guarda dónde iba y suelta los parlantes. */
  suspend fun terminar() {
    hacer {
        guardar()
        preferencias.guardarVolumen(_estado.value.volumen)
      }
      .join()
    close()
  }

  override fun close() = motor.close()

  private companion object {
    const val VOLVER_AL_PRINCIPIO_MS = 3_000L
    const val LATIDO_MS = 1_000L
    const val GUARDAR_CADA = 10
  }
}
