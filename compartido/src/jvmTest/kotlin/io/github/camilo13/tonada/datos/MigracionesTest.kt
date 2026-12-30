package io.github.camilo13.tonada.datos

import androidx.room3.Room
import androidx.room3.testing.MigrationTestHelper
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.deleteIfExists
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule

/** Lo que nadie quiere perder al actualizar: los ♥, los conteos, los nombres cambiados y las listas. */
class MigracionesTest {
  private val archivo: Path = Files.createTempDirectory("tonada").resolve("tonada.db")

  @get:Rule
  val ayuda = MigrationTestHelper(Path.of("schemas"), archivo, BundledSQLiteDriver(), BaseTonada::class, { ConstructorDeBase.initialize() }, emptyList())

  private suspend fun SQLiteConnection.conDatos() {
    execSQL(
      "INSERT INTO canciones (id, mediaStoreId, rutaRelativa, nombreArchivo, tamano, titulo, artista, album, albumId, pista, duracionMs, agregada, origen, editada, favorita, favoritaEn, reproducciones, ultimaVez, disponible) VALUES " +
        "('a', 71, 'Music/Tonada/', 'Celos.opus', 4000, 'Celos', 'Fantasmas', 'Caramelo', 9, 3, 185000, 1000, 'celular', 1, 1, 2000, 12, 3000, 1), " +
        "('b', NULL, 'Snaptube/', 'Perdida.mp3', 5000, 'Perdida', 'X', NULL, 0, NULL, 200000, 1500, 'celular', 0, 1, 2500, 4, 3500, 0)"
    )
    execSQL("INSERT INTO listas (id, nombre, creada) VALUES ('l', 'Viaje', 10)")
    execSQL("INSERT INTO lista_canciones (listaId, posicion, cancionId) VALUES ('l', 0, 'b'), ('l', 1, 'a')")
  }

  private suspend fun revisar() {
    val base = Room.databaseBuilder<BaseTonada>(archivo.toString()).abrir(BundledSQLiteDriver())
    try {
      val porId = base.canciones().todasAhora().associateBy { it.id }
      assertEquals(
        Cancion("a", 71, "Music/Tonada/", "Celos.opus", 4000, "Celos", "Fantasmas", "Caramelo", 9, 3, 185_000, 1000, "celular", true, true, 2000, 12, 3000, true),
        porId["a"],
      )
      // La que ya no tiene archivo conserva lo suyo, para cuando vuelva.
      val b = porId.getValue("b")
      assertFalse(b.disponible)
      assertNull(b.numero)
      assertTrue(b.favorita)
      assertEquals(4, b.reproducciones)
      assertEquals(listOf("b", "a"), base.listas().puestos().first().map { it.cancionId })
    } finally {
      base.close()
    }
  }

  @Test
  fun `de la 2 a la 3 no se pierde nada`() = runTest {
    ayuda.createDatabase(2).apply {
      conDatos()
      execSQL("INSERT INTO en_youtube (cancionId, video, buscada) VALUES ('a', '_TrlDpMvn0Q', 5)")
      close()
    }
    ayuda.runMigrationsAndValidate(3, MIGRACIONES.toList()).close()
    revisar()
  }

  @Test
  fun `de la 3 a la 4 las listas conservan su orden y nada figura en la cuenta`() = runTest {
    ayuda.createDatabase(2).apply {
      conDatos()
      close()
    }
    ayuda.runMigrationsAndValidate(3, MIGRACIONES.toList()).close()
    ayuda.runMigrationsAndValidate(4, MIGRACIONES.toList()).close()
    revisar()
    val base = Room.databaseBuilder<BaseTonada>(archivo.toString()).abrir(BundledSQLiteDriver())
    try {
      assertEquals(listOf("b" to 0L, "a" to 1L), base.listas().puestos().first().map { it.cancionId to it.agregada })
      assertTrue(base.cuenta().enCuenta().isEmpty())
    } finally {
      base.close()
    }
  }

  @Test
  fun `desde la primera version tampoco`() = runTest {
    ayuda.createDatabase(1).apply {
      conDatos()
      close()
    }
    // Como en el celular: la app nueva abre la base vieja y la pone al día sola.
    revisar()
  }
}
