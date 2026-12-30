package io.github.camilo13.tonada.reproductor

import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.ordenConInsertadas
import io.github.camilo13.tonada.reglas.ordenQueEmpiezaPor
import kotlin.random.Random

/**
 * La cola donde el sistema no trae una hecha: en el computador y en el iPhone. En Android la lleva
 * Media3, con las mismas reglas:
 * - el aleatorio empieza por la que suena y nunca se acaba: al terminar la vuelta, mezcla otra vez;
 * - en orden, al terminar vuelve a la primera, en pausa.
 *
 * No cambia: cada cosa que se hace devuelve la cola nueva.
 */
data class ColaDeReproduccion(
  /** Los ids de las canciones, como se ven en la cola. */
  val ids: List<String> = emptyList(),
  /** La posición en [ids] de la que suena. */
  val actual: Int = 0,
  val modo: Modo = Modo.EN_ORDEN,
  /** Las posiciones de [ids] en el orden en que van a sonar. */
  val orden: List<Int> = ids.indices.toList(),
) {
  init {
    require(ids.isEmpty() || actual in ids.indices) { "La posición $actual no está en la cola de ${ids.size}" }
    require(orden.size == ids.size) { "El orden no es de esta cola" }
  }

  val idActual: String?
    get() = ids.getOrNull(actual)

  private val puesto: Int
    get() = orden.indexOf(actual)

  /** Las que faltan por sonar en esta vuelta, en su orden: lo que muestra «A continuación». */
  val faltan: List<Int>
    get() = if (ids.isEmpty()) emptyList() else orden.drop(puesto + 1)

  /** Lo que sigue cuando la canción termina sola. */
  fun alTerminar(azar: Random = Random.Default): Paso =
    when {
      ids.isEmpty() -> Paso(this, sigue = false)
      modo == Modo.REPETIR_UNA -> Paso(this, sigue = true)
      puesto < orden.lastIndex -> Paso(copy(actual = orden[puesto + 1]), sigue = true)
      modo == Modo.ALEATORIO -> Paso(copy(actual = orden.first()).mezclada(azar), sigue = true)
      modo == Modo.REPETIR_TODO -> Paso(copy(actual = orden.first()), sigue = true)
      else -> Paso(copy(actual = 0), sigue = false)
    }

  /** El botón «siguiente». null si no hay a dónde ir (la última, en orden). */
  fun siguiente(): ColaDeReproduccion? =
    when {
      ids.isEmpty() -> null
      puesto < orden.lastIndex -> copy(actual = orden[puesto + 1])
      modo == Modo.ALEATORIO || modo == Modo.REPETIR_TODO -> copy(actual = orden.first())
      else -> null
    }

  /** El botón «anterior». null si no hay: entonces la que suena vuelve al principio. */
  fun anterior(): ColaDeReproduccion? =
    when {
      ids.isEmpty() -> null
      puesto > 0 -> copy(actual = orden[puesto - 1])
      modo == Modo.ALEATORIO || modo == Modo.REPETIR_TODO -> copy(actual = orden.last())
      else -> null
    }

  fun saltarA(posicion: Int): ColaDeReproduccion = copy(actual = posicion)

  fun conModo(nuevo: Modo, azar: Random = Random.Default): ColaDeReproduccion =
    when {
      nuevo == modo -> this
      nuevo == Modo.ALEATORIO -> copy(modo = nuevo).mezclada(azar)
      else -> copy(modo = nuevo, orden = ids.indices.toList())
    }

  /** Mete canciones justo después de la que suena, o al final. Lo que ya estaba mezclado se respeta. */
  fun con(nuevas: List<String>, despues: Boolean): ColaDeReproduccion {
    if (nuevas.isEmpty()) return this
    if (ids.isEmpty()) return de(nuevas, 0, modo)
    val donde = if (despues) actual + 1 else ids.size
    val todas = ids.take(donde) + nuevas + ids.drop(donde)
    val otroOrden =
      if (modo == Modo.ALEATORIO) ordenConInsertadas(orden.toIntArray(), actual, donde, nuevas.size, despues).toList()
      else todas.indices.toList()
    return copy(ids = todas, orden = otroOrden)
  }

  /** Quita la de [posicion]. Si era la que suena, queda la que seguía. */
  fun sin(posicion: Int): ColaDeReproduccion {
    if (posicion !in ids.indices) return this
    if (ids.size == 1) return ColaDeReproduccion(modo = modo)
    val queSuena = if (posicion != actual) actual else orden.getOrNull(puesto + 1) ?: orden[puesto - 1]
    fun corrida(i: Int) = if (i > posicion) i - 1 else i
    return copy(
      ids = ids.filterIndexed { i, _ -> i != posicion },
      actual = corrida(queSuena),
      orden = orden.filter { it != posicion }.map(::corrida),
    )
  }

  private fun mezclada(azar: Random): ColaDeReproduccion =
    if (ids.isEmpty()) this else copy(orden = ordenQueEmpiezaPor(actual, ids.size, azar).toList())

  /** La cola que sigue, y si la música continúa o queda en pausa. */
  data class Paso(val cola: ColaDeReproduccion, val sigue: Boolean)

  companion object {
    /** Una cola nueva: tocar una canción de una lista, o «Mezclar». */
    fun de(ids: List<String>, inicio: Int, modo: Modo, azar: Random = Random.Default): ColaDeReproduccion {
      val cola = ColaDeReproduccion(ids, inicio.coerceIn(0, (ids.size - 1).coerceAtLeast(0)), modo)
      return if (modo == Modo.ALEATORIO) cola.mezclada(azar) else cola
    }
  }
}
