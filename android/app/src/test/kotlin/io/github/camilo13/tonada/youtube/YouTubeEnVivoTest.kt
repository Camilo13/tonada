package io.github.camilo13.tonada.youtube

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Habla con YouTube de verdad, así que no corre siempre (ni en GitHub): solo con
 * TONADA_EN_VIVO=1. Sirve para saber, cuando YouTube cambia algo, si la librería sigue
 * funcionando sin tener que probar en el celular. Usa «Me at the zoo», el primer video de
 * YouTube: 19 segundos.
 */
class YouTubeEnVivoTest {
  @Test
  fun `lee un video y baja su audio`() {
    assumeTrue(System.getenv("TONADA_EN_VIVO") == "1")
    val lector = LectorDeYouTube()
    val video = lector.leer("jNQXAC9IVRw")
    println("Título: ${video.titulo} · canal: ${video.canal} · ${video.duracionMs} ms")
    println("Audio: opus=${video.audio.opus} ${video.audio.kbps} kbps, ${video.audio.bytes} bytes")
    assertTrue(video.titulo.isNotBlank())
    assertTrue(video.duracionMs in 15_000..25_000)
    val destino = File(System.getenv("TONADA_DESTINO") ?: File.createTempFile("zoo", ".webm").path)
    var ultimo = 0L
    lector.bajar(video.audio, destino, { true }) { hechos, _ -> ultimo = hechos }
    println("Bajados: $ultimo bytes en ${destino.path}")
    assertTrue(destino.length() > 50_000)
    video.audio.bytes?.let { assertTrue(destino.length() == it) }
    val imagen = lector.imagen(video)
    println("Imagen: ${imagen?.size} bytes")
    assertTrue(imagen != null && imagen.size > 1000)
  }
}
