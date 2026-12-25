package io.github.camilo13.tonada.reproductor

import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import io.github.camilo13.tonada.reglas.Apagado
import java.lang.reflect.Proxy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * El temporizador con un reproductor de mentira y el reloj de las pruebas: así se ve bajar la
 * música sin esperar 15 minutos de verdad.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TemporizadorTest {
  /** Lo que el temporizador le hizo al reproductor. */
  private class Falso {
    var volumen = 0.8f
    val volumenes = mutableListOf<Float>()
    var pausas = 0
    var pausarAlFinal = false
    val jugador: ExoPlayer =
      Proxy.newProxyInstance(ExoPlayer::class.java.classLoader, arrayOf(ExoPlayer::class.java)) { _, m, args ->
        when (m.name) {
          "getVolume" -> volumen
          "setVolume" -> {
            volumen = args!![0] as Float
            volumenes += volumen
            null
          }
          "pause" -> {
            pausas++
            null
          }
          "setPauseAtEndOfMediaItems" -> {
            pausarAlFinal = args!![0] as Boolean
            null
          }
          "getPauseAtEndOfMediaItems" -> pausarAlFinal
          "getCurrentTimeline" -> Timeline.EMPTY
          else -> if (m.returnType == Boolean::class.javaPrimitiveType) false else if (m.returnType == Int::class.javaPrimitiveType) 0 else null
        }
      } as ExoPlayer
  }

  private fun TestScope.armar(): Triple<Falso, Temporizador, MutableList<Apagado>> {
    val falso = Falso()
    val avisos = mutableListOf<Apagado>()
    return Triple(falso, Temporizador(falso.jugador, backgroundScope) { avisos += it }, avisos)
  }

  @Test
  fun `a los 15 minutos baja la musica en 5 segundos, pausa y deja el volumen como estaba`() = runTest {
    val (falso, t, avisos) = armar()
    t.programar(15)
    assertTrue(t.estado.finMs > 0)
    advanceTimeBy(15 * 60_000L - 1)
    runCurrent()
    assertEquals(0, falso.pausas)
    advanceTimeBy(2)
    runCurrent()
    // Ya se quitó el temporizador y empieza a bajar.
    assertFalse(t.estado.activo)
    advanceTimeBy(Apagado.PASOS_AL_BAJAR * Apagado.MS_POR_PASO + 10)
    runCurrent()
    assertEquals(1, falso.pausas)
    assertEquals(Apagado.PASOS_AL_BAJAR + 1, falso.volumenes.size)
    // Va bajando de a poco hasta 0, y al final vuelve al volumen de antes.
    assertEquals(0.8f * (1 - 1 / 20f), falso.volumenes.first(), 1e-4f)
    assertEquals(0f, falso.volumenes[Apagado.PASOS_AL_BAJAR - 1], 1e-4f)
    assertEquals(0.8f, falso.volumen, 1e-4f)
    assertEquals(listOf(true, false), avisos.map { it.activo })
  }

  @Test
  fun `quitarlo antes de tiempo no apaga nada`() = runTest {
    val (falso, t, avisos) = armar()
    t.programar(30)
    advanceTimeBy(10 * 60_000L)
    t.quitar()
    advanceTimeBy(60 * 60_000L)
    runCurrent()
    assertEquals(0, falso.pausas)
    assertTrue(falso.volumenes.isEmpty())
    assertEquals(listOf(true, false), avisos.map { it.activo })
  }

  @Test
  fun `al terminar la cancion pausa al final y luego se quita`() = runTest {
    val (falso, t, _) = armar()
    t.alTerminarLaCancion()
    assertTrue(t.estado.alTerminar)
    assertTrue(falso.pausarAlFinal)
    // Una canción saltada a mano no cuenta: solo cuando una termina sola.
    t.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
    assertTrue(t.estado.alTerminar)
    t.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM)
    assertFalse(t.estado.activo)
    assertFalse(falso.pausarAlFinal)
  }

  @Test
  fun `poner otro tiempo reemplaza el anterior`() = runTest {
    val (falso, t, _) = armar()
    t.alTerminarLaCancion()
    t.programar(15)
    assertFalse(falso.pausarAlFinal)
    assertFalse(t.estado.alTerminar)
    t.programar(45)
    advanceTimeBy(20 * 60_000L)
    runCurrent()
    assertEquals(0, falso.pausas)
  }
}
