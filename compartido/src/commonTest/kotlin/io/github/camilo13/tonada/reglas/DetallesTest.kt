package io.github.camilo13.tonada.reglas

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset
import kotlinx.datetime.asTimeZone
import kotlinx.datetime.toInstant
import kotlin.test.assertEquals
import kotlin.test.Test

class DetallesTest {
  /** Colombia: cinco horas menos, todo el año. */
  private val alla = UtcOffset(hours = -5)
  private val bogota = alla.asTimeZone()

  private fun ms(ano: Int, mes: Int, dia: Int, hora: Int = 12, minuto: Int = 0) =
    LocalDateTime(ano, mes, dia, hora, minuto).toInstant(alla).toEpochMilliseconds()

  @Test
  fun `dice de que app viene`() {
    assertEquals("en Snaptube", dondeEsta("snaptube/download/SnapTube Audio/"))
    assertEquals("en WhatsApp", dondeEsta("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Audio/"))
    assertEquals("en Tonada", dondeEsta("Music/Tonada/"))
    assertEquals("en Descargas", dondeEsta("Download/"))
    assertEquals("en Mixes", dondeEsta("Music/Mixes/"))
  }

  @Test
  fun `el formato sale de la extension`() {
    assertEquals("MP3", nombreDeFormato("La-33 - Soledad (Audio Oficial)(MP3_160K).mp3"))
    assertEquals("Opus", nombreDeFormato("La-33 - Soledad.opus"))
    assertEquals("AAC (M4A)", nombreDeFormato("Mix.m4a"))
    assertEquals("Audio", nombreDeFormato("sin-extension"))
  }

  @Test
  fun `las fechas en espanol con el ano solo si es otro`() {
    val hoy = ms(2026, 12, 26)
    assertEquals("15 de noviembre", fechaCorta(ms(2026, 11, 15), hoy, bogota))
    assertEquals("3 de marzo de 2025", fechaCorta(ms(2025, 3, 3), hoy, bogota))
    assertEquals("26 de diciembre de 2026, 4:57 p.\u00a0m.", fechaYHora(ms(2026, 12, 26, 16, 57), bogota))
    assertEquals("26 de diciembre de 2026, 12:05 a.\u00a0m.", fechaYHora(ms(2026, 12, 26, 0, 5), bogota))
    assertEquals("26 de diciembre de 2026, 12:00 p.\u00a0m.", fechaYHora(ms(2026, 12, 26, 12), bogota))
  }

  @Test
  fun `cuantas veces sono`() {
    val hoy = ms(2026, 12, 26)
    assertEquals("Todavía no la has escuchado", textoEscuchas(0, 0, hoy, bogota))
    assertEquals("12 veces · la última el 20 de diciembre", textoEscuchas(12, ms(2026, 12, 20), hoy, bogota))
    assertEquals("1 vez · la última el 20 de diciembre", textoEscuchas(1, ms(2026, 12, 20), hoy, bogota))
  }

  @Test
  fun `la tarjeta de ya la tienes`() {
    val hoy = ms(2026, 12, 26)
    assertEquals("Ya tienes «Soledad»", textoYaLaTienes("Soledad"))
    assertEquals(
      "La-33 · en Snaptube · MP3 · desde el 15 de noviembre",
      detalleYaLaTienes("La-33", "snaptube/download/SnapTube Audio/", "Soledad.mp3", ms(2026, 11, 15), hoy, bogota),
    )
  }
}
