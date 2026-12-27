package io.github.camilo13.tonada.youtube

import com.grack.nanojson.JsonObject
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.stream.AudioTrackType

/*
 * La lectura liviana: de lo que NewPipe le pide a YouTube para un video (5 pedidos, unos 440 KB),
 * Tonada solo necesita el reproductor de visionOS, que trae el nombre, el canal, la duración, las
 * imágenes y el audio con su dirección lista. Son 2 pedidos (el visitante y el reproductor) y unos
 * 60 KB. Lo demás (comentarios, videos relacionados, la página web) no se pide.
 *
 * Aquí se lee esa respuesta. Si no tiene la forma de siempre (YouTube cambió algo), lanza
 * NoSePudo(CAMBIO) y el lector usa la lectura completa de NewPipe, que se actualiza con la
 * librería.
 */

/** Una de las pistas de audio que trae la respuesta. */
internal data class FormatoDeAudio(
  val url: String,
  val mime: String,
  val kbps: Int,
  val bytes: Long?,
  val tipo: AudioTrackType?,
  val drc: Boolean,
)

/** El video de la respuesta del reproductor de visionOS. [cpn] va en la dirección, como hace NewPipe. */
internal fun videoDeVisionOs(id: String, respuesta: JsonObject, cpn: String): Video {
  val estado = respuesta.getObject("playabilityStatus")
  revisarEstado(estado.getString("status"), estado.getString("reason"))
  val detalles = respuesta.getObject("videoDetails")
  // YouTube a veces responde con otro video («esto no se puede ver en esta app»).
  if (detalles.getString("videoId") != id) throw NoSePudo(Motivo.CAMBIO)
  if (estado.has("liveStreamability") || detalles.getBoolean("isLive", false) || detalles.getBoolean("isPostLiveDvr", false)) {
    throw NoSePudo(Motivo.NO_SE_PUEDE)
  }
  val titulo = detalles.getString("title")?.takeIf { it.isNotBlank() } ?: throw NoSePudo(Motivo.CAMBIO)
  val segundos = detalles.getString("lengthSeconds")?.toLongOrNull() ?: throw NoSePudo(Motivo.CAMBIO)
  val formatos =
    respuesta.getObject("streamingData").getArray("adaptiveFormats").mapNotNull { f ->
      val o = f as? JsonObject ?: return@mapNotNull null
      val mime = o.getString("mimeType").orEmpty()
      if (!mime.startsWith("audio/")) return@mapNotNull null
      // Sin «url» viene cifrada: eso lo sabe descifrar la lectura completa.
      val url = o.getString("url")?.takeIf { it.startsWith("https://") } ?: return@mapNotNull null
      val pista = o.getObject("audioTrack")
      FormatoDeAudio(
        url = url,
        mime = mime,
        kbps = (o.getInt("averageBitrate", 0).takeIf { it > 0 } ?: o.getInt("bitrate", 0)) / 1000,
        bytes = o.getString("contentLength")?.toLongOrNull()?.takeIf { it > 0 },
        tipo = if (pista.getString("id").isNullOrEmpty()) null else YoutubeParsingHelper.extractAudioTrackType(o.getString("xtags")),
        drc = o.getBoolean("isDrc", false),
      )
    }
  val audio = elegirFormato(formatos) ?: throw NoSePudo(Motivo.CAMBIO)
  // Con «n» la dirección hay que descifrarla con el reproductor web: eso lo hace la completa.
  if (CON_N.containsMatchIn(audio.url)) throw NoSePudo(Motivo.CAMBIO)
  val imagenes =
    detalles.getObject("thumbnail").getArray("thumbnails")
      .mapNotNull { it as? JsonObject }
      .sortedByDescending { it.getInt("width", 0).toLong() * it.getInt("height", 0) }
      .mapNotNull { it.getString("url")?.takeIf { u -> u.startsWith("https://") } }
  return Video(
    id = id,
    titulo = titulo,
    canal = detalles.getString("author")?.takeIf { it.isNotBlank() },
    duracionMs = segundos * 1000,
    audio = Pista("${audio.url}&cpn=$cpn", audio.bytes, opus = esOpus(audio.mime), kbps = audio.kbps),
    imagenes = imagenes,
  )
}

/**
 * Como hace NewPipe: «a bot» es el robot; cualquier otro estado que no sea OK es un video que no
 * se puede (privado, con edad, de pago, de otro país).
 */
private fun revisarEstado(estado: String?, razon: String?) {
  if (estado == null || estado.equals("ok", ignoreCase = true)) return
  if (estado.equals("login_required", ignoreCase = true) && razon?.contains("a bot") == true) throw NoSePudo(Motivo.ROBOT)
  throw NoSePudo(Motivo.NO_SE_PUEDE)
}

private fun esOpus(mime: String) = mime.startsWith("audio/webm") && mime.contains("opus")

private fun esAac(mime: String) = mime.startsWith("audio/mp4")

/**
 * El audio original (no un doblaje), sin el de volumen comprimido (DRC) si hay del otro. Opus
 * primero, con el mayor bitrate; si no hay, AAC. Igual que [LectorDeYouTube.elegirAudio].
 */
internal fun elegirFormato(formatos: List<FormatoDeAudio>): FormatoDeAudio? {
  val originales = formatos.filter { it.tipo == null || it.tipo == AudioTrackType.ORIGINAL }.ifEmpty { formatos }
  val sinDrc = originales.filter { !it.drc }.ifEmpty { originales }
  return sinDrc.filter { esOpus(it.mime) }.maxByOrNull { it.kbps } ?: sinDrc.filter { esAac(it.mime) }.maxByOrNull { it.kbps }
}

private val CON_N = Regex("[?&]n=")
