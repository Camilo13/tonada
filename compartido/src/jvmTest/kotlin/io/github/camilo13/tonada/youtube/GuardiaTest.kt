package io.github.camilo13.tonada.youtube

import java.io.InterruptedIOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardiaTest {
  /** Un reloj de mentiras: dormir lo adelanta, así las pruebas no esperan de verdad. */
  private var ahora = 1_000_000L
  private var dormido = 0L
  private val guardia =
    Guardia(reloj = { ahora }, monotono = { ahora }) { ms ->
      dormido += ms
      ahora += ms
    }

  @Test
  fun `entre dos lecturas pasa al menos segundo y medio`() {
    guardia.turno(Prioridad.ESCUCHAR)
    assertEquals(0L, dormido)
    var avisado: Long? = null
    guardia.turno(Prioridad.ESCUCHAR) { avisado = it }
    assertEquals(RitmoDeLecturas.ESPACIO_MS, dormido)
    assertEquals(RitmoDeLecturas.ESPACIO_MS, avisado)
  }

  @Test
  fun `muchas seguidas esperan a que salga la mas vieja de los dos minutos`() {
    val primera = ahora
    repeat(5) { guardia.turno(Prioridad.ESCUCHAR) }
    guardia.turno(Prioridad.ESCUCHAR)
    assertTrue("esperó hasta ${ahora - primera}", ahora >= primera + RitmoDeLecturas.VENTANA_CORTA_MS)
  }

  @Test
  fun `dejar lista la siguiente no espera si no hay lugar`() {
    guardia.turno(Prioridad.ESCUCHAR)
    ahora += 5_000
    guardia.turno(Prioridad.PREVIA)
    ahora += 5_000
    // Dos en dos minutos: la siguiente se deja para después.
    assertThrows(SinTurno::class.java) { guardia.turno(Prioridad.PREVIA) }
    // Lo que pide la persona sí tiene lugar.
    guardia.turno(Prioridad.ESCUCHAR)
    assertEquals(0L, dormido)
  }

  @Test
  fun `dejar lista la siguiente tampoco espera el segundo y medio`() {
    guardia.turno(Prioridad.ESCUCHAR)
    assertThrows(SinTurno::class.java) { guardia.turno(Prioridad.PREVIA) }
  }

  @Test
  fun `bajar deja lugar para escuchar`() {
    repeat(4) { guardia.turno(Prioridad.BAJAR) }
    val antes = ahora
    // Cuatro bajadas en dos minutos: la quinta espera, pero escuchar todavía no.
    guardia.turno(Prioridad.ESCUCHAR)
    assertTrue(ahora - antes <= RitmoDeLecturas.ESPACIO_MS)
  }

  @Test
  fun `si YouTube pide comprobar no se le pregunta nada por 10 minutos`() {
    val hasta = guardia.pidioComprobar()
    assertEquals(ahora + 10 * 60_000L, hasta)
    assertEquals(hasta, guardia.pausaHasta())
    val e = assertThrows(NoSePudo::class.java) { guardia.turno(Prioridad.ESCUCHAR) }
    assertEquals(Motivo.ROBOT, e.motivo)
    assertEquals(hasta, (e.cause as EnPausa).hasta)
    // Ni bajar ni dejar lista la siguiente.
    assertThrows(NoSePudo::class.java) { guardia.turno(Prioridad.PREVIA) }
    ahora = hasta
    assertNull(guardia.pausaHasta())
    guardia.turno(Prioridad.ESCUCHAR)
  }

  @Test
  fun `si se repite la pausa es mas larga y con seis horas tranquilas se olvida`() {
    val inicio = ahora
    assertEquals(inicio + 10 * 60_000L, guardia.pidioComprobar())
    // Pedirla otra vez durante la pausa no la alarga.
    assertEquals(inicio + 10 * 60_000L, guardia.pidioComprobar())
    ahora = inicio + 11 * 60_000L
    assertEquals(ahora + 30 * 60_000L, guardia.pidioComprobar())
    ahora += 31 * 60_000L
    assertEquals(ahora + 60 * 60_000L, guardia.pidioComprobar())
    ahora += 61 * 60_000L
    assertEquals(ahora + 60 * 60_000L, guardia.pidioComprobar())
    ahora += RitmoDeLecturas.OLVIDO_MS + 1
    assertEquals(ahora + 10 * 60_000L, guardia.pidioComprobar())
  }

  @Test
  fun `cada pausa nueva se avisa para guardarla`() {
    val guardadas = mutableListOf<EstadoDeGuardia>()
    guardia.alCambiar = { guardadas += it }
    val hasta = guardia.pidioComprobar()
    guardia.pidioComprobar()
    assertEquals(listOf(EstadoDeGuardia(hasta, 1, ahora)), guardadas)
  }

  @Test
  fun `la pausa guardada sigue al volver a abrir`() {
    val hasta = guardia.pidioComprobar()
    val texto = guardia.estado.comoTexto()
    val otra = Guardia(reloj = { ahora }, monotono = { ahora })
    otra.cargar(EstadoDeGuardia.deTexto(texto))
    assertEquals(hasta, otra.pausaHasta())
  }

  @Test
  fun `lo guardado no pisa una pausa mas nueva`() {
    val vieja = EstadoDeGuardia(pausaHasta = ahora - 1, pausas = 1, ultimaPausa = ahora - 20 * 60_000L)
    val hasta = guardia.pidioComprobar()
    guardia.cargar(vieja)
    assertEquals(hasta, guardia.pausaHasta())
  }

  @Test
  fun `lo que no tiene la forma de siempre se toma como sin pausa`() {
    assertEquals(EstadoDeGuardia(), EstadoDeGuardia.deTexto(null))
    assertEquals(EstadoDeGuardia(), EstadoDeGuardia.deTexto("hola"))
    assertEquals(EstadoDeGuardia(), EstadoDeGuardia.deTexto("1,2"))
    assertEquals(EstadoDeGuardia(), EstadoDeGuardia.deTexto("1,-2,3"))
    assertEquals(EstadoDeGuardia(5, 2, 3), EstadoDeGuardia.deTexto("5,2,3"))
  }

  @Test
  fun `si cancelan mientras espera sale sin contar`() {
    val g = Guardia(reloj = { ahora }, monotono = { ahora }) { throw InterruptedException() }
    g.turno(Prioridad.ESCUCHAR)
    assertThrows(InterruptedIOException::class.java) { g.turno(Prioridad.ESCUCHAR) }
    Thread.interrupted()
    // La que se canceló no se contó: la siguiente solo espera el segundo y medio de la primera.
    ahora += RitmoDeLecturas.ESPACIO_MS
    g.turno(Prioridad.ESCUCHAR)
  }

  @Test
  fun `lo que no llego a YouTube no gasta el turno`() {
    val primera = guardia.turno(Prioridad.ESCUCHAR)
    guardia.devolver(primera)
    // Sin la primera, la segunda no espera el segundo y medio.
    guardia.turno(Prioridad.ESCUCHAR)
    assertEquals(0L, dormido)
  }

  @Test
  fun `si se corrige la hora del celular hacia atras no se queda esperando`() {
    ahora = 1_700_000_000_000L
    var monotono = 0L
    val g = Guardia(reloj = { ahora }, monotono = { monotono }) { monotono += it }
    g.turno(Prioridad.ESCUCHAR)
    monotono += 2_000
    // La hora del celular se atrasa una hora: el ritmo no cambia.
    ahora -= 60 * 60_000L
    val antes = monotono
    g.turno(Prioridad.ESCUCHAR)
    assertEquals(antes, monotono)
  }
}
