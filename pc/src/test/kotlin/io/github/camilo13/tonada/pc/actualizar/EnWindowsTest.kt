package io.github.camilo13.tonada.pc.actualizar

import io.github.camilo13.tonada.pc.Lugares
import io.github.camilo13.tonada.pc.esperar
import java.nio.file.Path
import kotlin.io.path.copyTo
import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals

/** Con los instaladores de verdad. Lo corre pc/probar-instalador.ps1 en el Windows de GitHub, que ya instaló una vieja. */
class EnWindowsTest {
  @Test
  fun `se cambia por la nueva cuando se cierra, y se abre`() {
    val nueva = System.getProperty("tonada.msi")?.let(Path::of) ?: return
    val programa = Lugares.programaEnWindows.resolve("Tonada.exe")
    val ajustes = programa.resolveSibling("app/Tonada.cfg")
    assertEquals(true, programa.exists(), "No está la vieja en $programa")
    check("tonada.version=9.9" !in ajustes.readText())
    val msi = nueva.copyTo(createTempDirectory("con espacios y ñ").resolve("Tonada-9.9.msi"))

    // Hace de la Tonada abierta.
    val abierta = ProcessBuilder("ping", "-n", "60", "127.0.0.1").redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    EnWindows(programa).instalarAlCerrarse(msi, msi.parent, abrir = true, abierta.pid())
    Thread.sleep(3_000)
    check("tonada.version=9.9" !in ajustes.readText()) { "No esperó a que se cerrara" }
    abierta.destroy()

    esperar("que se instale", 120_000) { ajustes.exists() && "tonada.version=9.9" in runCatching { ajustes.readText() }.getOrDefault("") }
    esperar("que se abra", 60_000) { ProcessHandle.allProcesses().anyMatch { it.info().command().orElse("") == "$programa" } }
    esperar("que se borre lo que se bajó") { !msi.exists() }
    esperar("que use la carpeta de siempre", 30_000) { Path.of(System.getenv("LOCALAPPDATA"), "Tonada", "tonada.db").exists() }
  }
}
