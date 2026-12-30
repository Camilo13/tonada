package io.github.camilo13.tonada.cuenta

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CuadernoTest {
  private fun cancion(titulo: String = "Celos", huella: String = "h1", cambio: Long = 1) = CancionDeCuenta(titulo = titulo, artista = "X", huella = huella, cambio = cambio)

  private fun con(vararg c: Pair<String, CancionDeCuenta>) = Cuaderno(mapOf(*c))

  @Test
  fun `vale lo ultimo que se hizo con el corazon y con el nombre`() {
    val celular = con("a" to cancion().copy(favorita = true, favoritaEn = 10, favoritaCambio = 10))
    val computador = con("a" to cancion("Celos (en vivo)").copy(editada = true, nombreEn = 20, favorita = false, favoritaCambio = 15))
    val c = unir(listOf(celular, computador)).canciones.getValue("a")
    assertFalse(c.favorita)
    assertEquals("Celos (en vivo)", c.titulo)
  }

  @Test
  fun `el corazon de antes de la cuenta no se pierde`() {
    val vieja = con("a" to cancion().copy(favorita = true, favoritaEn = 10))
    assertTrue(unir(listOf(vieja, con("a" to cancion()))).canciones.getValue("a").favorita)
  }

  @Test
  fun `los conteos de cada aparato se suman y no se repiten`() {
    val celular = con("a" to cancion().copy(escuchas = mapOf("cel" to 5, "pc" to 1)))
    val computador = con("a" to cancion().copy(escuchas = mapOf("pc" to 3)))
    val unido = unir(listOf(celular, computador, celular, computador))
    assertEquals(mapOf("cel" to 5, "pc" to 3), unido.canciones.getValue("a").escuchas)
  }

  @Test
  fun `el mismo archivo con dos ids es una sola cancion`() {
    val celular = Cuaderno(mapOf("b" to cancion().copy(favorita = true, favoritaEn = 5)), mapOf("l" to ListaDeCuenta("Viaje", 1, canciones = mapOf("b" to Puesto(3)))))
    val computador = con("a" to cancion("Celos.mp3"), "z" to cancion("Otra", "h2"))
    val u = unir(listOf(celular, computador))
    assertEquals(setOf("a", "z"), u.canciones.keys)
    assertTrue(u.canciones.getValue("a").favorita)
    assertEquals(mapOf("b" to "a"), u.mismas)
    assertEquals(listOf("a"), u.listas.getValue("l").enOrden().map { it.first })
  }

  @Test
  fun `cada uno agrega a la misma lista y quedan todas en orden`() {
    fun lista(vararg p: Pair<String, Puesto>) = Cuaderno(listas = mapOf("l" to ListaDeCuenta("Viaje", 1, canciones = mapOf(*p))))
    val celular = lista("a" to Puesto(0), "b" to Puesto(100))
    val computador = lista("a" to Puesto(0, 150), "c" to Puesto(90))
    assertEquals(listOf("c", "b"), unir(listOf(celular, computador)).listas.getValue("l").enOrden().map { it.first })
    // Y si se vuelve a poner, vuelve.
    val otraVez = lista("a" to Puesto(200))
    assertEquals(listOf("c", "b", "a"), unir(listOf(celular, otraVez, computador)).listas.getValue("l").enOrden().map { it.first })
  }

  @Test
  fun `lo que se quita no vuelve desde un aparato que no se ha enterado`() {
    val quitada = Cuaderno(mapOf("a" to cancion(cambio = 50).copy(quitada = true)), mapOf("l" to ListaDeCuenta("", 60, borrada = true)))
    val viejo = Cuaderno(mapOf("a" to cancion(cambio = 10)), mapOf("l" to ListaDeCuenta("Viaje", 1, cambiada = 70)))
    val u = unir(listOf(viejo, quitada))
    assertTrue(u.canciones.getValue("a").quitada)
    assertTrue(u.listas.getValue("l").borrada)
    // Subirla otra vez, después, sí la devuelve.
    assertFalse(unir(listOf(u, con("a" to cancion(cambio = 80)))).canciones.getValue("a").quitada)
  }

  /** La regla 4: en cualquier orden, de a pedazos y repetido, da lo mismo. */
  @Test
  fun `unir da lo mismo en cualquier orden y repetido`() {
    val r = Random(7)
    repeat(300) { vuelta ->
      val cuadernos = List(4) { alAzar(r) }
      val todo = unir(cuadernos)
      assertEquals(todo, unir(cuadernos.shuffled(r)), "en otro orden, vuelta $vuelta")
      assertEquals(todo, unir(listOf(todo, todo)), "repetido, vuelta $vuelta")
      assertEquals(todo, unir(listOf(unir(cuadernos.take(2)), unir(cuadernos.drop(2)))), "de a pedazos, vuelta $vuelta")
      assertEquals(todo, unir(listOf(todo, cuadernos.random(r))), "con uno viejo, vuelta $vuelta")
    }
  }

  private fun alAzar(r: Random): Cuaderno {
    val ids = listOf("a", "b", "c", "d", "e")
    fun hora() = r.nextLong(0, 6)
    val canciones =
      ids.filter { r.nextBoolean() }.associateWith {
        val favorita = r.nextBoolean()
        CancionDeCuenta(
          titulo = "t${r.nextInt(3)}", artista = "x", album = listOf(null, "z").random(r), editada = r.nextBoolean(), nombreEn = hora(), duracionMs = hora(),
          agregada = hora(), favorita = favorita, favoritaEn = if (favorita) hora() else 0, favoritaCambio = hora(),
          escuchas = ids.take(r.nextInt(3)).associateWith { r.nextInt(4) }, ultimaVez = hora(), huella = DE_CADA_UNO.getValue(it), quitada = r.nextBoolean(), cambio = hora(),
        )
      }
    val listas =
      listOf("l", "m").filter { r.nextBoolean() }.associateWith {
        ListaDeCuenta("n${r.nextInt(3)}", hora(), hora(), r.nextInt(5) == 0, ids.filter { r.nextBoolean() }.associateWith { Puesto(hora(), hora() - 1) })
      }
    return Cuaderno(canciones, listas)
  }

  private companion object {
    /** El archivo de una canción de la cuenta no cambia; «a» y «b», y «c» y «e», son el mismo. */
    val DE_CADA_UNO = mapOf("a" to "h1", "b" to "h1", "c" to "h2", "d" to "h3", "e" to "h2")
  }
}
