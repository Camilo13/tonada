package io.github.camilo13.tonada.cuenta

import okio.BufferedSink
import okio.Source

/**
 * Donde vive la música de la cuenta: Google Drive hoy, un servidor propio después. Solo guarda y
 * entrega archivos; qué subir, bajar o quitar lo decide [Sincronizador].
 *
 * Lo que falla sale como [FallaDeCuenta]. Repetir cualquier cosa no hace daño.
 */
interface Almacen {
  /** Todo lo que hay, también lo que está en la papelera del almacén. */
  suspend fun listar(): List<Guardado>

  /** Sube una canción. Si se corta, vuelve a empezar desde donde iba o, si no puede, desde el principio. */
  suspend fun subir(cancion: PorSubir, avance: (Long) -> Unit): Guardado

  /** Escribe en [a] lo de [g] desde el byte [desde]. */
  suspend fun bajar(g: Guardado, desde: Long, a: BufferedSink, avance: (Long) -> Unit)

  /** A la papelera del almacén, no del todo: ahí la persona la puede recuperar. */
  suspend fun quitar(g: Guardado)

  suspend fun recuperar(g: Guardado)

  suspend fun leerCuaderno(g: Guardado): String

  /** Reemplaza el cuaderno de [aparato]; [anterior] es el que ya había. */
  suspend fun escribirCuaderno(aparato: Aparato, anterior: Guardado?, texto: String): Guardado
}

enum class Clase {
  CANCION,
  CUADERNO,
}

/** Un archivo del almacén. [ref] es como lo llama el almacén; [id], el de la canción o el del aparato. */
data class Guardado(
  val ref: String,
  val clase: Clase,
  val id: String,
  val nombre: String,
  val tamano: Long,
  /** SHA-256 de lo que hay guardado, como lo calcula el almacén. */
  val huella: String,
  val enPapelera: Boolean = false,
)

/** [abrir] se puede llamar varias veces: cada vez entrega el archivo desde el principio. */
class PorSubir(val id: String, val nombre: String, val huella: String, val tamano: Long, val abrir: () -> Source)

/** Por qué no se pudo, para decírselo a la persona y saber si vale la pena repetir. */
enum class Motivo(val seRepiteSolo: Boolean) {
  SIN_INTERNET(true),
  /** Hay internet, pero es de datos móviles y se eligió no gastarlos. */
  SIN_WIFI(true),
  /** El almacén pidió ir más despacio, o está fallando. */
  ESPERAR(true),
  /** Se quitó el permiso o venció: hay que volver a entrar. */
  SIN_PERMISO(false),
  /** No cabe más en la cuenta. */
  CUENTA_LLENA(false),
  /** No cabe más en este aparato. */
  APARATO_LLENO(false),
  /** No aparece la carpeta de la música: un disco desconectado. */
  SIN_CARPETA(true),
  OTRO(false),
}

class FallaDeCuenta(val motivo: Motivo, mensaje: String, causa: Throwable? = null) : Exception(mensaje, causa)
