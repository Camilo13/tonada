package io.github.camilo13.tonada.reglas

import io.github.camilo13.tonada.youtube.EnInternet

/*
 * Escuchar en línea: una canción de «En internet» entra a la cola sin guardarla. En la cola va con
 * un id propio («yt:» y el del video) y una dirección propia (tonada-yt://ID); al sonar, Tonada
 * le pide a YouTube la dirección del audio. Sin Android, para probarlo en el computador.
 */

/** Los ids de tu música son otros (nunca empiezan así): con esto se sabe que la canción es en línea. */
const val PREFIJO_EN_LINEA = "yt:"

/** La dirección que lleva en la cola. Solo la entiende el reproductor de Tonada. */
const val ESQUEMA_EN_LINEA = "tonada-yt"

private val ID_DE_VIDEO = Regex("[A-Za-z0-9_-]{11}")

fun idEnLinea(video: String): String = PREFIJO_EN_LINEA + video

/** El video de un id de la cola, o null si es una canción de tu música (o algo raro). */
fun videoEnLinea(id: String?): String? =
  id?.takeIf { it.startsWith(PREFIJO_EN_LINEA) }?.removePrefix(PREFIJO_EN_LINEA)?.takeIf { ID_DE_VIDEO.matches(it) }

fun esEnLinea(id: String?): Boolean = videoEnLinea(id) != null

fun direccionEnLinea(video: String): String = "$ESQUEMA_EN_LINEA://$video"

/** El video de tonada-yt://ID. Cualquier otra dirección da null: el reproductor no la abre. */
fun videoDeDireccion(direccion: String): String? {
  val inicio = "$ESQUEMA_EN_LINEA://"
  if (!direccion.startsWith(inicio)) return null
  return direccion.removePrefix(inicio).trimEnd('/').takeIf { ID_DE_VIDEO.matches(it) }
}

/** YouTube da la dirección del audio por unas 6 horas; se deja de usar un poco antes. */
private const val MARGEN_MS = 10 * 60 * 1000L
private const val COMO_MUCHO_MS = 6 * 60 * 60 * 1000L

/** Si la dirección no dice cuándo vence, se usa 4 horas, menos de lo que suele durar. */
private const val SIN_FECHA_MS = 4 * 60 * 60 * 1000L

private val VENCE = Regex("[?&/]expire[=/](\\d{9,11})([&/]|$)")

/** Hasta cuándo sirve la dirección del audio, según su «expire=», o «/expire/» en las del iPhone (en segundos). */
fun venceDireccion(url: String, ahoraMs: Long): Long {
  val vence = VENCE.find(url)?.groupValues?.get(1)?.toLongOrNull()?.times(1000) ?: return ahoraMs + SIN_FECHA_MS
  return (vence - MARGEN_MS).coerceIn(ahoraMs, ahoraMs + COMO_MUCHO_MS)
}

/** El último byte (incluido) del pedazo que empieza en [desde]: [trozo] bytes, o hasta [fin] si llega antes. */
fun hastaDelPedazo(desde: Long, fin: Long?, trozo: Long): Long {
  val hasta = desde + trozo - 1
  return if (fin != null) minOf(hasta, fin - 1) else hasta
}

/**
 * Lo que manda la pantalla para una canción en línea, ya revisado: el reproductor no le cree los
 * textos largos ni las imágenes que no sean de YouTube.
 */
fun enLineaRevisada(video: String, titulo: CharSequence?, artista: CharSequence?, duracionMs: Long?, imagen: String?): EnInternet? {
  if (!ID_DE_VIDEO.matches(video)) return null
  val nombre = titulo?.toString()?.trim()?.recortado(MAXIMO_TEXTO)?.takeIf { it.isNotEmpty() } ?: return null
  return EnInternet(
    id = video,
    titulo = nombre,
    artista = artista?.toString()?.trim()?.recortado(MAXIMO_TEXTO)?.takeIf { it.isNotEmpty() },
    duracionMs = (duracionMs ?: 0L).coerceIn(0L, COMO_MUCHO_MS),
    imagen = imagen?.takeIf { it.length <= MAXIMO_DIRECCION && esImagenDeInternet(it) },
  )
}

/** Como take(n), sin partir un emoji (o cualquier letra de dos mitades) por la mitad. */
private fun String.recortado(n: Int): String {
  val t = take(n)
  return if (t.length == n && t.last().isHighSurrogate()) t.dropLast(1) else t
}

/** Las direcciones de las carátulas de YouTube son mucho más cortas. */
private const val MAXIMO_DIRECCION = 2_000

private const val MAXIMO_TEXTO = 200

private val SEPARADORES = Regex("[\\t\\r\\n]+")

/** Las canciones en línea de la cola, para seguir donde iba: una por línea, los datos con tabs. */
fun enLineaComoTexto(canciones: List<EnInternet>): String =
  canciones.joinToString("\n") { c ->
    listOf(c.id, c.titulo, c.artista.orEmpty(), c.duracionMs.toString(), c.imagen.orEmpty()).joinToString("\t") { SEPARADORES.replace(it, " ") }
  }

/** Lo que [enLineaComoTexto] guardó. Lo que no tenga la forma de siempre se descarta. */
fun enLineaDeTexto(texto: String?): List<EnInternet> =
  texto.orEmpty().lines().mapNotNull { linea ->
    val partes = linea.split('\t')
    if (partes.size != 5) return@mapNotNull null
    enLineaRevisada(partes[0], partes[1], partes[2], partes[3].toLongOrNull(), partes[4].ifEmpty { null })
  }.distinctBy { it.id }

/*
 * Con datos móviles. Escuchar en línea gasta alrededor de 1 MB por minuto (el audio va a unos
 * 160 kbps); en Ajustes → Internet se puede dejar solo para Wi-Fi. La primera vez con datos se
 * avisa cuánto gasta.
 */

// Con espacios que no se cortan: «1 MB» no se parte entre dos renglones.
const val GASTO_EN_LINEA = "Escuchar en línea gasta alrededor de 1\u00A0MB por minuto: una canción son unos 4\u00A0MB."
const val TEXTO_SOLO_CON_WIFI = "Estás con datos móviles, y escuchar en línea está solo para Wi-Fi."
const val TEXTO_SE_FUE_EL_INTERNET = "Se fue el internet y la canción en línea se detuvo."
const val TEXTO_CONEXION_LENTA = "La conexión está muy lenta y la canción en línea se detuvo."

/** En Ajustes → Internet: cuánto ocupa lo que ya sonó en línea ([ocupa] ya con formato, o null si no hay nada). */
fun textoLoQueSono(ocupa: String?): String =
  if (ocupa == null) "Nada por ahora. Lo que escuchas en línea se guarda un tiempo, hasta 150\u00A0MB, para que repetirlo no gaste internet."
  else "Ocupa $ocupa. Repetirlo no gasta internet, y ⬇ lo guarda al momento. Pasados 150\u00A0MB se borra solo lo más viejo."

/** Lo que pasa al tocar una canción de «En internet» para escucharla. */
enum class AlEscuchar {
  ESCUCHAR,
  /** La primera vez con datos móviles: antes se dice cuánto gasta. */
  AVISAR_GASTO,
  /** Con datos móviles y el ajuste apagado: en línea no suena. */
  SOLO_CON_WIFI,
}

fun alEscucharEnLinea(conDatos: Boolean, permitidoConDatos: Boolean, yaAvisado: Boolean): AlEscuchar =
  when {
    !conDatos -> AlEscuchar.ESCUCHAR
    !permitidoConDatos -> AlEscuchar.SOLO_CON_WIFI
    !yaAvisado -> AlEscuchar.AVISAR_GASTO
    else -> AlEscuchar.ESCUCHAR
  }

/** Si el reproductor puede pedir audio a YouTube ahora (también a mitad de canción). */
enum class UsoDeLaRed {
  PUEDE,
  /** Con datos móviles y el ajuste apagado. */
  SOLO_CON_WIFI,
  /**
   * Sin ninguna red, con el ajuste apagado: es el momento en que el Wi-Fi se fue y Android está
   * pasando a los datos, así que mejor no pedir nada. Se toma como «sin internet».
   */
  SIN_RED,
}

/** [conDatos] es null si no hay ninguna red activa. Con el ajuste prendido, siempre puede. */
fun puedeUsarLaRed(conDatos: Boolean?, permitidoConDatos: Boolean): UsoDeLaRed =
  when {
    permitidoConDatos -> UsoDeLaRed.PUEDE
    conDatos == null -> UsoDeLaRed.SIN_RED
    conDatos -> UsoDeLaRed.SOLO_CON_WIFI
    else -> UsoDeLaRed.PUEDE
  }
