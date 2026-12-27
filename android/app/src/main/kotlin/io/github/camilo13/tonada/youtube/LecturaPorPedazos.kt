package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.reglas.hastaDelPedazo
import java.io.Closeable
import java.io.IOException
import java.io.InputStream

/** Un pedazo pedido: lo que va llegando y, si el servidor lo dijo, cuánto pesa el archivo entero. */
interface Trozo : Closeable {
  val datos: InputStream
  val total: Long?
}

/**
 * Lee un archivo de internet de [desde] en adelante, por pedazos de [trozo] bytes: cuando uno se
 * acaba pide el siguiente. Si un pedazo llega más corto, sigue desde donde quedó; si llega vacío,
 * es el final. [fin] (sin incluir) es hasta dónde leer, o null para leer hasta el final. Sin
 * Android, para probarlo en el computador.
 */
class LecturaPorPedazos(
  private val abrir: (desde: Long, hasta: Long) -> Trozo,
  desde: Long,
  private var fin: Long?,
  /** Cuánto pesa el archivo, si ya se sabe; si no, lo dice el primer pedazo. */
  total: Long?,
  private val trozo: Long,
) {
  var total: Long? = total
    private set

  /** El próximo byte que se va a leer, contado desde el principio del archivo. */
  var posicion: Long = desde
    private set

  private var actual: Trozo? = null
  private var inicioDelActual = 0L
  private var hastaDelActual = 0L

  /** Lo que falta por leer, si se sabe. */
  val faltan: Long?
    get() = fin?.let { it - posicion }

  /** Pide el primer pedazo. Si el archivo ya se acabó en [desde], no pide nada. */
  fun empezar() {
    val t = total
    if (t == null || posicion < t) abrirSiguiente()
    if (fin == null) fin = total
  }

  /** Como InputStream.read: cuántos bytes puso en [buffer], o -1 si se acabó. */
  fun leer(buffer: ByteArray, offset: Int, length: Int): Int {
    if (length == 0) return 0
    while (true) {
      val f = fin
      if (f != null && posicion >= f) return -1
      val t = actual ?: abrirSiguiente()
      val maximo = minOf(length.toLong(), hastaDelActual - posicion + 1, (f ?: Long.MAX_VALUE) - posicion).toInt()
      val n =
        try {
          t.datos.read(buffer, offset, maximo)
        } catch (e: IOException) {
          cerrar()
          throw e
        }
      if (n > 0) {
        posicion += n
        if (posicion > hastaDelActual) cerrar()
        return n
      }
      // El pedazo se acabó antes de tiempo: si no trajo nada, es el final del archivo.
      val vacio = posicion == inicioDelActual
      cerrar()
      if (vacio || total?.let { posicion >= it } == true) return -1
    }
  }

  fun cerrar() {
    val t = actual ?: return
    actual = null
    try {
      t.close()
    } catch (_: IOException) {
      // Ya no importa: se pide otro o se acabó.
    }
  }

  private fun abrirSiguiente(): Trozo {
    val hasta = hastaDelPedazo(posicion, fin ?: total, trozo)
    val nuevo = abrir(posicion, hasta)
    if (total == null) total = nuevo.total
    actual = nuevo
    inicioDelActual = posicion
    hastaDelActual = hasta
    return nuevo
  }
}
