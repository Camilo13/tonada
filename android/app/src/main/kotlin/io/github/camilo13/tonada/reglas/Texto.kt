package io.github.camilo13.tonada.reglas

import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.text.Collator
import java.text.Normalizer
import java.text.NumberFormat
import java.util.Locale

/**
 * Lo que la web hace con los textos (js/util.js y js/componentes.js), igualito: buscar sin
 * tildes, ordenar como en español, plurales, tiempos y el color de cada carátula.
 */

private val ESPANOL: Locale = Locale.forLanguageTag("es-CO")

private val MARCAS = Regex("[\u0300-\u036f]")

/** «canción», «CANCION» y «Canción » son lo mismo para buscar. */
fun normalizar(texto: String?): String =
  MARCAS.replace(Normalizer.normalize(texto.orEmpty(), Normalizer.Form.NFD), "").lowercase(Locale.ROOT).trim()

private val COLADOR: Collator = Collator.getInstance(Locale.forLanguageTag("es")).apply { strength = Collator.PRIMARY }

private val TROZOS = Regex("\\d+|\\D+")

/**
 * El orden del español, sin importar tildes ni mayúsculas, y con los números como números:
 * «Canción 2» va antes que «Canción 10». Es el Intl.Collator('es', { sensitivity: 'base',
 * numeric: true }) de la web.
 */
val ordenEspanol: Comparator<String> = Comparator { a, b -> compararEspanol(a, b) }

fun compararEspanol(a: String, b: String): Int {
  val x = TROZOS.findAll(a).map { it.value }.toList()
  val y = TROZOS.findAll(b).map { it.value }.toList()
  for (i in 0 until minOf(x.size, y.size)) {
    val p = x[i]
    val q = y[i]
    val cp = clase(p[0])
    val cq = clase(q[0])
    val r =
      when {
        cp != cq -> cp.compareTo(cq) // signos, después números, después letras
        cp == NUMERO -> compararNumeros(p, q)
        else -> COLADOR.compare(p, q)
      }
    if (r != 0) return r
  }
  return x.size.compareTo(y.size)
}

private const val SIGNO = 0
private const val NUMERO = 1
private const val LETRA = 2

private fun clase(c: Char): Int =
  when {
    c.isDigit() -> NUMERO
    c.isLetter() -> LETRA
    else -> SIGNO
  }

private fun compararNumeros(a: String, b: String): Int {
  val x = a.trimStart('0')
  val y = b.trimStart('0')
  return if (x.length != y.length) x.length.compareTo(y.length) else x.compareTo(y)
}

/** «1 canción», «1.234 canciones». */
fun plural(n: Int, uno: String, varios: String): String =
  "${NumberFormat.getIntegerInstance(ESPANOL).format(n)} ${if (n == 1) uno else varios}"

/** 3:07, o 1:02:03 si pasa de una hora. */
fun formatoTiempo(ms: Long): String {
  var s = (ms / 1000).coerceAtLeast(0)
  val horas = s / 3600
  s -= horas * 3600
  val min = s / 60
  val seg = s % 60
  return if (horas > 0) "%d:%02d:%02d".format(horas, min, seg) else "%d:%02d".format(min, seg)
}

/** «48 min», «2 h», «1 h 15 min». */
fun formatoDuracionLarga(ms: Long): String {
  val min = Math.round(ms.coerceAtLeast(0) / 60_000.0)
  if (min < 60) return "$min min"
  val horas = min / 60
  val resto = min % 60
  return if (resto > 0) "$horas h $resto min" else "$horas h"
}

/** «850 KB», «4,2 MB», «1,6 GB». */
fun formatoTamano(bytes: Long): String {
  if (bytes <= 0) return "0 MB"
  val f = NumberFormat.getNumberInstance(ESPANOL).apply { maximumFractionDigits = 1 }
  val kb = 1024.0
  return when {
    bytes < kb * kb -> "${f.format(bytes / kb)} KB"
    bytes < kb * kb * kb -> "${f.format(bytes / (kb * kb))} MB"
    else -> "${f.format(bytes / (kb * kb * kb))} GB"
  }
}

/** Un tono de color (0 a 359) que siempre es el mismo para el mismo texto, como en la web. */
fun tono(texto: String?): Int {
  var x = 7L
  texto.orEmpty().codePoints().forEach { cp -> x = (x * 31 + cp) and 0xFFFF_FFFFL }
  return (x % 360).toInt()
}

/** La letra del abecedario donde va un título: la Ñ aparte, los números y signos en «#». */
fun letraDe(texto: String?): String {
  val t = texto.orEmpty().trim()
  if (t.isEmpty()) return "#"
  val primera = String(Character.toChars(t.codePointAt(0)))
  if (primera == "ñ" || primera == "Ñ") return "Ñ"
  val base = Normalizer.normalize(primera, Normalizer.Form.NFD).first().uppercaseChar()
  return if (base in 'A'..'Z') base.toString() else "#"
}

private val MOJIBAKE = Regex("[ÃÂâ][\u0080-\u00bf€‚ƒ„…†‡ˆ‰Š‹ŒŽ‘’“”•–—˜™š›œžŸ]")
private val CP1252: Charset = Charset.forName("windows-1252")

/**
 * Arregla los nombres que llegaron dañados: etiquetas guardadas en UTF-8 que Android leyó como
 * si fueran de otra codificación («Tiempo Paâ€™ Matar» → «Tiempo Pa’ Matar»,
 * «CanciÃ³n» → «Canción»). Si el texto no tiene esa pinta, o no se puede arreglar del todo,
 * queda igual.
 */
fun repararTexto(texto: String): String {
  if (!MOJIBAKE.containsMatchIn(texto)) return texto
  val bytes = ByteArray(texto.length)
  for ((i, c) in texto.withIndex()) {
    bytes[i] =
      when {
        c.code < 0x100 -> c.code.toByte()
        else -> CP1252.newEncoder().runCatching { encode(CharBuffer.wrap(charArrayOf(c))).get() }.getOrNull() ?: return texto
      }
  }
  return try {
    StandardCharsets.UTF_8.newDecoder()
      .onMalformedInput(CodingErrorAction.REPORT)
      .onUnmappableCharacter(CodingErrorAction.REPORT)
      .decode(ByteBuffer.wrap(bytes))
      .toString()
  } catch (_: CharacterCodingException) {
    texto
  }
}

/** Lo que se adivina del nombre del archivo cuando no trae etiquetas. */
data class DesdeNombre(val titulo: String, val artista: String? = null)

private val EXTENSION = Regex("\\.[a-z0-9]{2,5}$", RegexOption.IGNORE_CASE)
private val ESPACIOS = Regex("\\s+")
private val NUMERO_INICIAL = Regex("^\\d{1,3}\\s*[-.)]\\s*")
private val ADORNOS =
  Regex("\\s*[(\\[][^)\\]]*(video|audio|letra|lyric|oficial|official|\\bhd\\b|\\bhq\\b)[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE)
private val GUION = Regex("\\s+[-–—]\\s+")

/**
 * «03 - Los Kjarkas – Llorando se fue (Video Oficial).mp3» → artista «Los Kjarkas», título
 * «Llorando se fue». Igual que desdeNombre en js/etiquetas.js.
 */
fun desdeNombre(nombre: String?): DesdeNombre {
  var base = EXTENSION.replace(nombre.orEmpty(), "")
  base = ESPACIOS.replace(base.replace('_', ' '), " ").trim()
  base = NUMERO_INICIAL.replaceFirst(base, "")
  base = ADORNOS.replace(base, "").trim()
  val partes = base.split(GUION)
  if (partes.size >= 2 && partes[0].isNotEmpty() && partes[1].isNotEmpty()) {
    return DesdeNombre(titulo = partes.drop(1).joinToString(" - ").trim(), artista = partes[0].trim())
  }
  return DesdeNombre(titulo = base)
}

/** Cuándo cuenta como escuchada: a los 30 s, o a la mitad si la canción es más corta. */
fun umbralDeEscucha(duracionMs: Long): Long =
  if (duracionMs <= 0) 30_000 else minOf(30_000, duracionMs / 2)
