package io.github.camilo13.tonada.pc.sistema

import io.github.camilo13.tonada.pc.ParlantesDeMentira
import io.github.camilo13.tonada.pc.TonadaPc
import io.github.camilo13.tonada.pc.esperar
import io.github.camilo13.tonada.pc.poner
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue

/** El escritorio manda y Tonada responde, en un D-Bus aparte: el de la persona no se toca. */
@OptIn(ExperimentalPathApi::class)
class MprisTest {
  private val raiz: Path = Files.createTempDirectory("tonada-bus")
  private val donde = raiz.resolve("bus")
  private var bus: Process? = null

  @BeforeTest
  fun abrir() {
    assumeTrue(Path.of("/usr/bin/dbus-daemon").exists())
    bus = ProcessBuilder("/usr/bin/dbus-daemon", "--session", "--nofork", "--address=unix:path=$donde").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    esperar("que abra el bus") { donde.exists() }
  }

  @AfterTest
  fun cerrar() {
    bus?.destroy()
    bus?.waitFor()
    // La carátula de la última puede estar guardándose todavía.
    esperar("borrar la carpeta") { runCatching { raiz.deleteRecursively() }.isSuccess }
  }

  @Test
  fun `las teclas llegan y el escritorio sabe que suena`() {
    val musica = raiz.resolve("musica")
    for (n in listOf("a", "b")) poner("wav", musica, n)
    val t = TonadaPc(raiz.resolve("datos").createDirectories(), musica) { ParlantesDeMentira(msPorPedazo = 20) }
    t.empezar()
    esperar("leer la carpeta") { t.biblioteca.vista.value?.canciones?.size == 2 }
    val mpris = Mpris(t, donde, raiz.resolve("suena"))
    val escritorio = BusDeLinux(donde) { null }
    fun pedir(interfaz: String, miembro: String, firma: String = "", vararg que: Any) = escritorio.llamar("org.mpris.MediaPlayer2.tonada", "/org/mpris/MediaPlayer2", interfaz, miembro, firma, que.toList()).cuerpo
    fun dice(que: String) = (pedir("org.freedesktop.DBus.Properties", "Get", "ss", "org.mpris.MediaPlayer2.Player", que).single() as Variante).valor
    fun titulo() = ((dice("Metadata") as Map<*, *>)["xesam:title"] as Variante?)?.valor
    fun tecla(cual: String) = pedir("org.mpris.MediaPlayer2.Player", cual)
    try {
      assertEquals("Stopped", dice("PlaybackStatus"))
      runBlocking { t.reproductor.tocar(t.biblioteca.vista.value!!.porTitulo, 0, "Prueba").join() }
      assertEquals("Playing", dice("PlaybackStatus"))
      assertEquals("a", titulo())
      tecla("PlayPause")
      esperar("la pausa") { dice("PlaybackStatus") == "Paused" }
      tecla("Play")
      tecla("Next")
      esperar("la otra") { titulo() == "b" }
      assertEquals("Playing", dice("PlaybackStatus"))
      pedir("org.freedesktop.DBus.Properties", "Set", "ssv", "org.mpris.MediaPlayer2.Player", "LoopStatus", Variante("s", "Track"))
      esperar("que repita") { dice("LoopStatus") == "Track" }
      val todo = pedir("org.freedesktop.DBus.Properties", "GetAll", "s", "org.mpris.MediaPlayer2").single() as Map<*, *>
      assertEquals(Variante("s", "Tonada"), todo["Identity"])
    } finally {
      escritorio.close()
      mpris.close()
      runBlocking { t.terminar() }
    }
  }
}
