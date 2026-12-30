package io.github.camilo13.tonada.reglas

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

internal actual fun descomponer(texto: String): String = Normalizer.normalize(texto, Normalizer.Form.NFD)

private val COLADOR: Collator = Collator.getInstance(Locale.forLanguageTag("es")).apply { strength = Collator.PRIMARY }

internal actual fun compararLetras(a: String, b: String): Int = COLADOR.compare(a, b)
