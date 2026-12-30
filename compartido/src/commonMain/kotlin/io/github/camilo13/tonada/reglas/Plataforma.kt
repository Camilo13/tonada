package io.github.camilo13.tonada.reglas

/*
 * Lo que cada aparato hace a su manera con los textos. En Android y el computador lo hace Java; en
 * el iPhone, su propio sistema.
 */

/** Separa cada letra de su tilde («é» → «e» y la tilde suelta), para poder quitarla. */
internal expect fun descomponer(texto: String): String

/** El orden del español entre dos textos sin números: sin tildes ni mayúsculas, y la Ñ después de la N. */
internal expect fun compararLetras(a: String, b: String): Int
