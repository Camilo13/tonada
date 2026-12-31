package io.github.camilo13.tonada.cuenta

import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.cuenta.google.DuenoDeCuenta
import io.github.camilo13.tonada.cuenta.google.GoogleDrive
import io.github.camilo13.tonada.cuenta.google.PermisoDeGoogle
import java.net.URI
import java.net.URLDecoder
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okio.Buffer

/** La conexión de verdad (HTTP, OAuth y la API de Drive) contra un Google de mentira en este computador. */
class GoogleDriveTest {
  private val google = GoogleDeMentira()
  private var hora = 1_000_000L
  private var larga: String? = "larga"
  private val permiso = PermisoDeGoogle(InternetDeJava(5_000), ClaveDeGoogle("cliente", "secreto"), google.direcciones, { hora }) { larga }
  private val drive = GoogleDrive(InternetDeJava(5_000), permiso, google.direcciones, esperaMs = 5)

  @AfterTest fun cerrar() = google.close()

  private val audio = Random(1).nextBytes(900_000)

  private fun cancion(id: String = "a", bytes: ByteArray = audio, nombre: String = "Celos ñandú.opus") =
    PorSubir(id, nombre, Buffer().write(bytes).sha256().hex(), bytes.size.toLong()) { Buffer().write(bytes) }

  private suspend fun bajar(g: Guardado, desde: Long = 0) = Buffer().also { drive.bajar(g, desde, it) {} }.readByteArray()

  private suspend fun motivoDe(hacer: suspend () -> Unit) = assertFailsWith<FallaDeCuenta> { hacer() }.motivo

  /** El navegador: hace lo que haría la persona y vuelve a la dirección que dijo Tonada. */
  private fun navegador(responder: (Map<String, String>) -> Unit): (String) -> Unit = { url ->
    val q = URI(url).rawQuery.split('&').associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
    assertEquals("code", q["response_type"])
    assertEquals("S256", q["code_challenge_method"])
    assertEquals("https://www.googleapis.com/auth/drive.file", q["scope"])
    google.reto = q["code_challenge"]
    thread(isDaemon = true) { responder(q) }
  }

  private fun abrir(url: String): String = URI(url).toURL().openConnection().let { c -> (c as java.net.HttpURLConnection).run { (if (responseCode >= 400) errorStream else inputStream).readBytes().decodeToString() } }

  @Test
  fun `entra por el navegador y no le cree a cualquiera que llame`() = runBlocking {
    var final = ""
    val puerta =
      PuertaDelNavegador(
        navegador { q ->
          val a = q.getValue("redirect_uri")
          abrir("$a/favicon.ico")
          assertFalse("Listo" in abrir("$a/?code=robado&state=inventado"))
          abrir("$a/?state=${q["state"]}&code=el%2Fc%C3%B3digo&scope=x").also { final = it }
        },
        volver = "tonada://cuenta",
      )
    assertEquals("larga", puerta.entrar(permiso))
    // La primera llave ya quedó: no hace falta pedir otra.
    drive.listar()
    assertEquals(1, google.pedidos.count { it == "POST /token" })
    delay(100)
    assertTrue("¡Listo!" in final && "tonada://cuenta" in final, final)
  }

  @Test
  fun `si la persona dice que no o se arrepiente se sabe`() = runBlocking {
    val no = PuertaDelNavegador(navegador { q -> abrir("${q["redirect_uri"]}/?error=access_denied&state=${q["state"]}") })
    assertEquals(Motivo.SIN_PERMISO, motivoDe { no.entrar(permiso) })
    var direccion = ""
    val esperando = launch { PuertaDelNavegador(navegador { q -> direccion = q.getValue("redirect_uri") }).entrar(permiso) }
    while (direccion.isEmpty()) delay(10)
    esperando.cancel(CancellationException("se arrepintió"))
    esperando.join()
    assertFailsWith<java.net.ConnectException> { abrir(direccion) }
    Unit
  }

  /** Entrar otra vez no lo arregla: hay que decirlo distinto. */
  @Test
  fun `si la clave de Tonada quedó mal puesta lo dice`() = runBlocking {
    val mala = PermisoDeGoogle(InternetDeJava(5_000), ClaveDeGoogle("cliente", "mal pegado"), google.direcciones, { hora }) { null }
    val puerta = PuertaDelNavegador(navegador { q -> abrir("${q["redirect_uri"]}/?state=${q["state"]}&code=el%2Fc%C3%B3digo") })
    assertEquals(Motivo.OTRO, motivoDe { puerta.entrar(mala) })
  }

  @Test
  fun `sube baja bota y recupera`() = runBlocking {
    var van = 0L
    val g = drive.subir(cancion()) { van = it }
    assertEquals(900_000, van)
    assertEquals(cancion().huella, g.huella)
    assertContentEquals(audio, bajar(g))
    assertContentEquals(audio.copyOfRange(500_000, 900_000), bajar(g, 500_000))
    assertEquals(listOf(g), drive.listar())
    drive.quitar(g)
    assertEquals(listOf(g.copy(enPapelera = true)), drive.listar())
    drive.recuperar(g)
    assertEquals(listOf(g), drive.listar())
    // Una que ya borraron del todo ya está quitada.
    google.archivos.remove(g.ref)
    drive.quitar(g)
    assertEquals(DuenoDeCuenta("Ana", "ana@ejemplo.com", 16106127360, 1024), drive.dueno())
  }

  @Test
  fun `todo va en una sola carpeta y la lista llega completa aunque venga en paginas`() = runBlocking {
    google.porPagina = 2
    repeat(5) { drive.subir(cancion("c$it", byteArrayOf(it.toByte())), {}) }
    // Otro aparato, que no sabe cuál es la carpeta, la encuentra.
    val otro = GoogleDrive(InternetDeJava(5_000), permiso, google.direcciones, esperaMs = 5)
    assertEquals(5, otro.listar().size)
    otro.escribirCuaderno(Aparato("pc", "PC"), null, "{}")
    val carpetas = google.archivos.values.filter { "folder" in it.datos["mimeType"].toString() }
    assertEquals(1, carpetas.size)
    assertEquals(6, google.archivos.values.count { carpetas.single().id in it.datos["parents"].toString() })
  }

  @Test
  fun `el cuaderno se reemplaza y si lo borraron se hace otro`() = runBlocking {
    val uno = drive.escribirCuaderno(Aparato("pc", "PC «de la sala»"), null, "{\"ñ\":1}")
    assertEquals(listOf(uno), drive.listar())
    assertEquals("{\"ñ\":1}", drive.leerCuaderno(uno))
    val dos = drive.escribirCuaderno(Aparato("pc", "PC"), uno, "{\"ñ\":2}")
    assertEquals(uno.ref, dos.ref)
    assertTrue(uno.huella != dos.huella)
    assertEquals("{\"ñ\":2}", drive.leerCuaderno(dos))
    google.archivos.remove(dos.ref)
    val tres = drive.escribirCuaderno(Aparato("pc", "PC"), dos, "{}")
    assertEquals(listOf(tres), drive.listar())
  }

  @Test
  fun `si se corta subiendo sigue desde donde llego`() = runBlocking {
    google.cortarTras = 200_000
    google.cortes = 2
    val g = drive.subir(cancion()) {}
    assertContentEquals(audio, google.archivos.getValue(g.ref).contenido)
    assertEquals(1, google.pedidos.count { it == "POST /upload/drive/v3/files" })
    // Y si Google ya no se acuerda, empieza otra vez y no quedan dos.
    google.cortes = 1
    google.olvidarSesiones = true
    val otra = drive.subir(cancion("b", audio.reversedArray())) {}
    assertContentEquals(audio.reversedArray(), google.archivos.getValue(otra.ref).contenido)
    assertEquals(2, drive.listar().size)
  }

  @Test
  fun `si se corta bajando sigue desde donde iba`() = runBlocking {
    val g = drive.subir(cancion()) {}
    google.cortarTras = 200_000
    google.cortes = 4
    assertContentEquals(audio, bajar(g))
    // Sin avanzar nada, no insiste para siempre.
    google.cortarTras = 0
    google.cortes = 100
    assertEquals(Motivo.SIN_INTERNET, motivoDe { bajar(g) })
  }

  @Test
  fun `una llave vencida se cambia sola y un permiso quitado se avisa`() = runBlocking {
    drive.listar()
    hora += 3_600_000
    drive.listar()
    assertEquals(2, google.pedidos.count { it == "POST /token" })
    // Google la dejó de aceptar antes de tiempo.
    google.llavesQueSirven.clear()
    drive.subir(cancion()) {}
    assertEquals(1, drive.listar().size)
    google.llavesQueSirven.clear()
    google.permisoQuitado = true
    assertEquals(Motivo.SIN_PERMISO, motivoDe { drive.listar() })
    larga = null
    assertEquals(Motivo.SIN_PERMISO, motivoDe { drive.listar() })
  }

  @Test
  fun `entiende lo que Google responde`() = runBlocking {
    suspend fun con(codigo: Int, razon: String, veces: Int = 100) = motivoDe {
      google.responder = codigo to razon
      google.vecesQueResponde = veces
      drive.subir(cancion()) {}
    }
    assertEquals(Motivo.CUENTA_LLENA, con(403, "storageQuotaExceeded"))
    assertEquals(Motivo.ESPERAR, con(403, "userRateLimitExceeded"))
    assertEquals(Motivo.ESPERAR, con(429, "rateLimitExceeded"))
    assertEquals(Motivo.ESPERAR, con(503, ""))
    assertEquals(Motivo.OTRO, con(403, "accessNotConfigured"))
    // Si fue un momento, ni se nota.
    google.responder = 429 to "rateLimitExceeded"
    google.vecesQueResponde = 2
    assertEquals(0, drive.listar().size)
    google.close()
    assertEquals(Motivo.SIN_INTERNET, motivoDe { drive.listar() })
  }

  /** Todo junto: dos aparatos, el sincronizador y Drive por la red, con cortes. */
  @Test
  fun `de un aparato al otro pasando por Drive`() = runBlocking {
    val reloj = Reloj()
    val aparatos = listOf("TECNO", "PC").map { AparatoDeMentira(it, GoogleDrive(InternetDeJava(5_000), permiso, google.direcciones, esperaMs = 5), reloj) }
    try {
      val (celular, pc) = aparatos
      repeat(4) { celular.poner("Canción $it.opus", "audio $it ".repeat(20_000)) }
      celular.biblioteca.vista.collectHasta { it?.canciones?.size == 4 }
      celular.biblioteca.alternarFavorita(celular.cancion("Canción 2.opus").id)
      google.cortarTras = 70_000
      google.cortes = 3
      celular.sincronizar()
      google.cortes = 3
      assertEquals(4, pc.sincronizar().enLaCuenta)
      assertEquals(celular.canciones(), pc.canciones())
      assertTrue(pc.cancion("Canción 2.opus").favorita)
      val antes = google.pedidos.size
      pc.sincronizar()
      // Sin nada nuevo, basta con preguntar qué hay.
      assertEquals(listOf("GET /drive/v3/files"), google.pedidos.drop(antes))
    } finally {
      aparatos.forEach { it.cerrar() }
    }
  }
}

private suspend fun <T> kotlinx.coroutines.flow.Flow<T>.collectHasta(listo: (T) -> Boolean) {
  first { listo(it) }
}
