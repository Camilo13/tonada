package io.github.camilo13.tonada.pc.sistema

import io.github.camilo13.tonada.datos.Versiones
import io.github.camilo13.tonada.pc.Lugares
import io.github.camilo13.tonada.pc.TonadaPc
import io.github.camilo13.tonada.pc.VERSION
import io.github.camilo13.tonada.reglas.lasQueTraen
import java.io.Closeable
import java.io.IOException
import java.nio.file.Path

/** Los archivos que publica .github/workflows/apk.yml para el computador. */
private val INSTALADOR = if (Lugares.enWindows) "Tonada-Windows.msi" else "Tonada-Linux.tar.gz"

/**
 * Lo que une a Tonada con el resto del computador: las teclas de música, los archivos que se abren
 * con ella y el aviso de versión nueva. Si algo de esto no se puede, la app funciona igual.
 */
class EnElSistema(private val tonada: TonadaPc, datos: Path, puerta: Puerta) : Closeable {
  private val abiertos =
    listOfNotNull(
      siSePuede { puerta.also { it.escuchar(tonada::abrirDeAfuera) } },
      siSePuede { if (Lugares.enWindows) TeclasDeWindows(::alTocar) else BusDeLinux.direccion()?.let { Mpris(tonada, it, datos.resolve("suena")) } },
    )

  init {
    val versiones = Versiones()
    tonada.mirarVersiones { versiones.consultar(VERSION) { lasQueTraen(INSTALADOR, it) } }
  }

  private fun alTocar(a: TeclasDeWindows.Accion) {
    val r = tonada.reproductor
    when (a) {
      TeclasDeWindows.Accion.SIGUIENTE -> r.siguiente()
      TeclasDeWindows.Accion.ANTERIOR -> r.anterior()
      TeclasDeWindows.Accion.PARAR -> r.ponerASonar(false)
      TeclasDeWindows.Accion.PLAY_PAUSA -> r.playPausa()
    }
  }

  override fun close() = abiertos.forEach { siSePuede { it.close() } }

  private fun <T> siSePuede(hacer: () -> T): T? =
    try {
      hacer()
    } catch (e: IOException) {
      System.err.println("Tonada: ${e.message}")
      null
    }
}
