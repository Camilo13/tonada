package io.github.camilo13.tonada.iphone.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.inicio.Explorar
import io.github.camilo13.tonada.inicio.GENEROS
import io.github.camilo13.tonada.inicio.Tuyas
import io.github.camilo13.tonada.iphone.Carpeta
import io.github.camilo13.tonada.iphone.IphoneDeMentira
import io.github.camilo13.tonada.iphone.esperar
import io.github.camilo13.tonada.iphone.internet.InternetDeMentira
import io.github.camilo13.tonada.iphone.okio
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.NO_ES_UN_ENLACE
import io.github.camilo13.tonada.reglas.TamanoLetra
import io.github.camilo13.tonada.reglas.Tema
import io.github.camilo13.tonada.ui.EnLinea
import io.github.camilo13.tonada.ui.EstadoSorpresa
import io.github.camilo13.tonada.ui.FilaDeInternet
import java.io.File
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeBytes
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.skiko.MainUIDispatcher

/**
 * Dibuja cada pantalla del iPhone, sin iPhone, y deja la foto en iphone/build/capturas para mirarla.
 * Con -Ptonada.musica=… usa una copia de esa carpeta en vez de los tonos de prueba.
 */
class PantallasTest {
  // Con otro nombre que las de la música: si fuera igual, sonaría la tuya.
  private val internet = InternetDeMentira().apply { titulo = "Los Kjarkas - Wa ya yay (Video Oficial)" }
  private val i = IphoneDeMentira(clave = ClaveDeGoogle("de-prueba", "de-prueba"), internet = internet)
  private val fotos: Path = Path.of("build/capturas").createDirectories()

  @AfterTest fun borrar() = i.cerrar()

  private fun conMusica() {
    val suya = System.getProperty("tonada.musica")?.let(::File)?.listFiles()?.filter { it.isFile }?.take(40).orEmpty()
    if (suya.isNotEmpty()) {
      suya.forEach { it.copyTo(i.musica.resolve(it.name)) }
    } else {
      listOf("Los Kjarkas - Llorando se fue", "Los Kjarkas - Tiempo al tiempo", "Aniceto Molina - El campanero", "Pastor López - Lloró mi corazón", "Garzón y Collazos - Pueblito viejo").forEach { i.poner("wav", it) }
      i.poner("wav", "Una canción con un nombre larguísimo que no cabe en ninguna pantalla de celular", "Cumbias")
    }
    i.t.empezar()
    esperar("leer la carpeta") { i.canciones().size >= maxOf(suya.size, 6) }
  }

  /**
   * En el hilo de la ventana, como en la app de verdad: Compose no se puede tocar desde varios, y lo que deja para un
   * momento después lo hace ahí.
   */
  private fun dibujar(alEmpezar: Acciones.() -> Unit = {}, ancho: Int = 393, alto: Int = 852, usar: suspend ImageComposeScene.(Acciones) -> Unit) = runBlocking(MainUIDispatcher) {
    lateinit var acciones: Acciones
    val escena =
      ImageComposeScene(ancho * 2, alto * 2, Density(2f), MainUIDispatcher) {
        AppDeIphone(i.t, conEntrada = false) {
          acciones = this
          alEmpezar()
        }
      }
    val dibujada = runCatching {
      escena.pasar()
      escena.usar(acciones)
    }
    // Si algo ya falló, cerrar suele fallar también: que no tape lo primero.
    val alCerrar = runCatching { escena.close() }
    dibujada.onFailure { e -> alCerrar.exceptionOrNull()?.let(e::addSuppressed) }.getOrThrow()
    alCerrar.getOrThrow()
  }

  private var reloj = 0L

  private suspend fun ImageComposeScene.pasar(cuadros: Int = 16) {
    repeat(cuadros) {
      reloj += 40_000_000L
      render(reloj)
      delay(20)
    }
  }

  private suspend fun ImageComposeScene.foto(nombre: String) {
    pasar()
    val png = checkNotNull(render(reloj).encodeToData()).bytes
    assertTrue(png.size > 5_000, "$nombre salió vacía")
    fotos.resolve("$nombre.png").writeBytes(png)
  }

  private suspend fun ImageComposeScene.tocar(x: Int, y: Int) {
    val donde = Offset(x * 2f, y * 2f)
    sendPointerEvent(PointerEventType.Press, donde)
    pasar(2)
    sendPointerEvent(PointerEventType.Release, donde)
    pasar()
  }

  @Test
  fun `las pantallas`() {
    conMusica()
    runBlocking {
      i.t.biblioteca.alternarFavorita(i.canciones().first().id)
      val l = i.t.biblioteca.crearLista("Para la finca")
      i.t.biblioteca.agregarALista(l.id, i.canciones().take(4).map { it.id })
    }
    esperar("la lista") { i.t.biblioteca.vista.value!!.listas.any { it.canciones.size == 4 } }
    val vista = i.t.biblioteca.vista.value!!
    val c = i.canciones().first { it.artista != "Artista desconocido" }
    dibujar { a ->
      foto("01-inicio")
      a.reproducir(i.canciones(), 1, "Biblioteca")
      foto("02-inicio-sonando")
      a.nav.tocar(Pestana.BUSCAR)
      foto("03-buscar")
      for (p in EnBiblioteca.entries) {
        a.nav.abrirBiblioteca(p)
        foto("04-biblioteca-${p.name.lowercase()}")
      }
      a.ir(Ruta.Artista(c.artista))
      foto("05-artista")
      a.nav.volver()
      a.ir(Ruta.Lista(vista.listas.first().lista.id))
      foto("06-lista")
      a.nav.volver()
      a.ir(Ruta.Lista(Ruta.FAVORITAS))
      foto("07-me-gusta")
      a.nav.volver()
      a.ir(Ruta.Ajustes)
      foto("08-ajustes")
      a.nav.volver()
      a.reproductorAbierto = true
      foto("09-reproductor")
      a.reproductorAbierto = false
      pasar()
      for ((nombre, capa) in
        listOf("menu" to Capa.Menu(c), "elegir-lista" to Capa.ElegirLista(listOf(c.id)), "nueva-lista" to Capa.NuevaLista(), "agregar" to Capa.AgregarCanciones(vista.listas.first().lista.id), "editar" to Capa.EditarCancion(c), "detalles" to Capa.Detalles(c), "eliminar" to Capa.Eliminar(c), "eliminadas" to Capa.Eliminadas)) {
        a.capa = capa
        foto("10-$nombre")
        a.capa = null
        pasar(12)
      }
    }
  }

  @Test
  fun `sin musica y en una pantalla pequena con letra grande y sol`() {
    i.musica.mkdirs()
    i.t.empezar()
    esperar("leer la carpeta") { i.t.biblioteca.vista.value != null }
    dibujar(ancho = 320, alto = 568) { foto("20-vacio") }
    i.poner("wav", "Los Kjarkas - Llorando se fue")
    i.t.volvio()
    esperar("que aparezca") { i.canciones().size == 1 }
    runBlocking {
      i.t.preferencias.ponerTema(Tema.SOL)
      i.t.preferencias.ponerLetra(TamanoLetra.entries.last())
    }
    dibujar(ancho = 320, alto = 568) { a ->
      foto("21-pequena")
      a.reproducir(i.canciones(), 0, "Biblioteca")
      a.reproductorAbierto = true
      foto("22-pequena-reproductor")
      a.reproductorAbierto = false
      a.ir(Ruta.Ajustes)
      foto("23-pequena-ajustes")
    }
  }

  @Test
  fun `el tamano de la letra se mueve con la bolita`() {
    conMusica()
    dibujar(alto = 1500) { a ->
      a.ir(Ruta.Ajustes)
      foto("24-ajustes-completos")
      // La bolita, del medio a la punta: la letra cambia al soltar.
      sendPointerEvent(PointerEventType.Press, Offset(196f, 780f) * 2f)
      for (x in 210..364 step 14) {
        sendPointerEvent(PointerEventType.Move, Offset(x.toFloat(), 780f) * 2f)
        pasar(1)
      }
      assertEquals(TamanoLetra.MEDIANA, i.t.preferencias.apariencia.first().letra)
      sendPointerEvent(PointerEventType.Release, Offset(364f, 780f) * 2f)
      withTimeoutOrNull(5_000) { while (i.t.preferencias.apariencia.first().letra != TamanoLetra.entries.last()) pasar(1) } ?: throw AssertionError("No cambió la letra")
    }
  }

  private suspend fun ImageComposeScene.hasta(que: String, condicion: () -> Boolean) {
    withTimeoutOrNull(10_000) { while (!condicion()) pasar(1) } ?: throw AssertionError("No pasó: $que")
  }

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

  @Test
  fun `se puede tocar y volver`() {
    conMusica()
    dibujar { a ->
      // Las pestañas de abajo: Biblioteca es la de la derecha.
      tocar(340, 820)
      assertEquals(Pestana.BIBLIOTECA, a.nav.pestana)
      // El ▶ de abajo pone a sonar todo mezclado, y el nombre abre el reproductor grande.
      a.playPausa()
      pasar()
      assertTrue(i.sonido.sonando)
      tocar(100, 740)
      assertTrue(a.reproductorAbierto)
      // Deslizar hacia abajo lo cierra.
      sendPointerEvent(PointerEventType.Press, Offset(400f, 300f))
      for (y in 320..900 step 40) {
        sendPointerEvent(PointerEventType.Move, Offset(400f, y.toFloat()))
        pasar(1)
      }
      sendPointerEvent(PointerEventType.Release, Offset(400f, 900f))
      pasar()
      assertTrue(!a.reproductorAbierto)
      a.nav.volver()
      assertEquals(Pestana.INICIO, a.nav.pestana)
    }
  }

  @Test
  fun `lo que llega de otra app se dice en la pantalla y se puede escuchar`() {
    conMusica()
    val antes = i.canciones().size
    val buzon = i.poner("mp3", "Alfredo Gutiérrez - Anhelos", Carpeta.BUZON)
    dibujar { a ->
      i.t.llegaron(listOf(buzon.okio()))
      while (a.avisos.currentSnackbarData == null) pasar(1)
      foto("30-llego")
      assertEquals("Escuchar", a.avisos.currentSnackbarData?.visuals?.actionLabel)
      a.avisos.currentSnackbarData?.performAction()
      while (i.sonido.abiertas.isEmpty()) pasar(1)
      assertEquals(antes + 1, i.canciones().size)
    }
  }
}

/** Una página como las que da open.spotify.com/embed: cada canción, con su letra, su nombre y su artista. */
private fun paginaDeSpotify(tipo: String, nombre: String, canciones: List<Triple<String, String, String>>): String {
  val duran = mapOf("Son Tantas Noches" to 230_000, "Llorando se fue" to 2_000)
  val lista = canciones.joinToString(",") { (letra, titulo, artista) -> """{"uri":"spotify:track:${letra.repeat(22)}","title":"$titulo","subtitle":"$artista","duration":${duran[titulo] ?: 180_000},"entityType":"track"}""" }
  return """<script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"state":{"data":{"entity":{"type":"$tipo","name":"$nombre","subtitle":"Alguien","trackList":[$lista]}}}}}}</script>"""
}
