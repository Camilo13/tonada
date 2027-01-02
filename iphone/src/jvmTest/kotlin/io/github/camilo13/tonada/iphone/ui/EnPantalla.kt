package io.github.camilo13.tonada.iphone.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.iphone.IphoneDeMentira
import io.github.camilo13.tonada.iphone.esperar
import io.github.camilo13.tonada.iphone.internet.InternetDeMentira
import java.io.File
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeBytes
import kotlin.test.AfterTest
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.skiko.MainUIDispatcher

/** Para probar las pantallas del iPhone sin un iPhone: las dibuja, las toca y deja fotos en `iphone/build/capturas`. */
abstract class EnPantalla {
  // Con otro nombre que las de la música: si fuera igual, sonaría la tuya.
  protected val internet = InternetDeMentira().apply { titulo = "Los Kjarkas - Wa ya yay (Video Oficial)" }
  protected val i = IphoneDeMentira(clave = ClaveDeGoogle("de-prueba", "de-prueba"), internet = internet)
  protected val fotos: Path = Path.of("build/capturas").createDirectories()

  @AfterTest fun borrar() = i.cerrar()

  protected fun conMusica() {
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
  protected fun dibujar(alEmpezar: Acciones.() -> Unit = {}, ancho: Int = 393, alto: Int = 852, usar: suspend ImageComposeScene.(Acciones) -> Unit) = runBlocking(MainUIDispatcher) {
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

  protected suspend fun ImageComposeScene.pasar(cuadros: Int = 16) {
    repeat(cuadros) {
      reloj += 40_000_000L
      render(reloj)
      delay(20)
    }
  }

  protected suspend fun ImageComposeScene.foto(nombre: String) {
    pasar()
    val png = checkNotNull(render(reloj).encodeToData()).bytes
    assertTrue(png.size > 5_000, "$nombre salió vacía")
    fotos.resolve("$nombre.png").writeBytes(png)
  }

  protected suspend fun ImageComposeScene.tocar(x: Int, y: Int) {
    val donde = Offset(x * 2f, y * 2f)
    sendPointerEvent(PointerEventType.Press, donde)
    pasar(2)
    sendPointerEvent(PointerEventType.Release, donde)
    pasar()
  }

  /** Dónde quedó lo que se llama así. Con otra letra en el sistema, como en GitHub, los textos ocupan distinto. */
  protected fun ImageComposeScene.donde(nombre: String): Rect =
    semanticsOwners.flatMap { it.getAllSemanticsNodes(mergingEnabled = false) }.first { nombre in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }.boundsInRoot

  protected suspend fun ImageComposeScene.hasta(que: String, condicion: () -> Boolean) {
    withTimeoutOrNull(10_000) { while (!condicion()) pasar(1) } ?: throw AssertionError("No pasó: $que")
  }
}
