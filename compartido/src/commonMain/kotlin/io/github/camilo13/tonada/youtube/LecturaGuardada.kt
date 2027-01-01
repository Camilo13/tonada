package io.github.camilo13.tonada.youtube

// Lo que se leyó de un video, para guardarlo en un archivo mientras su dirección sirve (unas 6 horas).

private const val VERSION = "1"

private val SEPARADORES = Regex("[\\t\\r\\n]+")

private fun sinSaltos(t: String) = SEPARADORES.replace(t, " ")

/** Una línea por dato; las imágenes, separadas con tabs. */
fun lecturaComoTexto(v: Video, vence: Long): String =
  listOf(
      VERSION,
      vence.toString(),
      sinSaltos(v.audio.url),
      v.audio.bytes?.toString().orEmpty(),
      if (v.audio.opus) "1" else "0",
      v.audio.kbps.toString(),
      sinSaltos(v.titulo),
      v.canal?.let(::sinSaltos).orEmpty(),
      v.duracionMs.toString(),
      v.imagenes.joinToString("\t") { sinSaltos(it) },
    )
    .joinToString("\n")

/** Lo que [lecturaComoTexto] guardó, o null si no tiene la forma de siempre. */
fun lecturaDeTexto(id: String, texto: String): Pair<Video, Long>? {
  val l = texto.split('\n')
  if (l.size != 10 || l[0] != VERSION) return null
  val vence = l[1].toLongOrNull() ?: return null
  val url = l[2].takeIf { it.startsWith("https://") } ?: return null
  val pista = Pista(url, l[3].toLongOrNull(), opus = l[4] == "1", kbps = l[5].toIntOrNull() ?: 0)
  val titulo = l[6].takeIf { it.isNotBlank() } ?: return null
  val video =
    Video(
      id = id,
      titulo = titulo,
      canal = l[7].ifEmpty { null },
      duracionMs = l[8].toLongOrNull() ?: return null,
      audio = pista,
      imagenes = l[9].split('\t').filter { it.startsWith("https://") },
    )
  return video to vence
}
