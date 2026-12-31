package io.github.camilo13.tonada.datos

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class ConsultasTest {
  private fun archivo(n: Long, nombre: String, tamano: Long = n * 1000, ruta: String = "Music/", titulo: String = nombre, artista: String = "X", album: String? = null, pista: Int? = null) =
    Archivo(n, ruta, "$nombre.mp3", tamano, titulo, artista, album, 1, pista, 200_000, 1_000 * n)

  private fun cancion(id: String, a: Archivo) =
    Cancion(id, a.numero, a.rutaRelativa, a.nombreArchivo, a.tamano, a.titulo, a.artista, a.album, a.albumId, a.pista, a.duracionMs, a.agregada)

  private fun ids(): () -> String {
    var n = 0
    return { "nueva${++n}" }
  }

  @Test
  fun `las nuevas entran con id propio`() {
    val f = fusionar(emptyList(), listOf(archivo(1, "a"), archivo(2, "b")), ids())
    assertEquals(listOf("nueva1", "nueva2"), f.despues.map { it.id })
    assertTrue(f.antes.isEmpty())
  }

  @Test
  fun `lo que no cambio no se vuelve a escribir`() {
    val a = archivo(1, "a")
    val f = fusionar(listOf(cancion("x", a)), listOf(a), ids())
    assertTrue(f.vacia)
  }

  @Test
  fun `si el sistema no pudo leer el archivo se queda lo que ya se sabia`() {
    val a = archivo(1, "Celos", artista = "Fantasmas", album = "Caramelo", pista = 3)
    val sinLeer = a.copy(titulo = "Celos opus", artista = ARTISTA_DESCONOCIDO, album = null, pista = null, duracionMs = 0)
    assertTrue(fusionar(listOf(cancion("x", a)), listOf(sinLeer), ids()).vacia)
    // Si sí lo leyó, manda lo que dice el archivo.
    val corregida = fusionar(listOf(cancion("x", a)), listOf(a.copy(artista = "Otro", duracionMs = 150_000)), ids()).despues.single()
    assertEquals("Otro" to 150_000L, corregida.artista to corregida.duracionMs)
    // Y si nunca se supo nada, vale lo que se adivine del nombre.
    assertEquals("Celos opus", fusionar(listOf(cancion("x", a.copy(duracionMs = 0))), listOf(sinLeer), ids()).despues.single().titulo)
  }

  @Test
  fun `si Android le cambia el numero se reconoce por el archivo y conserva el corazon`() {
    val vieja = cancion("x", archivo(1, "a")).copy(favorita = true, reproducciones = 9)
    val f = fusionar(listOf(vieja), listOf(archivo(50, "a", tamano = 1000)), ids())
    val c = f.despues.single()
    assertEquals("x", c.id)
    assertEquals(50L, c.numero)
    assertTrue(c.favorita)
    assertEquals(9, c.reproducciones)
    // Antes de tomar el 50, suelta el 1.
    assertEquals(listOf<Long?>(null), f.antes.map { it.numero })
  }

  @Test
  fun `un numero reusado por otro archivo no hereda el corazon`() {
    val vieja = cancion("x", archivo(1, "a")).copy(favorita = true)
    val f = fusionar(listOf(vieja), listOf(archivo(1, "otra", tamano = 777)), ids())
    val nueva = f.despues.first { it.id == "nueva1" }
    assertFalse(nueva.favorita)
    val perdida = f.despues.first { it.id == "x" }
    assertFalse(perdida.disponible)
    assertEquals(null, perdida.numero)
    assertTrue(perdida.favorita) // si el archivo vuelve, vuelve con su ♥
  }

  @Test
  fun `las que faltan quedan como no encontradas sin borrarse`() {
    val f = fusionar(listOf(cancion("x", archivo(1, "a"))), emptyList(), ids())
    val c = f.despues.single()
    assertEquals("x", c.id)
    assertFalse(c.disponible)
  }

  @Test
  fun `la que vuelve recupera su lugar`() {
    val perdida = cancion("x", archivo(1, "a")).copy(numero = null, disponible = false, reproducciones = 3)
    val f = fusionar(listOf(perdida), listOf(archivo(80, "a", tamano = 1000)), ids())
    val c = f.despues.single()
    assertEquals("x", c.id)
    assertTrue(c.disponible)
    assertEquals(3, c.reproducciones)
  }

  @Test
  fun `dos que se intercambian el numero no chocan`() {
    val a = cancion("a", archivo(1, "a"))
    val b = cancion("b", archivo(2, "b"))
    val f = fusionar(listOf(a, b), listOf(archivo(2, "a", tamano = 1000), archivo(1, "b", tamano = 2000)), ids())
    assertEquals(setOf("a", "b"), f.antes.map { it.id }.toSet())
    assertEquals(mapOf("a" to 2L, "b" to 1L), f.despues.associate { it.id to it.numero })
  }

  @Test
  fun `el nombre editado a mano no lo pisa MediaStore`() {
    val editada = cancion("x", archivo(1, "a")).copy(titulo = "Mi nombre", editada = true)
    val f = fusionar(listOf(editada), listOf(archivo(1, "a", titulo = "Otro")), ids())
    assertTrue(f.vacia)
  }

  @Test
  fun `artistas albumes y carpetas`() {
    val cs =
      listOf(
        cancion("1", archivo(1, "z", artista = "Maná", album = "Sueños", pista = 2)),
        cancion("2", archivo(2, "y", artista = "Maná", album = "Sueños", pista = 1)),
        cancion("3", archivo(3, "x", artista = "Ábaco", album = "Sueños", ruta = "Download/WhatsApp/")),
        cancion("4", archivo(4, "w", artista = "Ábaco")),
      )
    assertEquals(listOf("Ábaco", "Maná"), artistas(cs).map { it.nombre })
    val album = albumes(cs).single()
    assertEquals(VARIOS_ARTISTAS, album.artista)
    assertEquals(listOf("2", "1", "3"), album.canciones.map { it.id })
    val carpetas = carpetas(cs)
    assertEquals(listOf("Music", "WhatsApp"), carpetas.map { it.nombre })
    assertEquals("Download", carpetas[1].padre)
    assertEquals(listOf("3", "4"), deArtista(cs, "Ábaco").map { it.id })
  }

  @Test
  fun `buscar pide todas las palabras sin tildes`() {
    val cs =
      listOf(
        cancion("1", archivo(1, "a", titulo = "Llorando se fue", artista = "Los Kjarkas")),
        cancion("2", archivo(2, "b", titulo = "Fue mentira", artista = "Otro")),
      )
    val r = buscar("FUE kjarkas", cs, artistas(cs), albumes(cs), emptyList())
    assertEquals(listOf("1"), r.canciones.map { it.id })
    assertTrue(buscar("   ", cs, emptyList(), emptyList(), emptyList()).vacio)
    assertEquals(listOf("2", "1"), buscar("fué", cs, emptyList(), emptyList(), emptyList()).canciones.map { it.id })
  }

  @Test
  fun `el nombre del archivo da titulo y artista cuando no hay etiquetas`() {
    assertEquals("Llorando se fue" to "Los Kjarkas", nombreYArtista("Los Kjarkas - Llorando se fue", null, "Los Kjarkas - Llorando se fue.mp3"))
    assertEquals("Mi canción" to ARTISTA_DESCONOCIDO, nombreYArtista("Mi canción", "<unknown>", "grabacion.mp3"))
    assertEquals("Tema" to "Grupo", nombreYArtista("Tema", "Grupo", "x.mp3"))
    assertEquals("x" to ARTISTA_DESCONOCIDO, nombreYArtista(null, null, "x.mp3"))
  }

  @Test
  fun `agregar a una lista no repite y sigue despues de la ultima`() {
    val p = nuevosPuestos("l", yaEstan = listOf("a", "b"), ids = listOf("b", "c", "c", "d"), desde = 7, cuando = 500)
    // La hora de cada una es distinta: así el orden sigue igual al juntarla con la de otro aparato.
    assertEquals(listOf(ListaCancion("l", 7, "c", 500), ListaCancion("l", 8, "d", 501)), p)
    assertTrue(nuevosPuestos("l", listOf("a"), listOf("a"), 1, 500).isEmpty())
  }

  @Test
  fun `lo compartido ya esta si pesa lo mismo y se llama igual o tiene el mismo titulo y artista`() {
    val a = cancion("a", archivo(1, "AUD-WA0001", tamano = 5000, titulo = "Llorando se fue", artista = "Los Kjarkas"))
    val cs = listOf(a, cancion("b", archivo(2, "otra", tamano = 7000)))
    assertEquals("a", yaLaTiene(cs, 5000, "aud-wa0001.mp3")?.id)
    assertEquals("a", yaLaTiene(cs, 5000, "copia.mp3", "LLORANDO se fue", "los kjarkas")?.id)
    assertNull(yaLaTiene(cs, 5001, "AUD-WA0001.mp3"))
    assertNull(yaLaTiene(cs, 5000, "copia.mp3", "Otra", "Los Kjarkas"))
    assertNull(yaLaTiene(cs, null, "AUD-WA0001.mp3"))
    // Si ya no está en el celular, se puede volver a traer.
    assertNull(yaLaTiene(listOf(a.copy(disponible = false)), 5000, "AUD-WA0001.mp3"))
  }

  @Test
  fun `un video ya convertido se reconoce por el nombre en Musica Tonada y la duracion`() {
    val m = cancion("m", archivo(1, "Mix", ruta = "Music/Tonada/").copy(nombreArchivo = "Mix (1).m4a", duracionMs = 3_600_000))
    assertEquals("m", yaLaConvirtio(listOf(m), "Mix.m4a", 3_601_500)?.id)
    assertNull(yaLaConvirtio(listOf(m), "Mix.m4a", 3_000_000))
    assertNull(yaLaConvirtio(listOf(m.copy(rutaRelativa = "Download/")), "Mix.m4a", 3_600_000))
  }

  private fun deSnaptube(id: String, titulo: String, artista: String, ms: Long, ruta: String = "snaptube/download/SnapTube Audio/") =
    Cancion(id, 7, ruta, "$titulo.mp3", 5_000_000, titulo, artista, null, 1, null, ms, 1_000)

  @Test
  fun `ya la tienes de Snaptube aunque se llame distinto`() {
    // Los dos casos reales del TECNO: el mismo audio, unas milésimas de diferencia.
    val soledad = deSnaptube("s", "Soledad", "La-33", 286_296)
    val llorar = deSnaptube("l", "Por Que Me Haces Llorar - Grupo Tentacion 2026 DJ DUVAN GUEJIA [DJFV]", "DJ DUVAN GUEJIA", 247_584)
    val todas = listOf(soledad, llorar)
    assertEquals("s", parecida(todas, "Soledad", 286_294)?.id)
    assertEquals("l", parecida(todas, "Por Que Me Haces Llorar", 247_574)?.id)
  }

  @Test
  fun `ya la tienes sin fijarse en tildes ni en lo de entre parentesis`() {
    val c = deSnaptube("c", "Carmín (Audio Oficial)", "Los Fantasmas del Caribe", 276_000)
    assertEquals("c", parecida(listOf(c), "Carmin", 277_500)?.id)
  }

  @Test
  fun `otra cancion con el mismo nombre pero otra duracion no es la misma`() {
    val uriel = deSnaptube("u", "Los Hombres No Deben Llorar", "Uriel Henao", 205_848)
    val envivo = deSnaptube("v", "Soledad", "La-33", 296_000)
    assertNull(parecida(listOf(uriel), "Llorar", 183_134))
    assertNull(parecida(listOf(envivo), "Soledad", 286_294))
  }

  @Test
  fun `la que ya no esta en el celular no cuenta`() {
    val borrada = deSnaptube("b", "Soledad", "La-33", 286_296).copy(disponible = false)
    assertNull(parecida(listOf(borrada), "Soledad", 286_294))
  }

  @Test
  fun `si hay varias gana la de duracion mas parecida`() {
    val a = deSnaptube("a", "Soledad", "La-33", 288_000)
    val b = deSnaptube("b", "Soledad", "La-33", 286_300)
    assertEquals("b", parecida(listOf(a, b), "Soledad", 286_294)?.id)
  }

  @Test
  fun `los detalles muestran las otras copias y la mas vieja primero`() {
    val vieja = deSnaptube("v", "Soledad", "La-33", 286_296).copy(agregada = 100)
    val nueva = deSnaptube("n", "Soledad", "La-33", 286_294, ruta = "Music/Tonada/").copy(agregada = 900)
    val otra = deSnaptube("o", "Carmín", "Los Fantasmas del Caribe", 276_174)
    assertEquals(listOf("v"), copiasDe(listOf(nueva, otra, vieja), nueva).map { it.id })
    assertEquals(listOf("n"), copiasDe(listOf(nueva, otra, vieja), vieja).map { it.id })
    assertTrue(copiasDe(listOf(nueva, otra, vieja), otra).isEmpty())
  }
}
