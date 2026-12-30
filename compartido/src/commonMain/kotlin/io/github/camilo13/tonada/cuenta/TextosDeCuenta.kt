package io.github.camilo13.tonada.cuenta

import io.github.camilo13.tonada.datos.EstadoEnCuenta
import io.github.camilo13.tonada.reglas.formatoTamano
import io.github.camilo13.tonada.reglas.plural

/** Cómo va la cuenta, en una frase. */
fun comoVa(e: EstadoDeCuenta, ahora: Long): String =
  when (val p = e.paso) {
    Paso.Mirando -> "Mirando qué hay de nuevo…"
    is Paso.Subiendo -> "Subiendo ${p.van} de ${p.son}: ${p.titulo}"
    is Paso.Bajando -> "Bajando ${p.van} de ${p.son}: ${p.titulo}"
    null ->
      when {
        e.aviso != null -> e.aviso.texto
        e.ultima == 0L -> "Todavía no se ha puesto al día."
        else -> "Al día, ${haceCuanto(ahora - e.ultima)}."
      }
  }

fun haceCuanto(ms: Long): String {
  val minutos = ms / 60_000
  return when {
    minutos < 1 -> "hace un momento"
    minutos < 60 -> "hace ${plural(minutos.toInt(), "minuto", "minutos")}"
    minutos < 24 * 60 -> "hace ${plural((minutos / 60).toInt(), "hora", "horas")}"
    else -> "hace ${plural((minutos / (24 * 60)).toInt(), "día", "días")}"
  }
}

/** Cuánto hay y cuánto cabe todavía. */
fun loQueHay(e: EstadoDeCuenta): String? {
  val b = e.balance ?: return null
  val canciones = if (b.enLaCuenta == 0) "Todavía no hay canciones en tu cuenta." else "${plural(b.enLaCuenta, "canción", "canciones")} en tu cuenta, ${formatoTamano(b.pesan)}."
  val libre = e.dueno?.let { d -> d.limite?.let { (it - d.usado).coerceAtLeast(0) } }
  return if (libre == null) canciones else "$canciones En tu Drive ${if (libre == 0L) "no cabe más" else "caben ${formatoTamano(libre)} más"}."
}

/** De qué parte del trabajo va, de 0 a 1, o null si no se sabe cuánto falta. */
fun EstadoDeCuenta.avance(): Float? =
  when (val p = paso) {
    is Paso.Subiendo -> (p.van - 1 + p.parte) / p.son
    is Paso.Bajando -> (p.van - 1 + p.parte) / p.son
    else -> null
  }

/** Lo que se le puede hacer a una canción desde su menú: subirla, quitarla o nada. */
enum class EnElMenu(val texto: String) {
  SUBIR("Subir a tu cuenta"),
  QUITAR("Quitar de tu cuenta"),
}

fun EstadoDeCuenta.enElMenu(cancion: EstadoEnCuenta?): EnElMenu? =
  when {
    fase != Fase.ADENTRO -> null
    cancion == null || cancion == EstadoEnCuenta.QUITADA -> EnElMenu.SUBIR
    // Es igual a otra que ya está arriba.
    cancion == EstadoEnCuenta.REPETIDA -> null
    else -> EnElMenu.QUITAR
  }
