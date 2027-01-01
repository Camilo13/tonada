package io.github.camilo13.tonada.reglas

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime

private val MESES =
  listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")

/** La hora de ahora, en milisegundos. */
fun ahoraMs(): Long = Clock.System.now().toEpochMilliseconds()

/** La zona horaria del aparato. */
internal fun zonaDeAqui(): TimeZone = TimeZoneContext.System.currentTimeZone()

internal fun enElCalendario(ms: Long, zona: TimeZone): LocalDateTime = Instant.fromEpochMilliseconds(ms).toLocalDateTime(zona)

private fun diaYMes(t: LocalDateTime) = "${t.day} de ${MESES[t.month.ordinal]}"

private fun diaMesYAno(t: LocalDateTime) = "${diaYMes(t)} de ${t.year}"

/** «5:32 p. m.». A mano: no todos los aparatos traen cómo se dice la hora en español. */
fun horaDe(ms: Long, zona: TimeZone = zonaDeAqui()): String {
  val t = enElCalendario(ms, zona)
  return "${(t.hour + 11) % 12 + 1}:${t.minute.toString().padStart(2, '0')} ${if (t.hour < 12) "a. m." else "p. m."}"
}

/**
 * De qué app o carpeta viene, como lo diría una persona: «en Snaptube», «en WhatsApp»,
 * «en Tonada» (lo que se guardó aquí). Si no es una conocida, el nombre de la carpeta.
 */
fun dondeEsta(carpeta: String): String {
  val c = carpeta.trim('/').lowercase()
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
  when (val e = nombreArchivo.substringAfterLast('.', "").lowercase()) {
    "" -> "Audio"
    "opus" -> "Opus"
    "ogg", "oga" -> "Ogg Vorbis"
    "m4a", "mp4", "aac" -> "AAC (${e.uppercase()})"
    else -> e.uppercase()
  }

/** «15 de noviembre», o con el año si no es el de [ahora]. */
fun fechaCorta(ms: Long, ahora: Long = ahoraMs(), zona: TimeZone = zonaDeAqui()): String {
  val dia = enElCalendario(ms, zona)
  return if (dia.year == enElCalendario(ahora, zona).year) diaYMes(dia) else diaMesYAno(dia)
}

/** «15 de noviembre de 2026, 4:57 p. m.»: para los detalles, donde importa cuál llegó primero. */
fun fechaYHora(ms: Long, zona: TimeZone = zonaDeAqui()): String {
  val dia = enElCalendario(ms, zona)
  val hora = if (dia.hour % 12 == 0) 12 else dia.hour % 12
  // «p. m.» no se parte al final de un renglón.
  val mitad = if (dia.hour < 12) "a.\u00a0m." else "p.\u00a0m."
  return "${diaMesYAno(dia)}, $hora:${dia.minute.toString().padStart(2, '0')} $mitad"
}

/** «12 veces · la última el 20 de diciembre», o que todavía no ha sonado. */
fun textoEscuchas(veces: Int, ultimaVez: Long, ahora: Long = ahoraMs(), zona: TimeZone = zonaDeAqui()): String =
  if (veces <= 0 || ultimaVez <= 0) {
    "Todavía no la has escuchado"
  } else {
    "${plural(veces, "vez", "veces")} · la última el ${fechaCorta(ultimaVez, ahora, zona)}"
  }

/** El título de la tarjeta antes de bajar una que ya está. */
fun textoYaLaTienes(titulo: String): String = "Ya tienes «$titulo»"

/** Lo de abajo: de quién es, dónde está y desde cuándo, para decidir si bajarla igual. */
fun detalleYaLaTienes(artista: String, carpeta: String, nombreArchivo: String, agregada: Long, ahora: Long = ahoraMs(), zona: TimeZone = zonaDeAqui()): String =
  "$artista · ${dondeEsta(carpeta)} · ${nombreDeFormato(nombreArchivo)} · desde el ${fechaCorta(agregada, ahora, zona)}"
