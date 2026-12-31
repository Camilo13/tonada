package io.github.camilo13.tonada.iphone.audio

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import platform.AVFAudio.AVAudioFile
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayer
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSURL

/** Los tonos de 2 segundos con los que se prueba el PC, uno en cada formato. */
fun sonidos(): Path = (NSProcessInfo.processInfo.environment["TONADA_SONIDOS"] as String).toPath()

/** Con lo que de verdad trae el iPhone para oír, en el simulador de un Mac. */
@OptIn(ExperimentalForeignApi::class)
class SonidoEnElSimuladorTest {
  private val disco = FileSystem.SYSTEM

  @Test
  fun elIphoneOyeUnOpusPasadoACaf() {
    val caf = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tonada-prueba.caf"
    disco.aCaf(sonidos() / "tono.opus", caf)
    val oido = assertNotNull(oir(caf), "No lo abre")
    println("El opus en CAF: $oido")
    assertEquals(2.0, oido.segundos, 0.03)
    assertTrue(oido.cruces > 200, "Es silencio: $oido")
    val reproductor = assertNotNull(reproductor(caf), "AVAudioPlayer no lo abre")
    assertEquals(2.0, reproductor.duration, 0.03)
    // En un Mac sin salida de sonido no se prepara ninguno: tiene que pasarle lo mismo que a un wav.
    assertEquals(reproductor(sonidos() / "tono.wav")?.prepareToPlay(), reproductor.prepareToPlay())
  }

  /** Para saber qué abre el iPhone sin ayuda. No falla: lo cuenta. */
  @Test
  fun loQueAbreSolo() {
    println("iOS ${NSProcessInfo.processInfo.operatingSystemVersionString}")
    for (f in listOf("mp3", "m4a", "flac", "wav", "opus", "ogg", "webm")) {
      val r = reproductor(sonidos() / "tono.$f")
      println("$f: ${oir(sonidos() / "tono.$f")}, AVAudioPlayer: ${r?.duration} s, se prepara: ${r?.prepareToPlay()}")
    }
  }

  private fun reproductor(ruta: Path): AVAudioPlayer? =
    try {
      AVAudioPlayer(NSURL.fileURLWithPath(ruta.toString()), null)
    } catch (_: Throwable) {
      null
    }

  private data class Oido(val segundos: Double, val cruces: Int)

  private fun oir(ruta: Path): Oido? {
    val archivo =
      try {
        AVAudioFile(forReading = NSURL.fileURLWithPath(ruta.toString()), error = null)
      } catch (_: Throwable) {
        return null
      }
    if (archivo.length <= 0) return null
    val todo = AVAudioPCMBuffer(pCMFormat = archivo.processingFormat, frameCapacity = archivo.length.toUInt() + 4_800u)
    if (!archivo.readIntoBuffer(todo, null)) return null
    val canal = todo.floatChannelData?.get(0) ?: return null
    var cruces = 0
    for (i in 1 until todo.frameLength.toInt()) if (canal[i - 1] < 0f && canal[i] >= 0f) cruces++
    return Oido(todo.frameLength.toInt() / archivo.processingFormat.sampleRate, cruces)
  }
}
