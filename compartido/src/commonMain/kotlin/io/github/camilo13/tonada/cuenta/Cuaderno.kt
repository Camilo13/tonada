package io.github.camilo13.tonada.cuenta

import kotlinx.serialization.Serializable

/**
 * Lo que un aparato sabe de la música de la cuenta. Cada uno escribe solo el suyo y lee los de los
 * demás: así dos aparatos nunca se pisan. [unir] los junta y da lo mismo en cualquier orden y
 * cuantas veces se haga (regla 4 de ARQUITECTURA.md).
 */
@Serializable
data class Cuaderno(
  val canciones: Map<String, CancionDeCuenta> = emptyMap(),
  val listas: Map<String, ListaDeCuenta> = emptyMap(),
  /** Ids que resultaron ser la misma canción: el de antes y el que quedó. */
  val mismas: Map<String, String> = emptyMap(),
)

@Serializable
data class CancionDeCuenta(
  val titulo: String,
  val artista: String,
  val album: String? = null,
  val pista: Int? = null,
  val editada: Boolean = false,
  val nombreEn: Long = 0,
  val duracionMs: Long = 0,
  /** Cuándo llegó por primera vez a alguno de los aparatos. */
  val agregada: Long = 0,
  val favorita: Boolean = false,
  val favoritaEn: Long = 0,
  val favoritaCambio: Long = 0,
  /** Cuántas veces ha sonado en cada aparato. */
  val escuchas: Map<String, Int> = emptyMap(),
  val ultimaVez: Long = 0,
  /** SHA-256 del archivo: dos con la misma son la misma canción. */
  val huella: String,
  /** Se quitó de la cuenta. La marca queda, para que no vuelva desde otro aparato (regla 5). */
  val quitada: Boolean = false,
  val cambio: Long = 0,
)

@Serializable
data class ListaDeCuenta(
  val nombre: String,
  val creada: Long,
  val cambiada: Long = 0,
  val borrada: Boolean = false,
  val canciones: Map<String, Puesto> = emptyMap(),
)

/** Una canción en una lista: cuándo entró y cuándo salió. Está si entró después de salir. */
@Serializable
data class Puesto(val agregada: Long = 0, val quitada: Long = -1) {
  val esta: Boolean
    get() = agregada > quitada
}

/** Las canciones de la lista, en orden. */
fun ListaDeCuenta.enOrden(): List<Pair<String, Puesto>> =
  canciones.entries.filter { it.value.esta }.map { it.key to it.value }.sortedWith(compareBy({ it.second.agregada }, { it.first }))

/** Junta varios cuadernos en uno con lo último de cada cosa. */
fun unir(cuadernos: List<Cuaderno>): Cuaderno {
  val canciones = HashMap<String, CancionDeCuenta>()
  val listas = HashMap<String, ListaDeCuenta>()
  val grupos = Grupos()
  val deHuella = HashMap<String, String>()
  for (c in cuadernos) {
    for ((id, es) in c.mismas) grupos.juntar(id, es)
    for ((id, x) in c.canciones) deHuella.put(x.huella, id)?.let { grupos.juntar(id, it) }
  }
  for (c in cuadernos) {
    for ((id, x) in c.canciones) {
      val real = grupos.de(id)
      canciones[real] = canciones[real]?.let { unirCanciones(it, x) } ?: x.enLimpio()
    }
    for ((id, x) in c.listas) {
      val puestos = HashMap<String, Puesto>()
      for ((cancion, p) in x.canciones) puestos[grupos.de(cancion)] = puestos[grupos.de(cancion)]?.con(p) ?: p
      val lista = x.copy(canciones = puestos)
      listas[id] = listas[id]?.let { unirListas(it, lista) } ?: lista
    }
  }
  return Cuaderno(canciones, listas, grupos.cambiados())
}

/** Ids que son la misma canción. De cada grupo queda el menor: todos los aparatos llegan al mismo sin preguntarse. */
private class Grupos {
  private val padre = HashMap<String, String>()

  fun de(id: String): String {
    var x = id
    while (true) x = padre[x] ?: return x
  }

  fun juntar(a: String, b: String) {
    val x = de(a)
    val y = de(b)
    if (x < y) padre[y] = x else if (y < x) padre[x] = y
  }

  fun cambiados(): Map<String, String> = padre.keys.associateWith(::de)
}

/** Con el ♥ de antes de que se guardara cuándo cambió. */
private fun CancionDeCuenta.enLimpio() = copy(favoritaCambio = maxOf(favoritaCambio, favoritaEn))

private val POR_NOMBRE =
  compareBy<CancionDeCuenta>({ it.nombreEn }, { it.editada }, { it.titulo }, { it.artista }, { it.album.orEmpty() }, { it.pista ?: 0 })
private val POR_FAVORITA = compareBy<CancionDeCuenta>({ it.favoritaCambio }, { it.favorita }, { it.favoritaEn })
private val POR_CAMBIO = compareBy<CancionDeCuenta>({ it.cambio }, { !it.quitada }, { it.huella })

private fun unirCanciones(una: CancionDeCuenta, otra: CancionDeCuenta): CancionDeCuenta {
  val a = una.enLimpio()
  val b = otra.enLimpio()
  val nombre = maxOf(a, b, POR_NOMBRE)
  val favorita = maxOf(a, b, POR_FAVORITA)
  val cambio = maxOf(a, b, POR_CAMBIO)
  return nombre.copy(
    duracionMs = maxOf(a.duracionMs, b.duracionMs),
    agregada = listOf(a.agregada, b.agregada).filter { it > 0 }.minOrNull() ?: 0,
    favorita = favorita.favorita,
    favoritaEn = favorita.favoritaEn,
    favoritaCambio = favorita.favoritaCambio,
    escuchas = (a.escuchas.keys + b.escuchas.keys).associateWith { maxOf(a.escuchas[it] ?: 0, b.escuchas[it] ?: 0) },
    ultimaVez = maxOf(a.ultimaVez, b.ultimaVez),
    huella = cambio.huella,
    quitada = cambio.quitada,
    cambio = cambio.cambio,
  )
}

private fun Puesto.con(otro: Puesto) = Puesto(maxOf(agregada, otro.agregada), maxOf(quitada, otro.quitada))

private fun unirListas(a: ListaDeCuenta, b: ListaDeCuenta): ListaDeCuenta {
  val nombre = maxOf(a, b, compareBy({ it.cambiada }, { it.nombre }))
  return ListaDeCuenta(
    nombre = nombre.nombre,
    creada = minOf(a.creada, b.creada),
    cambiada = nombre.cambiada,
    borrada = a.borrada || b.borrada,
    canciones = (a.canciones.keys + b.canciones.keys).associateWith { (a.canciones[it] ?: Puesto(-1)).con(b.canciones[it] ?: Puesto(-1)) },
  )
}
