package io.github.camilo13.tonada.youtube

/** Qué hacer cuando YouTube responde con un error al pedir un pedazo del audio. */
enum class AnteLaRespuesta {
  /** La dirección venció (403 o 410): se pide otra, una vez. */
  RENOVAR_DIRECCION,

  /** 416 desde la mitad: se pidió desde el último byte, o sea que se acabó. */
  FIN_DEL_ARCHIVO,

  /** 416 desde el principio: no hay nada que leer. */
  FUERA_DE_RANGO,

  /** Pasa a ratos (YouTube ocupado, demasiados pedidos, respuesta rara): el reproductor reintenta. */
  REINTENTAR,

  /** No se la da (404, o 403 otra vez con la dirección nueva): la canción no sale. */
  NO_SALE,
}

fun anteLaRespuesta(codigo: Int, desde: Long, yaRenovada: Boolean): AnteLaRespuesta =
  when {
    codigo == 416 -> if (desde > 0) AnteLaRespuesta.FIN_DEL_ARCHIVO else AnteLaRespuesta.FUERA_DE_RANGO
    (codigo == 403 || codigo == 410) && !yaRenovada -> AnteLaRespuesta.RENOVAR_DIRECCION
    codigo == 200 || codigo == 408 || codigo == 429 || codigo >= 500 -> AnteLaRespuesta.REINTENTAR
    else -> AnteLaRespuesta.NO_SALE
  }
