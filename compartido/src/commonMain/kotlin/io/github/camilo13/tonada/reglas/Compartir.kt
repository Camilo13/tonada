package io.github.camilo13.tonada.reglas

import kotlin.math.roundToLong

/**
 * Lo que llega compartido desde WhatsApp, Archivos u otra app. Aquí van solo las decisiones
 * (qué es cada archivo, cómo se llama al guardarlo y qué se le dice a la persona); copiar los
 * bytes lo hace importar/Importador.kt.
 */

/** Cómo se guarda un audio en Música/Tonada: la extensión y el tipo que entiende Android. */
enum class Formato(val extension: String, val mime: String) {
  MP3("mp3", "audio/mpeg"),
  AAC("aac", "audio/aac"),
  OGG("ogg", "audio/ogg"),
  OPUS("opus", "audio/ogg"),
  FLAC("flac", "audio/flac"),
  WAV("wav", "audio/x-wav"),
  AMR("amr", "audio/amr"),
  M4A("m4a", "audio/mp4"),
}

/** Las cajas que pueden traer video: hay que mirar adentro antes de guardar. */
enum class Caja {
  /** MP4, M4A, 3GP y parecidos. */
  MP4,
  /** WebM y MKV. */
  MATROSKA,
}

/** Lo que dicen los primeros bytes de un archivo, sin creerle al nombre ni al tipo que trae. */
sealed interface Contenido {
  data class Audio(val formato: Formato) : Contenido

  data class EnCaja(val caja: Caja) : Contenido

  data object NoEsAudio : Contenido
}

/** Cuántos bytes del principio hacen falta para reconocer el archivo. */
const val BYTES_PARA_RECONOCER = 4096

/** Reconoce el archivo por sus primeros bytes, como hace Android, y no por cómo se llama. */
fun reconocer(b: ByteArray): Contenido {
  fun dice(texto: String, desde: Int = 0) =
    b.size >= desde + texto.length && texto.indices.all { b[desde + it] == texto[it].code.toByte() }
  // Un byte que falta cuenta como 0: así un archivo de 1 byte no pasa por MP3.
  fun byte(i: Int) = if (i < b.size) b[i].toInt() and 0xFF else 0
  return when {
    dice("ID3") -> Contenido.Audio(Formato.MP3)
    dice("fLaC") -> Contenido.Audio(Formato.FLAC)
    dice("RIFF") && dice("WAVE", 8) -> Contenido.Audio(Formato.WAV)
    dice("#!AMR") -> Contenido.Audio(Formato.AMR)
    dice("OggS") -> Contenido.Audio(if (contiene(b, "OpusHead")) Formato.OPUS else Formato.OGG)
    dice("ftyp", 4) -> Contenido.EnCaja(Caja.MP4)
    byte(0) == 0x1A && byte(1) == 0x45 && byte(2) == 0xDF && byte(3) == 0xA3 -> Contenido.EnCaja(Caja.MATROSKA)
    // AAC suelto (ADTS): 12 bits en 1 y la capa en 00.
    byte(0) == 0xFF && (byte(1) and 0xF6) == 0xF0 -> Contenido.Audio(Formato.AAC)
    // MP3 sin etiquetas: 11 bits en 1 y una capa que no sea 00.
    byte(0) == 0xFF && (byte(1) and 0xE0) == 0xE0 && (byte(1) and 0x06) != 0 -> Contenido.Audio(Formato.MP3)
    else -> Contenido.NoEsAudio
  }
}

private fun contiene(b: ByteArray, texto: String): Boolean {
  val buscado = texto.encodeToByteArray()
  return (0..b.size - buscado.size).any { i -> buscado.indices.all { b[i + it] == buscado[it] } }
}

private val EXTENSION = Regex("\\.[A-Za-z0-9]{1,5}$")
private val PROHIBIDOS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")
private val ESPACIOS = Regex("\\s+")

/**
 * El nombre con que se guarda: el que traía, sin carpetas, sin caracteres que Android no acepta
 * y con la extensión de lo que de verdad es («nota.mp4» que era solo sonido queda «nota.m4a»).
 */
fun nombreParaGuardar(original: String?, formato: Formato): String {
  val sinCarpetas = original.orEmpty().substringAfterLast('/').substringAfterLast('\\')
  var base = PROHIBIDOS.replace(EXTENSION.replace(sinCarpetas, ""), " ").replace(ESPACIOS, " ").trim().trimStart('.').trim()
  if (base.length > 100) base = base.take(100).let { if (it.last().isHighSurrogate()) it.dropLast(1) else it }.trim()
  return "${base.ifEmpty { "Audio compartido" }}.${formato.extension}"
}

/** Si ya hay un archivo con ese nombre: «Canción (1).mp3», «Canción (2).mp3»… */
fun nombreLibre(nombre: String, existe: (String) -> Boolean): String {
  if (!existe(nombre)) return nombre
  val punto = nombre.lastIndexOf('.')
  val base = if (punto > 0) nombre.substring(0, punto) else nombre
  val extension = if (punto > 0) nombre.substring(punto) else ""
  return (1..9999).asSequence().map { "$base ($it)$extension" }.firstOrNull { !existe(it) } ?: "$base (10000)$extension"
}

/**
 * Solo se aceptan direcciones content:// de otras apps. Nunca file:// (podría apuntar a lo
 * privado de Tonada) ni una dirección de Tonada misma, que copiaría sus archivos internos a la
 * carpeta pública de Música.
 */
fun direccionAceptable(esquema: String?, autoridad: String?, esDeTonada: (String) -> Boolean): Boolean =
  esquema == "content" && !autoridad.isNullOrBlank() && !esDeTonada(autoridad)

/** Lo que pasó con cada archivo que llegó. */
sealed interface Llegada {
  data class Nueva(val titulo: String) : Llegada

  data class YaEstaba(val titulo: String) : Llegada

  data object NoSeReproduce : Llegada

  data object NoEsAudio : Llegada

  data object SinEspacio : Llegada

  /** No se pudo leer (la otra app no lo dejó ver o se cortó). */
  data object NoLlego : Llegada
}

/** El aviso de abajo: qué dice, cuánto se queda y si lleva el botón «Escuchar». */
data class AvisoDeLlegada(val texto: String, val ms: Long, val escuchar: Boolean = false)

const val NO_LLEGO_NADA = "No llegó ningún audio. Vuelve a compartirlo y elige Tonada."
const val NO_HAY_ESPACIO = "No queda espacio en el celular. Borra algunas canciones o fotos y vuelve a intentar."
const val SIN_PERMISO_PARA_GUARDAR = "Para guardar lo que compartes, Tonada necesita permiso para guardar archivos."

/**
 * Si llegó uno solo se dice qué pasó con él,
 * con su nombre; si llegaron varios, un resumen. [aparato], como se le dice en cada app.
 */
fun avisoDeLlegada(llegadas: List<Llegada>, aparato: String = "celular"): AvisoDeLlegada {
  llegadas.singleOrNull()?.let { una ->
    return when (una) {
      is Llegada.Nueva -> AvisoDeLlegada("Agregada a tu música: «${una.titulo}»", 12_000, escuchar = true)
      is Llegada.YaEstaba -> AvisoDeLlegada("«${una.titulo}» ya estaba en tu música", 12_000, escuchar = true)
      Llegada.NoSeReproduce -> AvisoDeLlegada("Ese audio no se puede reproducir en este $aparato.", 12_000)
      Llegada.NoEsAudio -> AvisoDeLlegada("Eso que compartiste no es un audio.", 8_000)
      Llegada.SinEspacio -> AvisoDeLlegada(NO_HAY_ESPACIO.replace("celular", aparato), 8_000)
      Llegada.NoLlego -> AvisoDeLlegada(NO_LLEGO_NADA, 10_000)
    }
  }
  val nuevas = llegadas.count { it is Llegada.Nueva }
  val yaEstaban = llegadas.count { it is Llegada.YaEstaba }
  val noSuenan = llegadas.count { it == Llegada.NoSeReproduce }
  val noAudio = llegadas.count { it == Llegada.NoEsAudio }
  val sinEspacio = llegadas.count { it == Llegada.SinEspacio }
  val noLlegaron = llegadas.count { it == Llegada.NoLlego }
  if (noLlegaron == llegadas.size) return AvisoDeLlegada(NO_LLEGO_NADA, 10_000)
  val partes = buildList {
    if (nuevas > 0) add(plural(nuevas, "canción nueva", "canciones nuevas"))
    if (yaEstaban > 0) add(if (yaEstaban == 1) "1 ya la tenías" else "$yaEstaban ya las tenías")
    if (noSuenan > 0) add(if (noSuenan == 1) "1 no se puede reproducir" else "$noSuenan no se pueden reproducir")
    if (noAudio > 0) add(if (noAudio == 1) "1 no era audio" else "$noAudio no eran audio")
    if (sinEspacio > 0) add(if (sinEspacio == 1) "1 no cupo" else "$sinEspacio no cupieron")
    if (noLlegaron > 0) add(if (noLlegaron == 1) "1 no llegó" else "$noLlegaron no llegaron")
  }
  val texto = "Listo: ${partes.joinToString(" · ")}" + if (sinEspacio > 0) ". No queda espacio en el $aparato." else ""
  return AvisoDeLlegada(texto, if (sinEspacio > 0) 8_000 else 5_000)
}

/** Mientras se guarda: «Guardando el audio que compartiste…» o «Guardando audio compartido 2 de 5…». */
fun textoGuardando(cual: Int, cuantos: Int, abrir: Boolean): String =
  when {
    abrir -> "Abriendo el audio…"
    cuantos == 1 -> "Guardando el audio que compartiste…"
    else -> "Guardando audio compartido $cual de $cuantos…"
  }

/**
 * Cuánto dura cada trama de audio, en muestras, sacado de cuándo empieza cada una ([tiempos], en
 * microsegundos, como los da Android). La última dura lo que la anterior. Con AAC casi siempre son
 * 1024; así también sale bien si el archivo dice otra cosa.
 */
fun duracionesDeTramas(tiempos: List<Long>, frecuencia: Int): IntArray {
  if (tiempos.isEmpty()) return IntArray(0)
  fun muestras(us: Long) = (us * frecuencia / 1_000_000.0).roundToLong()
  val duraciones = IntArray(tiempos.size)
  for (i in 0 until tiempos.size - 1) duraciones[i] = (muestras(tiempos[i + 1]) - muestras(tiempos[i])).toInt().takeIf { it > 0 } ?: TRAMA_DE_AAC
  duraciones[tiempos.size - 1] = if (tiempos.size > 1) duraciones[tiempos.size - 2] else TRAMA_DE_AAC
  return duraciones
}

/** Las muestras de una trama de AAC. */
const val TRAMA_DE_AAC = 1024
