package io.github.camilo13.tonada.youtube

import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.io.RandomAccessFile
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Qué hacer cuando un pedido a internet falla a la mitad. Sin Android, para probarlo en el
 * computador.
 * - Si Android dice que no hay red, se espera hasta 20 s a que vuelva (el Wi-Fi a veces se cae
 *   un momento); si no vuelve, es «sin internet».
 * - Si hay red, la conexión está lenta o se cortó: se vuelve a intentar, esperando 1, 2, 4 y
 *   hasta 8 s entre intentos, hasta que pasen 2 minutos fallando sin que llegue nada. Se cuenta
 *   desde la primera falla: tras una pausa larga (sin pedir nada), una falla no es «lenta».
 */
class Paciencia(
  private val hayRed: () -> Boolean,
  /** Cuándo llegó algo por última vez (la hora de [reloj]). */
  private val ultimoAvance: () -> Long,
  private val seguir: () -> Boolean = { true },
  private val reloj: () -> Long = System::currentTimeMillis,
  private val dormir: (Long) -> Unit = Thread::sleep,
) {
  private var seguidas = 0

  /** Cuándo empezaron las fallas seguidas de ahora, o null si no hay. */
  private var desde: Long? = null

  /** Llegó algo: los próximos intentos vuelven a esperar poco. */
  fun avanzo() {
    seguidas = 0
    desde = null
  }

  /**
   * Tras una falla de la red: vuelve cuando vale la pena intentar otra vez, o lanza NoSePudo
   * (SIN_INTERNET o LENTA). [alTardar] se llama antes de esperar con red, para avisar.
   */
  fun trasFalla(e: IOException, alTardar: () -> Unit = {}) {
    if (cancelado(e)) throw InterruptedIOException("Cancelado")
    if (!hayRed()) {
      val limite = reloj() + ESPERA_RED_MS
      while (!hayRed()) {
        if (reloj() >= limite) throw NoSePudo(Motivo.SIN_INTERNET, e)
        pausa(PASO_MS)
      }
      return
    }
    val ahora = reloj()
    val primera = desde ?: ahora.also { desde = it }
    // Si entretanto llegó algo por otro lado (otra parte de la bajada), se cuenta desde ahí.
    if (ahora - maxOf(primera, ultimoAvance()) >= SIN_AVANZAR_MS) throw NoSePudo(Motivo.LENTA, e)
    alTardar()
    pausa(minOf(1_000L shl minOf(seguidas++, 3), 8_000L))
  }

  /** Duerme [ms] mirando cada medio segundo si cancelaron. */
  fun pausa(ms: Long) {
    val hasta = reloj() + ms
    while (true) {
      if (!seguir()) throw InterruptedIOException("Cancelado")
      val falta = hasta - reloj()
      if (falta <= 0) return
      try {
        dormir(minOf(falta, PASO_MS))
      } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        throw InterruptedIOException("Cancelado")
      }
    }
  }

  /** Lo cortaron a propósito (tocaron «Cancelar» o «Siguiente»): no se vuelve a intentar. Un tiempo agotado sí. */
  private fun cancelado(e: IOException) = !seguir() || Thread.currentThread().isInterrupted || (e is InterruptedIOException && e !is SocketTimeoutException)

  companion object {
    const val ESPERA_RED_MS = 20_000L
    const val SIN_AVANZAR_MS = 2 * 60_000L
    private const val PASO_MS = 500L
  }
}

/**
 * Baja el audio de una canción a un archivo, con [partes] pedazos a la vez (como la app de
 * NewPipe): YouTube da cada conexión a su ritmo, y tres juntas llegan antes. Cada pedazo es de
 * [trozo] bytes; cada parte toma el siguiente que falte. Bloquea: se llama fuera del hilo
 * principal. Sin Android, para probarlo en el computador.
 *
 * - Si YouTube rechaza la dirección (403, 404 o 410: venció, o el celular cambió de red), se pide
 *   una nueva con [renovar] y se sigue desde donde iba. Hasta 2 veces.
 * - Si la red falla, lo decide [Paciencia]: «sin internet» solo si Android dice que no hay red.
 */
class BajadaPorPartes(
  private val abrir: (url: String, desde: Long, hasta: Long) -> Trozo,
  private val renovar: (Pista) -> Pista,
  private val hayRed: () -> Boolean,
  private val reloj: () -> Long = System::currentTimeMillis,
  private val dormir: (Long) -> Unit = Thread::sleep,
  private val partes: Int = PARTES,
  private val trozo: Long = TROZO,
) {
  /**
   * Baja [pista] a [destino]. [seguir] se mira a cada rato: si da false (cancelaron), para y lanza
   * InterruptedIOException. [alAvanzar] dice cuánto lleva; [alTardar] avisa con true cuando la
   * conexión está lenta y se sigue intentando, y con false cuando vuelve a llegar. Si no se pudo,
   * lanza NoSePudo.
   */
  fun bajar(pista: Pista, destino: File, seguir: () -> Boolean, alAvanzar: (bajados: Long, total: Long?) -> Unit, alTardar: (Boolean) -> Unit = {}) {
    RandomAccessFile(destino, "rw").use { archivo ->
      archivo.setLength(0)
      Trabajo(pista, archivo.channel, seguir, alAvanzar, alTardar).correr()
    }
  }

  private inner class Trabajo(
    @Volatile var pista: Pista,
    val canal: FileChannel,
    val seguirAfuera: () -> Boolean,
    val alAvanzar: (Long, Long?) -> Unit,
    val alTardar: (Boolean) -> Unit,
  ) {
    @Volatile var total: Long? = pista.bytes
    val hechos = AtomicLong(0)
    val ultimoAvance = AtomicLong(reloj())
    val siguiente = AtomicInteger(0)
    @Volatile var parar = false
    var tardando = false
    var renovaciones = 0
    var falla: Throwable? = null

    /** Aparte del resto: mientras se pide la dirección nueva, las otras partes siguen contando. */
    val llaveDeRenovar = Any()

    fun seguir() = !parar && seguirAfuera()

    fun correr() {
      // Sin saber cuánto pesa, el primer pedazo lo dice; después van las partes con el resto.
      if (total == null) {
        siguiente.set(1)
        bajarParte(0, Paciencia(hayRed, ultimoAvance::get, ::seguir, reloj, dormir))
      }
      val t = total ?: throw NoSePudo(Motivo.CAMBIO)
      if (t > MAXIMO_BYTES) throw NoSePudo(Motivo.NO_SE_PUEDE)
      if (t == 0L) throw NoSePudo(Motivo.CAMBIO)
      val cuantas = ((t + trozo - 1) / trozo).toInt()
      val ayudantes = (1 until minOf(partes, cuantas)).map { n -> Thread({ trabajar(cuantas) }, "TonadaBajada-$n").also { it.start() } }
      trabajar(cuantas)
      var interrumpido = false
      for (h in ayudantes) {
        while (h.isAlive) {
          try {
            h.join()
          } catch (_: InterruptedException) {
            // Cancelaron: se avisa a las otras partes y se espera a que suelten el archivo.
            interrumpido = true
            parar = true
            ayudantes.forEach { it.interrupt() }
          }
        }
      }
      if (interrumpido) {
        Thread.currentThread().interrupt()
        throw InterruptedIOException("Cancelado")
      }
      falla?.let { throw it }
      if (!seguirAfuera()) throw InterruptedIOException("Cancelado")
    }

    /** Toma pedazos hasta que no queden. Si uno falla del todo, paran todas. */
    fun trabajar(cuantas: Int) {
      val paciencia = Paciencia(hayRed, ultimoAvance::get, ::seguir, reloj, dormir)
      try {
        while (seguir()) {
          val i = siguiente.getAndIncrement()
          if (i >= cuantas) return
          bajarParte(i, paciencia)
        }
      } catch (e: Throwable) {
        synchronized(this) { if (falla == null) falla = e }
        parar = true
      }
    }

    fun bajarParte(i: Int, paciencia: Paciencia) {
      val finDeParte = (i + 1) * trozo
      var pos = i * trozo
      val buffer = ByteArray(64 * 1024)
      while (true) {
        val fin = total?.let { minOf(finDeParte, it) } ?: finDeParte
        if (pos >= fin) return
        if (!seguir()) throw InterruptedIOException("Cancelado")
        val usada = pista
        val antes = pos
        try {
          abrir(usada.url, pos, fin - 1).use { pedazo ->
            if (total == null) total = pedazo.total
            val hasta = total?.let { minOf(finDeParte, it) } ?: finDeParte
            while (pos < hasta) {
              val n = pedazo.datos.read(buffer, 0, minOf(buffer.size.toLong(), hasta - pos).toInt())
              if (n < 0) break
              escribir(buffer, n, pos)
              pos += n
              avanzo(n.toLong(), paciencia)
              if (!seguir()) throw InterruptedIOException("Cancelado")
            }
          }
          // Llegó más corto: se pide lo que falta. Si no llegó nada, es como un corte. Sin saber
          // cuánto pesaba, un primer pedazo corto es el archivo entero.
          if (pos == antes) paciencia.trasFalla(IOException("Pedazo vacío")) { tardar(true) }
          else if (total == null && pos < finDeParte) {
            total = pos
            return
          }
        } catch (e: ConexionHttp.CodigoHttp) {
          when (e.codigo) {
            403, 404, 410 -> renovarDesde(usada)
            416 -> if (total != null && pos >= total!!) return else throw NoSePudo(Motivo.CAMBIO, e)
            // YouTube ocupado o pidiendo calma: como una conexión lenta.
            200, 408, 429, in 500..599 -> paciencia.trasFalla(e) { tardar(true) }
            else -> throw NoSePudo(Motivo.CAMBIO, e)
          }
        } catch (e: NoSePudo) {
          throw e
        } catch (e: IOException) {
          paciencia.trasFalla(e) { tardar(true) }
        }
      }
    }

    fun escribir(buffer: ByteArray, n: Int, pos: Long) {
      val b = ByteBuffer.wrap(buffer, 0, n)
      var donde = pos
      while (b.hasRemaining()) donde += canal.write(b, donde)
    }

    fun avanzo(n: Long, paciencia: Paciencia) {
      paciencia.avanzo()
      ultimoAvance.set(reloj())
      val llevamos = hechos.addAndGet(n)
      synchronized(this) {
        if (tardando) {
          tardando = false
          alTardar(false)
        }
        alAvanzar(llevamos, total)
      }
    }

    fun tardar(si: Boolean) {
      synchronized(this) {
        if (tardando == si) return
        tardando = si
        alTardar(si)
      }
    }

    /** La dirección que se usó ya no sirve: se pide otra, salvo que otra parte ya lo hizo. */
    fun renovarDesde(usada: Pista) {
      synchronized(llaveDeRenovar) {
        if (pista !== usada) return
        if (++renovaciones > RENOVACIONES) throw NoSePudo(Motivo.CAMBIO)
        val nueva = renovar(usada)
        // Otro archivo del mismo video (otro formato u otro tamaño) revolvería el audio.
        val t = total
        if (nueva.opus != usada.opus || (t != null && nueva.bytes != null && nueva.bytes != t)) throw NoSePudo(Motivo.CAMBIO)
        pista = nueva
      }
    }
  }

  companion object {
    const val PARTES = 3

    /** 1 MB por pedido: rápido y sin que YouTube lo frene. */
    const val TROZO = 1024L * 1024

    const val RENOVACIONES = 2

    /** Un mix de tres horas en Opus pesa unos 200 MB. */
    const val MAXIMO_BYTES = 600L * 1024 * 1024
  }
}
