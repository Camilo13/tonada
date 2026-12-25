package io.github.camilo13.tonada.reglas

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrdenTest {
  @Test
  fun `empieza por la que suena y trae todas las demas una sola vez`() {
    repeat(200) { semilla ->
      val n = 1 + semilla % 40
      val primera = semilla % n
      val orden = ordenQueEmpiezaPor(primera, n, Random(semilla))
      assertEquals(primera, orden.first())
      assertEquals((0 until n).toList(), orden.sorted())
    }
  }

  @Test
  fun `de verdad mezcla`() {
    val n = 30
    val distintos = (0 until 20).map { ordenQueEmpiezaPor(0, n, Random(it)).toList() }.toSet()
    assertTrue("Salieron ${distintos.size} órdenes distintos de 20", distintos.size > 15)
    assertNotEquals((0 until n).toList(), ordenQueEmpiezaPor(0, n, Random(7)).toList())
  }

  @Test
  fun `una sola cancion`() {
    assertEquals(listOf(0), ordenQueEmpiezaPor(0, 1).toList())
  }

  @Test(expected = IllegalArgumentException::class)
  fun `la cola vacia no se mezcla`() {
    ordenQueEmpiezaPor(0, 0)
  }

  @Test(expected = IllegalArgumentException::class)
  fun `la primera tiene que estar en la cola`() {
    ordenQueEmpiezaPor(5, 3)
  }

  @Test
  fun `la vuelta termina al pasar de la ultima a la primera`() {
    assertTrue(terminoLaVuelta(anterior = 4, actual = 2, ultimaDelOrden = 4, primeraDelOrden = 2))
    assertFalse(terminoLaVuelta(anterior = 3, actual = 4, ultimaDelOrden = 4, primeraDelOrden = 2))
    // Con una sola canción no hay vuelta que mezclar.
    assertFalse(terminoLaVuelta(anterior = 0, actual = 0, ultimaDelOrden = 0, primeraDelOrden = 0))
  }

  @Test
  fun `los titulos van en orden del espanol`() {
    val titulos = listOf("beso", "Ábrete", "arena", "Zamba", "árbol", "Ñapa", "nube")
    assertEquals(listOf("Ábrete", "árbol", "arena", "beso", "nube", "Ñapa", "Zamba"), titulos.sortedWith(ordenEspanol))
  }

  @Test
  fun `que suene despues va justo detras de la actual en el aleatorio`() {
    // Cola de 4; suena la 2, que va de segunda en el orden mezclado [3, 2, 0, 1].
    // Se meten 2 canciones en la posición 3 de la cola: la 3 pasa a ser la 5.
    val r = ordenConInsertadas(intArrayOf(3, 2, 0, 1), actual = 2, donde = 3, cuantas = 2, despues = true)
    assertEquals(listOf(5, 2, 3, 4, 0, 1), r.toList())
  }

  @Test
  fun `anadir a la cola va al final del aleatorio`() {
    val r = ordenConInsertadas(intArrayOf(3, 2, 0, 1), actual = 2, donde = 4, cuantas = 1, despues = false)
    assertEquals(listOf(3, 2, 0, 1, 4), r.toList())
  }
}
