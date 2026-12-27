package io.github.camilo13.tonada.datos

import android.content.Context
import android.database.ContentObserver
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Todo lo que muestran las pantallas, ya agrupado y ordenado, de una sola vez. Se arma en
 * segundo plano cada vez que cambia algo en la base, y la pantalla solo lo dibuja.
 */
class Vista(
  /** Las que se pueden oír, en el orden de la web: las recién llegadas primero. */
  val canciones: List<Cancion>,
  val porTitulo: List<Cancion>,
  val artistas: List<Grupo>,
  val albumes: List<Grupo>,
  val carpetas: List<Carpeta>,
  val listas: List<ListaArmada>,
  val favoritas: List<Cancion>,
  val recientes: List<Cancion>,
  val masEscuchadas: List<Cancion>,
) {
  private val porId: Map<String, Cancion> = canciones.associateBy { it.id }

  /** Por su número de MediaStore (colas guardadas por la Etapa 1, y lo que manden otras apps). */
  private val porNumero: Map<Long, Cancion> by lazy { canciones.mapNotNull { c -> c.mediaStoreId?.let { it to c } }.toMap() }

  fun cancion(id: String): Cancion? = porId[id]

  fun cancionPorNumero(numero: Long): Cancion? = porNumero[numero]

  val duracionTotalMs: Long = canciones.sumOf { it.duracionMs }
  val tamanoTotal: Long = canciones.sumOf { it.tamano }

  companion object {
    fun armar(todas: List<Cancion>, listas: List<Lista>, puestos: List<ListaCancion>): Vista {
      val oibles = recienAgregadas(todas.filter { it.disponible && it.mediaStoreId != null })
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
      )
    }
  }
}

/**
 * La biblioteca de Tonada: lo que Android ya tiene indexado (WhatsApp, Bluetooth, Snaptube,
 * Descargas, la tarjeta SD), sin elegir carpetas y sin copiar nada, más lo propio de Tonada
 * (♥, conteos, listas) guardado en la base. Suena desde el archivo original.
 */
class Biblioteca(
  private val contexto: Context,
  private val base: BaseTonada,
  private val preferencias: Preferencias,
  alcance: CoroutineScope,
) {
  private val canciones = base.canciones()
  private val listas = base.listas()

  /** null hasta leer la base la primera vez (es un instante). */
  val vista: StateFlow<Vista?> =
    combine(canciones.todas(), listas.listas(), listas.puestos()) { c, l, p -> Vista.armar(c, l, p) }
      .flowOn(Dispatchers.Default)
      .stateIn(alcance, SharingStarted.Eagerly, null)

  private val sincronizando = Mutex()
  @Volatile private var sincronizada = false

  /** La vista ya lista; espera a la base si todavía no se ha leído. */
  suspend fun vistaLista(): Vista = vista.value ?: vista.first { it != null }!!

  /**
   * Pone la base al día con lo que hay hoy en el celular. Se llama al abrir la app: así
   * aparece la música nueva y se marcan las que ya no están. Nunca borra ♥, conteos ni listas.
   */
  suspend fun sincronizar() =
    sincronizando.withLock {
      withContext(Dispatchers.IO) {
        val archivos =
          try {
            leerMediaStore(contexto)
          } catch (e: SecurityException) {
            Log.w(TAG, "Sin permiso para leer la música", e)
            return@withContext
          }
        val fusion = fusionar(canciones.todasAhora(), archivos) { UUID.randomUUID().toString() }
        if (!fusion.vacia) canciones.sincronizar(fusion.antes, fusion.despues)
        traerFavoritasDeLaEtapa1()
        sincronizada = true
      }
    }

  /**
   * Hace [bloque] sin que se sincronice en el medio: la papelera guarda el archivo recuperado y
   * apunta su fila a él antes de que la sincronización lo vea (y lo tome por otra canción).
   */
  suspend fun <T> sinSincronizar(bloque: suspend () -> T): T = sincronizando.withLock { bloque() }

  /** La fila [id] ahora es el archivo [numero]. Solo dentro de [sinSincronizar]. */
  suspend fun apuntar(id: String, numero: Long, ruta: String, nombre: String, tamano: Long) = canciones.apuntar(id, numero, ruta, nombre, tamano)

  /** Avisa cuando Android cambia algo de la música del celular (llegó o se borró una canción). */
  fun cambios(): Flow<Unit> = callbackFlow {
    val observador =
      object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) {
          trySend(Unit)
        }
      }
    contexto.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observador)
    awaitClose { contexto.contentResolver.unregisterContentObserver(observador) }
  }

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
    val ahora = !(cancion(id)?.favorita ?: return false)
    canciones.ponerFavorita(id, ahora, if (ahora) System.currentTimeMillis() else 0)
    return ahora
  }

  suspend fun registrarReproduccion(id: String) = canciones.registrarReproduccion(id, System.currentTimeMillis())

  /** «Cambiar nombre o artista». Desde ahí el nombre es el de la persona, no el del archivo. */
  suspend fun editarCancion(id: String, titulo: String, artista: String, album: String?) =
    canciones.editar(id, titulo, artista, album)

  // ---------- Listas, como en js/biblioteca.js ----------

  suspend fun crearLista(nombre: String): Lista {
    val l = Lista(UUID.randomUUID().toString(), nombre, System.currentTimeMillis())
    listas.crear(l)
    return l
  }

  suspend fun renombrarLista(id: String, nombre: String) = listas.renombrar(id, nombre)

  /** Solo se borra la lista: las canciones siguen en el celular. */
  suspend fun eliminarLista(id: String) = listas.eliminar(id)

  /** Agrega al final las que no estaban. Devuelve cuántas entraron. */
  suspend fun agregarALista(id: String, ids: List<String>): Int = listas.agregar(id, ids)

  suspend fun quitarDeLista(id: String, cancionId: String) = listas.quitar(id, cancionId)

  /** La Etapa 1 guardaba los ♥ aparte, por número de MediaStore. Se pasan a la base una sola vez. */
  private suspend fun traerFavoritasDeLaEtapa1() {
    val numeros = preferencias.favoritasViejas()
    if (numeros.isEmpty()) return
    canciones.marcarFavoritasPorNumero(numeros.toList(), System.currentTimeMillis())
    preferencias.olvidarFavoritasViejas()
  }

  private companion object {
    const val TAG = "Biblioteca"
  }
}
