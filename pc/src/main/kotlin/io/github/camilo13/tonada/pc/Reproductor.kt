package io.github.camilo13.tonada.pc

import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.DondeIba
import io.github.camilo13.tonada.datos.Preferencias
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.pc.audio.Aviso
import io.github.camilo13.tonada.pc.audio.Motor
import io.github.camilo13.tonada.pc.audio.Salida
import io.github.camilo13.tonada.pc.internet.AudiosEnLinea
import io.github.camilo13.tonada.reglas.Apagado
import io.github.camilo13.tonada.reglas.ContadorDeFallas
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.TEXTO_CONEXION_LENTA
import io.github.camilo13.tonada.reglas.TEXTO_SE_FUE_EL_INTERNET
import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.idEnLinea
import io.github.camilo13.tonada.reglas.umbralDeEscucha
import io.github.camilo13.tonada.reglas.videoEnLinea
import io.github.camilo13.tonada.reproductor.ColaDeReproduccion
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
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
  /** Las de internet que hay en la cola, por su id («yt:…»). */
  val enLinea: Map<String, EnInternet> = emptyMap(),
  /** De dónde salió la cola: «Me gusta», «Mezcla de…». null si no se sabe (Tonada recién abierta). */
  val origen: String? = null,
  /** Las de la cola que se abrieron con Tonada sin estar en tu música, por su id. */
  val sueltas: Map<String, Cancion> = emptyMap(),
) {
  /** La de la cola que es de tu música o de internet; null si ya no está. */
  fun cual(id: String?, vista: Vista?): EnLaCola? =
    id?.let { i -> vista?.cancion(i)?.let { EnLaCola(i, it.titulo, it.artista, it.duracionMs, tuya = it) } ?: enLinea[i]?.let { EnLaCola(i, it.titulo, it.artista.orEmpty(), it.duracionMs, deInternet = it) } ?: sueltas[i]?.let { EnLaCola(i, it.titulo, it.artista, it.duracionMs, suelta = it) } }
}

/** Una de la cola, venga de donde venga. */
data class EnLaCola(val id: String, val titulo: String, val artista: String, val duracionMs: Long, val tuya: Cancion? = null, val deInternet: EnInternet? = null, val suelta: Cancion? = null) {
  /** La que está en un archivo de este computador. */
  val archivo: Cancion?
    get() = tuya ?: suelta
}

/** Una de internet para poner a sonar. Si ya la tienes, suena [tuya]. */
data class ParaSonar(val cancion: EnInternet, val tuya: Cancion? = null) {
  val id: String
    get() = tuya?.id ?: idEnLinea(cancion.id)
}

/**
 * El reproductor del computador: la cola, los modos, el apagado y los conteos, con las mismas
 * reglas que en el celular. El sonido lo hace [Motor]. Todo pasa por un solo turno, así dos clics
 * seguidos no se cruzan.
 */
class Reproductor(
  private val biblioteca: Biblioteca,
  private val preferencias: Preferencias,
  private val alcance: CoroutineScope,
  private val audios: AudiosEnLinea,
  /** Por qué YouTube no da canciones por un rato, y hasta cuándo. */
  private val textoDePausa: () -> String,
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
  private var preparada: String? = null

  /** Cambia cada vez que ponen otra cosa a sonar: lo que se iba agregando a la cola de antes, para. */
  @Volatile private var tanda = 0
  private var agregando: Job? = null

  /** Una de internet que no se ha abierto (Tonada recién abierta, o se fue la conexión): dónde sigue al darle play. */
  @Volatile private var pendienteMs: Long? = null

  private var guardaVolumen: Job? = null

  val posicionMs: Long
    get() = pendienteMs ?: motor.posicionMs

  /** Está sonando, pero falta que llegue de internet lo que sigue. */
  val cargando: Boolean
    get() = motor.cargando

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
    val enLinea = d.enLinea.associateBy { idEnLinea(it.id) }
    val ids = d.cola.filter { vista.cancion(it) != null || it in enLinea }
    if (ids.isEmpty() || _estado.value.cola.ids.isNotEmpty()) return@hacer
    val sigue = elegida in ids
    _estado.update { it.copy(enLinea = enLinea) }
    ponerCola(ColaDeReproduccion.de(ids, ids.indexOf(elegida).coerceAtLeast(0), d.modo), sonar = false, desdeMs = if (sigue) d.posicionMs else 0)
  }

  // ---------- Lo que se toca en la ventana ----------

  /** Una cola nueva que empieza por la de [inicio]. [origen]: de dónde sale. Con [modo], cambia el modo («Mezclar»). */
  fun tocar(canciones: List<Cancion>, inicio: Int, origen: String? = null, modo: Modo? = null): Job {
    agregando?.cancel()
    return hacer {
      val sueltas = canciones.filter { it.esSuelta }.associateBy { it.id }
      if (sueltas.isNotEmpty()) _estado.update { it.copy(sueltas = it.sueltas + sueltas) }
      otraCola(canciones.map { it.id }, emptyList(), inicio, origen, modo)
    }
  }

  /** Lo mismo con lo de internet: las que ya tienes suenan de tu música. */
  fun tocarDeInternet(canciones: List<ParaSonar>, inicio: Int, origen: String? = null): Job {
    agregando?.cancel()
    return hacer { otraCola(canciones.map { it.id }, canciones, inicio, origen) }
  }

  private suspend fun otraCola(ids: List<String>, deInternet: List<ParaSonar>, inicio: Int, origen: String?, modo: Modo? = null) {
    if (ids.isEmpty()) return
    fallas.sono()
    tanda++
    recordar(deInternet)
    _estado.update { it.copy(origen = origen) }
    ponerCola(ColaDeReproduccion.de(ids, inicio, modo ?: _estado.value.cola.modo), sonar = true)
  }

  private fun recordar(deInternet: List<ParaSonar>) {
    val nuevas = deInternet.filter { it.tuya == null }.associate { it.id to it.cancion }
    if (nuevas.isNotEmpty()) _estado.update { it.copy(enLinea = it.enLinea + nuevas) }
  }

  /**
   * Una lista de Spotify: cada canción hay que buscarla en YouTube Music, así que suena la primera
   * que se encuentra y las demás se van buscando mientras suena, siempre [POR_DELANTE] por delante y
   * no las 100 de una vez. Si ponen otra cosa a sonar, se deja de buscar.
   *
   * [pasos] da cada una lista para sonar, o null si no se encontró. [alNoHaber]: no se encontró
   * ninguna. [alFallar]: se dejó de buscar porque no se pudo (sin internet, pausa…).
   */
  fun tocarBuscando(pasos: List<suspend () -> ParaSonar?>, origen: String?, alNoHaber: () -> Unit, alFallar: (NoSePudo) -> Unit) {
    agregando?.cancel()
    agregando =
      alcance.launch {
        try {
          var i = 0
          var primera: ParaSonar? = null
          while (i < pasos.size && primera == null) primera = pasos[i++]()
          if (primera == null) return@launch alNoHaber()
          var mia = 0
          hacer {
              otraCola(listOf(primera.id), listOf(primera), 0, origen)
              mia = tanda
            }
            .join()
          while (i < pasos.size && tanda == mia) {
            if (_estado.value.cola.faltan.size >= POR_DELANTE) {
              delay(LATIDO_MS)
              continue
            }
            val otra = pasos[i++]() ?: continue
            hacer { if (tanda == mia) meter(listOf(otra.id), listOf(otra), despues = false) }.join()
          }
        } catch (e: NoSePudo) {
          alFallar(e)
        }
      }
  }

  fun mezclar(canciones: List<Cancion>, origen: String? = null) {
    if (canciones.isNotEmpty()) tocar(canciones, canciones.indices.random(), origen, Modo.ALEATORIO)
  }

  fun playPausa() = hacer { if (_estado.value.sonando) pausar() else sonar() }

  /** Los controles del sistema dicen cuál de las dos quieren. */
  fun ponerASonar(si: Boolean) = hacer { if (si != _estado.value.sonando) if (si) sonar() else pausar() }

  fun siguiente() = hacer {
    val e = _estado.value
    e.cola.siguiente()?.let { ponerCola(it, sonar = e.sonando) }
  }

  /** Si ya va por más de 3 segundos, vuelve al principio; si no, a la de antes. */
  fun anterior() = hacer {
    val e = _estado.value
    val antes = if (posicionMs > VOLVER_AL_PRINCIPIO_MS) null else e.cola.anterior()
    when {
      antes != null -> ponerCola(antes, sonar = e.sonando)
      pendienteMs != null -> pendienteMs = 0
      else -> motor.irA(0)
    }
  }

  fun irA(ms: Long) = hacer { if (pendienteMs != null) pendienteMs = ms else motor.irA(ms) }

  fun saltarA(posicion: Int) = hacer {
    val cola = _estado.value.cola
    if (posicion in cola.ids.indices) ponerCola(cola.saltarA(posicion), sonar = true)
  }

  fun alTocarAleatorio() = cambiarModo { it.alTocarAleatorio() }

  fun alTocarRepetir() = cambiarModo { it.alTocarRepetir() }

  /** Desde los controles del sistema: el modo, sin decir nada. */
  fun ponerModo(modo: Modo) = hacer {
    if (modo == _estado.value.cola.modo) return@hacer
    _estado.update { it.copy(cola = it.cola.conModo(modo)) }
    guardar()
  }

  private fun cambiarModo(cambio: (Modo) -> Pair<Modo, String>) = hacer {
    val (nuevo, texto) = cambio(_estado.value.cola.modo)
    _estado.update { it.copy(cola = it.cola.conModo(nuevo)) }
    _mensajes.tryEmit(texto)
    guardar()
  }

  fun agregar(canciones: List<Cancion>, despues: Boolean) = hacer { meter(canciones.map { it.id }, emptyList(), despues) }

  fun agregarDeInternet(c: ParaSonar, despues: Boolean) = hacer { meter(listOf(c.id), listOf(c), despues) }

  private suspend fun meter(ids: List<String>, deInternet: List<ParaSonar>, despues: Boolean) {
    recordar(deInternet)
    val antes = _estado.value.cola
    val nueva = antes.con(ids, despues)
    if (antes.ids.isEmpty()) ponerCola(nueva, sonar = false) else _estado.update { it.copy(cola = nueva) }
    guardar()
  }

  fun quitarDeLaCola(posicion: Int) = hacer {
    val e = _estado.value
    val nueva = e.cola.sin(posicion)
    if (posicion == e.cola.actual) ponerCola(nueva, sonar = e.sonando) else _estado.update { it.copy(cola = nueva) }
    guardar()
  }

  /** Una que se va a borrar: sale de la cola y, si sonaba, sigue la otra. */
  fun sacar(id: String) = hacer {
    val e = _estado.value
    var cola = e.cola
    while (id in cola.ids) cola = cola.sin(cola.ids.indexOf(id))
    if (cola == e.cola) return@hacer
    if (e.cola.idActual == id) ponerCola(cola, sonar = e.sonando) else _estado.update { it.copy(cola = cola) }
    guardar()
  }

  /** Una suelta que se guardó en tu música: en la cola ahora es [c], y sigue sonando igual. */
  fun yaEsTuya(id: String, c: Cancion) = hacer {
    if (id !in _estado.value.cola.ids) return@hacer
    if (lista == id) lista = c.id
    _estado.update { e -> e.copy(cola = e.cola.copy(ids = e.cola.ids.map { if (it == id) c.id else it }), sueltas = e.sueltas - id) }
    guardar()
  }

  /** Solo queda la que suena. */
  fun vaciarLaCola(): Job {
    agregando?.cancel()
    return hacer {
      _estado.update { e -> e.cola.idActual?.let { e.copy(cola = ColaDeReproduccion.de(listOf(it), 0, e.cola.modo)) } ?: e }
      guardar()
    }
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
    if (lista != e.cola.idActual) return ponerCola(e.cola, sonar = true, desdeMs = pendienteMs ?: 0)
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
    pendienteMs = null
    val id = cola.idActual
    val c = id?.let { biblioteca.vistaLista().cancion(it) ?: _estado.value.sueltas[it] }
    val video = videoEnLinea(id).takeIf { c == null && id in _estado.value.enLinea }
    lista = c?.id
    when {
      c != null -> abierta = motor.abrir(rutaDe(c.rutaRelativa, c.nombreArchivo), desdeMs, sonar)
      video != null && sonar -> {
        lista = id
        abierta = motor.abrir({ audios.abrir(video) }, desdeMs, sonar = true)
      }
      else -> {
        abierta = 0
        motor.parar()
        // En pausa no se le pide nada a YouTube: se abre al darle play.
        if (video != null) pendienteMs = desdeMs
      }
    }
    val hay = c != null || video != null
    _estado.update { it.copy(cola = cola, sonando = sonar && hay, enLinea = it.enLinea.filterKeys(cola.ids.toSet()::contains), sueltas = it.sueltas.filterKeys(cola.ids.toSet()::contains)) }
    // Una que se borró mientras estaba en la cola.
    if (!hay && id != null && sonar) saltarLaQueFallo("")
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
        val titulo = lista?.let { biblioteca.cancion(it)?.titulo ?: _estado.value.enLinea[it]?.titulo ?: _estado.value.sueltas[it]?.titulo }.orEmpty()
        lista = null
        val aviso =
          when (a.motivo) {
            Motivo.SIN_INTERNET -> TEXTO_SE_FUE_EL_INTERNET
            Motivo.LENTA -> TEXTO_CONEXION_LENTA
            Motivo.ROBOT -> textoDePausa()
            // Esta no sale, pero las demás sí.
            Motivo.NO_SE_PUEDE,
            Motivo.CAMBIO,
            null -> return saltarLaQueFallo(titulo)
          }
        // Las siguientes de internet tampoco saldrían: se queda aquí, y sigue al darle play.
        pendienteMs = motor.posicionMs
        _estado.update { it.copy(sonando = false) }
        _mensajes.tryEmit(aviso)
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
    if (motor.cargando) return
    if (motor.posicionMs > LATIDO_MS) fallas.sono()
    if (motor.posicionMs > PREPARAR_DESDE_MS) prepararLaQueSigue()
    oidoMs += LATIDO_MS
    val c = lista?.let { biblioteca.cancion(it) }
    if (!contada && c != null && oidoMs >= umbralDeEscucha(c.duracionMs)) {
      contada = true
      biblioteca.registrarReproduccion(c.id)
    }
    if (++latidos % GUARDAR_CADA == 0) guardar()
  }

  /** Si la que sigue es de internet, que llegue el comienzo mientras suena esta. */
  private fun prepararLaQueSigue() {
    val cola = _estado.value.cola
    val sigue = cola.faltan.firstOrNull()?.let { cola.ids[it] }?.takeIf { it in _estado.value.enLinea && it != preparada } ?: return
    preparada = sigue
    videoEnLinea(sigue)?.let(audios::preparar)
  }

  private suspend fun guardar() {
    val (cola, enLinea) = _estado.value.let { it.cola to it.enLinea }
    if (cola.ids.isEmpty()) return
    preferencias.guardarDondeIba(DondeIba(cola.ids, cola.actual, posicionMs, cola.modo, enLinea.values.toList()))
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

    /** Si van saltando canciones, no se le pide a YouTube la que sigue a cada una. */
    const val PREPARAR_DESDE_MS = 5_000L

    /** Las que se buscan en YouTube Music antes de que les toque sonar. */
    const val POR_DELANTE = 2
  }
}
