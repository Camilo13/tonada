package io.github.camilo13.tonada.inicio

import io.github.camilo13.tonada.youtube.BuscadorEnLinea
import io.github.camilo13.tonada.youtube.Descubrir
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class ExplorarTest {
  @Test
  fun `con la pausa de la guardia no se le pide nada a youtube`() = runBlocking {
    val e = Explorar(BuscadorEnLinea(), Descubrir(), enPausa = { true })
    for (pedir in listOf<suspend () -> Any>({ e.rincon(GENEROS[0]) }, { e.canciones(MOMENTOS[0]) }, { e.artista("Alzate") }, { e.lista("https://x") }, { e.mezcla("abc") })) {
      try {
        pedir()
        fail("debió parar por la pausa")
      } catch (n: NoSePudo) {
        assertEquals(Motivo.ROBOT, n.motivo)
      }
    }
  }
}
