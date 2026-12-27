package io.github.camilo13.tonada.reglas

import java.io.Reader
import java.io.Writer
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Properties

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
fun textoQueda(eliminadaEn: Long, ahora: Long, zona: ZoneId = ZoneId.systemDefault()): String {
  val vence = Instant.ofEpochMilli(eliminadaEn + DIAS_EN_PAPELERA * DIA_MS).atZone(zona).toLocalDate()
  val hoy = Instant.ofEpochMilli(ahora).atZone(zona).toLocalDate()
  return when (val dias = ChronoUnit.DAYS.between(hoy, vence)) {
    in Long.MIN_VALUE..0L -> "Se borra del todo hoy"
    1L -> "Se borra del todo mañana"
    else -> "Se borra del todo en $dias días"
  }
}

fun textoEliminar(titulo: String) = "¿Eliminar «$titulo»?"

/** Lo del diálogo: de dónde se borra y que se puede recuperar. */
fun detalleEliminar(carpeta: String) =
  "Se borra del celular (${dondeEsta(carpeta)}). Durante $DIAS_EN_PAPELERA días la puedes recuperar en Biblioteca → Listas → Eliminadas."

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

/** Se guarda como texto «clave=valor» (Properties), que se lee igual en cualquier versión. */
fun escribirDatos(d: DatosDeEliminada, salida: Writer) {
  val p = Properties()
  p["cancion"] = d.cancionId
  p["titulo"] = d.titulo
  p["artista"] = d.artista
  p["archivo"] = d.nombreArchivo
  p["mime"] = d.mime
  p["carpeta"] = d.carpeta
  p["tamano"] = d.tamano.toString()
  p["duracion"] = d.duracionMs.toString()
  p["eliminada"] = d.eliminadaEn.toString()
  p.store(salida, null)
}

/** null si falta algo: esa no se muestra (y se borra con las vencidas). */
fun leerDatos(entrada: Reader): DatosDeEliminada? {
  val p = Properties()
  try {
    p.load(entrada)
  } catch (e: IllegalArgumentException) {
    return null
  }
  return DatosDeEliminada(
    cancionId = p.getProperty("cancion")?.takeIf { it.isNotBlank() } ?: return null,
    titulo = p.getProperty("titulo") ?: return null,
    artista = p.getProperty("artista") ?: return null,
    nombreArchivo = p.getProperty("archivo")?.takeIf { it.isNotBlank() } ?: return null,
    mime = p.getProperty("mime")?.takeIf { it.startsWith("audio/") } ?: "audio/mpeg",
    carpeta = p.getProperty("carpeta").orEmpty(),
    tamano = p.getProperty("tamano")?.toLongOrNull() ?: return null,
    duracionMs = p.getProperty("duracion")?.toLongOrNull() ?: 0,
    eliminadaEn = p.getProperty("eliminada")?.toLongOrNull() ?: return null,
  )
}
