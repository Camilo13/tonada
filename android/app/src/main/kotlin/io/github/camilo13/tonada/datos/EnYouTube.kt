package io.github.camilo13.tonada.datos

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Upsert

/**
 * Cuál canción de YouTube Music es una de las tuyas, para hacer su mezcla. Se busca una sola vez:
 * si no estaba ([video] null), se vuelve a probar al mes.
 */
@Entity(tableName = "en_youtube")
data class EnYouTube(@PrimaryKey val cancionId: String, val video: String?, val buscada: Long)

@Dao
interface EnYouTubeDao {
  @Query("SELECT * FROM en_youtube WHERE cancionId = :id")
  suspend fun de(id: String): EnYouTube?

  @Upsert
  suspend fun guardar(e: EnYouTube)
}
