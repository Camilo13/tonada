package io.github.camilo13.tonada.reglas

import io.github.camilo13.tonada.youtube.EnInternet
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class EnLineaTest {
  @Test
  fun `el id en la cola dice que es en linea y no se confunde con los de tu musica`() {
    assertEquals("yt:_TrlDpMvn0Q", idEnLinea("_TrlDpMvn0Q"))
    assertEquals("_TrlDpMvn0Q", videoEnLinea("yt:_TrlDpMvn0Q"))
    assertTrue(esEnLinea("yt:_TrlDpMvn0Q"))
    // Los ids de las canciones del celular.
    assertFalse(esEnLinea("3f2b8a51-6c0e-4d8f-9a7e-2b1c0d9e8f7a"))
    assertFalse(esEnLinea("1000302404"))
    assertFalse(esEnLinea("yt:corto"))
    assertFalse(esEnLinea("yt:_TrlDpMvn0Q/../x"))
    assertFalse(esEnLinea(null))
  }

  @Test
  fun `el reproductor solo abre tonada-yt con un video de verdad`() {
    assertEquals("tonada-yt://_TrlDpMvn0Q", direccionEnLinea("_TrlDpMvn0Q"))
    assertEquals("_TrlDpMvn0Q", videoDeDireccion("tonada-yt://_TrlDpMvn0Q"))
    assertEquals("_TrlDpMvn0Q", videoDeDireccion("tonada-yt://_TrlDpMvn0Q/"))
    assertNull(videoDeDireccion("https://rr1---sn.googlevideo.com/videoplayback?id=1"))
    assertNull(videoDeDireccion("content://media/external/audio/media/12"))
    assertNull(videoDeDireccion("tonada-yt://_TrlDpMvn0Q?x=1"))
    assertNull(videoDeDireccion("tonada-yt://"))
  }

  @Test
  fun `la direccion del audio se deja de usar antes de que venza`() {
    val ahora = 1_800_000_000_000L
    val vence = ahora / 1000 + 6 * 3600
    assertEquals(vence * 1000 - 10 * 60 * 1000, venceDireccion("https://x.googlevideo.com/videoplayback?expire=$vence&ei=abc", ahora))
    assertEquals(vence * 1000 - 10 * 60 * 1000, venceDireccion("https://x.googlevideo.com/videoplayback?ei=abc&expire=$vence", ahora))
    // En las del iPhone va entre barras.
    assertEquals(vence * 1000 - 10 * 60 * 1000, venceDireccion("https://manifest.googlevideo.com/api/manifest/hls_playlist/expire/$vence/ei/abc", ahora))
    // Sin fecha: 4 horas.
    assertEquals(ahora + 4 * 3600 * 1000, venceDireccion("https://x.googlevideo.com/videoplayback?ei=abc", ahora))
    // Una fecha que ya pasó: ya no sirve.
    assertEquals(ahora, venceDireccion("https://x.googlevideo.com/videoplayback?expire=${ahora / 1000 - 60}", ahora))
    // Una fecha muy lejana no se cree: 6 horas como mucho.
    assertEquals(ahora + 6 * 3600 * 1000, venceDireccion("https://x.googlevideo.com/videoplayback?expire=${ahora / 1000 + 86_400}", ahora))
  }

  @Test
  fun `los pedazos son de un mega y el ultimo llega hasta el final`() {
    val mega = 1024L * 1024
    assertEquals(mega - 1, hastaDelPedazo(0, 3_268_360, mega))
    assertEquals(2 * mega - 1, hastaDelPedazo(mega, 3_268_360, mega))
    assertEquals(3_268_359, hastaDelPedazo(3 * mega, 3_268_360, mega))
    // Sin saber cuánto pesa, un mega igual.
    assertEquals(5000 + mega - 1, hastaDelPedazo(5000, null, mega))
  }

  @Test
  fun `lo que manda la pantalla se revisa`() {
    val bien = enLineaRevisada("_TrlDpMvn0Q", " Celos ", "Los Fantasmas del Caribe", 185_000, "https://yt3.googleusercontent.com/a=w240-h240")
    assertEquals(EnInternet("_TrlDpMvn0Q", "Celos", "Los Fantasmas del Caribe", 185_000, "https://yt3.googleusercontent.com/a=w240-h240"), bien)
    // Una imagen de otro lado no pasa; la canción sí, sin imagen.
    assertNull(enLineaRevisada("_TrlDpMvn0Q", "Celos", null, 1, "https://otro.com/a.jpg")?.imagen)
    assertNull(enLineaRevisada("_TrlDpMvn0Q", "  ", null, 1, null))
    assertNull(enLineaRevisada("malo", "Celos", null, 1, null))
    assertEquals(200, enLineaRevisada("_TrlDpMvn0Q", "a".repeat(500), null, null, null)?.titulo?.length)
    assertEquals(0L, enLineaRevisada("_TrlDpMvn0Q", "Celos", null, -5, null)?.duracionMs)
  }

  @Test
  fun `las de la cola se guardan y se leen igual`() {
    val lista =
      listOf(
        EnInternet("_TrlDpMvn0Q", "Celos", "Los Fantasmas del Caribe", 185_000, "https://yt3.googleusercontent.com/a=w240-h240"),
        EnInternet("jNQXAC9IVRw", "Me at\tthe zoo", null, 19_000, null),
      )
    val leida = enLineaDeTexto(enLineaComoTexto(lista))
    assertEquals(listOf(lista[0], lista[1].copy(titulo = "Me at the zoo")), leida)
    assertEquals(emptyList<EnInternet>(), enLineaDeTexto(null))
    assertEquals(emptyList<EnInternet>(), enLineaDeTexto("basura\nmas\tbasura"))
  }

  @Test
  fun `con Wi-Fi siempre suena y con datos depende del ajuste`() {
    // Con Wi-Fi (o sin cobrar por lo que se gasta), da igual el ajuste.
    assertEquals(AlEscuchar.ESCUCHAR, alEscucharEnLinea(conDatos = false, permitidoConDatos = false, yaAvisado = false))
    // Con datos y el ajuste prendido: la primera vez se avisa cuánto gasta, después ya no.
    assertEquals(AlEscuchar.AVISAR_GASTO, alEscucharEnLinea(conDatos = true, permitidoConDatos = true, yaAvisado = false))
    assertEquals(AlEscuchar.ESCUCHAR, alEscucharEnLinea(conDatos = true, permitidoConDatos = true, yaAvisado = true))
    // Con datos y el ajuste apagado: no suena, aunque ya se haya avisado.
    assertEquals(AlEscuchar.SOLO_CON_WIFI, alEscucharEnLinea(conDatos = true, permitidoConDatos = false, yaAvisado = true))
    assertEquals(AlEscuchar.SOLO_CON_WIFI, alEscucharEnLinea(conDatos = true, permitidoConDatos = false, yaAvisado = false))
  }

  @Test
  fun `el reproductor no gasta datos si el ajuste esta apagado`() {
    assertEquals(UsoDeLaRed.PUEDE, puedeUsarLaRed(conDatos = false, permitidoConDatos = false))
    assertEquals(UsoDeLaRed.PUEDE, puedeUsarLaRed(conDatos = true, permitidoConDatos = true))
    assertEquals(UsoDeLaRed.SOLO_CON_WIFI, puedeUsarLaRed(conDatos = true, permitidoConDatos = false))
  }

  @Test
  fun `sin ninguna red y solo con Wi-Fi no pide nada mientras pasa a los datos`() {
    assertEquals(UsoDeLaRed.SIN_RED, puedeUsarLaRed(conDatos = null, permitidoConDatos = false))
    // Con el ajuste prendido da igual: si no hay red, el pedido falla solo.
    assertEquals(UsoDeLaRed.PUEDE, puedeUsarLaRed(conDatos = null, permitidoConDatos = true))
  }

  @Test
  fun `el titulo largo se corta sin partir un emoji`() {
    val titulo = "a".repeat(199) + "😀😀"
    val e = enLineaRevisada("_TrlDpMvn0Q", titulo, null, 1000, null)!!
    assertEquals("a".repeat(199), e.titulo)
  }

  @Test
  fun `una direccion de caratula demasiado larga no se guarda`() {
    val larga = "https://i.ytimg.com/vi/_TrlDpMvn0Q/" + "x".repeat(2_100) + ".jpg"
    assertEquals(null, enLineaRevisada("_TrlDpMvn0Q", "Celos", null, 1000, larga)!!.imagen)
    val buena = "https://i.ytimg.com/vi/_TrlDpMvn0Q/hqdefault.jpg"
    assertEquals(buena, enLineaRevisada("_TrlDpMvn0Q", "Celos", null, 1000, buena)!!.imagen)
  }
}
