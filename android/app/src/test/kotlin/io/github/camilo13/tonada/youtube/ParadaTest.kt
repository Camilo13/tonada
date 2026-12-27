package io.github.camilo13.tonada.youtube

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Test

class ParadaTest {
  @Test
  fun `sin internet una en linea se queda donde iba`() {
    assertEquals(Parada.SIN_INTERNET, paradaDe(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, enLinea = true))
    assertEquals(Parada.SIN_INTERNET, paradaDe(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT, enLinea = true))
  }

  @Test
  fun `con datos y solo para Wi-Fi tambien se queda`() {
    assertEquals(Parada.SOLO_CON_WIFI, paradaDe(FuenteDeYouTube.ERROR_SOLO_CON_WIFI, enLinea = true))
  }

  @Test
  fun `si YouTube pide comprobar se queda y avisa`() {
    assertEquals(Parada.YOUTUBE_PIDE_COMPROBAR, paradaDe(FuenteDeYouTube.ERROR_YOUTUBE_PIDE_COMPROBAR, enLinea = true))
  }

  @Test
  fun `con red pero sin que llegue nada se queda y dice que esta lenta`() {
    assertEquals(Parada.LENTA, paradaDe(FuenteDeYouTube.ERROR_CONEXION_LENTA, enLinea = true))
  }

  @Test
  fun `si YouTube responde con un error no es que se fue el internet`() {
    // Un 404, 429 o 5xx: internet hay. Se reintenta y, si sigue, pasa a la siguiente.
    assertEquals(Parada.FALLA, paradaDe(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, enLinea = true))
  }

  @Test
  fun `lo que no sale pasa a la siguiente`() {
    // YouTube no da el audio (AudioQueNoSale llega como archivo que no está).
    assertEquals(Parada.FALLA, paradaDe(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND, enLinea = true))
    assertEquals(Parada.FALLA, paradaDe(PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED, enLinea = true))
    // Las del celular no usan internet: un error ahí es de la canción.
    assertEquals(Parada.FALLA, paradaDe(PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED, enLinea = false))
    assertEquals(Parada.FALLA, paradaDe(PlaybackException.ERROR_CODE_DECODING_FAILED, enLinea = false))
  }
}
