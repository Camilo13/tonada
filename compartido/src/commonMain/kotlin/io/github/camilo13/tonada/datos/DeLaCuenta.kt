package io.github.camilo13.tonada.datos

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import io.github.camilo13.tonada.cuenta.CancionDeCuenta
import io.github.camilo13.tonada.cuenta.Cuaderno
import io.github.camilo13.tonada.cuenta.ListaDeCuenta
import io.github.camilo13.tonada.cuenta.Puesto
import io.github.camilo13.tonada.cuenta.enOrden
import io.github.camilo13.tonada.cuenta.unir
import kotlinx.coroutines.flow.Flow

/**
 * Lo que se quitó de una lista, o la lista entera ([LA_LISTA]). Sin esta marca volvería desde otro
 * aparato que todavía la tiene.
 */
@Entity(tableName = "quitados", primaryKeys = ["listaId", "cancionId"])
data class Quitado(val listaId: String, val cancionId: String, val cuando: Long) {
  companion object {
    const val LA_LISTA = ""
  }
}

/** Los nombres se guardan en la base: no se cambian. */
enum class EstadoEnCuenta {
  /** La persona pidió subirla. */
  POR_SUBIR,
  EN_LA_CUENTA,
  QUITADA,
  /** Es igual a otra que este aparato ya tiene en la cuenta: no se sube dos veces. */
  REPETIDA,
}

/** Las canciones que están en la cuenta, estuvieron o van a estar. [EnCuenta.huella] es el SHA-256 del archivo, o vacía si no se ha leído. Las que no salen aquí son solo de este aparato. */
@Entity(
  tableName = "en_cuenta",
  foreignKeys = [ForeignKey(entity = FilaDeCancion::class, parentColumns = ["id"], childColumns = ["cancionId"], onDelete = ForeignKey.CASCADE)],
)
data class EnCuenta(@PrimaryKey val cancionId: String, val huella: String, val estado: EstadoEnCuenta, val cambio: Long)

/** Cuántas veces sonó en otro aparato. En `canciones` va el total; las de aquí son la resta. */
@Entity(
  tableName = "escuchas_de_otros",
  primaryKeys = ["cancionId", "aparato"],
  foreignKeys = [ForeignKey(entity = FilaDeCancion::class, parentColumns = ["id"], childColumns = ["cancionId"], onDelete = ForeignKey.CASCADE)],
)
data class EscuchasDeOtro(val cancionId: String, val aparato: String, val veces: Int)

/** Una canción que ya estaba en la cuenta con otro id: el que tenía aquí y el que quedó. */
@Entity(tableName = "mismas") data class Misma(@PrimaryKey val id: String, val es: String)

@Dao
interface CuentaDao {
  @Query("SELECT * FROM mismas") fun mismas(): Flow<List<Misma>>

  @Query("SELECT * FROM mismas") suspend fun mismasAhora(): List<Misma>

  @Query("SELECT * FROM en_cuenta") suspend fun enCuenta(): List<EnCuenta>

  @Query("SELECT * FROM en_cuenta") fun mirarEnCuenta(): Flow<List<EnCuenta>>

  @Query("SELECT * FROM canciones") suspend fun filas(): List<FilaDeCancion>

  @Query("SELECT * FROM archivos") suspend fun archivos(): List<ArchivoDeCancion>

  @Query("SELECT * FROM escuchas_de_otros") suspend fun escuchasDeOtros(): List<EscuchasDeOtro>

  @Query("SELECT * FROM listas") suspend fun listas(): List<Lista>

  @Query("SELECT * FROM lista_canciones ORDER BY listaId, posicion") suspend fun puestos(): List<ListaCancion>

  @Query("SELECT * FROM quitados") suspend fun quitados(): List<Quitado>

  @Upsert suspend fun ponerEnCuenta(e: List<EnCuenta>)

  @Upsert suspend fun ponerFilas(filas: List<FilaDeCancion>)

  @Upsert suspend fun ponerArchivo(a: ArchivoDeCancion)

  @Upsert suspend fun ponerEscuchas(e: List<EscuchasDeOtro>)

  @Upsert suspend fun ponerListas(l: List<Lista>)

  @Upsert suspend fun ponerMismas(m: List<Misma>)

  @Upsert suspend fun ponerPuestos(p: List<ListaCancion>)

  @Query("DELETE FROM lista_canciones WHERE listaId = :id") suspend fun vaciarLista(id: String)

  @Query("DELETE FROM listas WHERE id = :id") suspend fun borrarLista(id: String)

  @Query("DELETE FROM canciones WHERE id = :id") suspend fun borrarFila(id: String)

  @Query("DELETE FROM archivos WHERE cancionId = :id") suspend fun borrarArchivo(id: String)

  @Query("UPDATE OR IGNORE en_youtube SET cancionId = :es WHERE cancionId = :id") suspend fun pasarVideo(id: String, es: String)

  /** Las que se borraron de este aparato y siguen en la cuenta: que vuelvan a bajar. */
  @Query("DELETE FROM archivos WHERE disponible = 0 AND cancionId IN (SELECT cancionId FROM en_cuenta WHERE estado = 'EN_LA_CUENTA')")
  suspend fun volverATraer(): Int

  @Query("DELETE FROM en_cuenta") suspend fun olvidarEnCuenta()

  @Query("UPDATE canciones SET reproducciones = MAX(0, reproducciones - COALESCE((SELECT SUM(veces) FROM escuchas_de_otros WHERE cancionId = canciones.id), 0))")
  suspend fun dejarLasDeAqui()

  @Query("DELETE FROM escuchas_de_otros") suspend fun olvidarEscuchas()

  @Query("DELETE FROM canciones WHERE id NOT IN (SELECT cancionId FROM archivos)") suspend fun borrarSinArchivo()

  /** Al salir de la cuenta: queda la música de este aparato, con sus ♥ y sus listas. */
  @Transaction
  suspend fun olvidar() {
    dejarLasDeAqui()
    olvidarEscuchas()
    olvidarEnCuenta()
    borrarSinArchivo()
  }

  /** Lo que este aparato sabe de las canciones que están en la cuenta (o que se quitaron de ella). */
  @Transaction
  suspend fun cuaderno(aparato: String): Cuaderno {
    val todasEnCuenta = enCuenta()
    // Sin huella: se dijo que no se subiera antes de que llegara a la cuenta. Eso es solo de aquí.
    val enCuenta =
      todasEnCuenta
        .filter { it.huella.isNotEmpty() && (it.estado == EstadoEnCuenta.EN_LA_CUENTA || it.estado == EstadoEnCuenta.QUITADA) }
        .associateBy { it.cancionId }
    val vanEnListas = todasEnCuenta.map { it.cancionId }.toSet()
    val deOtros = escuchasDeOtros().groupBy { it.cancionId }
    val canciones =
      filas().mapNotNull { f ->
        val e = enCuenta[f.id] ?: return@mapNotNull null
        val otras = deOtros[f.id].orEmpty().associate { it.aparato to it.veces }
        val aqui = f.reproducciones - otras.values.sum()
        f.id to
          CancionDeCuenta(
            titulo = f.titulo,
            artista = f.artista,
            album = f.album,
            pista = f.pista,
            editada = f.editada,
            nombreEn = f.nombreEn,
            duracionMs = f.duracionMs,
            agregada = f.agregada,
            favorita = f.favorita,
            favoritaEn = f.favoritaEn,
            favoritaCambio = f.favoritaCambio,
            escuchas = if (aqui > 0) otras + (aparato to aqui) else otras,
            ultimaVez = f.ultimaVez,
            huella = e.huella,
            quitada = e.estado == EstadoEnCuenta.QUITADA,
            cambio = e.cambio,
          )
      }
    val puestos = puestos().filter { it.cancionId in vanEnListas }.groupBy { it.listaId }
    val quitados = quitados().groupBy { it.listaId }
    fun deLista(id: String): Map<String, Puesto> {
      val todos = HashMap<String, Puesto>()
      for (q in quitados[id].orEmpty()) if (q.cancionId != Quitado.LA_LISTA) todos[q.cancionId] = Puesto(-1, q.cuando)
      for (p in puestos[id].orEmpty()) todos[p.cancionId] = Puesto(p.agregada, todos[p.cancionId]?.quitada ?: -1)
      return todos
    }
    val listas = listas().associate { it.id to ListaDeCuenta(it.nombre, it.creada, it.cambiada, canciones = deLista(it.id)) }
    val borradas =
      quitados().filter { it.cancionId == Quitado.LA_LISTA && it.listaId !in listas }.associate { it.listaId to ListaDeCuenta("", it.cuando, borrada = true) }
    return Cuaderno(canciones.toMap(), listas + borradas, mismasAhora().associate { it.id to it.es })
  }

  /**
   * Junta lo de aquí con [otros] y deja la base igual a eso, todo de una vez: si alguien toca un ♥
   * en el medio, espera. No toca ningún archivo. Devuelve lo que quedó.
   */
  @Transaction
  suspend fun juntar(aparato: String, otros: List<Cuaderno>): Cuaderno {
    val unido = unir(otros + cuaderno(aparato))
    cambiarIds(unido.mismas)
    ponerCanciones(aparato, unido)
    ponerListas(unido)
    return unido
  }

  /** La misma canción tenía aquí un id y en otro aparato otro: queda uno, con su archivo y sus listas. */
  @Transaction
  suspend fun cambiarIds(mismas: Map<String, String>) {
    val filas = filas().associateBy { it.id }.toMutableMap()
    val archivos = archivos().associateBy { it.cancionId }.toMutableMap()
    val yaDichas = mismasAhora().associate { it.id to it.es }
    val porDecir = mismas.filter { yaDichas[it.key] != it.value }
    if (porDecir.isNotEmpty()) ponerMismas(porDecir.map { Misma(it.key, it.value) })
    val cambian = mismas.filterKeys { it in filas }
    if (cambian.isEmpty()) return
    val puestos = puestos()
    val enCuenta = enCuenta().associateBy { it.cancionId }
    val escuchas = escuchasDeOtros().groupBy { it.cancionId }
    for ((id, es) in cambian) {
      val vieja = filas.getValue(id)
      // Los conteos y el ♥ los pone después ponerCanciones, con lo de todos.
      if (es !in filas) {
        filas[es] = vieja.copy(id = es)
        ponerFilas(listOf(filas.getValue(es)))
        enCuenta[id]?.let { ponerEnCuenta(listOf(it.copy(cancionId = es))) }
        ponerEscuchas(escuchas[id].orEmpty().map { it.copy(cancionId = es) })
      }
      val suyo = archivos[id]
      // Su número es de una sola fila: primero se suelta. Si las dos tienen archivo, queda el que esté.
      borrarArchivo(id)
      if (suyo != null && archivos[es]?.disponible != true) {
        archivos[es] = suyo.copy(cancionId = es)
        ponerArchivo(archivos.getValue(es))
      }
      pasarVideo(id, es)
    }
    for ((lista, suyos) in puestos.groupBy { it.listaId }) {
      if (suyos.none { it.cancionId in cambian }) continue
      vaciarLista(lista)
      ponerPuestos(suyos.map { it.copy(cancionId = cambian[it.cancionId] ?: it.cancionId) }.distinctBy { it.cancionId })
    }
    cambian.keys.forEach { borrarFila(it) }
  }

  @Transaction
  suspend fun ponerCanciones(aparato: String, unido: Cuaderno) {
    val filas = filas().associateBy { it.id }
    val conArchivo = archivos().filter { it.disponible }.map { it.cancionId }.toSet()
    val enCuenta = enCuenta().associateBy { it.cancionId }
    val escuchas = escuchasDeOtros().toSet()
    val nuevasFilas = mutableListOf<FilaDeCancion>()
    val nuevasEnCuenta = mutableListOf<EnCuenta>()
    val nuevasEscuchas = mutableListOf<EscuchasDeOtro>()
    for ((id, c) in unido.canciones) {
      val fila = filas[id]
      // Una que se quitó antes de llegar aquí: la marca ya va en el cuaderno, no hace falta la fila.
      if (fila == null && c.quitada) continue
      val base =
        fila ?: FilaDeCancion(id, c.titulo, c.artista, c.album, c.pista, c.duracionMs, c.agregada, Cancion.ORIGEN_CELULAR, false, false, 0, 0, 0)
      // El nombre sin cambiar sale del archivo, y cada aparato lo lee a su manera: solo se toma de
      // la cuenta si alguien lo escribió o si aquí no hay archivo.
      val delaCuenta = c.editada || id !in conArchivo
      val nueva =
        base.copy(
          titulo = if (delaCuenta) c.titulo else base.titulo,
          artista = if (delaCuenta) c.artista else base.artista,
          album = if (delaCuenta) c.album else base.album,
          editada = if (delaCuenta) c.editada else base.editada,
          nombreEn = if (delaCuenta) c.nombreEn else base.nombreEn,
          favorita = c.favorita,
          favoritaEn = c.favoritaEn,
          favoritaCambio = c.favoritaCambio,
          reproducciones = c.escuchas.values.sum(),
          ultimaVez = c.ultimaVez,
        )
      if (nueva != fila) nuevasFilas += nueva
      val estado = EnCuenta(id, c.huella, if (c.quitada) EstadoEnCuenta.QUITADA else EstadoEnCuenta.EN_LA_CUENTA, c.cambio)
      val previo = enCuenta[id]
      // Si aquí se pidió volver a subirla después de que se quitó, eso manda.
      if (previo != estado && (previo == null || previo.estado != EstadoEnCuenta.POR_SUBIR || previo.cambio < c.cambio)) nuevasEnCuenta += estado
      for ((otro, veces) in c.escuchas) if (otro != aparato) EscuchasDeOtro(id, otro, veces).let { if (it !in escuchas) nuevasEscuchas += it }
    }
    if (nuevasFilas.isNotEmpty()) ponerFilas(nuevasFilas)
    if (nuevasEnCuenta.isNotEmpty()) ponerEnCuenta(nuevasEnCuenta)
    if (nuevasEscuchas.isNotEmpty()) ponerEscuchas(nuevasEscuchas)
  }

  @Transaction
  suspend fun ponerListas(unido: Cuaderno) {
    val listas = listas().associateBy { it.id }
    val puestos = puestos().groupBy { it.listaId }
    val conFila = filas().map { it.id }.toSet()
    for ((id, l) in unido.listas) {
      val previa = listas[id]
      if (l.borrada) {
        if (previa != null) {
          vaciarLista(id)
          borrarLista(id)
        }
        continue
      }
      val nueva = Lista(id, l.nombre, l.creada, l.cambiada)
      if (nueva != previa) ponerListas(listOf(nueva))
      val antes = puestos[id].orEmpty()
      // Las que son solo de este aparato siguen en su lista, en su lugar.
      val soloDeAqui = antes.filter { it.cancionId !in unido.canciones }.map { it.cancionId to it.agregada }
      val quedan =
        (l.enOrden().filter { it.first in conFila && it.first in unido.canciones }.map { it.first to it.second.agregada } + soloDeAqui)
          .sortedWith(compareBy({ it.second }, { it.first }))
          .mapIndexed { i, (cancion, agregada) -> ListaCancion(id, i, cancion, agregada) }
      if (quedan.map { it.cancionId to it.agregada } != antes.map { it.cancionId to it.agregada }) {
        vaciarLista(id)
        ponerPuestos(quedan)
      }
    }
  }
}
