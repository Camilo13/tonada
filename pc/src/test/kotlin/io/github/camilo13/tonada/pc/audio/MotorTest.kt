package io.github.camilo13.tonada.pc.audio

import io.github.camilo13.tonada.pc.ParlantesDeMentira
import io.github.camilo13.tonada.pc.esperar
import io.github.camilo13.tonada.pc.sonido
import io.github.camilo13.tonada.reproductor.Aviso
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals

class MotorTest {
  private val avisos = CopyOnWriteArrayList<Aviso>()

  /** Unos audífonos que se desconectan en el tercer pedazo. */
  private class SeDesconectan(private val otros: Salida = ParlantesDeMentira()) : Salida by otros {
    private var van = 0

    override fun escribir(sonido: ByteArray) = if (++van > 2) throw SinSonido() else otros.escribir(sonido)
  }

  @Test
  fun `si desconectan los audifonos sigue por los parlantes`() {
    val parlantes = ParlantesDeMentira()
    val salidas = ArrayDeque(listOf(SeDesconectan(), parlantes))
    Motor({ salidas.removeFirst() }, avisos::add).use { m ->
      m.abrir(sonido("wav"), 0, sonar = true)
      esperar("terminar la canción") { avisos.isNotEmpty() }
      assertEquals(listOf<Aviso>(Aviso.Termino(1)), avisos.toList())
      assertEquals(true, parlantes.bytes > 300_000)
    }
  }

  @Test
  fun `sin parlantes avisa y se queda quieta y no pasa las canciones`() {
    Motor({ throw SinSonido() }, avisos::add).use { m ->
      m.abrir(sonido("wav"), 0, sonar = true)
      esperar("el aviso") { avisos.isNotEmpty() }
      Thread.sleep(200)
      assertEquals(listOf<Aviso>(Motor.SIN_PARLANTES), avisos.toList())
    }
  }

  @Test
  fun `los avisos dicen de cual cancion son`() {
    Motor({ ParlantesDeMentira() }, avisos::add).use { m ->
      m.abrir(sonido("wav").resolveSibling("no-existe.mp3"), 0, sonar = true)
      m.abrir(sonido("mp3"), 0, sonar = true)
      esperar("los dos avisos") { avisos.size == 2 }
      assertEquals(listOf(Aviso.NoSuena(1), Aviso.Termino(2)), avisos.toList())
    }
  }
}
