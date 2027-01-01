package io.github.camilo13.tonada.youtube

/** Una lista o un álbum que compartieron desde YouTube: su nombre, quién la armó y sus canciones. */
data class ListaCompartida(val nombre: String, val de: String?, val canciones: List<EnInternet>)

/** De una lista compartida se traen hasta tantas canciones (YouTube las da de a 100). */
const val MAXIMO_DE_LISTA = 300
