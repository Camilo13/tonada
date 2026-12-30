package io.github.camilo13.tonada.datos

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** La biblioteca entera con una base de verdad (en memoria) y una música de mentira. */
class BibliotecaTest {
  private class Musica(var hay: List<Archivo>?) : MusicaDelAparato {
    override suspend fun leer() = hay

    override fun cambios(): Flow<Unit> = emptyFlow()
  }

  private val alcance = CoroutineScope(Dispatchers.Default)
  private val base = Room.inMemoryDatabaseBuilder<BaseTonada>().abrir(BundledSQLiteDriver())

  @AfterTest
  fun cerrar() {
    alcance.cancel()
    base.close()
  }

  private fun archivo(nombre: String, tamano: Long = 1000) =
    Archivo(null, "Música/", "$nombre.mp3", tamano, nombre, "X", null, 0, null, 200_000, 1000)

  private suspend fun Biblioteca.cuando(listo: (Vista) -> Boolean): Vista = vista.first { it != null && listo(it) }!!

  @Test
  fun `en el computador la cancion se reconoce por su carpeta y su nombre`() = runBlocking {
    val musica = Musica(listOf(archivo("Celos"), archivo("Carmín")))
    val b = Biblioteca(musica, base, alcance)
    b.sincronizar()
    val celos = b.cuando { it.canciones.size == 2 }.porTitulo[1]
    b.alternarFavorita(celos.id)
    b.cuando { it.favoritas.size == 1 }
    val lista = b.crearLista("Viaje")
    assertEquals(1, b.agregarALista(lista.id, listOf(celos.id, celos.id)))

    // Se le corrigieron las etiquetas (pesa distinto) y la otra se borró.
    musica.hay = listOf(archivo("Celos", tamano = 1234))
    b.sincronizar()
    val v = b.cuando { it.canciones.size == 1 }
    assertEquals(celos.id, v.favoritas.single().id)
    assertEquals(celos.id, v.listas.single().canciones.single().id)

    // Sin poder leer la carpeta (un disco desconectado) no se toca nada.
    musica.hay = null
    b.sincronizar()
    assertTrue(b.cancionesAhora().single { it.id == celos.id }.disponible)

    // La borrada vuelve: es la misma de antes.
    musica.hay = listOf(archivo("Celos", tamano = 1234), archivo("Carmín"))
    b.sincronizar()
    b.cuando { it.canciones.size == 2 }
    assertEquals(2, b.cancionesAhora().size)
  }
}
