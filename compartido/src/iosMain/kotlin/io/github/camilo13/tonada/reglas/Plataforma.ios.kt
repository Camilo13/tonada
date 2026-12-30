package io.github.camilo13.tonada.reglas

import kotlinx.cinterop.BetaInteropApi
import platform.Foundation.NSString
import platform.Foundation.create
import platform.Foundation.decomposedStringWithCanonicalMapping
import platform.Foundation.precomposedStringWithCanonicalMapping

@OptIn(BetaInteropApi::class) private fun nativo(texto: String): NSString = NSString.create(string = texto)

internal actual fun descomponer(texto: String): String = nativo(texto).decomposedStringWithCanonicalMapping

/** La Ñ va como una N con algo que ordena después de cualquier letra: queda entre la N y la O. */
private const val DESPUES_DE_LA_N = "n\uffff"

private fun clave(texto: String): String =
  sinTildes(nativo(texto.lowercase()).precomposedStringWithCanonicalMapping.replace("ñ", DESPUES_DE_LA_N))

internal actual fun compararLetras(a: String, b: String): Int = clave(a).compareTo(clave(b))
