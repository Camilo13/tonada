package io.github.camilo13.tonada.youtube

/** Por qué no se pudo; cada una tiene su aviso. */
enum class Motivo {
  /** Android dice que no hay ninguna red. */
  SIN_INTERNET,

  /** Hay red, pero en 2 minutos no llegó nada. */
  LENTA,
  NO_SE_PUEDE,
  ROBOT,
  CAMBIO,
}

class NoSePudo(val motivo: Motivo, causa: Throwable? = null) : Exception(motivo.name, causa)
