package io.github.camilo13.tonada.ui

import androidx.media3.common.Player
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CargandoTest {
  @Test
  fun `carga cuando le dieron play y esta trayendo el audio`() {
    assertTrue(cargandoDe(quiereSonar = true, estadoDelJugador = Player.STATE_BUFFERING))
  }

  @Test
  fun `no carga en pausa, sonando, sin cola o con error`() {
    // En pausa también trae audio, pero nadie está esperando: no da vueltas.
    assertFalse(cargandoDe(quiereSonar = false, estadoDelJugador = Player.STATE_BUFFERING))
    assertFalse(cargandoDe(quiereSonar = true, estadoDelJugador = Player.STATE_READY))
    // Tras «Se fue el internet» el reproductor queda IDLE con ▶ pedido: ahí avisa, no carga.
    assertFalse(cargandoDe(quiereSonar = true, estadoDelJugador = Player.STATE_IDLE))
    assertFalse(cargandoDe(quiereSonar = true, estadoDelJugador = Player.STATE_ENDED))
  }
}
