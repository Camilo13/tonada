package io.github.camilo13.tonada.iphone.audio

import java.nio.file.Path

/** Los tonos de 2 segundos con los que se prueba el PC, uno en cada formato. */
fun sonido(formato: String): Path = Path.of(System.getProperty("tonada.sonidos"), "tono.$formato")
