package io.github.camilo13.tonada.youtube

/**
 * A qué servidor terminó mandando cada dirección de audio, para ir directo la próxima vez. Guarda
 * las últimas [MAXIMO]: una cola larga en línea, más lo que se baja. Sin Android, para probarla
 * en el computador.
 */
class Desvios {
  private val llegadas =
    object : LinkedHashMap<String, String>(MAXIMO, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > MAXIMO
    }

  /** Adónde ir directo con [direccion], si ya se sabe. */
  @Synchronized fun donde(direccion: String): String? = llegadas[direccion]

  /** Pidiendo [direccion] se terminó en [llegada]. Solo direcciones seguras. */
  @Synchronized
  fun recordar(direccion: String, llegada: String) {
    if (llegada.startsWith("https://") && llegada != direccion) llegadas[direccion] = llegada
  }

  @Synchronized
  fun olvidar(direccion: String) {
    llegadas.remove(direccion)
  }

  companion object {
    const val MAXIMO = 64
  }
}
