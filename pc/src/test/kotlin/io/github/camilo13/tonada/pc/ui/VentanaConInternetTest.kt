package io.github.camilo13.tonada.pc.ui

import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.inicio.GENEROS
import io.github.camilo13.tonada.pc.ParlantesDeMentira
import io.github.camilo13.tonada.pc.TonadaPc
import io.github.camilo13.tonada.pc.esperar
import io.github.camilo13.tonada.pc.internet.InternetDeMentira
import io.github.camilo13.tonada.pc.poner
import io.github.camilo13.tonada.reglas.EnFila
import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.reglas.Tema
import io.github.camilo13.tonada.reglas.TipoDeSpotify
import io.github.camilo13.tonada.reproductor.ParaSonar
import io.github.camilo13.tonada.youtube.ArtistaEnInternet
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.DeSpotify
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.ListaCompartida
import io.github.camilo13.tonada.youtube.ListaEnInternet
import kotlin.io.path.createDirectories
import kotlin.test.Test
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Color
import org.jetbrains.skia.Surface as Lienzo

/** Buscar, las listas de internet y el Inicio con mezclas, con un internet de mentira. */
class VentanaConInternetTest : ConFotos() {
  @Test
  fun `lo de internet se dibuja`() {
    val musica = raiz.resolve("musica")
    for (n in listOf("Los Tales - La buena", "Los Tales - Otra tarde")) poner("wav", musica, n)
    fun una(l: Char, titulo: String, ms: Long = 2_000) = EnInternet(l.toString().repeat(11), titulo, "Los Tales", ms, "https://lh3.googleusercontent.com/$l=w120-h120")
    val album = EnlaceDeSpotify(TipoDeSpotify.LISTA, "l".repeat(22))
    val tema = EnlaceDeSpotify(TipoDeSpotify.CANCION, "t".repeat(22))
    fun deSpotify(l: Char, titulo: String, ms: Long = 2_000) = CancionDeSpotify(l.toString().repeat(22), titulo, listOf("Los Tales"), ms, "https://i.scdn.co/image/$l")
    val internet =
      InternetDeMentira().apply {
        resultados = listOf(una('a', "La buena"), una('b', "Una canción con un nombre larguísimo que de verdad no cabe en el renglón de la ventana"), una('c', "Está en la fila", 245_000), una('d', "La que baja", 3_725_000))
        imagen = cuadro(200, 90, 40)
        listas = mapOf("PL" + "x".repeat(20) to ListaCompartida("Para la carretera", "Ana", resultados + una('e', "Otra tarde", 90_000)))
        deSpotify = mapOf(
          album to DeSpotify(TipoDeSpotify.LISTA, album.id, "Mis de siempre", "Ana", "https://i.scdn.co/image/x", listOf(deSpotify('p', "La buena"), deSpotify('q', "Otra tarde", 90_000), deSpotify('r', "La nueva"))),
          tema to DeSpotify(TipoDeSpotify.CANCION, tema.id, "La nueva", "Los Tales", null, listOf(deSpotify('r', "La nueva"))),
        )
      }
    val t = TonadaPc(raiz.resolve("datos").createDirectories(), musica, internet = internet) { ParlantesDeMentira(msPorPedazo = 60) }
    try {
      foto(t, "p-ajustes-internet", Pagina.Ajustes, alto = 1500)
      t.empezar()
      esperar("leer la carpeta") { t.biblioteca.vista.value?.canciones?.size == 2 }
      t.reproductor.tocarDeInternet(internet.resultados.drop(1).map { ParaSonar(it) }, 0)
      esperar("que suene") { t.reproductor.posicionMs > 0 }
      internet.demoraMs = 60_000
      t.bajadas.guardar(listOf(EnFila("a".repeat(11), "La buena"), EnFila("d".repeat(11), "La que baja"), EnFila("c".repeat(11), "Está en la fila")))
      esperar("la pregunta y la que baja") { t.bajadas.pregunta.value != null && t.bajadas.ahora.value?.id?.startsWith("d") == true }
      foto(t, "f-buscar", Pagina.Buscar, buscado = "la buena")
      foto(t, "g-buscar-claro", Pagina.Buscar, Apariencia(tema = Tema.SOL), ancho = 760, alto = 520, buscado = "la buena")
      foto(t, "h-buscar-nada", Pagina.Buscar)
      foto(t, "i-video", Pagina.Buscar, buscado = "https://youtu.be/${"c".repeat(11)}")
      foto(t, "j-spotify", Pagina.Buscar, buscado = "https://open.spotify.com/track/${tema.id}")
      foto(t, "k-lista", Pagina.DeYouTube("PL" + "x".repeat(20)))
      foto(t, "l-lista-spotify", Pagina.Buscar, buscado = "https://open.spotify.com/playlist/${album.id}")
      foto(t, "m-no-llega", Pagina.DeYouTube("PL" + "z".repeat(20)))
      internet.conRed = false
      foto(t, "n-sin-red", Pagina.Buscar, buscado = "algo que no hay")
    } finally {
      runBlocking { t.terminar() }
    }
  }

  @Test
  fun `el inicio con internet y explorar se dibujan`() {
    val musica = raiz.resolve("musica")
    for (n in listOf("Los Tales - La buena", "Los Tales - Otra tarde", "Ana Ruiz - Mar", "Pedro - Lejos", "Pedro - Cerca")) poner("wav", musica, n)
    fun imagen(l: String) = "https://lh3.googleusercontent.com/$l=w120-h120"
    fun una(l: Char, titulo: String, de: String) = EnInternet(l.toString().repeat(11), titulo, de, 215_000, imagen("$l"))
    val internet =
      InternetDeMentira().apply {
        // Las tres primeras son tuyas: de ellas salen las mezclas.
        val tuyas = listOf(una('x', "La buena", "Los Tales"), una('y', "Mar", "Ana Ruiz"), una('z', "Lejos", "Pedro")).map { it.copy(duracionMs = 2_000) }
        resultados = tuyas + listOf("Una que no tienes", "Otra que tampoco", "La de siempre", "Vuelve", "Mi pueblo", "Amanecer").mapIndexed { i, x -> una('a' + i, x, if (i % 2 == 0) "Los Tales" else "Grupo Nuevo") }
        artistas = listOf("Los Tales", "Grupo Nuevo", "La Banda", "Los del Valle").map { ArtistaEnInternet(it, "https://music.youtube.com/channel/x", null, 1_250_000) }
        albumes = listOf("El primero", "El segundo").map { ListaEnInternet(it, "https://music.youtube.com/playlist?list=PL" + "x".repeat(20), "Los Tales", imagen(it.takeLast(3)), 12) }
        deLaGente = listOf("Vallenatos de oro", "Para la finca").map { ListaEnInternet(it, "https://music.youtube.com/playlist?list=PL" + "x".repeat(20), "Ana", imagen(it.takeLast(3)), 12) }
        this.imagen = cuadro(40, 110, 160)
      }
    val t = TonadaPc(raiz.resolve("datos").createDirectories(), musica, internet = internet) { ParlantesDeMentira(msPorPedazo = 60) }
    try {
      t.empezar()
      esperar("leer la carpeta") { t.biblioteca.vista.value?.canciones?.size == 5 }
      foto(t, "q-inicio-armando", Pagina.Inicio)
      esperar("armar las mezclas", hastaMs = 40_000) { t.inicioEnLinea.paraTi.value != null }
      foto(t, "r-inicio-internet", Pagina.Inicio, alto = 2300)
      foto(t, "s-inicio-chico", Pagina.Inicio, Apariencia(tema = Tema.SOL), ancho = 760, alto = 2000)
      foto(t, "t-mezcla", Pagina.DeMezcla(t.inicioEnLinea.paraTi.value!!.mezclas.first()))
      foto(t, "u-genero", Pagina.DeRincon(GENEROS[1]), alto = 1100)
      foto(t, "v-artista", Pagina.ArtistaDeInternet("Los Tales"), alto = 1100)
      foto(t, "w-artista-tuyo", Pagina.Artista("Los Tales"))
      // Con el internet apagado en Ajustes, solo lo tuyo.
      runBlocking { t.preferencias.ponerInicioConInternet(false) }
      foto(t, "x-inicio-apagado", Pagina.Inicio)
    } finally {
      runBlocking { t.terminar() }
    }
  }

  /** Una carátula de un solo color. */
  private fun cuadro(r: Int, g: Int, b: Int): ByteArray =
    Lienzo.makeRasterN32Premul(64, 64).use { s ->
      s.canvas.clear(Color.makeRGB(r, g, b))
      checkNotNull(s.makeImageSnapshot().encodeToData()).bytes
    }
}
