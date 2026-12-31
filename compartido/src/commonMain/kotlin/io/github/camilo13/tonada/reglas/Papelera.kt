package io.github.camilo13.tonada.reglas

import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil

/**
 * La papelera de Tonada: lo que se elimina desde la app se guarda una semana y después se borra
 * del todo. La de Android guarda 30 días y ninguna app lo puede cambiar; por eso Tonada tiene
 * la suya. Aquí están las cuentas y los textos, sin Android.
 */
const val DIAS_EN_PAPELERA = 7

private const val DIA_MS = 24L * 60 * 60 * 1000

/** Si ya pasó la semana: entonces se borra del todo. */
fun vencida(eliminadaEn: Long, ahora: Long): Boolean = ahora - eliminadaEn >= DIAS_EN_PAPELERA * DIA_MS

/** «Se borra del todo en 5 días», «mañana» u «hoy», por el calendario de [zona]. */
fun textoQueda(eliminadaEn: Long, ahora: Long, zona: TimeZone = zonaDeAqui()): String {
  val vence = enElCalendario(eliminadaEn + DIAS_EN_PAPELERA * DIA_MS, zona).date
  val hoy = enElCalendario(ahora, zona).date
  return when (val dias = hoy.daysUntil(vence)) {
    in Int.MIN_VALUE..0 -> "Se borra del todo hoy"
    1 -> "Se borra del todo mañana"
    else -> "Se borra del todo en $dias días"
  }
}

fun textoEliminar(titulo: String) = "¿Eliminar «$titulo»?"

/** Lo del diálogo: de dónde se borra, que se puede recuperar y que en la cuenta sigue. [aparato] y [eliminadas], como se dicen en cada app. */
fun detalleEliminar(carpeta: String, enLaCuenta: Boolean = false, aparato: String = "del celular", eliminadas: String = "Biblioteca → Listas → Eliminadas") =
  "Se borra $aparato (${dondeEsta(carpeta)}). Durante $DIAS_EN_PAPELERA días la puedes recuperar en $eliminadas." +
    if (enLaCuenta) " En tu cuenta y en tus otros aparatos sigue." else ""

/** Si no hay espacio para guardar la copia de la semana. */
const val SIN_ESPACIO_PARA_GUARDARLA =
  "No hay espacio para guardarla $DIAS_EN_PAPELERA días. Si la eliminas, no se va a poder recuperar."

fun textoEliminada(titulo: String) = "Eliminaste «$titulo»"

fun textoRecuperada(titulo: String) = "«$titulo» volvió a tu música, en Música/Tonada"

const val NO_SE_PUDO_ELIMINAR = "No se pudo eliminar. Puede que otra app la esté usando."

const val NO_SE_PUDO_RECUPERAR = "No se pudo recuperar: no hay espacio o la copia ya no está."

/** Lo que se guarda de cada eliminada junto al audio, para mostrarla y para recuperarla. */
data class DatosDeEliminada(
  val cancionId: String,
  val titulo: String,
  val artista: String,
  val nombreArchivo: String,
  val mime: String,
  /** Dónde estaba (snaptube/download/…/): para decir de dónde se borró. */
  val carpeta: String,
  val tamano: Long,
  val duracionMs: Long,
  val eliminadaEn: Long,
)
