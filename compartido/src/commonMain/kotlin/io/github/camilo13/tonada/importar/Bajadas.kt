package io.github.camilo13.tonada.importar

import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Preferencias
import io.github.camilo13.tonada.reglas.EnFila
import io.github.camilo13.tonada.reglas.Llegada
import io.github.camilo13.tonada.reglas.SE_CANCELO
import io.github.camilo13.tonada.reglas.SPOTIFY_CAMBIO
import io.github.camilo13.tonada.reglas.SPOTIFY_NO_LA_TIENE
import io.github.camilo13.tonada.reglas.VIDEO_QUE_NO_SE_PUEDE
import io.github.camilo13.tonada.reglas.YOUTUBE_CAMBIO
import io.github.camilo13.tonada.reglas.YOUTUBE_PIDE_COMPROBAR
import io.github.camilo13.tonada.reglas.YOUTUBE_SIGUE_EN_PAUSA
import io.github.camilo13.tonada.reglas.avisoDeLlegada
import io.github.camilo13.tonada.reglas.cancionDeSpotify
import io.github.camilo13.tonada.reglas.muyLenta
import io.github.camilo13.tonada.reglas.noLaEncontre
import io.github.camilo13.tonada.reglas.sinInternet
import io.github.camilo13.tonada.reglas.textoBajando
import io.github.camilo13.tonada.youtube.Motivo
import kotlin.concurrent.Volatile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okio.IOException

/** La que baja ahora: su id en la fila y cómo va. */
data class Bajando(val id: String, val como: Bajada)

/** Pidieron una que ya estaba en la música: se pregunta si bajarla igual. */
data class YaLaTienes(val pedida: EnFila, val tuya: Cancion)

/** Lo que pasó con una. [cancion]: para «Escuchar». [otraVez]: para «Reintentar». */
data class AvisoDeBajada(val texto: String, val cancion: Cancion? = null, val otraVez: EnFila? = null)

/** La carpeta donde queda lo que se baja, en lo que le importa a la fila. */
interface DondeQuedan {
  /** Qué decir si no queda espacio en este aparato. */
  val sinEspacio: String

  /** Por qué ahora no se puede guardar nada (se desconectó el disco), o null si se puede. */
  suspend fun impedimento(): String?

  suspend fun quedaEspacio(): Boolean

  /** Para el registro del sistema: qué falló, sin nombres ni direcciones. */
  fun anotar(que: String)
}

/**
 * Lo que se guarda de internet en tu música, de a una y en el orden en que se pidió. La fila queda
 * anotada: si cierran Tonada, sigue al abrirla.
 */
class Bajadas(
  private val biblioteca: Biblioteca,
  private val preferencias: Preferencias,
  private val donde: DondeQuedan,
  private val alcance: CoroutineScope,
  crear: (avance: (Bajada?) -> Unit) -> GuardarDeInternet,
) {
  private val _fila = MutableStateFlow<List<EnFila>>(emptyList())

  /** Lo que se pidió y no ha terminado. La que baja va primero. */
  val fila: StateFlow<List<EnFila>> = _fila.asStateFlow()

  private val _ahora = MutableStateFlow<Bajando?>(null)
  val ahora: StateFlow<Bajando?> = _ahora.asStateFlow()

  private val _guardadas = MutableStateFlow<Set<String>>(emptySet())

  /** Las que se guardaron desde que se abrió Tonada. */
  val guardadas: StateFlow<Set<String>> = _guardadas.asStateFlow()

  private val _pregunta = MutableStateFlow<YaLaTienes?>(null)
  val pregunta: StateFlow<YaLaTienes?> = _pregunta.asStateFlow()

  private val _avisos = MutableSharedFlow<AvisoDeBajada>(extraBufferCapacity = 8)
  val avisos: SharedFlow<AvisoDeBajada> = _avisos.asSharedFlow()

  private val youtube = crear { b -> _ahora.update { it?.copy(como = b ?: it.como) } }

  /** Las que se bajan aunque ya las tengan: dijeron que sí. */
  private val aunqueLaTenga = MutableStateFlow<Set<String>>(emptySet())

  @Volatile private var trabajo: Job? = null

  /** Retoma lo que quedó en la fila y empieza a trabajar. */
  fun empezar() {
    alcance.launch {
      val quedaron = preferencias.leerFila()
      _fila.update { ya -> quedaron + ya.filter { n -> quedaron.none { it.id == n.id } } }
      launch { _fila.collect { preferencias.guardarFila(it) } }
      while (true) {
        val f = _fila.first { it.isNotEmpty() }.first()
        val t = launch(Dispatchers.IO) { bajar(f) }
        trabajo = t
        // Pudieron quitarla justo antes de anotar quién la baja.
        if (_fila.value.none { it.id == f.id }) t.cancel()
        t.join()
        _ahora.value = null
        _fila.update { fila -> fila.filterNot { it.id == f.id } }
      }
    }
  }

  /** ⬇. Si una ya esperaba y ahora es para una lista, se le anota la lista. */
  fun guardar(nuevas: List<EnFila>, aunqueLaTenga: Boolean = false) {
    if (aunqueLaTenga) this.aunqueLaTenga.update { ya -> ya + nuevas.map { it.id } }
    _fila.update { fila ->
      val porId = nuevas.associateBy { it.id }
      fila.map { f -> porId[f.id]?.takeIf { it.lista != null && f.lista == null }?.let { f.copy(lista = it.lista, usar = f.usar ?: it.usar) } ?: f } +
        nuevas.distinctBy { it.id }.filter { n -> fila.none { it.id == n.id } }
    }
  }

  /** La que espera sale de la fila; la que baja se cancela. */
  fun quitar(id: String) {
    val era = _fila.value.firstOrNull()?.id == id
    _fila.update { fila -> fila.filterNot { it.id == id } }
    if (era && _ahora.value?.id == id) {
      trabajo?.cancel()
      _avisos.tryEmit(AvisoDeBajada(SE_CANCELO))
    }
  }

  /** «Bajarla igual» o «No». */
  fun responder(bajar: Boolean) {
    val p = _pregunta.value ?: return
    _pregunta.value = null
    if (bajar) guardar(listOf(p.pedida), aunqueLaTenga = true)
  }

  private suspend fun bajar(f: EnFila) {
    _ahora.value = Bajando(f.id, Bajada(textoBajando(f.titulo, null), null))
    val forzar = f.id in aunqueLaTenga.value
    aunqueLaTenga.update { it - f.id }
    try {
      donde.impedimento()?.let { return avisar(it, otraVez = f) }
      val conocidas = alDia()
      val laQueUsa = if (forzar) null else conocidas.firstOrNull { it.id == f.usar && it.disponible }
      val spotify = cancionDeSpotify(f.id)
      val r =
        when {
          laQueUsa != null -> Resultado.Tenia(laQueUsa, f.titulo)
          spotify != null -> youtube.guardarDeSpotify(spotify, f.spotify, conocidas, forzar)
          else -> youtube.guardar(f.id, conocidas, forzar)
        }
      // Si la cancelaron, la falla es por eso y no por el internet.
      currentCoroutineContext().ensureActive()
      contar(f, r)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      donde.anotar("no se pudo guardar la canción: ${e::class.simpleName}")
      avisar(if (e is IOException && !donde.quedaEspacio()) donde.sinEspacio else YOUTUBE_CAMBIO)
    }
  }

  private suspend fun contar(f: EnFila, r: Resultado) {
    // Pudo pasar a una lista mientras bajaba.
    val lista = _fila.value.firstOrNull { it.id == f.id }?.lista ?: f.lista
    when (r) {
      is Resultado.Guardada -> {
        val nueva = alDia().firstOrNull(r.esEsta)
        _guardadas.update { it + f.id + r.video }
        if (lista != null && nueva != null) agregarALista(lista, nueva)
        avisar(avisoDeLlegada(listOf(Llegada.Nueva(nueva?.titulo ?: r.titulo))).texto, nueva)
      }
      // Las de una lista que ya estaban solo van a la lista, sin preguntar.
      is Resultado.Tenia -> if (lista != null) agregarALista(lista, r.cancion) else _pregunta.value = YaLaTienes(f, r.cancion)
      Resultado.SinEspacio -> avisar(donde.sinEspacio)
      is Resultado.NoEsta -> avisar(noLaEncontre(r.titulo))
      is Resultado.Fallo ->
        when (r.motivo) {
          Motivo.SIN_INTERNET -> avisar(sinInternet(r.titulo), otraVez = f)
          Motivo.LENTA -> avisar(muyLenta(r.titulo), otraVez = f)
          Motivo.NO_SE_PUEDE -> avisar(if (r.deSpotify) SPOTIFY_NO_LA_TIENE else VIDEO_QUE_NO_SE_PUEDE)
          // Sin «Reintentar»: reintentar es lo que alarga la pausa.
          Motivo.ROBOT -> avisar(if (r.sigueEnPausa) YOUTUBE_SIGUE_EN_PAUSA else YOUTUBE_PIDE_COMPROBAR)
          Motivo.CAMBIO -> avisar(if (r.deSpotify) SPOTIFY_CAMBIO else YOUTUBE_CAMBIO)
        }
    }
  }

  private fun avisar(texto: String, cancion: Cancion? = null, otraVez: EnFila? = null) {
    _avisos.tryEmit(AvisoDeBajada(texto, cancion, otraVez))
  }

  /** Si borraron la lista mientras bajaba, la canción queda igual en tu música. */
  private suspend fun agregarALista(lista: String, c: Cancion) {
    try {
      biblioteca.agregarALista(lista, listOf(c.id))
    } catch (e: CancellationException) {
      throw e
    } catch (e: RuntimeException) {
      donde.anotar("no se pudo agregar a la lista: ${e::class.simpleName}")
    }
  }

  /** La música al día, leída de la base: justo después de leer la carpeta, la vista todavía no llega. */
  private suspend fun alDia(): List<Cancion> {
    biblioteca.sincronizar()
    return biblioteca.cancionesAhora()
  }
}
