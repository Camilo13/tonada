package io.github.camilo13.tonada.youtube

import kotlinx.serialization.json.JsonElement
import okio.ByteString.Companion.decodeBase64

/*
 * La lectura liviana: de lo que NewPipe le pide a YouTube para un video (5 pedidos, unos 440 KB),
 * Tonada solo necesita el reproductor de visionOS, que trae el nombre, el canal, la duración, las
 * imágenes y el audio con su dirección lista. Son 2 pedidos (el visitante y el reproductor) y unos
 * 60 KB. Lo demás (comentarios, videos relacionados, la página web) no se pide.
 *
 * Aquí se lee esa respuesta, en todos los aparatos. Si no tiene la forma de siempre (YouTube cambió
 * algo), lanza NoSePudo(CAMBIO): Android y el computador usan entonces la lectura completa de
 * NewPipe, que se actualiza con la librería.
 */

/** Una de las pistas de audio que trae la respuesta. */
internal data class FormatoDeAudio(
  val url: String,
  val mime: String,
  val kbps: Int,
  val bytes: Long?,
  /** false: un doblaje, o el audio que describe lo que se ve. */
  val original: Boolean,
  val drc: Boolean,
)

/** El video de la respuesta del reproductor de visionOS. [cpn] va en la dirección, como hace NewPipe. */
fun videoDeVisionOs(id: String, respuesta: JsonElement, cpn: String): Video = leerRespuesta(id, respuesta) { mejorPista(respuesta, cpn) }

/**
 * Lo mismo para el iPhone. En vez del audio, [Video.audio] lleva la dirección de su lista en HLS, el
 * formato de Apple: el iPhone lo oye sin ayuda, y YouTube lo entrega entero aunque la lectura sea de hace rato.
 */
fun videoEnHls(id: String, respuesta: JsonElement): Video =
  leerRespuesta(id, respuesta) {
    val lista = respuesta.en("streamingData", "hlsManifestUrl").texto?.takeIf { it.startsWith("https://") } ?: throw NoSePudo(Motivo.CAMBIO)
    Pista(lista, null, opus = false, kbps = 0)
  }

private fun leerRespuesta(id: String, respuesta: JsonElement, audio: () -> Pista): Video {
  val estado = respuesta.en("playabilityStatus")
  revisarEstado(estado.en("status").texto, estado.en("reason").texto)
  val detalles = respuesta.en("videoDetails")
  // YouTube a veces responde con otro video («esto no se puede ver en esta app»).
  if (detalles.en("videoId").texto != id) throw NoSePudo(Motivo.CAMBIO)
  if (estado.en("liveStreamability") != null || detalles.en("isLive").esVerdad || detalles.en("isPostLiveDvr").esVerdad) {
    throw NoSePudo(Motivo.NO_SE_PUEDE)
  }
  val titulo = detalles.en("title").texto?.takeIf { it.isNotBlank() } ?: throw NoSePudo(Motivo.CAMBIO)
  val segundos = detalles.en("lengthSeconds").numero ?: throw NoSePudo(Motivo.CAMBIO)
  val imagenes =
    detalles.en("thumbnail", "thumbnails").lista
      .sortedByDescending { (it.en("width").numero ?: 0) * (it.en("height").numero ?: 0) }
      .mapNotNull { it.en("url").texto?.takeIf { u -> u.startsWith("https://") } }
  return Video(id, titulo, detalles.en("author").texto?.takeIf { it.isNotBlank() }, segundos * 1000, audio(), imagenes)
}

private fun mejorPista(respuesta: JsonElement, cpn: String): Pista {
  val formatos =
    respuesta.en("streamingData", "adaptiveFormats").lista.mapNotNull { f ->
      val mime = f.en("mimeType").texto.orEmpty()
      if (!mime.startsWith("audio/")) return@mapNotNull null
      // Sin «url» viene cifrada: eso lo sabe descifrar la lectura completa.
      val url = f.en("url").texto?.takeIf { it.startsWith("https://") } ?: return@mapNotNull null
      FormatoDeAudio(
        url = url,
        mime = mime,
        kbps = ((f.en("averageBitrate").numero?.takeIf { it > 0 } ?: f.en("bitrate").numero ?: 0) / 1000).toInt(),
        bytes = f.en("contentLength").numero?.takeIf { it > 0 },
        original = f.en("audioTrack", "id").texto.isNullOrEmpty() || esElOriginal(f.en("xtags").texto),
        drc = f.en("isDrc").esVerdad,
      )
    }
  val audio = elegirFormato(formatos) ?: throw NoSePudo(Motivo.CAMBIO)
  // Con «n» la dirección hay que descifrarla con el reproductor web: eso lo hace la completa.
  if (CON_N.containsMatchIn(audio.url)) throw NoSePudo(Motivo.CAMBIO)
  return Pista("${audio.url}&cpn=$cpn", audio.bytes, opus = esOpus(audio.mime), kbps = audio.kbps)
}

/**
 * YouTube pide comprobar que no es un robot. Lo dice en el idioma en que se le pregunta: «Accede para
 * confirmar que no eres un bot», o «Sign in to confirm you're not a bot».
 */
private fun pideComprobar(razon: String?): Boolean = razon != null && BOT.containsMatchIn(razon)

private val BOT = Regex("\\bbot\\b", RegexOption.IGNORE_CASE)

/** Cualquier otro estado que no sea OK es un video que no se puede (privado, con edad, de pago, de otro país). */
private fun revisarEstado(estado: String?, razon: String?) {
  if (estado == null || estado.equals("ok", ignoreCase = true)) return
  if (estado.equals("login_required", ignoreCase = true) && pideComprobar(razon)) throw NoSePudo(Motivo.ROBOT)
  throw NoSePudo(Motivo.NO_SE_PUEDE)
}

private fun esOpus(mime: String) = mime.startsWith("audio/webm") && mime.contains("opus")

private fun esAac(mime: String) = mime.startsWith("audio/mp4")

/** Las «xtags» dicen qué audio es: una lista de nombres y valores, en base64. Lo que no diga «acont» es el original. */
fun esElOriginal(xtags: String?): Boolean {
  val datos = xtags?.decodeBase64() ?: return true
  val nombre = datos.indexOf("acont".encodeToByteArray())
  // Después del nombre van la marca del valor y cuánto mide.
  val desde = nombre + "acont".length + 2
  if (nombre < 0 || desde > datos.size) return true
  val valor = datos.substring(desde, minOf(datos.size, desde + datos[desde - 1].toInt().coerceAtLeast(0))).utf8()
  return valor !in OTROS_AUDIOS
}

private val OTROS_AUDIOS = setOf("dubbed", "dubbed-auto", "descriptive", "secondary")

/**
 * El audio original (no un doblaje), sin el de volumen comprimido (DRC) si hay del otro. Opus
 * primero, con el mayor bitrate; si no hay, AAC. Igual que la lectura completa.
 */
internal fun elegirFormato(formatos: List<FormatoDeAudio>): FormatoDeAudio? {
  val originales = formatos.filter { it.original }.ifEmpty { formatos }
  val sinDrc = originales.filter { !it.drc }.ifEmpty { originales }
  return sinDrc.filter { esOpus(it.mime) }.maxByOrNull { it.kbps } ?: sinDrc.filter { esAac(it.mime) }.maxByOrNull { it.kbps }
}

private val CON_N = Regex("[?&]n=")
