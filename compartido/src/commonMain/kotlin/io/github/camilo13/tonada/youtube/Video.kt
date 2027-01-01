package io.github.camilo13.tonada.youtube

/** Lo que hace falta de un video para guardar su canción. */
data class Video(
  val id: String,
  val titulo: String,
  val canal: String?,
  val duracionMs: Long,
  val audio: Pista,
  /** Las imágenes del video, de la más grande a la más pequeña. */
  val imagenes: List<String>,
)

/** El audio que se va a bajar: Opus en WebM (el mejor que da YouTube) o AAC en M4A. */
data class Pista(val url: String, val bytes: Long?, val opus: Boolean, val kbps: Int)

/**
 * Dónde buscar la imagen de un video. Primero las grandes de siempre de YouTube (1280×720, 640×480
 * y 480×360: las dos últimas en 4:3, con franjas si el video es 16:9), porque la lista a veces solo
 * trae las pequeñas, de 336×188. Si el video es viejo y no las tiene, las de la lista.
 */
fun imagenesDe(video: Video): List<String> =
  (listOf("maxresdefault", "sddefault", "hqdefault").map { "https://i.ytimg.com/vi/${video.id}/$it.jpg" } + video.imagenes.take(3)).distinct()
