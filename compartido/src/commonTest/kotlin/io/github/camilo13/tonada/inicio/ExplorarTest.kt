package io.github.camilo13.tonada.inicio

import io.github.camilo13.tonada.youtube.ArtistaEnInternet
import io.github.camilo13.tonada.youtube.Busquedas
import io.github.camilo13.tonada.youtube.Descubridor
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.ListaCompartida
import io.github.camilo13.tonada.youtube.ListaEnInternet
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.PaginaEnInternet
import io.github.camilo13.tonada.youtube.TipoDeBusqueda
import io.github.camilo13.tonada.youtube.mezclaDe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest

class ExplorarTest {
  private val pedidos = mutableListOf<String>()
  private var falla: Motivo? = null

  private fun <T> pedido(cual: String, r: T): T {
    pedidos += cual
    falla?.let { throw NoSePudo(it) }
    return r
  }

  private val buscador =
    object : Busquedas {
      override fun yaBuscado(texto: String, tipo: TipoDeBusqueda): PaginaEnInternet? = null

      override suspend fun buscar(texto: String, tipo: TipoDeBusqueda) =
        pedido("canciones:$texto", PaginaEnInternet(listOf(una("a", "Alzate"), una("b", "Yeison Jiménez"), una("c", "ALZATE")), null))

      override suspend fun masDe(texto: String, antes: PaginaEnInternet, tipo: TipoDeBusqueda) = antes
    }

  private val descubrir =
    object : Descubridor {
      override suspend fun mezcla(video: String) = pedido("mezcla:$video", listOf(una("m", "Otro")))

      override suspend fun deLista(lista: String) = pedido("lista:$lista", listOf(una("l", "Otro")))

      override suspend fun listaCompartida(lista: String) = pedido("compartida:$lista", ListaCompartida("Una", null, emptyList()))

      override suspend fun artistas(texto: String) =
        pedido("artistas:$texto", listOf("Alzate", "Los de Alzate", "Yeison Jiménez").map { ArtistaEnInternet(it, "u:$it", null, 10) })

      override suspend fun albumes(texto: String) =
        pedido("albumes:$texto", listOf("Alzate", "Otro", null).map { ListaEnInternet("De $it", "u:$it", it, null, null) })

      override suspend fun listasDeLaGente(texto: String) = pedido("gente:$texto", listOf(ListaEnInternet("Una", "u", "Ana", null, null)))
    }

  private var hora = 1_000L
  private var pausa = false
  private val e = Explorar(buscador, descubrir, enPausa = { pausa }, reloj = { hora })

  @Test
  fun `con la pausa no se le pide nada a youtube`() = runBlocking {
    pausa = true
    for (pedir in listOf<suspend () -> Any>({ e.rincon(GENEROS[0]) }, { e.canciones(MOMENTOS[0]) }, { e.artista("Alzate") }, { e.lista("https://x") }, { e.mezcla("abc") }))
      assertEquals(Motivo.ROBOT, assertFailsWith<NoSePudo> { pedir() }.motivo)
    assertTrue(pedidos.isEmpty())
  }

  @Test
  fun `volver a una pagina no la pide otra vez, hasta el otro dia`() = runBlocking {
    val cumbia = GENEROS.first()
    val p = e.rincon(cumbia)
    assertEquals(listOf("Alzate", "Yeison Jiménez"), p.artistas)
    assertEquals(listOf("canciones:cumbia", "gente:cumbia"), pedidos)
    e.rincon(cumbia)
    // Sorpréndeme aprovecha la página que ya se abrió.
    assertEquals(p.canciones, e.canciones(cumbia))
    assertEquals(2, pedidos.size)
    hora += 25L * 60 * 60 * 1000
    assertNull(e.yaTraido(Explorar.llaveDeRincon(cumbia)))
    e.rincon(cumbia)
    assertEquals(4, pedidos.size)
  }

  @Test
  fun `se guardan las ultimas cuarenta que se vieron`() = runBlocking {
    for (i in 0 until 40) e.mezcla("$i")
    // La primera se vuelve a ver: la que sale es la segunda.
    e.mezcla("0")
    e.mezcla("40")
    assertTrue(e.yaTraido(Explorar.llaveDeMezcla("0")) != null)
    assertNull(e.yaTraido(Explorar.llaveDeMezcla("1")))
  }

  @Test
  fun `de un artista, sus albumes y los parecidos`() = runBlocking {
    val p = e.artista("alzate")
    assertEquals("Alzate", p.artista?.nombre)
    assertEquals(listOf("De Alzate", "De null"), p.albumes.map { it.nombre })
    // «Los de Alzate» solo lleva su nombre: no es parecido.
    assertEquals(listOf("Yeison Jiménez"), p.parecidos.map { it.nombre })
  }

  @Test
  fun `si la mezcla no se puede traer, suenan las canciones al azar`() = runBlocking {
    val canciones = listOf(una("a", "A"), una("b", "B"))
    falla = Motivo.SIN_INTERNET
    assertEquals(canciones.toSet(), e.mezclaAlAzar(canciones).toSet())
    falla = null
    assertEquals(listOf("m"), e.mezclaAlAzar(canciones).map { it.id })
  }

  private fun una(id: String, artista: String) = EnInternet(id, "Tema $id", artista, 200_000, null)

  @Test
  fun `si YouTube contesta sin la mezcla, se pide otra vez y ya`() = runTest {
    falla = Motivo.NO_SE_PUEDE
    assertEquals(Motivo.NO_SE_PUEDE, assertFailsWith<NoSePudo> { descubrir.mezclaDe("x") }.motivo)
    assertEquals(listOf("mezcla:x", "mezcla:x"), pedidos)
    // Con lo demás no se insiste: si pide comprobar que no es un robot, sería peor.
    for (m in Motivo.entries - Motivo.NO_SE_PUEDE) {
      pedidos.clear()
      falla = m
      assertEquals(m, assertFailsWith<NoSePudo> { descubrir.mezclaDe("x") }.motivo)
      assertEquals(listOf("mezcla:x"), pedidos)
    }
  }
}
