package io.github.camilo13.tonada.datos

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * Una canción de la biblioteca. Se enlaza con el archivo que Android ya tiene indexado
 * (MediaStore): Tonada no copia nada. Lo propio de Tonada (♥, conteos, la fecha en que
 * llegó) vive aquí y no se pierde si Android le cambia el número al archivo.
 */
@Entity(tableName = "canciones", indices = [Index(value = ["mediaStoreId"], unique = true)])
data class Cancion(
  /** Un id propio de Tonada (UUID): no cambia aunque Android le cambie el número al archivo. */
  @PrimaryKey val id: String,
  /** El número del archivo en MediaStore. null si se perdió el archivo. */
  val mediaStoreId: Long?,
  /** La carpeta, como la muestra el administrador de archivos: «Snaptube/download». */
  val rutaRelativa: String,
  val nombreArchivo: String,
  val tamano: Long,
  val titulo: String,
  val artista: String,
  val album: String?,
  val albumId: Long,
  val pista: Int?,
  val duracionMs: Long,
  /** Cuándo llegó al celular (milisegundos). */
  val agregada: Long,
  val origen: String = ORIGEN_CELULAR,
  /** Si la persona le cambió el nombre o el artista: ya no se toma de MediaStore. */
  val editada: Boolean = false,
  val favorita: Boolean = false,
  val favoritaEn: Long = 0,
  val reproducciones: Int = 0,
  val ultimaVez: Long = 0,
  /** false si el archivo ya no está (borrado, o la tarjeta SD afuera). No se borra de una vez. */
  val disponible: Boolean = true,
) {
  /** La carpeta sin la «/» del final, que es como se muestra y se agrupa. */
  val carpeta: String
    get() = rutaRelativa.trimEnd('/')

  companion object {
    const val ORIGEN_CELULAR = "celular"
  }
}

@Entity(tableName = "listas")
data class Lista(@PrimaryKey val id: String, val nombre: String, val creada: Long)

/** Una canción dentro de una lista, en su puesto. Al borrar la lista se borran sus puestos. */
@Entity(
  tableName = "lista_canciones",
  primaryKeys = ["listaId", "posicion"],
  foreignKeys =
    [
      ForeignKey(entity = Lista::class, parentColumns = ["id"], childColumns = ["listaId"], onDelete = ForeignKey.CASCADE),
      ForeignKey(entity = Cancion::class, parentColumns = ["id"], childColumns = ["cancionId"], onDelete = ForeignKey.CASCADE),
    ],
  indices = [Index("cancionId")],
)
data class ListaCancion(val listaId: String, val posicion: Int, val cancionId: String)
