package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.camilo13.tonada.cuenta.Aviso
import io.github.camilo13.tonada.cuenta.Balance
import io.github.camilo13.tonada.cuenta.EstadoDeCuenta
import io.github.camilo13.tonada.cuenta.Fase
import io.github.camilo13.tonada.cuenta.Motivo
import io.github.camilo13.tonada.cuenta.Paso
import io.github.camilo13.tonada.cuenta.ReglasDeCuenta
import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.cuenta.google.DuenoDeCuenta
import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.pc.ParlantesDeMentira
import io.github.camilo13.tonada.pc.TonadaPc
import io.github.camilo13.tonada.pc.esperar
import io.github.camilo13.tonada.pc.poner
import io.github.camilo13.tonada.reglas.TamanoLetra
import io.github.camilo13.tonada.reglas.Tema
import io.github.camilo13.tonada.ui.AccionesDeCuenta
import io.github.camilo13.tonada.ui.PanelDeCuenta
import io.github.camilo13.tonada.ui.TemaTonada
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.fileSize
import kotlin.io.path.writeBytes
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Image

/**
 * Dibuja cada página de la ventana, sin abrir ninguna, y deja la foto en pc/build/capturas para
 * mirarla. Con -Dtonada.musica=… usa esa carpeta en vez de los tonos de prueba.
 */
@OptIn(ExperimentalPathApi::class)
class VentanaTest {
  private val raiz: Path = Files.createTempDirectory("tonada-ventana")
  private val fotos = Path.of("build/capturas").createDirectories()

  @AfterTest fun borrar() = raiz.deleteRecursively()

  private fun foto(t: TonadaPc, nombre: String, pagina: Pagina, a: Apariencia = Apariencia(), ancho: Int = 1180, alto: Int = 760) {
    val escena = ImageComposeScene(ancho, alto, Density(1f), Dispatchers.Unconfined) { TemaTonada(a) { Ventana(t, a, pagina) } }
    try {
      var imagen: Image = escena.render()
      // Unos cuadros más, para que lleguen las carátulas.
      for (i in 1..12) {
        Thread.sleep(40)
        imagen = escena.render(i * 40_000_000L)
      }
      val png = checkNotNull(imagen.encodeToData()).bytes
      assertTrue(png.size > 5_000, "$nombre salió vacía")
      fotos.resolve("$nombre.png").writeBytes(png)
    } finally {
      escena.close()
    }
  }

  @Test
  fun `todas las paginas se dibujan`() {
    val deVerdad = System.getProperty("tonada.musica")?.let(Path::of)
    val musica = deVerdad ?: raiz.resolve("musica")
    if (deVerdad == null) {
      for (n in listOf("Los Tales - La buena", "Otra - Una canción con un nombre larguísimo que no cabe en la fila", "Sola")) poner("wav", musica.resolve("Rock"), n)
      poner("mp3", musica, "x")
      poner("opus", musica.resolve("Tonada"), "y")
    }
    val t = TonadaPc(raiz.resolve("datos").createDirectories(), musica, ClaveDeGoogle("de mentira", "")) { ParlantesDeMentira(msPorPedazo = 20) }
    try {
      t.empezar()
      esperar("leer la carpeta") { t.biblioteca.vista.value?.canciones.orEmpty().isNotEmpty() }
      val cs = t.biblioteca.vista.value!!.porTitulo
      runBlocking {
        cs.take(3).forEach { t.biblioteca.alternarFavorita(it.id) }
        val lista = t.biblioteca.crearLista("Para el camino")
        t.biblioteca.agregarALista(lista.id, cs.take(4).map { it.id })
      }
      t.reproductor.tocar(cs, 0)
      esperar("empezar a sonar") { t.reproductor.estado.value.sonando && t.biblioteca.vista.value?.listas?.size == 1 }
      val vista = t.biblioteca.vista.value!!
      foto(t, "1-inicio", Pagina.Inicio)
      foto(t, "2-canciones", Pagina.Canciones)
      foto(t, "3-artistas", Pagina.Artistas)
      foto(t, "4-album", Pagina.Album(vista.albumes.first().nombre))
      foto(t, "5-lista", Pagina.DeLista(vista.listas.first().lista.id))
      foto(t, "6-ajustes", Pagina.Ajustes)
      foto(t, "7-claro", Pagina.Canciones, Apariencia(tema = Tema.SOL))
      foto(t, "8-chica", Pagina.Inicio, ancho = 760, alto = 520)
      foto(t, "9-carpetas", Pagina.Carpetas)
    } finally {
      runBlocking { t.terminar() }
    }
  }

  @Test
  fun `la cuenta se dibuja en cada momento`() {
    val adentro =
      EstadoDeCuenta(
        Fase.ADENTRO,
        DuenoDeCuenta("Ana", "ana@ejemplo.com", 15L shl 30, 4L shl 30),
        balance = Balance(24, 118L shl 20, porBajar = 3, aparatos = listOf("PC con Linux", "TECNO KL4")),
        ultima = System.currentTimeMillis() - 300_000,
      )
    val momentos =
      listOf(
        EstadoDeCuenta(Fase.SIN_CLAVE),
        EstadoDeCuenta(Fase.AFUERA),
        EstadoDeCuenta(Fase.AFUERA, aviso = Aviso(Motivo.SIN_PERMISO, "No se dio el permiso.")),
        EstadoDeCuenta(Fase.ENTRANDO),
        adentro,
        adentro.copy(paso = Paso.Subiendo("Una canción con un nombre larguísimo que casi no cabe en el renglón", 2, 7, 0.5f)),
        adentro.copy(aviso = Aviso(Motivo.SIN_PERMISO, "El permiso de Google venció o se quitó. Entra otra vez.")),
      )
    val nada = AccionesDeCuenta({}, {}, {}, {}, {}, {})
    for ((nombre, a) in listOf("d-cuenta" to Apariencia(), "e-cuenta-clara" to Apariencia(tema = Tema.SOL, letra = TamanoLetra.entries.last()))) {
      val escena = ImageComposeScene(1500, 1100, Density(1f), Dispatchers.Unconfined) {
        TemaTonada(a) {
          Surface(Modifier.fillMaxSize()) {
            FlowRow(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(32.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
              for (m in momentos) PanelDeCuenta(m, ReglasDeCuenta(), conDatosMoviles = m.aviso != null, nada, Modifier.width(330.dp))
            }
          }
        }
      }
      try {
        escena.render(0)
        fotos.resolve("$nombre.png").writeBytes(checkNotNull(escena.render(400_000_000).encodeToData()).bytes)
      } finally {
        escena.close()
      }
    }
  }

  @Test
  fun `al abrir se ve el logo y despues la app`() {
    val musica = raiz.resolve("musica")
    poner("mp3", musica, "x")
    val t = TonadaPc(raiz.resolve("datos").createDirectories(), musica) { ParlantesDeMentira() }
    val escena = ImageComposeScene(1180, 760, Density(1f), Dispatchers.Unconfined) { Aplicacion(t) }
    try {
      t.empezar()
      esperar("leer la carpeta") { t.biblioteca.vista.value?.canciones?.size == 1 }
      // Un cuadro cada 16 ms del reloj de la escena; la animación dura cerca de un segundo.
      val fotosDe = mapOf(5 to "a-entrada-blanco", 45 to "b-entrada-color", 220 to "c-entrada-fin")
      for (i in 1..220) {
        val imagen = escena.render(i * 16_000_000L)
        Thread.sleep(8)
        fotosDe[i]?.let { fotos.resolve("$it.png").writeBytes(checkNotNull(imagen.encodeToData()).bytes) }
      }
      // Al final ya no está el fondo de la entrada encima: se ve la barra de abajo.
      assertTrue(fotos.resolve("c-entrada-fin.png").fileSize() > 3 * fotos.resolve("a-entrada-blanco.png").fileSize() / 2)
    } finally {
      escena.close()
      runBlocking { t.terminar() }
    }
  }

  @Test
  fun `sin musica dice que hacer`() {
    val t = TonadaPc(raiz.resolve("datos").createDirectories(), raiz.resolve("musica").createDirectories()) { ParlantesDeMentira() }
    try {
      t.empezar()
      esperar("leer la carpeta") { t.biblioteca.vista.value != null }
      foto(t, "0-vacia", Pagina.Inicio)
    } finally {
      runBlocking { t.terminar() }
    }
  }
}
