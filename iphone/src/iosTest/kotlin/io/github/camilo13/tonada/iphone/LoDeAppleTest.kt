package io.github.camilo13.tonada.iphone

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.NativeSQLiteDriver
import io.github.camilo13.tonada.cuenta.Cuerpo
import io.github.camilo13.tonada.cuenta.FallaDeCuenta
import io.github.camilo13.tonada.cuenta.Motivo
import io.github.camilo13.tonada.cuenta.Pedido
import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.datos.BaseTonada
import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Preferencias
import io.github.camilo13.tonada.datos.abrir
import io.github.camilo13.tonada.importar.EscritorM4a
import io.github.camilo13.tonada.importar.ImagenDeCaratula
import io.github.camilo13.tonada.iphone.audio.etiquetasDeApple
import io.github.camilo13.tonada.iphone.audio.sonidos
import io.github.camilo13.tonada.iphone.cuenta.InternetDeIphone
import io.github.camilo13.tonada.iphone.cuenta.Llavero
import io.github.camilo13.tonada.iphone.cuenta.RedDeIphone
import io.github.camilo13.tonada.iphone.cuenta.VentanillaDeIphone
import io.github.camilo13.tonada.iphone.internet.MUESTRAS_POR_TRAMA
import io.github.camilo13.tonada.iphone.internet.trama
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Buffer
import okio.FileSystem
import okio.IOException
import okio.buffer
import okio.use
import platform.Foundation.NSURL
import platform.posix.AF_INET
import platform.posix.SOCK_STREAM
import platform.posix.close
import platform.posix.connect
import platform.posix.recv
import platform.posix.send
import platform.posix.sockaddr_in
import platform.posix.socket

/** Lo que Tonada hace con lo del iPhone, en el simulador de un Mac. */
@OptIn(ExperimentalForeignApi::class)
class LoDeAppleTest {
  private val disco = FileSystem.SYSTEM
  private val raiz = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tonada-${Random.nextLong()}"

  @AfterTest fun borrar() = disco.deleteRecursively(raiz)

  @Test
  fun elEnlaceQueMandaCompartir() {
    fun texto(direccion: String) = NSURL(string = direccion).textoCompartido()
    assertEquals("Mira: https://youtu.be/O3sIuatzXC4?si=a&t=1 ñ+", texto("tonada://enlace?texto=Mira:%20https://youtu.be/O3sIuatzXC4?si%3Da%26t%3D1%20%C3%B1+"))
    assertEquals("", texto("tonada://enlace?texto="))
    assertNull(texto("tonada://enlace"))
  }

  @Test
  fun leeLasEtiquetas() {
    for (f in listOf("mp3", "m4a", "flac", "wav")) {
      val e = etiquetasDeApple(sonidos() / "tono.$f")
      println("$f: ${e?.titulo} · ${e?.artista} · ${e?.album} · pista ${e?.pista} · ${e?.duracionMs} ms · carátula ${e?.caratula?.size}")
      assertEquals(2.0, assertNotNull(e, f).duracionMs / 1000.0, 0.1, f)
    }
    for (f in listOf("mp3", "m4a")) {
      val e = etiquetasDeApple(sonidos() / "tono.$f")!!
      assertEquals("Canción" to "Ñandú", e.titulo to e.artista, f)
    }
    assertNull(etiquetasDeApple(sonidos() / "no-esta.mp3"))
  }

  /** Lo que se guarda de YouTube: pedazos de AAC puestos en un .m4a por Tonada. */
  @Test
  fun leeLoQueTonadaArma() {
    disco.createDirectories(raiz)
    val salida = raiz / "armada.m4a"
    val foto = disco.read(sonidos() / "tono.aac") { readByteArray() }
    val tramas = Buffer().write(foto).let { b -> buildList { while (true) add(b.trama() ?: break) } }
    disco.sink(salida).buffer().use { s ->
      val como = tramas.first()
      // No hace falta que la foto se vea: que Apple la devuelva igual.
      val caratula = ImagenDeCaratula(byteArrayOf(-1, -40, -1, -32) + ByteArray(2_000) { it.toByte() }, 300, 300)
      EscritorM4a(s, como.configuracion, como.frecuencia, como.canales, IntArray(tramas.size) { tramas[it].datos.size }, IntArray(tramas.size) { MUESTRAS_POR_TRAMA }, listOf("TITLE" to "Señorita", "ARTIST" to "Ñandú"), caratula, 128).use { m ->
        tramas.forEach { m.escribir(it.datos) }
      }
    }
    val e = assertNotNull(etiquetasDeApple(salida))
    println("Armada por Tonada: ${e.titulo} · ${e.artista} · ${e.duracionMs} ms · carátula ${e.caratula?.size}")
    assertEquals("Señorita" to "Ñandú", e.titulo to e.artista)
    assertEquals(2.0, e.duracionMs / 1000.0, 0.1)
    assertEquals(2_004, e.caratula?.size)
  }

  @Test
  fun guardaLaBibliotecaYLosAjustes() = runBlocking {
    val musica = raiz / "Documents"
    disco.createDirectories(musica)
    disco.copy(sonidos() / "tono.wav", musica / "Los Kjarkas - Llorando se fue.wav")
    disco.copy(sonidos() / "tono.opus", musica / "tono.opus")
    suspend fun conTodo(que: suspend (Biblioteca, Preferencias) -> Unit) {
      val trabajo = SupervisorJob()
      val alcance = CoroutineScope(trabajo + Dispatchers.Default)
      val base = Room.databaseBuilder<BaseTonada>((raiz / "tonada.db").toString()).setQueryCoroutineContext(Dispatchers.IO).abrir(NativeSQLiteDriver())
      val ajustes = PreferenceDataStoreFactory.createWithPath(scope = alcance) { raiz / "ajustes.preferences_pb" }
      val b = Biblioteca(Carpeta(disco, musica, { Long.MAX_VALUE }, raiz / "ya-leido.json", ::etiquetasDeApple), base, alcance)
      try {
        withTimeout(20_000) { que(b, Preferencias(ajustes)) }
      } finally {
        trabajo.cancelAndJoin()
        base.close()
      }
    }
    conTodo { b, p ->
      b.sincronizar()
      val todas = b.vista.first { it?.canciones?.size == 2 }!!
      assertEquals(setOf("Los Kjarkas", "Ñandú"), todas.canciones.map { it.artista }.toSet())
      b.alternarFavorita(todas.porTitulo.first().id)
      p.ponerLetra(io.github.camilo13.tonada.reglas.TamanoLetra.entries.last())
    }
    conTodo { b, p ->
      assertEquals(1, b.vista.first { v -> v?.canciones?.any { it.favorita } == true }!!.canciones.count { it.favorita })
      assertEquals(io.github.camilo13.tonada.reglas.TamanoLetra.entries.last(), p.apariencia.first().letra)
    }
  }

  @Test
  fun elLlaveroGuardaYOlvida() = runBlocking {
    val l = Llavero("prueba-${Random.nextLong()}")
    assertNull(l.leer())
    l.guardar("una llave con ñ")
    assertEquals("una llave con ñ", l.leer())
    l.guardar("otra")
    assertEquals("otra", l.leer())
    l.vaciar()
    assertNull(l.leer())
    l.vaciar()
  }

  @Test
  fun sabeSiHayInternet() {
    assertEquals(Red.LIBRE, RedDeIphone {}.mirar())
  }

  @Test
  fun preguntaSubeYBajaAPedazos() = runBlocking {
    val internet = InternetDeIphone(disco, raiz / "subiendo")
    // Un archivo cualquiera del repositorio, desde la mitad.
    val foto = "https://raw.githubusercontent.com/Camilo13/tonada/main/icons/portada.png"
    val entera = internet.pedir(Pedido("GET", foto)) { r -> if (r.bien) r.cuerpo.readByteString() else error("Dijo ${r.codigo}") }
    val mitad = internet.pedir(Pedido("GET", foto, mapOf("Range" to "bytes=1000-"))) { r -> (r.codigo to r.cabeceras["content-range"]) to r.cuerpo.readByteString() }
    assertEquals(206 to "bytes 1000-${entera.size - 1}/${entera.size}", mitad.first)
    assertEquals(entera.substring(1000), mitad.second)
    // Google contesta qué le llegó: sin el cuerpo diría que falta «grant_type».
    val formulario = "grant_type=inventado&nada=ñ".encodeToByteArray()
    val dijo = internet.pedir(Pedido("POST", "https://oauth2.googleapis.com/token", cuerpo = Cuerpo("application/x-www-form-urlencoded", formulario.size.toLong()) { it.write(formulario) })) { r -> "${r.codigo} ${r.cuerpo.readUtf8()}" }
    println("Google dijo: $dijo")
    assertTrue(dijo.startsWith("400") && "unsupported_grant_type" in dijo, dijo)
    assertEquals(emptyList(), disco.list(raiz / "subiendo"))
    assertFailsWith<IOException> { internet.pedir(Pedido("GET", "https://no-existe.invalid/")) { } }
    // Al cancelar a la mitad se corta de una vez.
    val lento = launch(Dispatchers.Default) { internet.pedir(Pedido("GET", foto)) { awaitCancellation() } }
    delay(500)
    withTimeout(5_000) { lento.cancelAndJoin() }
  }

  @Test
  fun laVentanillaSoloLeCreeAQuienSabeElEstado() = runBlocking {
    VentanillaDeIphone().use { v ->
      val puerto = v.direccion.substringAfterLast(':').toInt()
      val codigo = async(Dispatchers.Default) { v.esperar("el-estado") }
      assertTrue(preguntar(puerto, "/favicon.ico").startsWith("HTTP/1.1 404"))
      assertTrue(preguntar(puerto, "/?code=robado&state=inventado").startsWith("HTTP/1.1 404"))
      assertTrue("¡Listo!" in preguntar(puerto, "/?state=el-estado&code=el%2Fc%C3%B3digo&scope=x"))
      assertEquals("el/código", withTimeout(5_000) { codigo.await() })
    }
    VentanillaDeIphone().use { v ->
      val espera = async(SupervisorJob() + Dispatchers.Default) { v.esperar("e") }
      preguntar(v.direccion.substringAfterLast(':').toInt(), "/?error=access_denied&state=e")
      assertEquals(Motivo.SIN_PERMISO, assertFailsWith<FallaDeCuenta> { espera.await() }.motivo)
    }
  }

  private fun preguntar(puerto: Int, que: String): String {
    val s = socket(AF_INET, SOCK_STREAM, 0)
    try {
      memScoped {
        val a = alloc<sockaddr_in>()
        a.sin_len = sizeOf<sockaddr_in>().convert()
        a.sin_family = AF_INET.convert()
        a.sin_port = (((puerto and 0xff) shl 8) or (puerto shr 8)).convert()
        a.sin_addr.s_addr = 0x0100007Fu
        assertEquals(0, connect(s, a.ptr.reinterpret(), sizeOf<sockaddr_in>().convert()))
      }
      val pregunta = "GET $que HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n".encodeToByteArray()
      pregunta.usePinned { send(s, it.addressOf(0), pregunta.size.convert(), 0) }
      var todo = ByteArray(0)
      val pedazo = ByteArray(4096)
      while (true) {
        val n = pedazo.usePinned { recv(s, it.addressOf(0), pedazo.size.convert(), 0) }.toInt()
        if (n <= 0) break
        todo += pedazo.copyOf(n)
      }
      return todo.decodeToString()
    } finally {
      close(s)
    }
  }
}
