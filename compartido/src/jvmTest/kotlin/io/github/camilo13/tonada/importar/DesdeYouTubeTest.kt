package io.github.camilo13.tonada.importar

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.EnYouTube
import io.github.camilo13.tonada.inicio.IdsDeYouTube
import io.github.camilo13.tonada.reglas.Formato
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.DireccionesDeAudio
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.Pista
import io.github.camilo13.tonada.youtube.SpotifyEnYouTube
import io.github.camilo13.tonada.youtube.Trozo
import io.github.camilo13.tonada.youtube.Video
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val ID = "abcdefghijk"

class DesdeYouTubeTest {
  @get:Rule val carpeta = TemporaryFolder()

  private val audio = ByteArray(5_000) { it.toByte() }
  private val cabecera = "OpusHead".toByteArray() + byteArrayOf(1, 2, 0x38, 1, 0x80.toByte(), 0xBB.toByte(), 0, 0, 0, 0, 0)
  private val avances = mutableListOf<Bajada?>()

  /** Un aparato en la memoria: guarda en [guardadas] y lee como «pista» el archivo bajado, en paquetes de 100. */
  private inner class DeMentira(val yaSono: Boolean = false, val espacio: Boolean = true) : DondeGuardar {
    val guardadas = mutableMapOf<String, ByteArray>()
    var leido: ByteArray? = null
    override val temporales: File = carpeta.root

    override fun hayRed() = true

    override fun hayEspacioPara(bytes: Long) = espacio

    override fun hora(ms: Long) = "5:32"

    override fun copiarLoQueSono(video: String, bytes: Long?, destino: File, avance: (Float) -> Unit, seguir: () -> Boolean) = yaSono.also { if (it) destino.writeBytes(audio) }

    override fun caratula(imagen: ByteArray) = ImagenDeCaratula(imagen, 10, 10)

    override fun <T> conPista(archivo: File, formato: Formato, leer: (PistaDeAudio) -> T): T {
      val bytes = archivo.readBytes().also { leido = it }
      return leer(
        object : PistaDeAudio {
          override val configuracion = cabecera
          override val frecuencia = 48_000
          override val canales = 2

          override fun cadaPaquete(hacer: (ByteArray, () -> Long) -> Unit) = bytes.toList().chunked(100).forEachIndexed { i, p -> hacer(byteArrayOf(0xFC.toByte()) + p) { i * 20_000L } }
        }
      )
    }

    override suspend fun guardar(nombre: String, formato: Formato, llenar: (OutputStream) -> Unit): (Cancion) -> Boolean {
      guardadas[nombre] = ByteArrayOutputStream().also(llenar).toByteArray()
      return { it.nombreArchivo == nombre }
    }

    override fun anotar(que: String) {}
  }

  private var pedidos = 0

  private fun trozo(desde: Long, hasta: Long): Trozo =
    object : Trozo {
      override val datos: InputStream = audio.inputStream(desde.toInt(), minOf(hasta + 1, audio.size.toLong()).toInt() - desde.toInt())
      override val total: Long = audio.size.toLong()

      override fun close() {}
    }.also { pedidos++ }

  private val video = Video(ID, "Los Tales - La buena (Video Oficial)", "Los Tales", 200_000, Pista("https://x/a", audio.size.toLong(), opus = true, kbps = 130), emptyList())

  private fun desde(aparato: DondeGuardar, leer: (String) -> Video = { video }, enYouTube: List<EnInternet> = emptyList()): DesdeYouTube {
    val ids =
      object : IdsDeYouTube {
        override suspend fun de(cancionId: String): EnYouTube? = null

        override suspend fun guardar(e: EnYouTube) {}
      }
    return DesdeYouTube(
      aparato,
      DireccionesDeAudio(leer),
      { throw NoSePudo(Motivo.NO_SE_PUEDE) },
      SpotifyEnYouTube({ enYouTube }, ids, enPausa = { false }),
      trozo = { _, d, h -> trozo(d, h) },
      imagen = { byteArrayOf(1, 2, 3) },
    ) {
      avances += it
    }
  }

  private fun cancion(titulo: String, ms: Long) =
    Cancion("1", null, "Música/", "$titulo.mp3", 1, titulo, "Los Tales", null, 0, null, ms, 0)

  @Test
  fun `baja el audio y lo guarda con su nombre y su artista`() = runBlocking {
    val aparato = DeMentira()
    val r = assertIs<Resultado.Guardada>(desde(aparato).guardar(ID, emptyList(), forzar = false))
    assertEquals("La buena", r.titulo)
    assertEquals(ID, r.video)
    assertTrue(audio.contentEquals(aparato.leido), "El audio llegó distinto")
    val (nombre, bytes) = aparato.guardadas.entries.single()
    assertEquals("Los Tales - La buena.opus", nombre)
    val etiquetas = LectorOpus.etiquetas(bytes.inputStream())
    assertEquals("La buena", etiquetas["TITLE"])
    assertEquals("Los Tales", etiquetas["ARTIST"])
    assertTrue(r.esEsta(cancion("x", 0).copy(nombreArchivo = nombre)))
    assertEquals(emptyList(), carpeta.root.list()!!.toList(), "Quedó algo de paso")
  }

  @Test
  fun `la que ya sono entera no se baja otra vez`() = runBlocking {
    assertIs<Resultado.Guardada>(desde(DeMentira(yaSono = true)).guardar(ID, emptyList(), forzar = false))
    assertEquals(0, pedidos)
  }

  @Test
  fun `si ya la tienes pregunta, y con forzar la baja`() = runBlocking {
    val conocidas = listOf(cancion("La Buena", 201_000))
    val aparato = DeMentira()
    assertIs<Resultado.Tenia>(desde(aparato).guardar(ID, conocidas, forzar = false))
    assertEquals(0, pedidos)
    assertIs<Resultado.Guardada>(desde(aparato).guardar(ID, conocidas, forzar = true))
    Unit
  }

  @Test
  fun `sin espacio no baja nada`() = runBlocking {
    assertEquals<Resultado>(Resultado.SinEspacio, desde(DeMentira(espacio = false)).guardar(ID, emptyList(), forzar = false))
    assertEquals(0, pedidos)
  }

  @Test
  fun `un video que no se puede lo dice`() = runBlocking {
    val r = desde(DeMentira(), leer = { throw NoSePudo(Motivo.NO_SE_PUEDE) }).guardar(ID, emptyList(), forzar = false)
    assertEquals<Resultado>(Resultado.Fallo(Motivo.NO_SE_PUEDE, null), r)
  }

  @Test
  fun `la de Spotify se guarda con el nombre de Spotify`() = runBlocking {
    val c = CancionDeSpotify("s".repeat(22), "La buena", listOf("Los Tales", "Otra"), 200_500)
    val aparato = DeMentira()
    val r = desde(aparato, enYouTube = listOf(EnInternet(ID, "La buena", "Los Tales", 200_000, null))).guardarDeSpotify(c.id, c, emptyList(), forzar = false)
    assertIs<Resultado.Guardada>(r)
    assertEquals("Los Tales, Otra - La buena.opus", aparato.guardadas.keys.single())
  }

  @Test
  fun `la de Spotify que no esta en YouTube lo dice`() = runBlocking {
    val c = CancionDeSpotify("s".repeat(22), "La buena", listOf("Los Tales"), 200_500)
    assertEquals<Resultado>(Resultado.NoEsta("La buena"), desde(DeMentira()).guardarDeSpotify(c.id, c, emptyList(), forzar = false))
  }
}
