package io.github.camilo13.tonada.youtube

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LecturaPorPedazosTest {
  private val archivo = ByteArray(2_500) { (it % 251).toByte() }

  /** Un servidor de mentiras: da los pedazos que le piden y anota cuáles fueron. */
  private inner class Servidor(val dicePeso: Boolean = true, val cortarEn: Int? = null, val fallarEnPedido: Int? = null) {
    val pedidos = mutableListOf<LongRange>()

    fun abrir(desde: Long, hasta: Long): Trozo {
      pedidos += desde..hasta
      if (pedidos.size == fallarEnPedido) throw IOException("Se fue el internet")
      val ultimo = minOf(hasta, archivo.size - 1L)
      var datos = if (desde >= archivo.size) ByteArray(0) else archivo.copyOfRange(desde.toInt(), ultimo.toInt() + 1)
      // Un pedazo que llega más corto (el servidor lo cortó a la mitad).
      if (cortarEn != null && pedidos.size == 1) datos = datos.copyOf(minOf(cortarEn, datos.size))
      val peso = if (dicePeso) archivo.size.toLong() else null
      return object : Trozo {
        override val datos: InputStream = ByteArrayInputStream(datos)
        override val total = peso

        override fun close() {}
      }
    }
  }

  private fun leerTodo(l: LecturaPorPedazos, deA: Int = 300): ByteArray {
    val salida = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(deA)
    while (true) {
      val n = l.leer(buffer, 0, buffer.size)
      if (n < 0) break
      salida.write(buffer, 0, n)
    }
    return salida.toByteArray()
  }

  @Test
  fun `lee el archivo entero por pedazos`() {
    val s = Servidor()
    val l = LecturaPorPedazos(s::abrir, 0, null, null, 1_000)
    l.empezar()
    assertEquals(2_500L, l.faltan)
    assertArrayEquals(archivo, leerTodo(l))
    assertEquals(listOf(0L..999L, 1_000L..1_999L, 2_000L..2_499L), s.pedidos)
  }

  @Test
  fun `adelantar empieza a pedir desde ahi`() {
    val s = Servidor()
    val l = LecturaPorPedazos(s::abrir, 1_200, null, 2_500, 1_000)
    l.empezar()
    assertEquals(1_300L, l.faltan)
    assertArrayEquals(archivo.copyOfRange(1_200, 2_500), leerTodo(l))
    assertEquals(listOf(1_200L..2_199L, 2_200L..2_499L), s.pedidos)
  }

  @Test
  fun `si piden solo un tramo no se lee de mas`() {
    val s = Servidor()
    val l = LecturaPorPedazos(s::abrir, 100, 1_600, 2_500, 1_000)
    l.empezar()
    assertEquals(1_500L, l.faltan)
    assertArrayEquals(archivo.copyOfRange(100, 1_600), leerTodo(l))
    assertEquals(listOf(100L..1_099L, 1_100L..1_599L), s.pedidos)
  }

  @Test
  fun `un pedazo cortado sigue desde donde quedo`() {
    val s = Servidor(cortarEn = 400)
    val l = LecturaPorPedazos(s::abrir, 0, null, 2_500, 1_000)
    l.empezar()
    assertArrayEquals(archivo, leerTodo(l))
    assertEquals(0L..999L, s.pedidos[0])
    assertEquals(400L..1_399L, s.pedidos[1])
  }

  @Test
  fun `sin saber cuanto pesa lee hasta un pedazo vacio`() {
    val s = Servidor(dicePeso = false)
    val l = LecturaPorPedazos(s::abrir, 0, null, null, 1_000)
    l.empezar()
    assertEquals(null, l.faltan)
    assertArrayEquals(archivo, leerTodo(l, deA = 4_096))
    assertEquals(2_500L..3_499L, s.pedidos.last())
  }

  @Test
  fun `al final del archivo no pide nada`() {
    val s = Servidor()
    val l = LecturaPorPedazos(s::abrir, 2_500, null, 2_500, 1_000)
    l.empezar()
    assertEquals(0L, l.faltan)
    assertEquals(-1, l.leer(ByteArray(10), 0, 10))
    assertEquals(emptyList<LongRange>(), s.pedidos)
  }

  @Test
  fun `si se va el internet a la mitad lo dice y deja la posicion donde iba`() {
    val s = Servidor(fallarEnPedido = 2)
    val l = LecturaPorPedazos(s::abrir, 0, null, 2_500, 1_000)
    l.empezar()
    val buffer = ByteArray(1_000)
    assertEquals(1_000, l.leer(buffer, 0, 1_000))
    assertThrows(IOException::class.java) { l.leer(buffer, 0, 1_000) }
    assertEquals(1_000L, l.posicion)
  }
}
