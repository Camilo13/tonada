package io.github.camilo13.tonada.youtube

import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Habla con YouTube de verdad, así que no corre siempre (ni en GitHub): solo con
 * TONADA_EN_VIVO=1. Sirve para saber, cuando YouTube cambia algo, si la librería sigue
 * funcionando sin tener que probar en el celular. Usa «Me at the zoo», el primer video de
 * YouTube: 19 segundos.
 */
class YouTubeEnVivoTest {
  @Test
  fun `lee un video y baja su audio`() {
    assumeTrue(System.getenv("TONADA_EN_VIVO") == "1")
    val conexion = ConexionHttp()
    val lector = LectorDeYouTube(conexion)
    // La liviana: si no sirve, aquí se nota (leer() usaría la completa sin decir nada).
    val video = lector.leerLiviano("jNQXAC9IVRw")
    println("Título: ${video.titulo} · canal: ${video.canal} · ${video.duracionMs} ms")
    println("Audio: opus=${video.audio.opus} ${video.audio.kbps} kbps, ${video.audio.bytes} bytes")
    assertTrue(video.titulo.isNotBlank())
    assertTrue(video.duracionMs in 15_000..25_000)
    val destino = File(System.getenv("TONADA_DESTINO") ?: File.createTempFile("zoo", ".webm").path)
    var ultimo = 0L
    val inicio = System.currentTimeMillis()
    BajadaPorPartes(conexion::trozo, { lector.leer(video.id).audio }, { true }).bajar(video.audio, destino, { true }, { hechos, _ -> ultimo = hechos })
    println("Bajada en ${System.currentTimeMillis() - inicio} ms")
    println("Bajados: $ultimo bytes en ${destino.path}")
    assertTrue(destino.length() > 50_000)
    video.audio.bytes?.let { assertTrue(destino.length() == it) }
    val imagen = lector.imagen(video)
    println("Imagen: ${imagen?.size} bytes")
    assertTrue(imagen != null && imagen.size > 1000)
  }

  @Test
  fun `busca canciones en YouTube Music y trae mas`() {
    assumeTrue(System.getenv("TONADA_EN_VIVO") == "1")
    val buscador = BuscadorEnLinea()
    val pagina = buscador.buscar("fantasmas del caribe")
    pagina.canciones.take(5).forEach { println("${it.titulo} · ${it.artista} · ${it.duracionMs} ms · ${it.imagen}") }
    assertTrue(pagina.canciones.size >= 5)
    assertTrue(pagina.canciones.all { it.id.length == 11 && it.duracionMs > 0 })
    assertTrue(pagina.canciones.any { it.artista?.contains("Fantasmas", ignoreCase = true) == true })
    // La segunda vez sale de lo guardado, sin preguntar.
    assertTrue(buscador.yaBuscado("Fantasmas del Caribe ") === pagina)
    if (pagina.hayMas) {
      val mas = buscador.masDe("fantasmas del caribe", pagina)
      println("Con «Ver más»: ${mas.canciones.size}")
      assertTrue(mas.canciones.size > pagina.canciones.size)
      assertTrue(mas.canciones.map { it.id }.toSet().size == mas.canciones.size)
    }
  }

  @Test
  fun `escucha en linea leyendo por pedazos como el reproductor`() {
    assumeTrue(System.getenv("TONADA_EN_VIVO") == "1")
    val conexion = ConexionHttp()
    val direcciones = DireccionesDeAudio(LectorDeYouTube(conexion)::leer)
    // «Celos», de Los Fantasmas del Caribe (la de las pruebas en el TECNO).
    val pista = direcciones.de("_TrlDpMvn0Q")
    println("Audio: opus=${pista.opus} ${pista.kbps} kbps, ${pista.bytes} bytes")
    // La segunda vez no le pregunta a YouTube.
    assertTrue(direcciones.de("_TrlDpMvn0Q") === pista)
    val l = LecturaPorPedazos({ desde, hasta -> conexion.trozo(pista.url, desde, hasta) }, 0, 2L * 1024 * 1024 + 10, pista.bytes, 1024L * 1024)
    val inicio = System.currentTimeMillis()
    l.empezar()
    val buffer = ByteArray(64 * 1024)
    var primero: ByteArray? = null
    var leidos = 0L
    while (true) {
      val n = l.leer(buffer, 0, buffer.size)
      if (n < 0) break
      if (primero == null) primero = buffer.copyOf(4).also { println("Primer pedazo en ${System.currentTimeMillis() - inicio} ms") }
      leidos += n
    }
    l.cerrar()
    println("Leídos $leidos bytes en ${System.currentTimeMillis() - inicio} ms, el archivo pesa ${l.total}")
    assertTrue(leidos == 2L * 1024 * 1024 + 10)
    assertTrue(l.total != null && l.total!! > 1_000_000)
    // WebM empieza con 1A 45 DF A3; MP4 trae «ftyp» en el byte 4.
    val p = primero!!
    assertTrue(if (pista.opus) p.contentEquals(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte())) else true)
    // Adelantar: pedir desde la mitad también funciona.
    val mitad = l.total!! / 2
    val m = LecturaPorPedazos({ desde, hasta -> conexion.trozo(pista.url, desde, hasta) }, mitad, mitad + 1000, l.total, 1024L * 1024)
    m.empezar()
    var desdeMitad = 0
    while (true) {
      val n = m.leer(buffer, 0, buffer.size)
      if (n < 0) break
      desdeMitad += n
    }
    m.cerrar()
    assertTrue(desdeMitad == 1000)
  }

  @Test
  fun `los mixes salen en videos y no en canciones`() {
    assumeTrue(System.getenv("TONADA_EN_VIVO") == "1")
    val buscador = BuscadorEnLinea()
    val videos = buscador.buscar("mix de cumbias", TipoDeBusqueda.VIDEOS)
    assertTrue("trajo ${videos.canciones.size}", videos.canciones.size >= 5)
    // Sin directos ni «shorts»: todos tienen duración, y hay mixes largos.
    assertTrue(videos.canciones.all { it.duracionMs > 60_000 })
    assertTrue(videos.canciones.count { it.duracionMs > 10 * 60_000 } >= 3)
    // Lo de canciones se guarda aparte: no se mezcla con lo de videos.
    val canciones = buscador.buscar("mix de cumbias", TipoDeBusqueda.CANCIONES)
    assertTrue(canciones.canciones.map { it.id } != videos.canciones.map { it.id })
    // Y el audio de un mix se puede leer, para escucharlo en línea o guardarlo.
    val mix = LectorDeYouTube().leer(videos.canciones.first { it.duracionMs > 10 * 60_000 }.id)
    println("Mix: ${mix.titulo} · ${mix.duracionMs / 60_000} min · opus=${mix.audio.opus} ${mix.audio.kbps} kbps, ${mix.audio.bytes} bytes")
    assertTrue(mix.audio.url.startsWith("https://"))
  }

  @Test
  fun `descubrir trae mezclas, artistas, albumes y listas`() = runBlocking {
    assumeTrue(System.getenv("TONADA_EN_VIVO") == "1")
    val d = Descubrir()
    // «Celos», de Los Fantasmas del Caribe: la radio de YouTube Music trae muchos artistas.
    val semilla = BuscadorEnLinea().buscar("Los Fantasmas del Caribe Celos").canciones.first()
    val mezcla = d.mezcla(semilla.id)
    println("Mezcla de ${semilla.titulo}: ${mezcla.size} canciones de ${mezcla.mapNotNull { it.artista }.distinct().size} artistas")
    println("  " + mezcla.take(6).joinToString { "${it.titulo} (${it.artista}, ${it.duracionMs / 1000} s, imagen=${it.imagen != null})" })
    assertTrue(mezcla.size >= 15)
    assertTrue(mezcla.mapNotNull { it.artista }.distinct().size >= 5)
    val artistas = d.artistas("Jhonny Rivera")
    println("Artistas: " + artistas.take(6).joinToString { "${it.nombre} (${it.oyentes}, imagen=${it.imagen != null})" })
    assertTrue(artistas.size >= 3)
    val albumes = d.albumes("Jhonny Rivera")
    println("Álbumes: " + albumes.take(5).joinToString { "${it.nombre} de ${it.de} (${it.canciones})" })
    assertTrue(albumes.isNotEmpty())
    val delAlbum = d.deLista(albumes.first().url)
    println("Del álbum ${albumes.first().nombre}: ${delAlbum.size} · " + delAlbum.take(3).joinToString { it.titulo })
    assertTrue(delAlbum.isNotEmpty())
    val listas = d.listasDeLaGente("cumbia")
    println("Listas de cumbia: " + listas.take(4).joinToString { "${it.nombre} de ${it.de} (${it.canciones})" })
    assertTrue(listas.isNotEmpty())
  }
}
