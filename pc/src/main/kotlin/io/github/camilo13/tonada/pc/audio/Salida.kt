package io.github.camilo13.tonada.pc.audio

import java.io.Closeable
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.SourceDataLine

/** A dónde va el sonido. En las pruebas no son los parlantes. */
interface Salida : Closeable {
  /** Espera si ya hay bastante guardado. Lanza [SinSonido] si los parlantes se desconectaron. */
  fun escribir(sonido: ByteArray)

  fun pausar()

  fun seguir()

  /** Bota lo que falta por sonar (al cambiar de canción o adelantar). */
  fun vaciar()

  /** Espera a que suene lo que falta (al terminar la canción). */
  fun terminar()

  /** Lo que se escribió y todavía no ha sonado. */
  val pendienteMs: Long
}

/** No hay parlantes, o los tiene otro programa. */
class SinSonido(causa: Throwable? = null) : Exception(causa)

/** Los parlantes o audífonos que estén elegidos en el sistema. */
class Parlantes : Salida {
  private val linea: SourceDataLine =
    try {
      val formato = AudioFormat(FRECUENCIA.toFloat(), 16, CANALES, true, false)
      AudioSystem.getSourceDataLine(formato).apply { open(formato, FRECUENCIA * BYTES_POR_MUESTRA / 5) }
    } catch (e: LineUnavailableException) {
      throw SinSonido(e)
    } catch (e: IllegalArgumentException) {
      throw SinSonido(e)
    }

  override fun escribir(sonido: ByteArray) {
    // Escribir menos de lo que se le dio es la forma en que Java avisa que ya no hay a dónde.
    if (linea.write(sonido, 0, sonido.size) < sonido.size) throw SinSonido()
  }

  override fun pausar() = linea.stop()

  override fun seguir() = linea.start()

  override fun vaciar() = linea.flush()

  override fun terminar() = linea.drain()

  override val pendienteMs: Long
    get() = (linea.bufferSize - linea.available()).coerceAtLeast(0) * 1000L / (FRECUENCIA * BYTES_POR_MUESTRA)

  override fun close() = linea.close()
}
