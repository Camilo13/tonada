package io.github.camilo13.tonada.pc.actualizar

import io.github.camilo13.tonada.pc.Lugares
import io.github.camilo13.tonada.pc.esperar
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** El pc/instalar.sh de verdad, con una Tonada de mentira en una carpeta con espacios. */
@OptIn(ExperimentalPathApi::class)
class EnLinuxTest {
  private val raiz: Path = Files.createTempDirectory("tonada en linux")
  private val casa = raiz.resolve("la casa").createDirectories()
  private val programas = raiz.resolve("programas")
  private val i = EnLinux(casa, mapOf("XDG_DATA_HOME" to "$programas", "XDG_CONFIG_HOME" to "$raiz/config"))
  private val instalada = casa.resolve(".local/opt/tonada")
  private val preparada = raiz.resolve("preparada")

  @AfterTest fun borrar() = raiz.deleteRecursively()

  /** Al abrirla escribe su número en la casa; con --comprobar termina con [comprobar]. */
  private fun publicada(numero: String, comprobar: Int = 0): Path {
    val que = raiz.resolve("por empacar $numero/tonada")
    val bin = que.resolve("Tonada/bin").createDirectories()
    que.resolve("Tonada/lib").createDirectories().resolve("numero").writeText(numero)
    bin.resolve("Tonada").apply {
      writeText("#!/bin/sh\n[ \"\$1\" = --comprobar ] && exit $comprobar\necho $numero > \"\$HOME/abierta\"\n")
      toFile().setExecutable(true)
    }
    Path.of("instalar.sh").copyTo(que.resolve("instalar.sh"))
    val archivo = raiz.resolve("Tonada-$numero.tar.gz")
    assertEquals(0, ProcessBuilder("tar", "-czf", "$archivo", "-C", "${que.parent}", "tonada").start().waitFor())
    return archivo
  }

  /** Hace de la Tonada abierta, que se cierra después de pedir el cambio. */
  private fun abierta() = ProcessBuilder("sleep", "60").start()

  private fun actualizar(archivo: Path, abrir: Boolean) {
    i.preparar(archivo, preparada)
    val p = abierta()
    i.instalarAlCerrarse(archivo, preparada, abrir, p.pid())
    Thread.sleep(400)
    assertFalse(programas.resolve("applications/tonada.desktop").exists(), "No esperó a que se cerrara")
    p.destroy()
    p.waitFor()
    // instalar.sh le pregunta al escritorio, uno por uno, con qué abre cada tipo de audio: en KDE son unos 6 segundos.
    esperar("que se instale", hastaMs = 40_000) { !archivo.exists() }
  }

  @Test
  fun `se instala cuando se cierra, y se abre la nueva`() {
    if (Lugares.enWindows) return
    instalada.resolve("lib").createDirectories().resolve("de la vieja").writeText("x")
    actualizar(publicada("3.2"), abrir = true)
    esperar("que se abra") { casa.resolve("abierta").exists() && casa.resolve("abierta").readText() == "3.2\n" }
    assertEquals("3.2", instalada.resolve("lib/numero").readText())
    assertFalse(instalada.resolve("lib/de la vieja").exists())
    assertFalse(preparada.exists())
    assertTrue("Exec=\"$instalada/bin/Tonada\" %F" in programas.resolve("applications/tonada.desktop").readText())
    assertEquals(listOf("tonada"), instalada.parent.toFile().list()!!.toList())
  }

  @Test
  fun `si no se pidio abrirla solo se instala`() {
    if (Lugares.enWindows) return
    actualizar(publicada("3.2"), abrir = false)
    Thread.sleep(300)
    assertEquals("3.2", instalada.resolve("lib/numero").readText())
    assertFalse(casa.resolve("abierta").exists())
  }

  @Test
  fun `si el cambio falla queda la de antes y se abre esa`() {
    if (Lugares.enWindows) return
    val bin = instalada.resolve("bin").createDirectories()
    bin.resolve("Tonada").apply {
      writeText("#!/bin/sh\necho la de antes > \"\$HOME/abierta\"\n")
      toFile().setExecutable(true)
    }
    val archivo = publicada("3.2")
    i.preparar(archivo, preparada)
    // Lo que ya no se pueda leer cuando llegue el momento de copiar.
    preparada.resolve("tonada/Tonada/lib/numero").toFile().setReadable(false)
    val p = abierta()
    i.instalarAlCerrarse(archivo, preparada, true, p.pid())
    p.destroy()
    esperar("que abra la de antes") { casa.resolve("abierta").exists() && casa.resolve("abierta").readText() == "la de antes\n" }
    assertFalse(instalada.resolveSibling("tonada.nueva").exists())
  }

  @Test
  fun `la que no arranca o no es Tonada no se ofrece`() {
    if (Lugares.enWindows) return
    assertFailsWith<NoSirve> { i.preparar(publicada("3.2", comprobar = 1), preparada) }
    assertFailsWith<NoSirve> { i.preparar(raiz.resolve("rota.tar.gz").apply { writeText("no es") }, preparada) }
  }
}
