package io.github.camilo13.tonada.cuenta

import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.cuenta.google.DireccionesDeGoogle
import io.github.camilo13.tonada.cuenta.google.DuenoDeCuenta
import io.github.camilo13.tonada.cuenta.google.GoogleDrive
import io.github.camilo13.tonada.cuenta.google.PermisoDeGoogle
import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.CuentaDao
import io.github.camilo13.tonada.datos.EnCuenta
import io.github.camilo13.tonada.datos.EstadoEnCuenta
import io.github.camilo13.tonada.datos.Preferencias
import io.github.camilo13.tonada.reglas.ahoraMs
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.IOException
import okio.Path

/** Cómo se da el permiso en este aparato. Devuelve la llave que dura. */
interface Puerta {
  suspend fun entrar(permiso: PermisoDeGoogle): String
}

/** Donde el aparato guarda la llave de la cuenta, de forma que otras apps no la puedan leer. */
interface Caja {
  suspend fun leer(): String?

  suspend fun guardar(secreto: String)

  suspend fun vaciar()
}

enum class Red {
  /** Wi-Fi o cable. */
  LIBRE,
  /** Se paga por lo que se gasta: datos móviles. */
  COBRA,
  NINGUNA,
}

/** Lo que cada aparato pone para tener cuenta. */
class DelAparato(
  val nombre: String,
  val archivos: ArchivosDelAparato,
  val caja: Caja,
  val puerta: Puerta,
  val internet: Internet,
  val red: () -> Red,
  val disco: FileSystem,
  /** Para lo que va bajando: se puede borrar sin perder nada. */
  val carpeta: Path,
  /** Cada cuánto mira si hay algo nuevo mientras está abierta, o null si solo al abrir. */
  val cadaMs: Long?,
)

enum class Fase {
  /** Esta Tonada se armó sin la clave de Google. */
  SIN_CLAVE,
  AFUERA,
  ENTRANDO,
  ADENTRO,
}

data class Aviso(val motivo: Motivo, val texto: String)

data class EstadoDeCuenta(
  val fase: Fase,
  val dueno: DuenoDeCuenta? = null,
  /** Lo que está haciendo ahora, o null si está quieta. */
  val paso: Paso? = null,
  val balance: Balance? = null,
  /** Cuándo terminó bien la última vez. 0 si nunca. */
  val ultima: Long = 0,
  val aviso: Aviso? = null,
)

/**
 * La cuenta de la persona: entrar, salir y tener todo al día sin que haga nada. Sincroniza al abrir,
 * cuando cambia algo y, si el aparato lo pide, cada tanto; si falla por internet, lo intenta otra vez.
 */
class Cuenta(
  private val clave: ClaveDeGoogle,
  private val aparato: DelAparato,
  private val biblioteca: Biblioteca,
  private val dao: CuentaDao,
  private val preferencias: Preferencias,
  private val alcance: CoroutineScope,
  direcciones: DireccionesDeGoogle = DireccionesDeGoogle(),
  private val ahora: () -> Long = ::ahoraMs,
  private val calmaMs: Long = 15_000,
) {
  private val permiso = PermisoDeGoogle(aparato.internet, clave, direcciones, ahora) { aparato.caja.leer() }
  private val drive = GoogleDrive(SoloSiSePuede(), permiso, direcciones)

  private val _estado = MutableStateFlow(EstadoDeCuenta(if (clave.hay) Fase.AFUERA else Fase.SIN_CLAVE))
  val estado: StateFlow<EstadoDeCuenta> = _estado

  /** Cómo está cada canción en la cuenta. Vacío si no se ha entrado. */
  val canciones: StateFlow<Map<String, EstadoEnCuenta>> =
    dao.mirarEnCuenta().map { l -> l.associate { it.cancionId to it.estado } }.stateIn(alcance, SharingStarted.Eagerly, emptyMap())

  private val pedidos = Channel<Unit>(Channel.CONFLATED)
  private val turno = Mutex()
  @Volatile private var enCurso: Job? = null
  private var entrando: Job? = null
  @Volatile private var conDatos = false
  @Volatile private var traerTodo = false

  /** Se llama una vez, al abrir la app. */
  @OptIn(FlowPreview::class)
  fun empezar() {
    if (!clave.hay) return
    alcance.launch {
      if (!recordar()) return@launch
      pedir()
    }
    alcance.launch { biblioteca.cambioAlgo.debounce(calmaMs).collect { pedir() } }
    alcance.launch { preferencias.reglasDeCuenta.drop(1).collect { pedir() } }
    alcance.launch {
      var fallas = 0
      while (true) {
        val espera = if (fallas > 0) ESPERAS_MS[minOf(fallas, ESPERAS_MS.size) - 1] else aparato.cadaMs
        if (espera == null) pedidos.receive() else withTimeoutOrNull(espera) { pedidos.receive() }
        fallas = if (sincronizar() || estado.value.aviso?.motivo?.seRepiteSolo != true) 0 else fallas + 1
      }
    }
  }

  /** Para lo que se toca en la pantalla: termina aunque la pantalla se cierre. */
  fun hacer(que: suspend Cuenta.() -> Unit) {
    alcance.launch { que() }
  }

  /** Que se ponga al día cuanto antes. */
  fun pedir() {
    pedidos.trySend(Unit)
  }

  /** Si ya había entrado, con lo último que se supo. */
  private suspend fun recordar(): Boolean {
    if (estado.value.fase == Fase.ADENTRO) return true
    if (!clave.hay || aparato.caja.leer() == null) return false
    val r = preferencias.leerResumenDeCuenta()?.let { runCatching { JSON.decodeFromString<Resumen>(it) }.getOrNull() } ?: Resumen()
    _estado.value = EstadoDeCuenta(Fase.ADENTRO, r.dueno, balance = r.balance, ultima = r.ultima)
    return true
  }

  // ---------- Entrar y salir ----------

  fun entrar() {
    val antes = estado.value
    if (!clave.hay || antes.fase == Fase.ENTRANDO) return
    _estado.value = antes.copy(fase = Fase.ENTRANDO, aviso = null)
    entrando =
      alcance.launch {
        try {
          aparato.caja.guardar(aparato.puerta.entrar(permiso))
          _estado.value = antes.copy(fase = Fase.ADENTRO, aviso = null)
          pedir()
        } catch (e: FallaDeCuenta) {
          _estado.value = antes.copy(aviso = Aviso(e.motivo, e.message.orEmpty()))
        } catch (_: IOException) {
          _estado.value = antes.copy(aviso = Aviso(Motivo.OTRO, "No se pudo abrir la página para entrar."))
        }
      }
    // Aquí y no adentro: si se arrepiente enseguida, lo de adentro no alcanza ni a empezar.
    entrando?.invokeOnCompletion { _estado.update { if (it.fase == Fase.ENTRANDO) antes else it } }
  }

  fun dejarDeEntrar() {
    entrando?.cancel()
  }

  /**
   * Olvida la cuenta en este aparato: su música se queda, con sus ♥ y sus listas. No le quita el
   * permiso a Tonada en Google, porque eso la sacaría también de los demás aparatos.
   */
  suspend fun salir() {
    enCurso?.cancelAndJoin()
    turno.withLock {
      aparato.caja.vaciar()
      permiso.olvidar()
      preferencias.guardarResumenDeCuenta(null)
      dao.olvidar()
      try {
        aparato.disco.deleteRecursively(aparato.carpeta)
      } catch (_: IOException) {
        // Es una copia: si no se puede borrar, no pasa nada.
      }
      _estado.value = EstadoDeCuenta(Fase.AFUERA)
    }
  }

  // ---------- Las canciones ----------

  suspend fun subir(cancionId: String) = marcar(cancionId, EstadoEnCuenta.POR_SUBIR)

  /** La quita de la cuenta. En los aparatos que ya la tienen, se queda. */
  suspend fun quitar(cancionId: String) = marcar(cancionId, EstadoEnCuenta.QUITADA)

  private suspend fun marcar(cancionId: String, estado: EstadoEnCuenta) {
    val huella = dao.enCuenta().firstOrNull { it.cancionId == cancionId }?.huella.orEmpty()
    dao.ponerEnCuenta(listOf(EnCuenta(cancionId, huella, estado, ahora())))
    pedir()
  }

  /** Trae las de la cuenta que no están aquí, también las que se borraron de este aparato. */
  suspend fun traer() {
    dao.volverATraer()
    traerTodo = true
    pedir()
  }

  // ---------- Al día ----------

  /** Una vuelta completa. false si no terminó; por qué, en [estado]. */
  suspend fun sincronizar(): Boolean {
    if (!recordar()) return false
    return turno.withLock {
      if (estado.value.fase != Fase.ADENTRO) return@withLock false
      try {
        coroutineScope {
          enCurso = currentCoroutineContext().job
          unaVuelta()
        }
        true
      } catch (e: CancellationException) {
        // Salió de la cuenta a la mitad, o de verdad se está cerrando Tonada.
        currentCoroutineContext().ensureActive()
        false
      } catch (e: FallaDeCuenta) {
        _estado.update { it.copy(aviso = Aviso(e.motivo, e.message.orEmpty())) }
        false
      } catch (_: IOException) {
        _estado.update { it.copy(aviso = Aviso(Motivo.OTRO, "No se pudo leer o guardar en este aparato.")) }
        false
      } finally {
        enCurso = null
        _estado.update { it.copy(paso = null) }
      }
    }
  }

  private suspend fun unaVuelta() {
    val reglas = preferencias.reglasDeCuenta.first()
    conDatos = reglas.conDatos
    comprobarLaRed()
    // Que la música del aparato esté leída: si no, parecería que no hay nada que subir.
    biblioteca.sincronizarSiHaceFalta()
    val traer = traerTodo
    val balance = sincronizador().sincronizar(drive, if (traer) reglas.copy(bajarSola = true) else reglas) { p -> _estado.update { it.copy(paso = p, aviso = null) } }
    if (traer) traerTodo = false
    val dueno = if (estado.value.dueno == null || balance.pesan != estado.value.balance?.pesan) drive.dueno() else estado.value.dueno
    _estado.update { it.copy(dueno = dueno, balance = balance, ultima = ahora(), aviso = null) }
    preferencias.guardarResumenDeCuenta(JSON.encodeToString(Resumen(dueno, balance, estado.value.ultima)))
  }

  private var elSincronizador: Sincronizador? = null

  private suspend fun sincronizador(): Sincronizador =
    elSincronizador
      ?: Sincronizador(Aparato(preferencias.idDeAparato(), aparato.nombre), biblioteca, dao, aparato.archivos, aparato.disco, aparato.carpeta, ahora).also {
        elSincronizador = it
      }

  private fun comprobarLaRed() {
    when (aparato.red()) {
      Red.LIBRE -> {}
      Red.COBRA -> if (!conDatos) throw FallaDeCuenta(Motivo.SIN_WIFI, "Sigue cuando haya Wi-Fi.")
      Red.NINGUNA -> throw FallaDeCuenta(Motivo.SIN_INTERNET, "Sin internet. Sigue cuando vuelva.")
    }
  }

  /** Mira la red antes de cada pedido: si el Wi-Fi se va a la mitad, no sigue con los datos móviles. */
  private inner class SoloSiSePuede : Internet {
    override suspend fun <T> pedir(pedido: Pedido, leer: suspend (Respuesta) -> T): T {
      comprobarLaRed()
      return aparato.internet.pedir(pedido, leer)
    }
  }

  @Serializable private class Resumen(val dueno: DuenoDeCuenta? = null, val balance: Balance? = null, val ultima: Long = 0)

  private companion object {
    val JSON = Json { ignoreUnknownKeys = true }

    /** Tras cada falla seguida: 30 s, 2 min, 10 min y media hora. */
    val ESPERAS_MS = listOf(30_000L, 120_000L, 600_000L, 1_800_000L)
  }
}
