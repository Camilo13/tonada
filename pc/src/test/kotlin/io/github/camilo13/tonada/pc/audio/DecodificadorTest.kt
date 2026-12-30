package io.github.camilo13.tonada.pc.audio

import io.github.camilo13.tonada.pc.FORMATOS
import io.github.camilo13.tonada.pc.sonido
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import kotlin.io.path.deleteExisting
import kotlin.io.path.writeText
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DecodificadorTest {
  private fun todo(d: Decodificador) = ByteArrayOutputStream().also { s -> while (true) s.write(d.leer() ?: break) }.toByteArray()

  private fun ms(bytes: Int) = bytes * 1000L / (FRECUENCIA * BYTES_POR_MUESTRA)

  /** Cuántas veces por segundo sube el canal izquierdo pasando por cero: el tono que se oye. */
  private fun tono(sonido: ByteArray): Double {
    val izquierdo = (0 until sonido.size - 3 step BYTES_POR_MUESTRA).map { (sonido[it].toInt() and 0xFF) or (sonido[it + 1].toInt() shl 8) }
    return izquierdo.zipWithNext().count { (a, b) -> a < 0 && b >= 0 } * 1000.0 / ms(sonido.size)
  }

  @Test
  fun `todos los formatos suenan completos y en su tono`() {
    for (f in FORMATOS) {
      Decodificador(sonido(f)).use { d ->
        val s = todo(d)
        assertTrue(abs(ms(s.size) - 2_000) < 120, "$f duró ${ms(s.size)} ms")
        assertTrue(abs(tono(s) - 440) < 12, "$f sonó a ${tono(s)} Hz")
        assertTrue(abs(d.posicionMs - 2_000) < 120, "$f terminó en ${d.posicionMs}")
        assertTrue(abs(d.duracionMs - 2_000) < 120, "$f dice durar ${d.duracionMs}")
      }
    }
  }

  @Test
  fun `adelantar cae donde se pidio, y se puede volver despues del final`() {
    for (f in FORMATOS) {
      Decodificador(sonido(f)).use { d ->
        d.irA(1_500)
        assertTrue(abs(ms(todo(d).size) - 500) < 120, "$f no cayó en 1,5 s")
        d.irA(0)
        assertTrue(abs(ms(todo(d).size) - 2_000) < 120, "$f no volvió al principio")
      }
    }
  }

  @Test
  fun `las etiquetas salen iguales de todos los formatos`() {
    for (f in FORMATOS - "wav") {
      val e = assertNotNull(leerEtiquetas(sonido(f)), f)
      assertEquals(listOf("Canción", "Ñandú", "Prueba", "3"), listOf(e.titulo, e.artista, e.album, "${e.pista}"), f)
    }
    assertNull(assertNotNull(leerEtiquetas(sonido("wav"))).titulo)
  }

  @Test
  fun `la caratula de adentro del archivo`() {
    for (f in listOf("mp3", "m4a", "opus")) {
      val c = assertNotNull(leerCaratula(sonido(f)), f)
      assertContentEquals(byteArrayOf(0xFF.toByte(), 0xD8.toByte()), c.copyOf(2), "$f no trajo un JPEG")
    }
    assertNull(leerCaratula(sonido("flac")))
  }

  @Test
  fun `un archivo que no es audio se rechaza sin cerrarse la app`() {
    val malo = Files.createTempFile("tonada", ".mp3").apply { writeText("esto no es música") }
    try {
      assertFailsWith<NoEsAudio> { Decodificador(malo) }
      assertNull(leerEtiquetas(malo))
      assertNull(leerCaratula(malo))
      assertNull(leerEtiquetas(malo.resolveSibling("no-existe.mp3")))
    } finally {
      malo.deleteExisting()
    }
  }

  @Test
  fun `el volumen baja el sonido y no lo rompe`() {
    fun muestra(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte())
    val s = muestra(20_000) + muestra(-20_000)
    aplicarVolumen(s, 0.5f)
    assertContentEquals(muestra(5_000) + muestra(-5_000), s)
    aplicarVolumen(s, 0f)
    assertContentEquals(ByteArray(4), s)
  }
}
