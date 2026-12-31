package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.camilo13.tonada.cuenta.Aviso
import io.github.camilo13.tonada.cuenta.Balance
import io.github.camilo13.tonada.cuenta.EstadoDeCuenta
import io.github.camilo13.tonada.cuenta.Fase
import io.github.camilo13.tonada.cuenta.Motivo
import io.github.camilo13.tonada.cuenta.Paso
import io.github.camilo13.tonada.cuenta.ReglasDeCuenta
import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.cuenta.google.DuenoDeCuenta
import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.inicio.GENEROS
import io.github.camilo13.tonada.pc.ParaSonar
import io.github.camilo13.tonada.pc.ParlantesDeMentira
import io.github.camilo13.tonada.pc.TonadaPc
import io.github.camilo13.tonada.pc.esperar
import io.github.camilo13.tonada.pc.internet.InternetDeMentira
import io.github.camilo13.tonada.pc.poner
import io.github.camilo13.tonada.reglas.EnFila
import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.reglas.TamanoLetra
import io.github.camilo13.tonada.reglas.Tema
import io.github.camilo13.tonada.reglas.TipoDeSpotify
import io.github.camilo13.tonada.ui.AccionesDeCuenta
import io.github.camilo13.tonada.ui.PanelDeCuenta
import io.github.camilo13.tonada.ui.TemaTonada
import io.github.camilo13.tonada.youtube.ArtistaEnInternet
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.DeSpotify
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.ListaCompartida
import io.github.camilo13.tonada.youtube.ListaEnInternet
import java.nio.file.Files
import java.nio.file.Path
import kotlin.coroutines.ContinuationInterceptor
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.fileSize
import kotlin.io.path.writeBytes
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Color
import org.jetbrains.skia.Image
import org.jetbrains.skia.Surface as Lienzo

/**
 * Dibuja cada página de la ventana, sin abrir ninguna, y deja la foto en pc/build/capturas para
 * mirarla. Con -Dtonada.musica=… usa esa carpeta en vez de los tonos de prueba.
 */
@OptIn(ExperimentalPathApi::class)
class VentanaTest {
  private val raiz: Path = Files.createTempDirectory("tonada-ventana")
  private val fotos = Path.of("build/capturas").createDirectories()

  @AfterTest fun borrar() = raiz.deleteRecursively()

  private fun foto(t: TonadaPc, nombre: String, pagina: Pagina, a: Apariencia = Apariencia(), ancho: Int = 1180, alto: Int = 760, buscado: String = "", y: EstadoDeVentana.() -> Unit = {}) {
    val alAbrir: EstadoDeVentana.() -> Unit = {
      ir(pagina)
      busqueda = buscado
      y()
    }
    dibujar(ancho, alto, { TemaTonada(a) { Ventana(t, a, alAbrir) } }) { escena ->
      var imagen: Image = escena.render()
      // Unos cuadros más, para que lleguen las carátulas.
      for (i in 1..if (buscado.isEmpty()) 12 else 30) {
        delay(40)
        imagen = escena.render(i * 40_000_000L)
      }
      val png = checkNotNull(imagen.encodeToData()).bytes
      assertTrue(png.size > 5_000, "$nombre salió vacía")
      fotos.resolve("$nombre.png").writeBytes(png)
    }
  }

  /** Todo en un solo hilo, como en la ventana de verdad: Compose no se puede tocar desde varios. */
  private fun dibujar(ancho: Int, alto: Int, contenido: @Composable () -> Unit, usar: suspend (ImageComposeScene) -> Unit) = runBlocking {
    val escena = ImageComposeScene(ancho, alto, Density(1f), checkNotNull(coroutineContext[ContinuationInterceptor]), contenido)
    try {
      usar(escena)
    } finally {
      escena.close()
    }
  }

  @Test
  fun `todas las paginas se dibujan`() {
    val deVerdad = System.getProperty("tonada.musica")?.let(Path::of)
    val musica = deVerdad ?: raiz.resolve("musica")
    if (deVerdad == null) {
      for (n in listOf("Los Tales - La buena", "Otra - Una canción con un nombre larguísimo que no cabe en la fila", "Sola")) poner("wav", musica.resolve("Rock"), n)
      poner("mp3", musica, "x")
      poner("opus", musica.resolve("Tonada"), "y")
    }
    val t = TonadaPc(raiz.resolve("datos").createDirectories(), musica, ClaveDeGoogle("de mentira", "")) { ParlantesDeMentira(msPorPedazo = 20) }
    try {
      t.empezar()
      esperar("leer la carpeta") { t.biblioteca.vista.value?.canciones.orEmpty().isNotEmpty() }
      val cs = t.biblioteca.vista.value!!.porTitulo
      runBlocking {
        cs.take(3).forEach { t.biblioteca.alternarFavorita(it.id) }
        val lista = t.biblioteca.crearLista("Para el camino")
        t.biblioteca.agregarALista(lista.id, cs.take(4).map { it.id })
      }
      t.reproductor.tocar(cs, 0)
      esperar("empezar a sonar") { t.reproductor.estado.value.sonando && t.biblioteca.vista.value?.listas?.size == 1 }
      val vista = t.biblioteca.vista.value!!
      foto(t, "1-inicio", Pagina.Inicio)
      foto(t, "2-canciones", Pagina.Canciones)
      foto(t, "3-artistas", Pagina.Artistas)
      foto(t, "4-album", Pagina.Album(vista.albumes.first().nombre))
      foto(t, "5-lista", Pagina.DeLista(vista.listas.first().lista.id))
      foto(t, "6-ajustes", Pagina.Ajustes)
      foto(t, "7-claro", Pagina.Canciones, Apariencia(tema = Tema.SOL))
      foto(t, "8-chica", Pagina.Inicio, ancho = 760, alto = 520)
      foto(t, "9-carpetas", Pagina.Carpetas)
      foto(t, "9a-grande", Pagina.Inicio) {
        grande = true
        colaAbierta = true
      }
      foto(t, "9b-grande-claro", Pagina.Inicio, Apariencia(tema = Tema.SOL), ancho = 760, alto = 520) { grande = true }
      foto(t, "9c-detalles", Pagina.Canciones) { dialogo = Dialogo.Detalles(cs.last()) }
      foto(t, "9d-agregar", Pagina.Canciones) { dialogo = Dialogo.AgregarCanciones(vista.listas.first().lista.id) }
      foto(t, "9e-eliminar", Pagina.Canciones) { dialogo = Dialogo.Eliminar(cs.last()) }
      if (deVerdad == null) {
        runBlocking { t.papelera.eliminar(cs.last()) }
        foto(t, "9f-eliminadas", Pagina.Eliminadas)
      }
    } finally {
      runBlocking { t.terminar() }
    }
  }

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

  @Test
  fun `la cuenta se dibuja en cada momento`() {
    val adentro =
      EstadoDeCuenta(
        Fase.ADENTRO,
        DuenoDeCuenta("Ana", "ana@ejemplo.com", 15L shl 30, 4L shl 30),
        balance = Balance(24, 118L shl 20, porBajar = 3, aparatos = listOf("PC con Linux", "TECNO KL4")),
        ultima = System.currentTimeMillis() - 300_000,
      )
    val momentos =
      listOf(
        EstadoDeCuenta(Fase.SIN_CLAVE),
        EstadoDeCuenta(Fase.AFUERA),
        EstadoDeCuenta(Fase.AFUERA, aviso = Aviso(Motivo.SIN_PERMISO, "No se dio el permiso.")),
        EstadoDeCuenta(Fase.ENTRANDO),
        adentro,
        adentro.copy(paso = Paso.Subiendo("Una canción con un nombre larguísimo que casi no cabe en el renglón", 2, 7, 0.5f)),
        adentro.copy(aviso = Aviso(Motivo.SIN_PERMISO, "El permiso de Google venció o se quitó. Entra otra vez.")),
      )
    val nada = AccionesDeCuenta({}, {}, {}, {}, {}, {})
    for ((nombre, a) in listOf("d-cuenta" to Apariencia(), "e-cuenta-clara" to Apariencia(tema = Tema.SOL, letra = TamanoLetra.entries.last()))) {
      val contenido = @Composable {
        TemaTonada(a) {
          Surface(Modifier.fillMaxSize()) {
            FlowRow(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(32.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
              for (m in momentos) PanelDeCuenta(m, ReglasDeCuenta(), conDatosMoviles = m.aviso != null, nada, Modifier.width(330.dp))
            }
          }
        }
      }
      dibujar(1500, 1100, contenido) { escena ->
        escena.render(0)
        fotos.resolve("$nombre.png").writeBytes(checkNotNull(escena.render(400_000_000).encodeToData()).bytes)
      }
    }
  }

  @Test
  fun `al abrir se ve el logo y despues la app`() {
    val musica = raiz.resolve("musica")
    poner("mp3", musica, "x")
    val t = TonadaPc(raiz.resolve("datos").createDirectories(), musica) { ParlantesDeMentira() }
    try {
      t.empezar()
      esperar("leer la carpeta") { t.biblioteca.vista.value?.canciones?.size == 1 }
      dibujar(1180, 760, { Aplicacion(t) }) { escena ->
        // Un cuadro cada 16 ms del reloj de la escena; la animación dura cerca de un segundo.
        val fotosDe = mapOf(5 to "a-entrada-blanco", 45 to "b-entrada-color", 220 to "c-entrada-fin")
        for (i in 1..220) {
          val imagen = escena.render(i * 16_000_000L)
          delay(8)
          fotosDe[i]?.let { fotos.resolve("$it.png").writeBytes(checkNotNull(imagen.encodeToData()).bytes) }
        }
      }
      // Al final ya no está el fondo de la entrada encima: se ve la barra de abajo.
      assertTrue(fotos.resolve("c-entrada-fin.png").fileSize() > 3 * fotos.resolve("a-entrada-blanco.png").fileSize() / 2)
    } finally {
      runBlocking { t.terminar() }
    }
  }

  @Test
  fun `sin musica dice que hacer`() {
    val t = TonadaPc(raiz.resolve("datos").createDirectories(), raiz.resolve("musica").createDirectories()) { ParlantesDeMentira() }
    try {
      t.empezar()
      esperar("leer la carpeta") { t.biblioteca.vista.value != null }
      foto(t, "0-vacia", Pagina.Inicio)
    } finally {
      runBlocking { t.terminar() }
    }
  }
}
