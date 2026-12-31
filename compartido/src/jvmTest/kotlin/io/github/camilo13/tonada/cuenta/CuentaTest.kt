package io.github.camilo13.tonada.cuenta

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.cuenta.google.DuenoDeCuenta
import io.github.camilo13.tonada.cuenta.google.PermisoDeGoogle
import io.github.camilo13.tonada.datos.Preferencias
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toPath

/** La cuenta entera en un aparato, contra el Google de mentira: entrar, ponerse al día sola, quedarse sin Wi-Fi y salir. */
class CuentaTest {
  private val google = GoogleDeMentira()
  private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val aparato = AparatoDeMentira("celular", AlmacenDeMentira(), Reloj())
  private val otro = AparatoDeMentira("pc", AlmacenDeMentira(), Reloj())
  private val datos = Files.createTempDirectory("tonada")
  private val preferencias = Preferencias(PreferenceDataStoreFactory.create(scope = alcance) { datos.resolve("a.preferences_pb").toFile() })
  private val preferenciasDelOtro = Preferencias(PreferenceDataStoreFactory.create(scope = alcance) { datos.resolve("b.preferences_pb").toFile() })
  @Volatile private var red = Red.LIBRE

  private class CajaDeMentira(var secreto: String? = null) : Caja {
    override suspend fun leer() = secreto

    override suspend fun guardar(secreto: String) {
      this.secreto = secreto
    }

    override suspend fun vaciar() {
      secreto = null
    }
  }

  private val caja = CajaDeMentira()

  /** La persona tarda en el navegador hasta que se diga. */
  private var seDemora: CompletableDeferred<Unit>? = null

  private fun cuenta(a: AparatoDeMentira = aparato, p: Preferencias = preferencias, c: Caja = caja, clave: ClaveDeGoogle = ClaveDeGoogle("cliente", "secreto")) =
    Cuenta(
      clave,
      DelAparato(
        a.nombre,
        a,
        c,
        object : Puerta {
          override suspend fun entrar(permiso: PermisoDeGoogle): String = google.larga.also { seDemora?.await() }
        },
        InternetDeJava(5_000),
        { red },
        a.disco,
        "/cache".toPath(),
        cadaMs = null,
      ),
      a.biblioteca,
      a.dao,
      p,
      alcance,
      google.direcciones,
      calmaMs = 50,
    )

  @AfterTest
  fun cerrar() {
    alcance.cancel()
    aparato.cerrar()
    otro.cerrar()
    google.close()
  }

  private suspend fun Cuenta.cuando(que: String, listo: (EstadoDeCuenta) -> Boolean): EstadoDeCuenta =
    try {
      withTimeout(20_000) { estado.first(listo) }
    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
      throw AssertionError("no llegó a: $que. Está en ${estado.value}", e)
    }

  private val enDrive
    get() = synchronized(google) { google.archivos.values.count { "cancion" in it.datos["appProperties"].toString() && !it.enPapelera } }

  @Test
  fun `se entra se pone al dia sola y al salir queda la musica`() = runBlocking {
    aparato.poner("Celos.opus")
    val c = cuenta()
    c.empezar()
    assertEquals(Fase.AFUERA, c.estado.value.fase)
    seDemora = CompletableDeferred()
    // Muchas veces: arrepentirse puede llegar antes de que empiece, o ya con la página abierta.
    repeat(300) {
      c.entrar()
      assertEquals(Fase.ENTRANDO, c.estado.value.fase)
      if (it % 3 == 0) Thread.sleep(1)
      c.dejarDeEntrar()
      c.cuando("arrepentirse") { e -> e.fase == Fase.AFUERA }
    }
    seDemora = null
    c.entrar()
    val e = c.cuando("subir la primera") { it.balance?.enLaCuenta == 1 && it.paso == null }
    assertEquals(DuenoDeCuenta("Ana", "ana@ejemplo.com", 16106127360, 1024), e.dueno)

    // Llega otra canción: sube sin que nadie toque nada.
    aparato.poner("Carmín.opus")
    c.cuando("subir la segunda") { it.balance?.enLaCuenta == 2 && it.paso == null }
    assertEquals(2, enDrive)

    // En otro aparato, con la misma cuenta.
    val d = cuenta(otro, preferenciasDelOtro, CajaDeMentira("larga"))
    assertTrue(d.sincronizar())
    assertEquals(setOf("Celos.opus", "Carmín.opus"), otro.canciones())
    otro.borrar("Celos.opus")
    assertTrue(d.sincronizar())
    assertEquals(1, d.estado.value.balance?.porBajar)
    d.traer()
    assertTrue(d.sincronizar())
    assertEquals(setOf("Celos.opus", "Carmín.opus"), otro.canciones())
    d.quitar(otro.cancion("Celos.opus").id)
    assertTrue(d.sincronizar())
    assertEquals(1, enDrive)

    d.salir()
    assertEquals(EstadoDeCuenta(Fase.AFUERA), d.estado.value)
    assertEquals(setOf("Celos.opus", "Carmín.opus"), otro.canciones())
    assertFalse(d.sincronizar())
    // Salir de uno no saca al otro.
    assertTrue(c.sincronizar())
  }

  @Test
  fun `sin wifi espera y con datos solo si se quiere`() = runBlocking {
    aparato.poner("Celos.opus")
    caja.secreto = "larga"
    red = Red.COBRA
    val c = cuenta()
    assertFalse(c.sincronizar())
    assertEquals(Motivo.SIN_WIFI, c.estado.value.aviso?.motivo)
    assertEquals(0, google.pedidos.size)
    preferencias.ponerReglasDeCuenta(ReglasDeCuenta(conDatos = true))
    assertTrue(c.sincronizar())
    assertNull(c.estado.value.aviso)
    assertEquals(1, enDrive)
  }

  @Test
  fun `al abrir muestra lo ultimo que supo aunque no haya internet`() = runBlocking {
    aparato.poner("Celos.opus")
    caja.secreto = "larga"
    assertTrue(cuenta().sincronizar())
    red = Red.NINGUNA
    val c = cuenta()
    c.empezar()
    val e = c.cuando("decir que no hay internet") { it.aviso?.motivo == Motivo.SIN_INTERNET && it.paso == null }
    assertEquals("ana@ejemplo.com", e.dueno?.correo)
    assertEquals(1, e.balance?.enLaCuenta)
    assertTrue(e.ultima > 0)
    // Quitó el permiso desde su cuenta de Google: sigue adentro, pero hay que entrar otra vez.
    red = Red.LIBRE
    google.llavesQueSirven.clear()
    google.permisoQuitado = true
    c.sincronizar()
    assertEquals(Motivo.SIN_PERMISO, c.estado.value.aviso?.motivo)
    google.permisoQuitado = false
    c.entrar()
    c.cuando("volver") { it.aviso == null && it.fase == Fase.ADENTRO && it.paso == null }
    Unit
  }

  @Test
  fun `si Tonada estrena clave se entra otra vez y todo vuelve a subir sin perder nada`() = runBlocking {
    aparato.poner("Celos.opus")
    aparato.poner("Carmín.opus")
    val celos = aparato.cancion("Celos.opus").id
    // El ♥ se le pone a lo que ya se ve en la pantalla, que se pone al día un instante después.
    aparato.biblioteca.vista.first { it?.cancion(celos) != null }
    assertTrue(aparato.biblioteca.alternarFavorita(celos))
    aparato.biblioteca.agregarALista(aparato.biblioteca.crearLista("Para el camino").id, listOf(celos))
    otro.poner("Mar.opus")
    caja.secreto = "larga"
    val cajaDelOtro = CajaDeMentira("larga")
    cuenta().let { c ->
      assertTrue(c.sincronizar())
      c.quitar(aparato.cancion("Carmín.opus").id)
      assertTrue(c.sincronizar())
    }
    assertTrue(cuenta(otro, preferenciasDelOtro, cajaDelOtro).sincronizar())
    assertEquals(setOf("Mar.opus", "Celos.opus"), otro.canciones())

    google.otraClave("nueva")
    val clave = ClaveDeGoogle("nueva", "secreto")
    val c = cuenta(clave = clave)
    val d = cuenta(otro, preferenciasDelOtro, cajaDelOtro, clave)
    for (x in listOf(c, d)) {
      assertFalse(x.sincronizar())
      // Con este motivo sale el botón de «Entrar otra vez».
      assertEquals(Fase.ADENTRO to Motivo.SIN_PERMISO, x.estado.value.let { it.fase to it.aviso?.motivo })
      x.entrar()
      x.cuando("volver a entrar") { it.aviso == null && it.fase == Fase.ADENTRO }
      assertTrue(x.sincronizar())
    }
    // Cada una una vez, sin la que se había quitado, y lo del otro llega aquí.
    assertEquals(2, enDrive)
    assertTrue(c.sincronizar())
    assertEquals(setOf("Celos.opus", "Carmín.opus", "Mar.opus"), aparato.canciones())
    for (a in listOf(aparato, otro)) {
      assertTrue(a.cancion("Celos.opus").favorita)
      assertEquals(listOf("Para el camino"), a.dao.listas().map { it.nombre })
      assertEquals(listOf(a.cancion("Celos.opus").id), a.dao.puestos().map { it.cancionId })
    }
  }

  @Test
  fun `sin la clave de Google no hay cuenta`() = runBlocking {
    caja.secreto = "larga"
    val c = cuenta(clave = ClaveDeGoogle("", ""))
    c.empezar()
    c.entrar()
    assertFalse(c.sincronizar())
    assertEquals(Fase.SIN_CLAVE, c.estado.value.fase)
  }
}
