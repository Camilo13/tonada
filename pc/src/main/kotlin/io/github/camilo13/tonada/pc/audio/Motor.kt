package io.github.camilo13.tonada.pc.audio

import java.io.Closeable
import java.nio.file.Path
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

/** Lo que cuenta el motor. [cual] es el número que devolvió [Motor.abrir]. */
sealed interface Aviso {
  data class Termino(val cual: Int) : Aviso

  data class NoSuena(val cual: Int) : Aviso

  data object SinParlantes : Aviso
}

/**
 * Hace sonar una canción a la vez, en su propio hilo: lee un pedazo, le pone el volumen y se lo da
 * a los parlantes. Las órdenes se hacen entre pedazo y pedazo, en el orden en que llegan.
 */
class Motor(private val abrirSalida: () -> Salida, private val avisar: (Aviso) -> Unit) : Closeable {
  private val ordenes = LinkedBlockingQueue<() -> Unit>()
  @Volatile private var cerrado = false
  @Volatile private var hastaMs = 0.0
  private var ultima = 0

  /** De 0 a 1. */
  @Volatile var volumen = 1f

  // Solo los toca el hilo.
  @Volatile private var salida: Salida? = null
  private var cancion: Decodificador? = null
  private var cual = 0
  private var sonando = false

  private val hilo = thread(name = "Tonada: sonido", isDaemon = true) { trabajar() }

  /** Dónde va lo que se está oyendo. */
  val posicionMs: Long
    get() = (hastaMs - (salida?.pendienteMs ?: 0)).toLong().coerceAtLeast(0)

  /** Deja lista la canción en [desdeMs], sonando o en pausa. Devuelve su número, para los avisos. */
  @Synchronized
  fun abrir(ruta: Path, desdeMs: Long, sonar: Boolean): Int {
    val numero = ++ultima
    hastaMs = desdeMs.toDouble()
    ordenes += {
      soltar()
      cual = numero
      try {
        cancion = Decodificador(ruta).also { if (desdeMs > 0) it.irA(desdeMs) }
        poner(sonar)
      } catch (_: NoEsAudio) {
        avisar(Aviso.NoSuena(numero))
      }
      hastaMs = desdeMs.toDouble()
    }
    return numero
  }

  fun seguir() {
    ordenes += { poner(true) }
  }

  fun pausar() {
    ordenes += { poner(false) }
  }

  fun irA(ms: Long) {
    ordenes += {
      cancion?.irA(ms)
      salida?.vaciar()
      hastaMs = ms.toDouble()
    }
  }

  fun parar() {
    ordenes += {
      soltar()
      hastaMs = 0.0
    }
  }

  private fun poner(si: Boolean) {
    if (si && salida == null) {
      try {
        salida = abrirSalida()
      } catch (_: SinSonido) {
        sonando = false
        avisar(Aviso.SinParlantes)
        return
      }
    }
    sonando = si && cancion != null
    if (sonando) salida?.seguir() else salida?.pausar()
  }

  private fun soltar() {
    sonando = false
    salida?.pausar()
    salida?.vaciar()
    cancion?.close()
    cancion = null
  }

  /** Si desconectan los audífonos se abre otra vez la salida, que ya es la que quedó puesta en el sistema. */
  private fun darle(pedazo: ByteArray) {
    for (intento in 1..2) {
      try {
        salida?.escribir(pedazo)
        return
      } catch (_: SinSonido) {
        salida?.close()
        salida = null
        if (intento == 1) poner(true)
        if (salida == null) break
      }
    }
    if (sonando) avisar(Aviso.SinParlantes)
    sonando = false
  }

  private fun trabajar() {
    while (!cerrado) {
      val orden = if (sonando) ordenes.poll() else ordenes.take()
      if (orden != null) {
        orden()
        continue
      }
      val c = cancion ?: continue
      val pedazo = c.leer()
      if (pedazo != null) {
        aplicarVolumen(pedazo, volumen)
        darle(pedazo)
        hastaMs = c.posicionMs
      } else {
        salida?.terminar()
        sonando = false
        avisar(Aviso.Termino(cual))
      }
    }
    soltar()
    salida?.close()
  }

  override fun close() {
    cerrado = true
    ordenes += {}
    hilo.join(1_000)
  }
}

/** El oído no oye el volumen en línea recta: al cuadrado, la mitad de la barra suena a la mitad. */
internal fun aplicarVolumen(sonido: ByteArray, volumen: Float) {
  if (volumen >= 1f) return
  val fuerza = volumen.coerceAtLeast(0f).let { it * it }
  for (i in 0 until sonido.size - 1 step 2) {
    val muestra = (sonido[i].toInt() and 0xFF) or (sonido[i + 1].toInt() shl 8)
    val nueva = (muestra * fuerza).toInt()
    sonido[i] = nueva.toByte()
    sonido[i + 1] = (nueva shr 8).toByte()
  }
}
