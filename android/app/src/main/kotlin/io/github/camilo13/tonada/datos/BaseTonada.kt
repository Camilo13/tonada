package io.github.camilo13.tonada.datos

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import androidx.room3.Upsert
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow

@Dao
interface CancionesDao {
  @Query("SELECT * FROM canciones")
  fun todas(): Flow<List<Cancion>>

  @Query("SELECT * FROM canciones")
  suspend fun todasAhora(): List<Cancion>

  @Upsert
  suspend fun guardar(canciones: List<Cancion>)

  @Query("UPDATE canciones SET favorita = :favorita, favoritaEn = :cuando WHERE id = :id")
  suspend fun ponerFavorita(id: String, favorita: Boolean, cuando: Long)

  @Query("UPDATE canciones SET favorita = 1, favoritaEn = :cuando WHERE mediaStoreId IN (:numeros) AND favorita = 0")
  suspend fun marcarFavoritasPorNumero(numeros: List<Long>, cuando: Long)

  /** «Cambiar nombre o artista»: desde ahí ya no se toma de MediaStore. */
  @Query("UPDATE canciones SET titulo = :titulo, artista = :artista, album = :album, editada = 1 WHERE id = :id")
  suspend fun editar(id: String, titulo: String, artista: String, album: String?)

  /** Volvió de la papelera: la fila apunta al archivo nuevo y vuelve a estar, con su ♥ y sus listas. */
  @Query("UPDATE canciones SET mediaStoreId = :numero, rutaRelativa = :ruta, nombreArchivo = :nombre, tamano = :tamano, disponible = 1 WHERE id = :id")
  suspend fun apuntar(id: String, numero: Long, ruta: String, nombre: String, tamano: Long)

  @Query("UPDATE canciones SET reproducciones = reproducciones + 1, ultimaVez = :cuando WHERE id = :id")
  suspend fun registrarReproduccion(id: String, cuando: Long)

  /** Lo que cambió en MediaStore, de una sola vez: o se guarda todo o nada. */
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

  @Query("UPDATE listas SET nombre = :nombre WHERE id = :id")
  suspend fun renombrar(id: String, nombre: String)

  @Query("DELETE FROM lista_canciones WHERE listaId = :id")
  suspend fun vaciar(id: String)

  @Query("DELETE FROM listas WHERE id = :id")
  suspend fun borrar(id: String)

  /** Borra la lista y sus puestos. Las canciones siguen en el celular. */
  @Transaction
  suspend fun eliminar(id: String) {
    vaciar(id)
    borrar(id)
  }

  @Query("SELECT cancionId FROM lista_canciones WHERE listaId = :id")
  suspend fun idsDe(id: String): List<String>

  @Query("SELECT COALESCE(MAX(posicion), -1) FROM lista_canciones WHERE listaId = :id")
  suspend fun ultimoPuesto(id: String): Int

  @Insert
  suspend fun meter(puestos: List<ListaCancion>)

  /** Agrega al final las que no estaban. Devuelve cuántas entraron. */
  @Transaction
  suspend fun agregar(id: String, ids: List<String>): Int {
    val nuevos = nuevosPuestos(id, idsDe(id), ids, ultimoPuesto(id) + 1)
    if (nuevos.isNotEmpty()) meter(nuevos)
    return nuevos.size
  }

  @Query("DELETE FROM lista_canciones WHERE listaId = :id AND cancionId = :cancionId")
  suspend fun quitar(id: String, cancionId: String)
}

/**
 * La base de datos de Tonada. Cada cambio de esquema sube la versión y lleva su migración
 * (el esquema de cada versión queda en app/schemas): nunca se borra la base para empezar de cero.
 */
@Database(
  entities = [Cancion::class, Lista::class, ListaCancion::class, EnYouTube::class],
  version = 2,
  exportSchema = true,
  // 2 (Tonada 2.7): la tabla en_youtube, para las mezclas del Inicio. Solo se agrega una tabla.
  autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class BaseTonada : RoomDatabase() {
  abstract fun canciones(): CancionesDao

  abstract fun listas(): ListasDao

  abstract fun enYouTube(): EnYouTubeDao

  companion object {
    fun abrir(contexto: Context): BaseTonada =
      Room.databaseBuilder<BaseTonada>(contexto.applicationContext, "tonada.db")
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
  }
}
