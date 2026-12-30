package io.github.camilo13.tonada.reglas

import kotlin.math.round
import kotlin.math.roundToLong

/**
 * Lo que se hace con los textos: buscar sin
 * tildes, ordenar como en español, plurales, tiempos y el color de cada carátula.
 */

private val MARCAS = Regex("[\u0300-\u036f]")

/** El texto sin tildes, diéresis ni virgulillas: «Ñandú» → «Nandu». */
internal fun sinTildes(texto: String): String = MARCAS.replace(descomponer(texto), "")

/** «canción», «CANCION» y «Canción » son lo mismo para buscar. */
fun normalizar(texto: String?): String = sinTildes(texto.orEmpty()).lowercase().trim()

private val TROZOS = Regex("\\d+|\\D+")

/**
 * El orden del español, sin importar tildes ni mayúsculas, y con los números como números:
 * «Canción 2» va antes que «Canción 10».
 */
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
        else -> compararLetras(p, q)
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

/** Un número entero como se escribe en Colombia, con punto en los miles: «12.345». */
private fun conMiles(n: Long): String {
  val cifras = n.toString().removePrefix("-")
  return (if (n < 0) "-" else "") + cifras.reversed().chunked(3).joinToString(".").reversed()
}

/** Con una cifra después de la coma, si hace falta: «4,2», «850». */
private fun conUnDecimal(x: Double): String {
  val decimas = round(x * 10).toLong()
  return conMiles(decimas / 10) + if (decimas % 10 == 0L) "" else ",${decimas % 10}"
}

/** «1 canción», «1.234 canciones». */
fun plural(n: Int, uno: String, varios: String): String = "${conMiles(n.toLong())} ${if (n == 1) uno else varios}"

/** 3:07, o 1:02:03 si pasa de una hora. */
fun formatoTiempo(ms: Long): String {
  val s = (ms / 1000).coerceAtLeast(0)
  fun dos(n: Long) = n.toString().padStart(2, '0')
  return if (s >= 3600) "${s / 3600}:${dos(s % 3600 / 60)}:${dos(s % 60)}" else "${s / 60}:${dos(s % 60)}"
}

/** «48 min», «2 h», «1 h 15 min». */
fun formatoDuracionLarga(ms: Long): String {
  val min = (ms.coerceAtLeast(0) / 60_000.0).roundToLong()
  if (min < 60) return "$min min"
  val horas = min / 60
  val resto = min % 60
  return if (resto > 0) "$horas h $resto min" else "$horas h"
}

/** «850 KB», «4,2 MB», «1,6 GB». */
fun formatoTamano(bytes: Long): String {
  if (bytes <= 0) return "0 MB"
  val kb = 1024.0
  return when {
    bytes < kb * kb -> "${conUnDecimal(bytes / kb)} KB"
    bytes < kb * kb * kb -> "${conUnDecimal(bytes / (kb * kb))} MB"
    else -> "${conUnDecimal(bytes / (kb * kb * kb))} GB"
  }
}

/** Los signos de un texto, enteros: un emoji ocupa dos letras y aquí cuenta como uno. */
private fun signosDe(texto: String): List<Int> = buildList {
  var i = 0
  while (i < texto.length) {
    val c = texto[i++]
    val sigue = texto.getOrNull(i)
    if (c.isHighSurrogate() && sigue != null && sigue.isLowSurrogate()) {
      add(0x10000 + ((c.code - 0xD800) shl 10) + (sigue.code - 0xDC00))
      i++
    } else {
      add(c.code)
    }
  }
}

/** Un tono de color (0 a 359) que siempre es el mismo para el mismo texto. */
fun tono(texto: String?): Int {
  var x = 7L
  signosDe(texto.orEmpty()).forEach { cp -> x = (x * 31 + cp) and 0xFFFF_FFFFL }
  return (x % 360).toInt()
}

/** La letra del abecedario donde va un título: la Ñ aparte, los números y signos en «#». */
fun letraDe(texto: String?): String {
  val t = texto.orEmpty().trim()
  if (t.isEmpty()) return "#"
  if (t[0] == 'ñ' || t[0] == 'Ñ') return "Ñ"
  // La mitad de un emoji no se separa de nada: se queda en «#».
  val base = if (t[0].isSurrogate()) '#' else descomponer(t[0].toString()).first().uppercaseChar()
  return if (base in 'A'..'Z') base.toString() else "#"
}

private val MOJIBAKE = Regex("[ÃÂâ][\u0080-\u00bf€‚ƒ„…†‡ˆ‰Š‹ŒŽ‘’“”•–—˜™š›œžŸ]")

/** Las letras de los bytes 0x80 a 0x9F en windows-1252; donde no hay ninguna, un cero. */
private const val CP1252 = "€\u0000‚ƒ„…†‡ˆ‰Š‹Œ\u0000Ž\u0000\u0000‘’“”•–—˜™š›œ\u0000žŸ"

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
        c in CP1252 -> (0x80 + CP1252.indexOf(c)).toByte()
        else -> return texto
      }
  }
  return runCatching { bytes.decodeToString(throwOnInvalidSequence = true) }.getOrDefault(texto)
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
 * «Llorando se fue».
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
