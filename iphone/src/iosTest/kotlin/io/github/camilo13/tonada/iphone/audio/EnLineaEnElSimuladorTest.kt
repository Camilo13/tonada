package io.github.camilo13.tonada.iphone.audio

import io.github.camilo13.tonada.cuenta.Pedido
import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.iphone.Carpeta
import io.github.camilo13.tonada.iphone.cuenta.InternetDeIphone
import io.github.camilo13.tonada.iphone.internet.Lecturas
import io.github.camilo13.tonada.iphone.internet.OirEnLinea
import io.github.camilo13.tonada.iphone.internet.Spotify
import io.github.camilo13.tonada.iphone.internet.YouTube
import io.github.camilo13.tonada.iphone.internet.soloTramas
import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.reglas.TEXTO_SOLO_CON_WIFI
import io.github.camilo13.tonada.reglas.TipoDeSpotify
import io.github.camilo13.tonada.reproductor.Aviso
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.Pista
import io.github.camilo13.tonada.youtube.Prioridad
import io.github.camilo13.tonada.youtube.TipoDeBusqueda
import io.github.camilo13.tonada.youtube.Video
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.TimeSource
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okio.FileSystem
import platform.Foundation.NSDate
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSRunLoop
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.Foundation.runUntilDate

/** Lo de internet con el AVPlayer del iPhone y una lista HLS de ejemplo de Apple, que es de solo audio como las de YouTube. */
@OptIn(ExperimentalForeignApi::class)
class EnLineaEnElSimuladorTest {
  private val disco = FileSystem.SYSTEM
  private val raiz = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tonada-en-linea-${Random.nextLong()}"
  private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val avisos = mutableListOf<Aviso>()
  private val leidos = mutableListOf<String>()
  private var red = Red.LIBRE

  @AfterTest
  fun borrar() {
    alcance.cancel()
    disco.deleteRecursively(raiz)
  }

  private fun sonido(direccion: (video: String) -> String): SonidoDeIphone {
    disco.createDirectories(raiz)
    val lecturas =
      Lecturas(disco, raiz / "lecturas", alPausar = {}, leer = { id ->
        leidos += id
        Video(id, "Prueba", null, 1_800_000, Pista(direccion(id), null, opus = false, kbps = 64), emptyList())
      })
    val carpeta = Carpeta(disco, raiz, { Long.MAX_VALUE }, raiz / "ya-leido.json", ::etiquetasDeApple)
    return SonidoDeIphone(disco, carpeta, PasadasACaf(disco, raiz / "caf"), OirEnLinea(lecturas, { red }) { false }, alcance) { avisos += it }
  }

  /** La prueba corre en el hilo principal, y es ahí donde trabaja el sonido: hay que dejarlo. */
  private fun esperar(que: String, segundos: Int = 30, condicion: () -> Boolean) {
    val inicio = TimeSource.Monotonic.markNow()
    while (!condicion()) {
      if (inicio.elapsedNow().inWholeSeconds > segundos) throw AssertionError("No pasó: $que. Avisos: $avisos")
      dejarCorrer(0.05)
    }
  }

  private fun dejarCorrer(segundos: Double) = NSRunLoop.mainRunLoop.runUntilDate(NSDate.dateWithTimeIntervalSinceNow(segundos))

  @Test
  fun suenaAdelantaYPausa() {
    sonido { DE_APPLE }.use { s ->
      s.abrirDeInternet("aaaaaaaaaaa", 0)
      assertTrue(s.cargando, "No dice que espera")
      esperar("que suene") { s.posicionMs > 1_000 }
      assertEquals(false, s.cargando)
      s.irA(600_000)
      assertEquals(600_000, s.posicionMs)
      esperar("que suene desde ahí") { s.posicionMs in 601_000..620_000 }
      s.pausar()
      dejarCorrer(0.7)
      val quieta = s.posicionMs
      dejarCorrer(1.0)
      assertEquals(quieta, s.posicionMs)
      assertEquals(false, s.cargando)
      s.seguir()
      esperar("que siga") { s.posicionMs > quieta + 1_000 }
      // Empezar a la mitad, y adelantarla antes de saber de dónde traerla.
      s.abrirDeInternet("bbbbbbbbbbb", 300_000)
      s.irA(900_000)
      esperar("que empiece ahí") { s.posicionMs in 901_000..920_000 }
      assertEquals(emptyList(), avisos)
    }
  }

  @Test
  fun avisaCuandoTermina() {
    sonido { DE_APPLE }.use { s ->
      val cual = s.abrirDeInternet("aaaaaaaaaaa", 1_790_000)
      esperar("que termine", 60) { avisos.isNotEmpty() }
      assertEquals<List<Aviso>>(listOf(Aviso.Termino(cual)), avisos)
    }
  }

  @Test
  fun siLaDireccionNoSirvePideOtra() {
    // La primera no está, como cuando vence; la segunda sí.
    sonido { if (leidos.size == 1) "https://devstreaming-cdn.apple.com/no-existe-para-tonada.m3u8" else DE_APPLE }.use { s ->
      s.abrirDeInternet("aaaaaaaaaaa", 0)
      esperar("que suene", 60) { s.posicionMs > 1_000 }
      assertEquals(2, leidos.size)
    }
  }

  @Test
  fun siNingunaSirveLoDice() {
    sonido { "https://devstreaming-cdn.apple.com/no-existe-para-tonada.m3u8" }.use { s ->
      val cual = s.abrirDeInternet("aaaaaaaaaaa", 45_000)
      esperar("el aviso", 60) { avisos.isNotEmpty() }
      assertEquals<List<Aviso>>(listOf(Aviso.NoSuena(cual, Motivo.NO_SE_PUEDE)), avisos)
      assertEquals(45_000, s.posicionMs)
    }
  }

  @Test
  fun alPararseRecuerdaDondeIba() {
    sonido { DE_APPLE }.use { s ->
      val cual = s.abrirDeInternet("aaaaaaaaaaa", 600_000)
      esperar("que suene") { s.posicionMs > 602_000 }
      // Salió de la casa, y es solo con Wi-Fi.
      red = Red.COBRA
      esperar("el aviso") { avisos.isNotEmpty() }
      assertEquals<List<Aviso>>(listOf(Aviso.NoSuena(cual, Motivo.SIN_INTERNET, TEXTO_SOLO_CON_WIFI)), avisos)
      assertTrue(s.posicionMs in 602_000..620_000, "Dice que iba en ${s.posicionMs}")
      assertEquals(false, s.cargando)
    }
  }

  /** Con YouTube de verdad, solo si se pide: a los Mac de GitHub YouTube les puede pedir comprobar. No falla: lo cuenta. */
  @Test
  fun youTubeDeVerdad() {
    if (NSProcessInfo.processInfo.environment["TONADA_EN_VIVO"] != "1") return
    val internet = InternetDeIphone(disco, raiz / "subiendo")
    val youtube = YouTube(internet)
    disco.createDirectories(raiz)
    val lecturas = Lecturas(disco, raiz / "lecturas", alPausar = { println("En vivo: pausa $it") }, leer = youtube::video)
    val carpeta = Carpeta(disco, raiz, { Long.MAX_VALUE }, raiz / "ya-leido.json", ::etiquetasDeApple)
    SonidoDeIphone(disco, carpeta, PasadasACaf(disco, raiz / "caf"), OirEnLinea(lecturas, { Red.LIBRE }), alcance) { avisos += it }.use { s ->
      fun contar(que: String, hacer: () -> String) =
        try {
          println("En vivo, $que: ${hacer()}")
        } catch (e: Throwable) {
          println("En vivo, $que: $e")
        }
      var encontrada: String? = null
      contar("buscar") {
        val p = runBlocking(Dispatchers.Default) { youtube.buscar("los kjarkas", TipoDeBusqueda.CANCIONES) }
        encontrada = p.canciones.first().id
        "${p.canciones.size} canciones, la primera «${p.canciones.first().titulo}»"
      }
      contar("mezclas y Explorar") {
        runBlocking(Dispatchers.Default) {
          val mezcla = youtube.mezcla(encontrada!!)
          val artistas = youtube.artistas("los kjarkas")
          val albumes = youtube.albumes("los kjarkas")
          val listas = youtube.listasDeLaGente("cumbia")
          "mezcla de ${mezcla.size}; ${artistas.size} artistas, el primero con ${artistas.first().oyentes} oyentes; ${albumes.size} álbumes, «${albumes.first().nombre}» de ${youtube.deLista(albumes.first().url).size}; ${listas.size} listas"
        }
      }
      // A las máquinas de GitHub YouTube les suelta la primera; con casi todas las demás pide comprobar que no son
      // un robot, y ahí empieza la pausa: va de última.
      for (id in listOfNotNull("dQw4w9WgXcQ", encontrada)) {
        var seLeyo = false
        contar("leer $id") {
          val v = runBlocking(Dispatchers.Default) { lecturas.video(id, Prioridad.ESCUCHAR) }
          seLeyo = true
          "${v.duracionMs} ms, ${v.audio.kbps} kbps"
        }
        if (!seLeyo) continue
        contar("oír $id") {
          avisos.clear()
          s.abrirDeInternet(id, 30_000)
          esperar("que suene o lo diga", 60) { s.posicionMs > 33_000 || avisos.isNotEmpty() }
          val antes = s.posicionMs
          s.irA(90_000)
          esperar("que adelante o lo diga", 60) { s.posicionMs in 92_000..100_000 || avisos.isNotEmpty() }
          "iba en $antes ms, adelantó a ${s.posicionMs} ms, avisos: $avisos"
        }
        contar("bajar $id") {
          runBlocking(Dispatchers.Default) {
            val pedazos = youtube.pedazos(lecturas.video(id, Prioridad.ESCUCHAR))
            val primero = internet.pedir(Pedido("GET", pedazos.first())) { r -> r.codigo to soloTramas(r.cuerpo.readByteString()).size }
            "${pedazos.size} pedazos, el primero: $primero"
          }
        }
      }
      contar("Spotify") {
        val d = runBlocking(Dispatchers.Default) { Spotify(internet).leer(EnlaceDeSpotify(TipoDeSpotify.CANCION, "4PTG3Z6ehGkBFwjybzWkR8")) }
        "«${d.nombre}» de ${d.de}"
      }
    }
  }

  private companion object {
    /** Media hora, solo audio, en pedazos de 10 segundos. */
    const val DE_APPLE = "https://devstreaming-cdn.apple.com/videos/streaming/examples/bipbop_4x3/gear0/prog_index.m3u8"
  }
}
