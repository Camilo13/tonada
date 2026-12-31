package io.github.camilo13.tonada.datos

import io.github.camilo13.tonada.reglas.ahoraMs
import kotlin.concurrent.Volatile
import kotlin.uuid.Uuid
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Todo lo que muestran las pantallas, ya agrupado y ordenado, de una sola vez. Se arma en
 * segundo plano cada vez que cambia algo en la base, y la pantalla solo lo dibuja.
 */
class Vista(
  /** Las que se pueden oír: las recién llegadas primero. */
  val canciones: List<Cancion>,
  val porTitulo: List<Cancion>,
  val artistas: List<Grupo>,
  val albumes: List<Grupo>,
  val carpetas: List<Carpeta>,
  val listas: List<ListaArmada>,
  val favoritas: List<Cancion>,
  val recientes: List<Cancion>,
  val masEscuchadas: List<Cancion>,
  private val mismas: Map<String, String> = emptyMap(),
) {
  private val porId: Map<String, Cancion> = canciones.associateBy { it.id }

  /** Por su número de MediaStore (colas guardadas por la Etapa 1, y lo que manden otras apps). */
  private val porNumero: Map<Long, Cancion> by lazy { canciones.mapNotNull { c -> c.numero?.let { it to c } }.toMap() }

  /** También por el id que tenía antes de que la cuenta viera que era la misma que en otro aparato (colas guardadas). */
  fun cancion(id: String): Cancion? = porId[id] ?: mismas[id]?.let(porId::get)

  fun cancionPorNumero(numero: Long): Cancion? = porNumero[numero]

  val duracionTotalMs: Long = canciones.sumOf { it.duracionMs }
  val tamanoTotal: Long = canciones.sumOf { it.tamano }

  companion object {
    fun armar(todas: List<Cancion>, listas: List<Lista>, puestos: List<ListaCancion>, mismas: List<Misma> = emptyList()): Vista {
      val oibles = recienAgregadas(todas.filter { it.disponible })
      val porId = oibles.associateBy { it.id }
      val deLista = puestos.groupBy { it.listaId }
      return Vista(
        canciones = oibles,
        porTitulo = porTitulo(oibles),
        artistas = artistas(oibles),
        albumes = albumes(oibles),
        carpetas = carpetas(oibles),
        listas =
          listas
            .sortedByDescending { it.creada }
            .map { l -> ListaArmada(l, deLista[l.id].orEmpty().mapNotNull { porId[it.cancionId] }) },
        favoritas = favoritas(oibles),
        recientes = recientes(oibles, 100),
        masEscuchadas = masEscuchadas(oibles, 100),
        mismas = mismas.associate { it.id to it.es },
      )
    }
  }
}

/**
 * La biblioteca de Tonada: la música del aparato, sin copiar nada, más lo propio de Tonada
 * (♥, conteos, listas) guardado en la base. Suena desde el archivo original.
 */
class Biblioteca(
  private val musica: MusicaDelAparato,
  private val base: BaseTonada,
  alcance: CoroutineScope,
  private val ahora: () -> Long = ::ahoraMs,
) {
  private val canciones = base.canciones()
  private val listas = base.listas()

  /** null hasta leer la base la primera vez (es un instante). */
  val vista: StateFlow<Vista?> =
    combine(canciones.todas(), listas.listas(), listas.puestos(), base.cuenta().mismas()) { c, l, p, m -> Vista.armar(c, l, p, m) }
      .flowOn(Dispatchers.Default)
      .stateIn(alcance, SharingStarted.Eagerly, null)

  private val _cambioAlgo = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

  /** Cambió algo que va a la cuenta: llegó una canción, un ♥, un nombre o una lista. Los conteos no avisan: van con lo siguiente. */
  val cambioAlgo: SharedFlow<Unit> = _cambioAlgo

  private fun avisar() {
    _cambioAlgo.tryEmit(Unit)
  }

  private val sincronizando = Mutex()
  @Volatile private var sincronizada = false

  /** La vista ya lista; espera a la base si todavía no se ha leído. */
  suspend fun vistaLista(): Vista = vista.value ?: vista.first { it != null }!!

  /**
   * Pone la base al día con la música que hay hoy en el aparato. Se llama al abrir la app: así
   * aparece la música nueva y se marcan las que ya no están. Nunca borra ♥, conteos ni listas.
   */
  suspend fun sincronizar() =
    sincronizando.withLock {
      val archivos = musica.leer() ?: return@withLock
      val fusion = fusionar(canciones.todasAhora(), archivos, ::nuevoId)
      if (!fusion.vacia) {
        canciones.sincronizar(fusion.antes, fusion.despues)
        avisar()
      }
      sincronizada = true
    }

  /**
   * Hace [bloque] sin que se sincronice en el medio: la papelera guarda el archivo recuperado y
   * apunta su fila a él antes de que la sincronización lo vea (y lo tome por otra canción).
   */
  suspend fun <T> sinSincronizar(bloque: suspend () -> T): T = sincronizando.withLock { bloque() }

  /** La fila [id] ahora es otro archivo ([numero]: el de MediaStore, en Android). Solo dentro de [sinSincronizar]. */
  suspend fun apuntar(id: String, numero: Long?, ruta: String, nombre: String, tamano: Long) = canciones.apuntar(id, numero, ruta, nombre, tamano)

  /** Avisa cuando cambia algo de la música del aparato (llegó o se borró una canción). */
  fun cambios(): Flow<Unit> = musica.cambios()

  /**
   * Todas las canciones, leídas de la base. Justo después de [sincronizar] la [vista] todavía no
   * se ha puesto al día (llega un instante después); esto sí.
   */
  suspend fun cancionesAhora(): List<Cancion> = canciones.todasAhora()

  /** Para el servicio: si la app no se ha abierto (reanudar desde el panel), sincroniza una vez. */
  suspend fun sincronizarSiHaceFalta(): Vista {
    if (!sincronizada) sincronizar()
    return vistaLista()
  }

  /**
   * Busca una canción por su id o, si viene de una cola guardada por la Etapa 1, por su número
   * de MediaStore. Los ids de Tonada nunca son solo números, así que no se confunden.
   */
  fun cancion(id: String): Cancion? {
    val v = vista.value ?: return null
    return v.cancion(id) ?: id.toLongOrNull()?.let(v::cancionPorNumero)
  }

  /** Marca o desmarca el ♥. Devuelve cómo quedó. */
  suspend fun alternarFavorita(id: String): Boolean {
    val si = !(cancion(id)?.favorita ?: return false)
    canciones.ponerFavorita(id, si, ahora())
    avisar()
    return si
  }

  suspend fun registrarReproduccion(id: String) = canciones.registrarReproduccion(id, ahora())

  /** «Cambiar nombre o artista». Desde ahí el nombre es el de la persona, no el del archivo. */
  suspend fun editarCancion(id: String, titulo: String, artista: String, album: String?) {
    canciones.editar(id, titulo, artista, album, ahora())
    avisar()
  }

  // ---------- Listas ----------

  suspend fun crearLista(nombre: String): Lista = 
    Lista(nuevoId(), nombre, ahora()).also {
      listas.crear(it)
      avisar()
    }

  suspend fun renombrarLista(id: String, nombre: String) {
    listas.renombrar(id, nombre, ahora())
    avisar()
  }

  /** Solo se borra la lista: las canciones siguen en el celular. */
  suspend fun eliminarLista(id: String) {
    listas.eliminar(id, ahora())
    avisar()
  }

  /** Agrega al final las que no estaban. Devuelve cuántas entraron. */
  suspend fun agregarALista(id: String, ids: List<String>): Int = listas.agregar(id, ids, ahora()).also { avisar() }

  suspend fun quitarDeLista(id: String, cancionId: String) {
    listas.quitar(id, cancionId, ahora())
    avisar()
  }
}

/** Un id propio de Tonada, que no se repite en ningún aparato. */
private fun nuevoId(): String = Uuid.random().toString()
