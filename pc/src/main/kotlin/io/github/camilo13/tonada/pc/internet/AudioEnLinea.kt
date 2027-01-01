package io.github.camilo13.tonada.pc.internet

import io.github.camilo13.tonada.pc.audio.Fuente
import io.github.camilo13.tonada.youtube.AnteLaRespuesta
import io.github.camilo13.tonada.youtube.ConexionHttp
import io.github.camilo13.tonada.youtube.DireccionesDeAudio
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.Paciencia
import io.github.camilo13.tonada.youtube.Pista
import io.github.camilo13.tonada.youtube.Prioridad
import io.github.camilo13.tonada.youtube.SinTurno
import io.github.camilo13.tonada.youtube.Tramos
import io.github.camilo13.tonada.youtube.Trozo
import io.github.camilo13.tonada.youtube.anteLaRespuesta
import java.io.IOException
import java.io.InterruptedIOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/**
 * El audio de un video que suena mientras llega: un hilo lo baja a [archivo] por pedazos, un poco
 * por delante de donde va sonando, y el reproductor lee de ahí. Si adelantan la canción a una parte
 * que no ha llegado, sigue desde ella.
 *
 * Si la dirección venció, pide otra; si la red falla, lo decide [Paciencia]. Cuando ya no se puede
 * seguir queda en [falla], y suena hasta donde alcanzó a llegar.
 */
internal class AudioEnLinea(
  val video: String,
  val archivo: Path,
  private val direcciones: DireccionesDeAudio,
  private val trozo: (url: String, desde: Long, hasta: Long) -> Trozo,
  private val hayRed: () -> Boolean,
  /** Para dejar lista la siguiente: solo el comienzo, hasta que se diga [seguir]. */
  @Volatile private var soloElComienzo: Boolean,
  /** Ya se cerró y soltó el archivo. */
  private val alSoltar: (AudioEnLinea) -> Unit,
) : Fuente {
  private val candado = ReentrantLock()
  private val cambio = candado.newCondition()

  // Con el candado puesto.
  private val canal = FileChannel.open(archivo, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.READ, StandardOpenOption.WRITE)
  private val tramos = Tramos()
  private var total: Long? = null
  private var cursor = 0L
  private var esperado: Long? = null
  private var termino = false
  private var solto = false

  /** El reproductor ya no la usa. */
  @Volatile private var cerrado = false

  /** Cuántos esperan que llegue entera, para guardarla. Mientras haya, sigue bajando aunque ya no suene. */
  @Volatile private var esperan = 0
  private var laQuierenEntera = false

  private val sobra: Boolean
    get() = cerrado && esperan == 0

  @Volatile private var ultimoAvance = System.currentTimeMillis()

  @Volatile
  override var falla: NoSePudo? = null
    private set

  /** Ya llegó todo. */
  @Volatile
  var entero = false
    private set

  private val hilo = thread(name = "Tonada: en línea", isDaemon = true) { bajar() }

  /** La que se estaba dejando lista ya va a sonar: que llegue el resto. */
  fun seguir() = candado.withLock {
    soloElComienzo = false
    cambio.signalAll()
  }

  /**
   * La están guardando: que llegue toda sin parar, y se espera aquí. [avance], de 0 a 1. false si no
   * se pudo, y entonces hay que bajarla aparte.
   */
  fun esperarEntera(avance: (Float) -> Unit, seguir: () -> Boolean): Boolean {
    candado.withLock {
      if (termino) return entero
      esperan++
      laQuierenEntera = true
      cambio.signalAll()
    }
    try {
      while (true) {
        val fraccion =
          candado.withLock {
            if (termino) return entero
            cambio.await(MIRAR_CADA_MS, TimeUnit.MILLISECONDS)
            total?.takeIf { it > 0 }?.let { tramos.cuanto().toFloat() / it }
          }
        if (!seguir()) throw InterruptedIOException("Cancelado")
        if (fraccion != null) avance(fraccion)
      }
    } finally {
      candado.withLock {
        esperan--
        if (sobra) hilo.interrupt()
      }
    }
  }

  // ---------- Lo que pide el reproductor ----------

  override fun total(): Long = candado.withLock {
    while (true) {
      if (cerrado) throw IOException("Cerrado")
      total?.let { return it }
      falla?.let { throw IOException(it) }
      cambio.await()
    }
    @Suppress("UNREACHABLE_CODE") 0
  }

  override fun leer(desde: Long, destino: ByteArray, cuantos: Int): Int = candado.withLock {
    cursor = desde
    cambio.signalAll()
    try {
      while (true) {
        if (cerrado) throw IOException("Cerrado")
        if (total?.let { desde >= it } == true) return -1
        val hay = tramos.hasta(desde) - desde
        if (hay > 0) {
          val n = canal.read(ByteBuffer.wrap(destino, 0, minOf(cuantos.toLong(), hay).toInt()), desde)
          cursor = desde + n
          return n
        }
        falla?.let { throw IOException(it) }
        esperado = desde
        cambio.await()
      }
    } finally {
      esperado = null
    }
    @Suppress("UNREACHABLE_CODE") -1
  }

  override fun alcanza(bytes: Int): Boolean = candado.withLock {
    // Si falló, que lo lea: suena lo que llegó y después se avisa.
    cerrado || falla != null || tramos.hasta(cursor) >= minOf(cursor + bytes, total ?: Long.MAX_VALUE)
  }

  override fun close() {
    candado.withLock {
      if (cerrado) return
      cerrado = true
      cambio.signalAll()
      if (sobra) hilo.interrupt()
    }
    soltarSiYa()
  }

  /** El archivo se suelta cuando ya nadie lo usa: ni el reproductor ni el hilo que lo llena. */
  private fun soltarSiYa() {
    candado.withLock {
      if (!cerrado || !termino || solto) return
      solto = true
      canal.close()
    }
    alSoltar(this)
  }

  // ---------- El hilo que lo baja ----------

  private fun bajar() {
    try {
      traer()
    } catch (_: InterruptedException) {
      // Pusieron otra.
    } catch (_: InterruptedIOException) {
    } catch (e: NoSePudo) {
      falla = e
    } catch (_: SinTurno) {
      // Era para dejar lista la siguiente y no hay lugar: se pedirá cuando le toque.
      falla = NoSePudo(Motivo.LENTA)
    } catch (e: IOException) {
      falla = NoSePudo(Motivo.CAMBIO, e)
    } catch (e: RuntimeException) {
      falla = NoSePudo(Motivo.CAMBIO, e)
    } finally {
      candado.withLock {
        termino = true
        cambio.signalAll()
      }
      soltarSiYa()
    }
  }

  private fun traer() {
    val paciencia = Paciencia(hayRed, { ultimoAvance }, seguir = { !sobra })
    var pista = pedirPista(paciencia)
    candado.withLock {
      total = pista.bytes
      cambio.signalAll()
    }
    var renovada = false
    while (true) {
      val desde = loQueSigue() ?: return
      try {
        unPedazo(pista, desde, paciencia)
        renovada = false
      } catch (e: ConexionHttp.CodigoHttp) {
        when (anteLaRespuesta(e.codigo, desde, renovada)) {
          AnteLaRespuesta.RENOVAR_DIRECCION -> {
            renovada = true
            direcciones.olvidar(video)
            pista = laMisma(pista, pedirPista(paciencia))
          }
          AnteLaRespuesta.FIN_DEL_ARCHIVO -> ponerTotal(desde)
          AnteLaRespuesta.REINTENTAR -> paciencia.trasFalla(e)
          AnteLaRespuesta.FUERA_DE_RANGO,
          AnteLaRespuesta.NO_SALE -> throw NoSePudo(Motivo.NO_SE_PUEDE, e)
        }
      } catch (e: IOException) {
        paciencia.trasFalla(e)
      }
    }
  }

  /** Cada intento es un pedido de los que YouTube vigila: hasta 3. */
  private fun pedirPista(paciencia: Paciencia): Pista {
    var intentos = 0
    while (true) {
      try {
        return direcciones.de(video, if (soloElComienzo) Prioridad.PREVIA else Prioridad.ESCUCHAR)
      } catch (e: NoSePudo) {
        if (e.motivo != Motivo.SIN_INTERNET || ++intentos >= INTENTOS_DE_LEER) throw e
        paciencia.trasFalla(IOException(e))
      }
    }
  }

  /** Otro archivo del mismo video (otro formato u otro tamaño) revolvería el audio. */
  private fun laMisma(antes: Pista, nueva: Pista): Pista {
    val t = total
    if (nueva.opus != antes.opus || (t != null && nueva.bytes != null && nueva.bytes != t)) throw NoSePudo(Motivo.CAMBIO)
    return nueva
  }

  /** Desde dónde falta bajar. Espera si ya va muy por delante. null si no falta nada o se cerró. */
  private fun loQueSigue(): Long? = candado.withLock {
    while (!sobra) {
      val t = total
      val chico = laQuierenEntera || t != null && t <= ENTERO_HASTA
      val adelante = tramos.falta(cursor, t)
      // Si adelantaron una canción normal, al final se completa lo que se saltaron: así queda entera.
      val falta = adelante ?: if (chico) tramos.falta(0, t) else null
      if (t != null && tramos.falta(0, t) == null) {
        entero = true
        return null
      }
      if (falta != null && (laQuierenEntera || adelante == null || falta - cursor < if (soloElComienzo) COMIENZO else POR_DELANTE)) return falta
      cambio.await()
    }
    return null
  }

  private fun unPedazo(pista: Pista, desde: Long, paciencia: Paciencia) {
    val hasta = candado.withLock { minOf(desde + PEDAZO, total ?: Long.MAX_VALUE, tramos.siguiente(desde) ?: Long.MAX_VALUE) }
    trozo(pista.url, desde, hasta - 1).use { t ->
      if (total == null) t.total?.let(::ponerTotal)
      val paso = ByteArray(32 * 1024)
      var donde = desde
      while (donde < hasta) {
        val n = t.datos.read(paso, 0, minOf(paso.size.toLong(), hasta - donde).toInt())
        if (n < 0) break
        val b = ByteBuffer.wrap(paso, 0, n)
        val saltaron =
          candado.withLock {
            if (sobra) throw InterruptedIOException("Cerrado")
            while (b.hasRemaining()) canal.write(b, donde + b.position())
            tramos.agregar(donde, donde + n)
            donde += n
            cambio.signalAll()
            // El reproductor espera algo que no viene en este pedazo.
            esperado?.let { tramos.hasta(it) == it && (it < donde || it - donde > CERCA) } == true
          }
        ultimoAvance = System.currentTimeMillis()
        paciencia.avanzo()
        if (saltaron) return
      }
      if (donde == desde) throw IOException("Pedazo vacío")
      // Sin saber cuánto pesaba, un pedazo corto es el último.
      if (total == null && donde < hasta) ponerTotal(donde)
    }
  }

  private fun ponerTotal(bytes: Long) = candado.withLock {
    total = bytes
    cambio.signalAll()
  }

  private companion object {
    /** 1 MB por pedido: rápido y sin que YouTube lo frene. */
    const val PEDAZO = 1024L * 1024
    const val INTENTOS_DE_LEER = 3
    const val MIRAR_CADA_MS = 200L

    /** Al dejar lista la siguiente: cerca de medio minuto. */
    const val COMIENZO = 512L * 1024

    /** Lo que se baja por delante de lo que suena: unos 8 minutos. De un mix de horas no se baja todo de una. */
    const val POR_DELANTE = 8L * 1024 * 1024

    /** Hasta aquí es una canción: se guarda entera aunque la adelanten. */
    const val ENTERO_HASTA = 20L * 1024 * 1024

    /** Lo que falta poco para que llegue: no vale la pena pedirlo aparte. */
    const val CERCA = 256L * 1024
  }
}
