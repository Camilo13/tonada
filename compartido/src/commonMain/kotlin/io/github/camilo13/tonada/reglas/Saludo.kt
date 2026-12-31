package io.github.camilo13.tonada.reglas

import kotlinx.datetime.TimeZone

/** Lo de arriba del Inicio, según la hora del aparato. */
fun saludo(ahora: Long = ahoraMs(), zona: TimeZone = zonaDeAqui()): String =
  when (enElCalendario(ahora, zona).hour) {
    in 5..11 -> "Buenos días"
    in 12..18 -> "Buenas tardes"
    else -> "Buenas noches"
  }
