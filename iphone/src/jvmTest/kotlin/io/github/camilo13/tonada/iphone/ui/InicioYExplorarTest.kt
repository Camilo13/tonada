package io.github.camilo13.tonada.iphone.ui

import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.inicio.Explorar
import io.github.camilo13.tonada.inicio.GENEROS
import io.github.camilo13.tonada.inicio.Tuyas
import io.github.camilo13.tonada.iphone.internet.InternetDeMentira
import io.github.camilo13.tonada.reglas.Tema
import io.github.camilo13.tonada.ui.EstadoSorpresa
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first

/** Las mezclas del Inicio y Explorar, con un YouTube de mentira. */
class InicioYExplorarTest : EnPantalla() {
  /** Al buscar una de las tuyas sale ella; al buscar un artista, cinco de él. */
  private fun comoYouTubeMusic(buscado: String): String {
    val tuya = i.canciones().firstOrNull { "${it.artista} ${it.titulo}" == buscado }
    return InternetDeMentira.pagina(if (tuya != null) listOf(Triple("v" + tuya.titulo.filter(Char::isLetter).take(10).padEnd(10, 'x'), tuya.titulo, tuya.artista)) else List(8) { Triple("$it".padEnd(11, 'y'), "Tema $it", if (it < 5) buscado else "Artista $it") })
  }

  @Test
  fun `el inicio con internet`() {
    conMusica()
    internet.alBuscar = ::comoYouTubeMusic
    dibujar(alto = 3000) { a ->
      hasta("las mezclas") { i.t.inicioEnLinea.paraTi.value != null && !i.t.inicioEnLinea.renovando.value }
      pasar(40)
      foto("50-inicio-con-internet")
      val p = i.t.inicioEnLinea.paraTi.value!!
      assertTrue(p.mezclas.size >= 3, "${p.mezclas.map { it.nombre }}")
      assertTrue(p.noTienes.isNotEmpty() && p.parecidos.isNotEmpty() && p.faltan.isNotEmpty())
      assertTrue(i.raiz.resolve("Caches/inicio.json").isFile)
      // Una mezcla, y que suene.
      a.nav.ir(Ruta.DeMezcla(p.mezclas.first().video))
      pasar(30)
      foto("51-mezcla")
      a.oirMezcla(p.mezclas.first().canciones, "Mezcla")
      hasta("que suene") { i.sonido.abiertas.lastOrNull() == "O3sIuatzXC4" }
      a.nav.volver()
      // Ya están: volver al Inicio no las pide otra vez.
      val pedidos = internet.pedidos.size
      pasar(30)
      assertEquals(pedidos, internet.pedidos.size)
      a.renovarInicio(Tuyas(i.canciones(), emptyList(), emptyList()))
      hasta("que se renueven") { i.t.inicioEnLinea.paraTi.value!!.cuando > p.cuando }
    }
  }

  @Test
  fun `explorar`() {
    conMusica()
    internet.alBuscar = ::comoYouTubeMusic
    dibujar(alto = 1700) { a ->
      a.nav.ir(Ruta.DeRincon(GENEROS.first()))
      hasta("la cumbia") { i.t.explorar.yaTraido(Explorar.llaveDeRincon(GENEROS.first())) != null }
      pasar(40)
      foto("52-genero")
      a.nav.ir(Ruta.ArtistaDeInternet("Los Kjarkas"))
      hasta("el artista") { i.t.explorar.yaTraido(Explorar.llaveDeArtista("Los Kjarkas")) != null }
      pasar(40)
      foto("53-artista-de-internet")
      a.sorprendeme.sorprender(listOf("Aniceto Molina"), a::oirMezcla) { throw AssertionError(it) }
      hasta("que suene algo") { i.sonido.abiertas.isNotEmpty() }
      assertTrue(a.sorprendeme.estado is EstadoSorpresa.Salio)
      // Sin internet, la página dice por qué está vacía.
      i.red = Red.NINGUNA
      hasta("que se note") { !a.hayInternet }
      a.nav.ir(Ruta.DeRincon(GENEROS[1]))
      foto("54-genero-sin-internet")
    }
  }

  @Test
  fun `el inicio no le pide nada a youtube con datos moviles ni apagado`() {
    i.red = Red.COBRA
    conMusica()
    dibujar { a ->
      pasar(30)
      assertEquals(emptyList(), internet.pedidos.toList())
      i.t.preferencias.ponerInicioConInternet(false)
      hasta("que quede apagado") { i.t.ajustesEnLinea.value?.inicio == false }
      i.red = Red.LIBRE
      hasta("que se note") { a.red == Red.LIBRE }
      pasar(30)
      assertEquals(emptyList(), internet.pedidos.toList())
      foto("55-inicio-apagado")
      a.renovarInicio(Tuyas(i.canciones(), emptyList(), emptyList()))
      pasar()
      assertEquals("Ajustes", a.avisos.currentSnackbarData?.visuals?.actionLabel)
    }
  }
}
