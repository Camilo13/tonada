package io.github.camilo13.tonada.datos

import androidx.room3.AutoMigration
import androidx.room3.ConstructedBy
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.Transaction
import androidx.room3.Upsert
import androidx.sqlite.SQLiteDriver
import kotlinx.coroutines.flow.Flow

/** Cada canción con su archivo de este aparato. Sin archivo, no está disponible. */
private const val CON_SU_ARCHIVO =
  """
  SELECT c.*, a.numero, COALESCE(a.rutaRelativa, '') AS rutaRelativa, COALESCE(a.nombreArchivo, '') AS nombreArchivo,
    COALESCE(a.tamano, 0) AS tamano, COALESCE(a.albumId, 0) AS albumId, COALESCE(a.disponible, 0) AS disponible
  FROM canciones c LEFT JOIN archivos a ON a.cancionId = c.id
  """

@Dao
interface CancionesDao {
  @Query(CON_SU_ARCHIVO)
  fun todas(): Flow<List<Cancion>>

  @Query(CON_SU_ARCHIVO)
  suspend fun todasAhora(): List<Cancion>

  @Upsert
  suspend fun guardarFilas(filas: List<FilaDeCancion>)

  @Upsert
  suspend fun guardarArchivos(archivos: List<ArchivoDeCancion>)

  @Transaction
  suspend fun guardar(canciones: List<Cancion>) {
    guardarFilas(canciones.map { it.fila() })
    guardarArchivos(canciones.map { it.archivo() })
  }

  @Query("UPDATE canciones SET favorita = :favorita, favoritaEn = CASE WHEN :favorita THEN :cuando ELSE 0 END, favoritaCambio = :cuando WHERE id = :id")
  suspend fun ponerFavorita(id: String, favorita: Boolean, cuando: Long)

  /** «Cambiar nombre o artista»: desde ahí ya no se toma del archivo. */
  @Query("UPDATE canciones SET titulo = :titulo, artista = :artista, album = :album, editada = 1, nombreEn = :cuando WHERE id = :id")
  suspend fun editar(id: String, titulo: String, artista: String, album: String?, cuando: Long)

  /** Volvió de la papelera: la canción apunta al archivo nuevo y vuelve a estar, con su ♥ y sus listas. */
  @Query("UPDATE archivos SET numero = :numero, rutaRelativa = :ruta, nombreArchivo = :nombre, tamano = :tamano, disponible = 1 WHERE cancionId = :id")
  suspend fun apuntar(id: String, numero: Long?, ruta: String, nombre: String, tamano: Long)

  @Query("UPDATE canciones SET reproducciones = reproducciones + 1, ultimaVez = :cuando WHERE id = :id")
  suspend fun registrarReproduccion(id: String, cuando: Long)

  /** Lo que cambió en los archivos, de una sola vez: o se guarda todo o nada. */
  @Transaction
  suspend fun sincronizar(antes: List<Cancion>, despues: List<Cancion>) {
    if (antes.isNotEmpty()) guardar(antes)
    if (despues.isNotEmpty()) guardar(despues)
  }
}

@Dao
interface ListasDao {
  @Query("SELECT * FROM listas")
  fun listas(): Flow<List<Lista>>

  @Query("SELECT * FROM lista_canciones ORDER BY listaId, posicion")
  fun puestos(): Flow<List<ListaCancion>>

  @Insert
  suspend fun crear(lista: Lista)

  @Query("UPDATE listas SET nombre = :nombre, cambiada = :cuando WHERE id = :id")
  suspend fun renombrar(id: String, nombre: String, cuando: Long)

  @Query("DELETE FROM lista_canciones WHERE listaId = :id")
  suspend fun vaciar(id: String)

  @Query("DELETE FROM listas WHERE id = :id")
  suspend fun borrar(id: String)

  @Upsert
  suspend fun marcarQuitado(q: Quitado)

  /** Borra la lista y sus puestos, y deja la marca. Las canciones siguen en el aparato. */
  @Transaction
  suspend fun eliminar(id: String, cuando: Long) {
    vaciar(id)
    borrar(id)
    marcarQuitado(Quitado(id, Quitado.LA_LISTA, cuando))
  }

  @Query("SELECT cancionId FROM lista_canciones WHERE listaId = :id")
  suspend fun idsDe(id: String): List<String>

  @Query("SELECT COALESCE(MAX(posicion), -1) FROM lista_canciones WHERE listaId = :id")
  suspend fun ultimoPuesto(id: String): Int

  @Insert
  suspend fun meter(puestos: List<ListaCancion>)

  /** Agrega al final las que no estaban. Devuelve cuántas entraron. */
  @Transaction
  suspend fun agregar(id: String, ids: List<String>, cuando: Long): Int {
    val nuevos = nuevosPuestos(id, idsDe(id), ids, ultimoPuesto(id) + 1, cuando)
    if (nuevos.isNotEmpty()) meter(nuevos)
    return nuevos.size
  }

  @Query("DELETE FROM lista_canciones WHERE listaId = :id AND cancionId = :cancionId")
  suspend fun sacar(id: String, cancionId: String)

  @Transaction
  suspend fun quitar(id: String, cancionId: String, cuando: Long) {
    sacar(id, cancionId)
    marcarQuitado(Quitado(id, cancionId, cuando))
  }
}

/**
 * La base de datos de Tonada. Cada cambio de esquema sube la versión y lleva su migración
 * (el esquema de cada versión queda en compartido/schemas): nunca se borra la base para empezar de cero.
 */
@Database(
  entities =
    [
      FilaDeCancion::class,
      ArchivoDeCancion::class,
      Lista::class,
      ListaCancion::class,
      EnYouTube::class,
      Quitado::class,
      EnCuenta::class,
      EscuchasDeOtro::class,
      Misma::class,
    ],
  version = 4,
  exportSchema = true,
  // 2 (Tonada 2.7): la tabla en_youtube, para las mezclas del Inicio. Solo se agrega una tabla.
  // 3: la canción y su archivo van aparte (Migraciones.kt).
  // 4: lo que necesita la cuenta para juntar lo de varios aparatos (Migraciones.kt).
  autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@ConstructedBy(ConstructorDeBase::class)
abstract class BaseTonada : RoomDatabase() {
  abstract fun canciones(): CancionesDao

  abstract fun listas(): ListasDao

  abstract fun enYouTube(): EnYouTubeDao

  abstract fun cuenta(): CuentaDao
}

/** Lo escribe Room para cada aparato. */
@Suppress("KotlinNoActualForExpect")
expect object ConstructorDeBase : RoomDatabaseConstructor<BaseTonada> {
  override fun initialize(): BaseTonada
}

/** Abre la base con sus migraciones. Cada aparato dice dónde está el archivo y con qué SQLite. */
fun RoomDatabase.Builder<BaseTonada>.abrir(sqlite: SQLiteDriver): BaseTonada = setDriver(sqlite).addMigrations(*MIGRACIONES).build()
