package io.github.camilo13.tonada.iphone.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.reglas.TamanoLetra
import io.github.camilo13.tonada.iphone.Carpeta
import io.github.camilo13.tonada.iphone.IphoneDeMentira
import io.github.camilo13.tonada.iphone.esperar
import io.github.camilo13.tonada.iphone.okio
import io.github.camilo13.tonada.reglas.Tema
import java.io.File
import java.nio.file.Path
import kotlin.coroutines.ContinuationInterceptor
import kotlin.io.path.createDirectories
import kotlin.io.path.writeBytes
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

/**
 * Dibuja cada pantalla del iPhone, sin iPhone, y deja la foto en iphone/build/capturas para mirarla.
 * Con -Ptonada.musica=… usa una copia de esa carpeta en vez de los tonos de prueba.
 */
class PantallasTest {
  private val i = IphoneDeMentira(clave = ClaveDeGoogle("de-prueba", "de-prueba"))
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

  /** Todo en un solo hilo, como en el iPhone: Compose no se puede tocar desde varios. */
  private fun dibujar(alEmpezar: Acciones.() -> Unit = {}, ancho: Int = 393, alto: Int = 852, usar: suspend ImageComposeScene.(Acciones) -> Unit) = runBlocking {
    lateinit var acciones: Acciones
    val escena =
      ImageComposeScene(ancho * 2, alto * 2, Density(2f), checkNotNull(coroutineContext[ContinuationInterceptor])) {
        AppDeIphone(i.t, conEntrada = false) {
          acciones = this
          alEmpezar()
        }
      }
    try {
      escena.pasar()
      escena.usar(acciones)
    } finally {
      escena.close()
    }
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
