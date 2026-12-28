package io.github.camilo13.tonada.reglas

/** El modo de la pantalla (Ajustes → Modo), como en la web. */
enum class Tema(val clave: String, val nombre: String, val ayuda: String) {
  OSCURO("oscuro", "Oscuro", "Gasta menos batería"),
  SOL("sol", "Modo sol", "Se ve mejor al aire libre"),
  AUTO("auto", "Automático", "Como el celular");

  /** Si la pantalla se ve clara: el modo sol, o el automático con el celular en claro. */
  fun claro(celularClaro: Boolean): Boolean = this == SOL || (this == AUTO && celularClaro)

  companion object {
    fun leer(clave: String?): Tema = entries.firstOrNull { it.clave == clave } ?: OSCURO
  }
}

/**
 * El color de la app (Ajustes → Color), con los mismos valores de web/css/app.css: cada uno trae
 * su versión para fondo oscuro y para fondo claro, revisadas para que el texto se lea (4,5:1 o
 * más en textos y 3:1 o más en botones). [sobre] es el color de lo que va encima del acento.
 */
enum class Acento(
  val clave: String,
  val nombre: String,
  val oscuro: Long,
  val oscuroTexto: Long,
  val oscuroSobre: Long,
  val claro: Long,
  val claroTexto: Long,
  val claroSobre: Long,
) {
  AZUL("azul", "Azul", 0xFF4D8DFF, 0xFF80ACFF, 0xFF04112E, 0xFF2F6BEA, 0xFF1C4FC0, 0xFFFFFFFF),
  NARANJA("naranja", "Naranja", 0xFFF2A43A, 0xFFF6B558, 0xFF1D1305, 0xFFC97910, 0xFF8F4700, 0xFF1D1305),
  VERDE("verde", "Verde", 0xFF3ECF7A, 0xFF62DC95, 0xFF03200E, 0xFF20A157, 0xFF116B38, 0xFF03200E),
  MORADO("morado", "Morado", 0xFFA68BFF, 0xFFBCA8FF, 0xFF170D3A, 0xFF6D45E8, 0xFF5531C9, 0xFFFFFFFF),
  ROSA("rosa", "Rosa", 0xFFFF6FAE, 0xFFFF93C3, 0xFF33061C, 0xFFD63677, 0xFFA8195A, 0xFFFFFFFF),
  TURQUESA("turquesa", "Turquesa", 0xFF2DD4C4, 0xFF5FE0D4, 0xFF032624, 0xFF129C8E, 0xFF0B6E64, 0xFF032624);

  companion object {
    fun leer(clave: String?): Acento = entries.firstOrNull { it.clave == clave } ?: AZUL
  }
}

/**
 * El tamaño de la letra (Ajustes → Tamaño de la letra): cinco puntos en una línea, de Pequeña a
 * Grande con Mediana en el medio. Multiplica el tamaño que ya tiene el celular: si allá la letra
 * está grande, aquí «Mediana» la deja igual de grande.
 */
enum class TamanoLetra(val clave: String, val nombre: String, val escala: Float) {
  PEQUENA("pequena", "Pequeña", 0.85f),
  MENOS("menos", "Un poco pequeña", 0.92f),
  MEDIANA("mediana", "Mediana", 1f),
  MAS("mas", "Un poco grande", 1.15f),
  GRANDE("grande", "Grande", 1.3f);

  /** El tamaño final: el del celular por el elegido, sin pasar de 2 (lo más grande de Android). */
  fun escalaCon(celular: Float): Float = minOf(celular * escala, maxOf(celular, 2f))

  companion object {
    fun leer(clave: String?): TamanoLetra =
      entries.firstOrNull { it.clave == clave }
        // Los nombres de la primera prueba, antes de la línea.
        ?: when (clave) {
          "muy-grande" -> GRANDE
          else -> MEDIANA
        }
  }
}

/** El fondo de cada modo, para revisar el contraste de los acentos. */
const val FONDO_OSCURO = 0xFF0F1115
const val FONDO_CLARO = 0xFFF4F5F7

/** El contraste entre dos colores (0xAARRGGBB), como lo mide la guía WCAG: de 1 a 21. */
fun contraste(a: Long, b: Long): Double {
  fun canal(c: Long, corrimiento: Int): Double {
    val x = ((c shr corrimiento) and 0xFF) / 255.0
    return if (x <= 0.03928) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4)
  }
  fun luz(c: Long) = 0.2126 * canal(c, 16) + 0.7152 * canal(c, 8) + 0.0722 * canal(c, 0)
  val (mas, menos) = listOf(luz(a), luz(b)).sortedDescending()
  return (mas + 0.05) / (menos + 0.05)
}
