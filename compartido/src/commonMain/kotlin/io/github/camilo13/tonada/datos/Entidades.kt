package io.github.camilo13.tonada.datos

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * Una canción de la biblioteca, como la usan las pantallas: lo suyo ([FilaDeCancion]) y su archivo
 * en este aparato ([ArchivoDeCancion]), que en la base van aparte. Tonada no copia nada: suena
 * desde el archivo original.
 */
data class Cancion(
  /** Un id propio de Tonada (UUID): no cambia aunque el archivo cambie de sitio. */
  val id: String,
  /** El número que el sistema le da al archivo (en Android, el de MediaStore). null si no usa números o si se perdió. */
  val numero: Long?,
  /** La carpeta, como la muestra el administrador de archivos: «Snaptube/download». */
  val rutaRelativa: String,
  val nombreArchivo: String,
  val tamano: Long,
  val titulo: String,
  val artista: String,
  val album: String?,
  /** El número del álbum en MediaStore, para su carátula. 0 donde no hay. */
  val albumId: Long,
  val pista: Int?,
  val duracionMs: Long,
  /** Cuándo llegó (milisegundos). */
  val agregada: Long,
  val origen: String = ORIGEN_CELULAR,
  /** Si la persona le cambió el nombre o el artista: ya no se toma del archivo. */
  val editada: Boolean = false,
  val favorita: Boolean = false,
  val favoritaEn: Long = 0,
  val reproducciones: Int = 0,
  val ultimaVez: Long = 0,
  /** Si el archivo está en este aparato. false si se borró, o con la tarjeta SD afuera: no se olvida de una vez. */
  val disponible: Boolean = true,
  /** Cuándo se cambió el nombre, y cuándo se puso o se quitó el ♥. Entre dos aparatos vale lo último que se hizo. */
  val nombreEn: Long = 0,
  val favoritaCambio: Long = 0,
) {
  /** La carpeta sin la «/» del final, que es como se muestra y se agrupa. */
  val carpeta: String
    get() = rutaRelativa.trimEnd('/')

  internal fun fila() =
    FilaDeCancion(
      id, titulo, artista, album, pista, duracionMs, agregada, origen, editada, favorita, favoritaEn, reproducciones, ultimaVez, nombreEn, favoritaCambio,
    )

  internal fun archivo() = ArchivoDeCancion(id, numero, rutaRelativa, nombreArchivo, tamano, albumId, disponible)

  companion object {
    /** Llegó como archivo a este aparato. (El valor se guarda en la base: no se cambia.) */
    const val ORIGEN_CELULAR = "celular"
  }
}

/** Lo que es de la canción en cualquier aparato: su nombre, el ♥ y los conteos. */
@Entity(tableName = "canciones")
data class FilaDeCancion(
  @PrimaryKey val id: String,
  val titulo: String,
  val artista: String,
  val album: String?,
  val pista: Int?,
  val duracionMs: Long,
  val agregada: Long,
  val origen: String,
  val editada: Boolean,
  val favorita: Boolean,
  val favoritaEn: Long,
  val reproducciones: Int,
  val ultimaVez: Long,
  @ColumnInfo(defaultValue = "0") val nombreEn: Long = 0,
  @ColumnInfo(defaultValue = "0") val favoritaCambio: Long = 0,
)

/** Dónde está el archivo de una canción en este aparato. En otro puede estar en otra parte, o no estar. */
@Entity(
  tableName = "archivos",
  foreignKeys = [ForeignKey(entity = FilaDeCancion::class, parentColumns = ["id"], childColumns = ["cancionId"], onDelete = ForeignKey.CASCADE)],
  indices = [Index(value = ["numero"], unique = true)],
)
data class ArchivoDeCancion(
  @PrimaryKey val cancionId: String,
  val numero: Long?,
  val rutaRelativa: String,
  val nombreArchivo: String,
  val tamano: Long,
  val albumId: Long,
  val disponible: Boolean,
)

@Entity(tableName = "listas")
data class Lista(
  @PrimaryKey val id: String,
  val nombre: String,
  val creada: Long,
  /** Cuándo se le cambió el nombre. */
  @ColumnInfo(defaultValue = "0") val cambiada: Long = 0,
)

/** Una canción dentro de una lista, en su puesto. Al borrar la lista se borran sus puestos. */
@Entity(
  tableName = "lista_canciones",
  primaryKeys = ["listaId", "posicion"],
  foreignKeys =
    [
      ForeignKey(entity = Lista::class, parentColumns = ["id"], childColumns = ["listaId"], onDelete = ForeignKey.CASCADE),
      ForeignKey(entity = FilaDeCancion::class, parentColumns = ["id"], childColumns = ["cancionId"], onDelete = ForeignKey.CASCADE),
    ],
  indices = [Index("cancionId")],
)
data class ListaCancion(
  val listaId: String,
  val posicion: Int,
  val cancionId: String,
  /** Cuándo entró. Da el orden al juntar la lista con la de otro aparato. */
  @ColumnInfo(defaultValue = "0") val agregada: Long = 0,
)
