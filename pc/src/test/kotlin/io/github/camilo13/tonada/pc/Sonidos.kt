package io.github.camilo13.tonada.pc

import io.github.camilo13.tonada.pc.audio.Salida
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Los tonos de 2 segundos de src/test/resources/sonidos, uno en cada formato. */
val FORMATOS = listOf("mp3", "m4a", "opus", "ogg", "flac", "wav")

fun sonido(formato: String): Path = Path.of(checkNotNull(object {}.javaClass.getResource("/sonidos/tono.$formato")).toURI())

fun poner(formato: String, carpeta: Path, nombre: String): Path =
  sonido(formato).copyTo(carpeta.createDirectories().resolve("$nombre.$formato"), overwrite = true)

/** Unos parlantes de mentira: guardan lo que les llega, sin sonar. */
class ParlantesDeMentira(private val msPorPedazo: Long = 0) : Salida {
  val pedazos = CopyOnWriteArrayList<ByteArray>()
  @Volatile var sonando = false

  /** Cuántos pedazos habían sonado cada vez que se botó lo pendiente: al adelantar, al cambiar de canción y al terminar. */
  private val cortes = CopyOnWriteArrayList<Int>()

  val bytes: Int
    get() = pedazos.sumOf { it.size }

  /** Lo que ha sonado desde la primera vez que se adelantó. */
  val bytesDesdeElSalto: Int
    get() = pedazos.drop(cortes.first()).sumOf { it.size }

  override fun escribir(sonido: ByteArray) {
    if (msPorPedazo > 0) Thread.sleep(msPorPedazo)
    pedazos += sonido
  }

  override fun pausar() {
    sonando = false
  }

  override fun seguir() {
    sonando = true
  }

  override fun vaciar() {
    cortes += pedazos.size
  }

  override fun terminar() = Unit

  override val pendienteMs = 0L

  override fun close() = pausar()
}

/** Espera a que algo pase, hasta 10 segundos. */
fun esperar(que: String, hastaMs: Long = 10_000, condicion: () -> Boolean) = runBlocking {
  try {
    withTimeout(hastaMs) { while (!condicion()) delay(10) }
  } catch (e: TimeoutCancellationException) {
    throw AssertionError("No pasó: $que", e)
  }
}
