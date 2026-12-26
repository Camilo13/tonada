package io.github.camilo13.tonada.reglas

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ESPANOL: Locale = Locale.forLanguageTag("es-CO")
private val DIA_Y_MES = DateTimeFormatter.ofPattern("d 'de' MMMM", ESPANOL)
private val DIA_MES_Y_ANO = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", ESPANOL)
private val HORA = DateTimeFormatter.ofPattern("h:mm a", ESPANOL)

/**
 * De qué app o carpeta viene, como lo diría una persona: «en Snaptube», «en WhatsApp»,
 * «en Tonada» (lo que se guardó aquí). Si no es una conocida, el nombre de la carpeta.
 */
fun dondeEsta(carpeta: String): String {
  val c = carpeta.trim('/').lowercase(Locale.ROOT)
  return when {
    "snaptube" in c -> "en Snaptube"
    "whatsapp" in c -> "en WhatsApp"
    "telegram" in c -> "en Telegram"
    "bluetooth" in c -> "en Bluetooth"
    c == "music/tonada" -> "en Tonada"
    c == "download" || c.startsWith("download/") -> "en Descargas"
    c.isEmpty() -> "en la memoria"
    else -> "en ${carpeta.trim('/').substringAfterLast('/')}"
  }
}

/** El formato por la extensión del archivo: «MP3», «Opus», «M4A». */
fun nombreDeFormato(nombreArchivo: String): String =
  when (val e = nombreArchivo.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
    "" -> "Audio"
    "opus" -> "Opus"
    "ogg", "oga" -> "Ogg Vorbis"
    "m4a", "mp4", "aac" -> "AAC (${e.uppercase(Locale.ROOT)})"
    else -> e.uppercase(Locale.ROOT)
  }

/** «15 de noviembre», o con el año si no es el de [ahora]. */
fun fechaCorta(ms: Long, ahora: Long = System.currentTimeMillis(), zona: ZoneId = ZoneId.systemDefault()): String {
  val dia = Instant.ofEpochMilli(ms).atZone(zona)
  val hoy = Instant.ofEpochMilli(ahora).atZone(zona)
  return (if (dia.year == hoy.year) DIA_Y_MES else DIA_MES_Y_ANO).format(dia)
}

/** «15 de noviembre de 2026, 4:57 p. m.»: para los detalles, donde importa cuál llegó primero. */
fun fechaYHora(ms: Long, zona: ZoneId = ZoneId.systemDefault()): String {
  val dia = Instant.ofEpochMilli(ms).atZone(zona)
  return "${DIA_MES_Y_ANO.format(dia)}, ${HORA.format(dia)}"
}

/** «12 veces · la última el 20 de diciembre», o que todavía no ha sonado. */
fun textoEscuchas(veces: Int, ultimaVez: Long, ahora: Long = System.currentTimeMillis(), zona: ZoneId = ZoneId.systemDefault()): String =
  if (veces <= 0 || ultimaVez <= 0) {
    "Todavía no la has escuchado"
  } else {
    "${plural(veces, "vez", "veces")} · la última el ${fechaCorta(ultimaVez, ahora, zona)}"
  }

/** El título de la tarjeta antes de bajar una que ya está. */
fun textoYaLaTienes(titulo: String): String = "Ya tienes «$titulo»"

/** Lo de abajo: de quién es, dónde está y desde cuándo, para decidir si bajarla igual. */
fun detalleYaLaTienes(artista: String, carpeta: String, nombreArchivo: String, agregada: Long, ahora: Long = System.currentTimeMillis(), zona: ZoneId = ZoneId.systemDefault()): String =
  "$artista · ${dondeEsta(carpeta)} · ${nombreDeFormato(nombreArchivo)} · desde el ${fechaCorta(agregada, ahora, zona)}"
