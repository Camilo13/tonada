package io.github.camilo13.tonada.iphone.ui

import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.NO_ES_UN_ENLACE
import io.github.camilo13.tonada.reglas.TamanoLetra
import io.github.camilo13.tonada.ui.EnLinea
import io.github.camilo13.tonada.ui.FilaDeInternet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** Buscar, los enlaces y oír en línea, con un YouTube de mentira. */
class PantallasConInternetTest : EnPantalla() {
  @Test
  fun `buscar en internet, oir y guardar`() {
    conMusica()
    i.t.preferencias.let { p -> runBlocking { p.ponerLetra(TamanoLetra.entries.first()) } }
    dibujar { a ->
      a.nav.tocar(Pestana.BUSCAR)
      a.busqueda = "llorando"
      hasta("los resultados") { a.enLinea.estado is EnLinea.Listo }
      // Las carátulas llegan un momento después.
      pasar(30)
      foto("40-en-internet")
      val filas = (a.enLinea.estado as EnLinea.Listo).pagina.canciones.map { FilaDeInternet(it, EstadoEnInternet.PARA_GUARDAR, null) }
      a.oir(filas, 0, "En internet: «llorando»")
      hasta("que suene") { i.sonido.abiertas.lastOrNull() == "O3sIuatzXC4" }
      foto("41-sonando-de-internet")
      a.reproductorAbierto = true
      foto("42-reproductor-de-internet")
      a.reproductorAbierto = false
      internet.demoraMs = 400
      a.alBoton(filas[1])
      hasta("que baje") { i.t.bajadas.ahora.value?.como?.fraccion?.let { it > 0 } == true }
      foto("43-bajando")
      internet.demoraMs = 0
      hasta("que se guarde") { i.t.bajadas.fila.value.isEmpty() && i.canciones().any { it.titulo == "Wa ya yay" } }
      hasta("el aviso") { a.avisos.currentSnackbarData != null }
      foto("44-guardada")
    }
  }

  @Test
  fun `enlaces pegados, listas de YouTube y de Spotify`() {
    conMusica()
    internet.deSpotify["37i9dQZEVXbOa2lmxNORXQ"] = paginaDeSpotify("playlist", "Bolivia", listOf(Triple("a", "Son Tantas Noches", "Pacha"), Triple("b", "Llorando se fue", "Los Kjarkas"), Triple("c", "Otra que no está", "Nadie")))
    dibujar { a ->
      a.nav.tocar(Pestana.BUSCAR)
      a.busqueda = "https://youtu.be/dQw4w9WgXcQ"
      pasar(30)
      foto("45-un-video")
      a.oirVideo("dQw4w9WgXcQ")
      hasta("que suene") { i.sonido.abiertas.lastOrNull() == "dQw4w9WgXcQ" }
      assertEquals(null, a.preparando)
      a.busqueda = "https://music.youtube.com/playlist?list=PL9D4C6DB82A1CA2C0"
      hasta("la lista") { a.nav.lugar.ruta is Ruta.DeYouTube && a.yaTraida(a.nav.lugar.ruta) != null }
      pasar(30)
      foto("46-lista-de-youtube")
      a.nav.volver()
      // Al abrirla, Buscar queda limpio: volver no la abre otra vez.
      assertEquals("", a.busqueda)
      a.busqueda = "https://open.spotify.com/playlist/37i9dQZEVXbOa2lmxNORXQ?si=x"
      hasta("la de Spotify") { a.nav.lugar.ruta is Ruta.DeSpotify && a.yaTraida(a.nav.lugar.ruta) != null }
      pasar(30)
      foto("47-lista-de-spotify")
      val l = a.yaTraida(a.nav.lugar.ruta)!!
      a.oir(l.canciones.map { FilaDeInternet(it, EstadoEnInternet.PARA_GUARDAR, null) }, 0, "Lista «Bolivia»", l.deSpotify)
      hasta("que la encuentre en YouTube") { i.sonido.abiertas.lastOrNull() == "O3sIuatzXC4" }
    }
  }

  @Test
  fun `con datos moviles pregunta la primera vez, y sin internet lo dice`() {
    conMusica()
    dibujar { a ->
      a.nav.tocar(Pestana.BUSCAR)
      a.busqueda = "llorando"
      hasta("los resultados") { a.enLinea.estado is EnLinea.Listo }
      i.red = Red.COBRA
      hasta("que se note") { a.red == Red.COBRA }
      val filas = (a.enLinea.estado as EnLinea.Listo).pagina.canciones.map { FilaDeInternet(it, EstadoEnInternet.PARA_GUARDAR, null) }
      a.oir(filas, 0, "x")
      assertEquals(emptyList(), i.sonido.abiertas.toList())
      foto("48-aviso-de-datos")
      a.conDatos(a.capa as Capa.AntesDeOir)
      hasta("que suene") { i.sonido.abiertas.isNotEmpty() }
      // «Solo con Wi-Fi» también cuenta como respondido, y desde ahí no suena.
      a.soloConWifi()
      hasta("que quede") { i.t.ajustesEnLinea.value?.conDatos == false }
      val antes = i.sonido.abiertas.size
      a.oir(filas, 1, "x")
      pasar()
      assertEquals(antes, i.sonido.abiertas.size)
      i.red = Red.NINGUNA
      hasta("que se note") { !a.hayInternet }
      a.avisos.currentSnackbarData?.dismiss()
      foto("49-sin-internet")
    }
  }

  @Test
  fun `lo que llega con Compartir se abre en Buscar`() {
    conMusica()
    // Llegó con Tonada cerrada: espera a la pantalla.
    i.t.llegoUnEnlace("Mira esta: https://youtu.be/O3sIuatzXC4?si=abc")
    dibujar { a ->
      hasta("que lo abra") { a.nav.pestana == Pestana.BUSCAR }
      pasar(40)
      foto("56-llego-un-enlace")
      assertEquals(emptyList(), i.sonido.abiertas.toList(), "No suena sola")
      // Con otra cosa encima: una lista, que tiene su página.
      a.nav.tocar(Pestana.INICIO)
      a.ir(Ruta.Ajustes)
      a.reproductorAbierto = true
      i.t.llegoUnEnlace("https://www.youtube.com/playlist?list=PLcaS978ni-AtNy0AdTXV2c2GgCC8GNc6S")
      hasta("la lista") { a.nav.lugar.ruta == Ruta.DeYouTube("PLcaS978ni-AtNy0AdTXV2c2GgCC8GNc6S") }
      assertEquals(Pestana.BUSCAR, a.nav.pestana)
      assertTrue(!a.reproductorAbierto)
      // Lo que no es de YouTube ni de Spotify no mueve nada.
      i.t.llegoUnEnlace("https://ejemplo.com/una-receta")
      hasta("el aviso") { a.avisos.currentSnackbarData?.visuals?.message == NO_ES_UN_ENLACE }
      assertEquals(Ruta.DeYouTube("PLcaS978ni-AtNy0AdTXV2c2GgCC8GNc6S"), a.nav.lugar.ruta)
    }
  }
}

/** Una página como las que da open.spotify.com/embed: cada canción, con su letra, su nombre y su artista. */
private fun paginaDeSpotify(tipo: String, nombre: String, canciones: List<Triple<String, String, String>>): String {
  val duran = mapOf("Son Tantas Noches" to 230_000, "Llorando se fue" to 2_000)
  val lista = canciones.joinToString(",") { (letra, titulo, artista) -> """{"uri":"spotify:track:${letra.repeat(22)}","title":"$titulo","subtitle":"$artista","duration":${duran[titulo] ?: 180_000},"entityType":"track"}""" }
  return """<script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"type":"$tipo","name":"$nombre","subtitle":"Alguien","trackList":[$lista]}}}}}}</script>"""
}
