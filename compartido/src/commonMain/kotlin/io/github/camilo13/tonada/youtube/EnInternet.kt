package io.github.camilo13.tonada.youtube

/** Una canción de YouTube Music, como sale en Buscar. [imagen] es su carátula, si trae. */
data class EnInternet(val id: String, val titulo: String, val artista: String?, val duracionMs: Long, val imagen: String?)
