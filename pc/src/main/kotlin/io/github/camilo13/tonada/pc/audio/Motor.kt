package io.github.camilo13.tonada.pc.audio

import io.github.camilo13.tonada.youtube.Motivo
import java.io.Closeable
import java.io.IOException
import java.nio.file.Path
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Lo que cuenta el motor. [cual] es el número que devolvió [Motor.abrir]. */
sealed interface Aviso {
  data class Termino(val cual: Int) : Aviso

  /** [motivo]: por qué no llegó, si venía de internet. null si el audio no sirve. */
  data class NoSuena(val cual: Int, val motivo: Motivo? = null) : Aviso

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
  @Volatile private var ultima = 0

  /** Está esperando que llegue de internet lo que sigue. */
  @Volatile
  var cargando = false
    private set

  /** De 0 a 1. */
  @Volatile var volumen = 1f

  // Solo los toca el hilo.
  @Volatile private var salida: Salida? = null
  private var cancion: Decodificador? = null
  private var cual = 0

  /** De dónde sale la de ahora, si es de internet. Lo pone el hilo; de afuera solo se cierra, para que no espere más. */
  @Volatile private var fuente: Fuente? = null
  private var sonando = false

  private val hilo = thread(name = "Tonada: sonido", isDaemon = true) { trabajar() }

  /** Dónde va lo que se está oyendo. */
  val posicionMs: Long
    get() = (hastaMs - (salida?.pendienteMs ?: 0)).toLong().coerceAtLeast(0)

  /** Deja lista la canción en [desdeMs], sonando o en pausa. Devuelve su número, para los avisos. */
  fun abrir(ruta: Path, desdeMs: Long, sonar: Boolean): Int = abrir(desdeMs, sonar, deInternet = false) { AudioAbierto(ruta) }

  /** Lo mismo con una de internet. [crear] corre en el hilo del sonido, cuando ya se soltó la de antes. */
  fun abrir(crear: () -> Fuente, desdeMs: Long, sonar: Boolean): Int =
    abrir(desdeMs, sonar, deInternet = true) { numero ->
      val f = crear()
      fuente = f
      // Entretanto pidieron otra: ya no hace falta esperar esta.
      if (numero != ultima) f.close()
      AudioAbierto(f)
    }

  @Synchronized
  private fun abrir(desdeMs: Long, sonar: Boolean, deInternet: Boolean, audio: (Int) -> AudioAbierto): Int {
    val numero = ++ultima
    noEsperarMas()
    hastaMs = desdeMs.toDouble()
    cargando = deInternet
    ordenes += {
      soltar()
      cual = numero
      try {
        cancion = Decodificador(audio(numero)).also { if (desdeMs > 0) it.irA(desdeMs) }
        poner(sonar)
      } catch (_: IOException) {
        avisar(Aviso.NoSuena(numero, fuente?.falla?.motivo))
        noEsperarMas()
      }
      if (numero == ultima) {
        cargando = false
        hastaMs = desdeMs.toDouble()
      }
    }
    return numero
  }

  /** Si el hilo está esperando que llegue algo de internet, deja de esperar. */
  private fun noEsperarMas() {
    fuente?.close()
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

  @Synchronized
  fun parar() {
    ultima++
    noEsperarMas()
    cargando = false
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
    fuente?.close()
    fuente = null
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
      val orden =
        when {
          !sonando -> ordenes.take()
          cargando -> ordenes.poll(MIRAR_CADA_MS, TimeUnit.MILLISECONDS)
          else -> ordenes.poll()
        }
      if (orden != null) {
        orden()
        continue
      }
      val c = cancion ?: continue
      // De internet: mejor un silencio que quedarse pegado leyendo, y se vuelve con algo por delante.
      val falta = fuente?.alcanza(if (cargando) PARA_SEGUIR else PARA_LEER) == false
      if (falta && cual == ultima) cargando = true
      if (falta) continue
      cargando = false
      val pedazo = c.leer()
      if (pedazo != null) {
        aplicarVolumen(pedazo, volumen)
        darle(pedazo)
        hastaMs = c.posicionMs
      } else {
        sonando = false
        // Ya pidieron otra: esta no terminó, la cortaron.
        if (cual != ultima) continue
        salida?.terminar()
        val falla = fuente?.falla
        avisar(if (falla != null) Aviso.NoSuena(cual, falla.motivo) else Aviso.Termino(cual))
      }
    }
    soltar()
    salida?.close()
  }

  override fun close() {
    cerrado = true
    noEsperarMas()
    ordenes += {}
    hilo.join(1_000)
  }

  private companion object {
    const val MIRAR_CADA_MS = 50L

    /** Lo que tiene que haber llegado para leer sin esperar, y para volver a sonar (unos 8 segundos). */
    const val PARA_LEER = 64 * 1024
    const val PARA_SEGUIR = 128 * 1024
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
