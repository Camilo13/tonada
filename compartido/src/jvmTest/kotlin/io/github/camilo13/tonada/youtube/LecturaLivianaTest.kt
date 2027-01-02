package io.github.camilo13.tonada.youtube

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Respuestas de visionOS hechas a mano, con la forma que tienen las de YouTube (sin pedirle nada). */
class LecturaLivianaTest {
  private val id = "_TrlDpMvn0Q"

  private fun respuesta(
    estado: String = """{"status": "OK"}""",
    videoId: String = id,
    extraDetalles: String = "",
    formatos: String = FORMATOS,
  ): JsonElement =
    Json.parseToJsonElement(
        """
        {
          "playabilityStatus": $estado,
          "videoDetails": {
            "videoId": "$videoId",
            "title": "Celos",
            "author": "Los Fantasmas del Caribe",
            "lengthSeconds": "245",
            $extraDetalles
            "thumbnail": {"thumbnails": [
              {"url": "https://i.ytimg.com/vi/$id/default.jpg", "width": 120, "height": 90},
              {"url": "https://i.ytimg.com/vi/$id/hqdefault.jpg", "width": 480, "height": 360},
              {"url": "http://inseguro/x.jpg", "width": 1280, "height": 720}
            ]}
          },
          "streamingData": {"adaptiveFormats": $formatos}
        }
        """
      )

  @Test
  fun `trae el nombre, el canal, la duracion, las imagenes y el mejor opus`() {
    val v = videoDeVisionOs(id, respuesta(), "CPN123")
    assertEquals("Celos", v.titulo)
    assertEquals("Los Fantasmas del Caribe", v.canal)
    assertEquals(245_000L, v.duracionMs)
    assertEquals(listOf("https://i.ytimg.com/vi/$id/hqdefault.jpg", "https://i.ytimg.com/vi/$id/default.jpg"), v.imagenes)
    assertTrue(v.audio.opus)
    assertEquals("https://rr1.googlevideo.com/videoplayback?itag=251&expire=1&cpn=CPN123", v.audio.url)
    assertEquals(4_000_000L, v.audio.bytes)
    assertEquals(135, v.audio.kbps)
  }

  @Test
  fun `sin opus va el AAC`() {
    val v = videoDeVisionOs(id, respuesta(formatos = "[${AAC}, ${VIDEO}]"), "C")
    assertTrue(!v.audio.opus)
    assertTrue(v.audio.url.contains("itag=140"))
  }

  @Test
  fun `para el iPhone va la lista en HLS`() {
    fun conLista(url: String) = Json.parseToJsonElement(respuesta().toString().replace("\"streamingData\":{", "\"streamingData\":{\"hlsManifestUrl\":\"$url\","))
    val v = videoEnHls(id, conLista("https://manifest.googlevideo.com/api/manifest/hls_variant/x"))
    assertEquals("Celos" to 245_000L, v.titulo to v.duracionMs)
    assertEquals(Pista("https://manifest.googlevideo.com/api/manifest/hls_variant/x", null, opus = false, kbps = 0), v.audio)
    // Sin ella, o sin https, no hay qué oír.
    for (r in listOf(respuesta(), conLista("http://manifest.googlevideo.com/x"))) assertEquals(Motivo.CAMBIO, assertThrows(NoSePudo::class.java) { videoEnHls(id, r) }.motivo)
  }

  @Test
  fun `el robot es el robot`() {
    // La primera es la que de verdad llega: se pregunta en español.
    for (razon in listOf("Accede para confirmar que no eres un bot", "Sign in to confirm you're not a bot")) {
      val r = respuesta(estado = """{"status": "LOGIN_REQUIRED", "reason": "$razon"}""")
      assertEquals(Motivo.ROBOT, assertThrows(NoSePudo::class.java) { videoDeVisionOs(id, r, "C") }.motivo)
      assertEquals(Motivo.ROBOT, assertThrows(NoSePudo::class.java) { videoEnHls(id, r) }.motivo)
    }
  }

  @Test
  fun `un video privado o con edad no se puede`() {
    val e = assertThrows(NoSePudo::class.java) { videoDeVisionOs(id, respuesta(estado = """{"status": "LOGIN_REQUIRED", "reason": "Este video es privado"}"""), "C") }
    assertEquals(Motivo.NO_SE_PUEDE, e.motivo)
    val f = assertThrows(NoSePudo::class.java) { videoDeVisionOs(id, respuesta(estado = """{"status": "UNPLAYABLE", "reason": "Video unavailable"}"""), "C") }
    assertEquals(Motivo.NO_SE_PUEDE, f.motivo)
  }

  @Test
  fun `un en vivo no se puede`() {
    val e = assertThrows(NoSePudo::class.java) { videoDeVisionOs(id, respuesta(extraDetalles = """"isLive": true,"""), "C") }
    assertEquals(Motivo.NO_SE_PUEDE, e.motivo)
  }

  @Test
  fun `si responde con otro video o sin direcciones va la lectura completa`() {
    assertEquals(Motivo.CAMBIO, assertThrows(NoSePudo::class.java) { videoDeVisionOs(id, respuesta(videoId = "otroVideo00"), "C") }.motivo)
    val cifrada = """[{"itag": 251, "mimeType": "audio/webm; codecs=\"opus\"", "signatureCipher": "s=abc&url=x"}]"""
    assertEquals(Motivo.CAMBIO, assertThrows(NoSePudo::class.java) { videoDeVisionOs(id, respuesta(formatos = cifrada), "C") }.motivo)
    val conN = """[{"itag": 251, "url": "https://rr1.googlevideo.com/videoplayback?itag=251&n=abc", "mimeType": "audio/webm; codecs=\"opus\""}]"""
    assertEquals(Motivo.CAMBIO, assertThrows(NoSePudo::class.java) { videoDeVisionOs(id, respuesta(formatos = conN), "C") }.motivo)
    assertEquals(Motivo.CAMBIO, assertThrows(NoSePudo::class.java) { videoDeVisionOs(id, respuesta(formatos = "[$VIDEO]"), "C") }.motivo)
  }

  @Test
  fun `el original antes que un doblaje y sin el de volumen comprimido`() {
    val doblado = FormatoDeAudio("https://d", "audio/webm; codecs=\"opus\"", 160, null, original = false, drc = false)
    val original = FormatoDeAudio("https://o", "audio/webm; codecs=\"opus\"", 130, null, original = true, drc = false)
    val drc = FormatoDeAudio("https://c", "audio/webm; codecs=\"opus\"", 140, null, original = true, drc = true)
    assertEquals(original, elegirFormato(listOf(doblado, drc, original)))
    // Si solo hay con volumen comprimido, sirve igual.
    assertEquals(drc, elegirFormato(listOf(doblado, drc)))
  }

  private companion object {
    const val OPUS =
      """{"itag": 251, "url": "https://rr1.googlevideo.com/videoplayback?itag=251&expire=1", "mimeType": "audio/webm; codecs=\"opus\"", "bitrate": 150000, "averageBitrate": 135000, "contentLength": "4000000"}"""
    const val OPUS_BAJO =
      """{"itag": 250, "url": "https://rr1.googlevideo.com/videoplayback?itag=250", "mimeType": "audio/webm; codecs=\"opus\"", "bitrate": 70000, "averageBitrate": 64000, "contentLength": "2000000"}"""
    const val AAC =
      """{"itag": 140, "url": "https://rr1.googlevideo.com/videoplayback?itag=140", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "bitrate": 130000, "averageBitrate": 128000, "contentLength": "3900000"}"""
    const val VIDEO =
      """{"itag": 248, "url": "https://rr1.googlevideo.com/videoplayback?itag=248", "mimeType": "video/webm; codecs=\"vp9\"", "bitrate": 2000000}"""
    const val FORMATOS = "[$VIDEO, $OPUS_BAJO, $AAC, $OPUS]"
  }
}
