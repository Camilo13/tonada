package io.github.camilo13.tonada.youtube

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.util.concurrent.atomic.AtomicLong
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BajadaPorPartesTest {
  @get:Rule val carpeta = TemporaryFolder()

  private val archivo = ByteArray(2_500) { (it % 251).toByte() }
  private val reloj = AtomicLong(1_000_000L)
  private var red = true

  /** Un YouTube de mentiras: da los pedazos que le piden y anota cuáles fueron, con qué dirección. */
  private inner class Servidor(
    val dicePeso: Boolean = true,
    /** Qué responder en el pedido número n (desde 1): un código o una falla de la red. */
    val antes: (n: Int, url: String) -> Unit = { _, _ -> },
    val cortarEnPrimero: Int? = null,
  ) {
    val pedidos = mutableListOf<Triple<String, Long, Long>>()

    fun abrir(url: String, desde: Long, hasta: Long): Trozo {
      val n = synchronized(pedidos) { pedidos += Triple(url, desde, hasta); pedidos.size }
      antes(n, url)
      val ultimo = minOf(hasta, archivo.size - 1L)
      var datos = if (desde >= archivo.size) ByteArray(0) else archivo.copyOfRange(desde.toInt(), ultimo.toInt() + 1)
      if (cortarEnPrimero != null && n == 1) datos = datos.copyOf(minOf(cortarEnPrimero, datos.size))
      val peso = if (dicePeso) archivo.size.toLong() else null
      return object : Trozo {
        override val datos: InputStream = ByteArrayInputStream(datos)
        override val total = peso

        override fun close() {}
      }
    }
  }

  private val pista = Pista("https://a/1", 2_500, opus = true, kbps = 160)

  private fun bajada(s: Servidor, partes: Int = 1, renovar: (Pista) -> Pista = { Pista("https://a/nueva", 2_500, true, 160) }) =
    BajadaPorPartes(s::abrir, renovar, { red }, reloj::get, { reloj.addAndGet(it) }, partes = partes, trozo = 1_000)

  private fun destino() = File(carpeta.root, "audio.webm")

  @Test
  fun `baja el archivo entero con tres partes a la vez`() {
    val s = Servidor()
    val avances = mutableListOf<Long>()
    bajada(s, partes = 3).bajar(pista, destino(), { true }, { hechos, _ -> synchronized(avances) { avances += hechos } })
    assertArrayEquals(archivo, destino().readBytes())
    assertEquals(setOf(0L to 999L, 1_000L to 1_999L, 2_000L to 2_499L), s.pedidos.map { it.second to it.third }.toSet())
    assertEquals(2_500L, avances.max())
  }

  @Test
  fun `sin saber cuanto pesa lo dice el primer pedazo`() {
    val s = Servidor()
    bajada(s, partes = 3).bajar(pista.copy(bytes = null), destino(), { true }, { _, _ -> })
    assertArrayEquals(archivo, destino().readBytes())
    assertEquals(0L to 999L, s.pedidos.first().let { it.second to it.third })
  }

  @Test
  fun `si YouTube rechaza la direccion pide otra y sigue donde iba`() {
    val s = Servidor(antes = { n, _ -> if (n == 2) throw ConexionHttp.CodigoHttp(403) })
    var renovadas = 0
    bajada(s) {
        renovadas++
        Pista("https://a/nueva", 2_500, true, 160)
      }
      .bajar(pista, destino(), { true }, { _, _ -> })
    assertArrayEquals(archivo, destino().readBytes())
    assertEquals(1, renovadas)
    // El segundo pedazo se volvió a pedir, ya con la dirección nueva.
    assertEquals(Triple("https://a/nueva", 1_000L, 1_999L), s.pedidos[2])
  }

  @Test
  fun `si sigue rechazando despues de dos direcciones nuevas se rinde`() {
    val s = Servidor(antes = { n, _ -> if (n >= 2) throw ConexionHttp.CodigoHttp(403) })
    var renovadas = 0
    val e =
      assertThrows(NoSePudo::class.java) {
        bajada(s) {
            renovadas++
            Pista("https://a/$renovadas", 2_500, true, 160)
          }
          .bajar(pista, destino(), { true }, { _, _ -> })
      }
    assertEquals(Motivo.CAMBIO, e.motivo)
    assertEquals(2, renovadas)
  }

  @Test
  fun `una direccion nueva de otro archivo no se mezcla`() {
    val s = Servidor(antes = { n, _ -> if (n == 2) throw ConexionHttp.CodigoHttp(403) })
    val e = assertThrows(NoSePudo::class.java) { bajada(s) { Pista("https://a/nueva", 3_000, true, 160) }.bajar(pista, destino(), { true }, { _, _ -> }) }
    assertEquals(Motivo.CAMBIO, e.motivo)
  }

  @Test
  fun `con red y la conexion cortada sigue intentando y avisa que esta lenta`() {
    val s = Servidor(antes = { n, _ -> if (n in 2..4) throw IOException("Se cortó") })
    val avisos = mutableListOf<Boolean>()
    bajada(s).bajar(pista, destino(), { true }, { _, _ -> }, { avisos += it })
    assertArrayEquals(archivo, destino().readBytes())
    assertEquals(listOf(true, false), avisos)
  }

  @Test
  fun `YouTube ocupado es como una conexion lenta`() {
    val s = Servidor(antes = { n, _ -> if (n == 1) throw ConexionHttp.CodigoHttp(503) })
    bajada(s).bajar(pista, destino(), { true }, { _, _ -> })
    assertArrayEquals(archivo, destino().readBytes())
  }

  @Test
  fun `un pedazo que llega corto se completa`() {
    val s = Servidor(cortarEnPrimero = 300)
    bajada(s).bajar(pista, destino(), { true }, { _, _ -> })
    assertArrayEquals(archivo, destino().readBytes())
    assertEquals(Triple("https://a/1", 300L, 999L), s.pedidos[1])
  }

  @Test
  fun `sin red espera un rato y si no vuelve es sin internet`() {
    val s =
      Servidor(
        antes = { _, _ ->
          red = false
          throw IOException("Sin red")
        }
      )
    val inicio = reloj.get()
    val e = assertThrows(NoSePudo::class.java) { bajada(s).bajar(pista, destino(), { true }, { _, _ -> }) }
    assertEquals(Motivo.SIN_INTERNET, e.motivo)
    assertTrue(reloj.get() - inicio >= Paciencia.ESPERA_RED_MS)
  }

  @Test
  fun `si la red vuelve sigue sola`() {
    val s =
      Servidor(
        antes = { n, _ ->
          if (n == 2) {
            red = false
            throw IOException("Sin red")
          }
        }
      )
    // La red vuelve a los 5 s.
    val b =
      BajadaPorPartes(
        s::abrir,
        { it },
        { red || reloj.get() > 1_005_000L },
        reloj::get,
        { reloj.addAndGet(it) },
        partes = 1,
        trozo = 1_000,
      )
    b.bajar(pista, destino(), { true }, { _, _ -> })
    assertArrayEquals(archivo, destino().readBytes())
  }

  @Test
  fun `con red pero sin que llegue nada en dos minutos es conexion lenta`() {
    val s = Servidor(antes = { _, _ -> throw IOException("Nada") })
    val inicio = reloj.get()
    val e = assertThrows(NoSePudo::class.java) { bajada(s).bajar(pista, destino(), { true }, { _, _ -> }) }
    assertEquals(Motivo.LENTA, e.motivo)
    assertTrue(reloj.get() - inicio >= Paciencia.SIN_AVANZAR_MS)
  }

  @Test
  fun `si cancelan para`() {
    val s = Servidor()
    var pedidos = 0
    assertThrows(InterruptedIOException::class.java) { bajada(s, partes = 3).bajar(pista, destino(), { pedidos++ < 2 }, { _, _ -> }) }
  }

  @Test
  fun `si una parte falla del todo paran las demas`() {
    val s = Servidor(antes = { _, url -> if (url == "https://a/1") throw ConexionHttp.CodigoHttp(404) })
    val e = assertThrows(NoSePudo::class.java) { bajada(s, partes = 3) { throw NoSePudo(Motivo.NO_SE_PUEDE) }.bajar(pista, destino(), { true }, { _, _ -> }) }
    assertEquals(Motivo.NO_SE_PUEDE, e.motivo)
  }

  @Test
  fun `tras mucho rato sin pedir nada una falla no es conexion lenta`() {
    // Como el reproductor en pausa: lo último que llegó fue hace 5 minutos.
    val ultimo = reloj.get()
    reloj.addAndGet(5 * 60_000L)
    val p = Paciencia({ true }, { ultimo }, { true }, reloj::get, { reloj.addAndGet(it) })
    p.trasFalla(IOException("Se cerró la conexión"))
    p.trasFalla(IOException("Otra vez"))
  }
}
