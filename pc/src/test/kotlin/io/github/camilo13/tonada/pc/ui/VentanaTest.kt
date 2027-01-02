package io.github.camilo13.tonada.pc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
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
import io.github.camilo13.tonada.pc.actualizar.Instalador
import io.github.camilo13.tonada.pc.actualizar.Novedad
import io.github.camilo13.tonada.pc.actualizar.huellaDe
import io.github.camilo13.tonada.pc.esperar
import io.github.camilo13.tonada.pc.poner
import io.github.camilo13.tonada.reglas.ArchivoPublicado
import io.github.camilo13.tonada.reglas.TamanoLetra
import io.github.camilo13.tonada.reglas.Tema
import io.github.camilo13.tonada.reglas.VersionNueva
import io.github.camilo13.tonada.ui.AccionesDeCuenta
import io.github.camilo13.tonada.ui.LineaDeLetra
import io.github.camilo13.tonada.ui.PanelDeCuenta
import io.github.camilo13.tonada.ui.TemaTonada
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import kotlin.io.path.createDirectories
import kotlin.io.path.fileSize
import kotlin.io.path.writeBytes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

/** Las páginas de tu música, los diálogos, la cuenta y la entrada. */
class VentanaTest : ConFotos() {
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
      foto(t, "6b-ajustes-completos", Pagina.Ajustes, alto = 1700)
      foto(t, "6c-ajustes-letra-grande", Pagina.Ajustes, Apariencia(tema = Tema.SOL, letra = TamanoLetra.entries.last()), ancho = 760, alto = 1900)
      foto(t, "7-claro", Pagina.Canciones, Apariencia(tema = Tema.SOL))
      foto(t, "8-chica", Pagina.Inicio, ancho = 760, alto = 520)
      foto(t, "9-carpetas", Pagina.Carpetas)
      foto(t, "9a-grande", Pagina.Inicio) {
        grande = true
        colaAbierta = true
      }
      foto(t, "9b-grande-claro", Pagina.Inicio, Apariencia(tema = Tema.SOL), ancho = 760, alto = 520) { grande = true }
      foto(t, "9c-detalles", Pagina.Canciones) { dialogo = Dialogo.Detalles(cs.last()) }
      foto(t, "9d-agregar", Pagina.Canciones) { dialogo = Dialogo.AgregarCanciones(vista.listas.first().lista.id) }
      foto(t, "9e-eliminar", Pagina.Canciones) { dialogo = Dialogo.Eliminar(cs.last()) }
      dibujar(1180, 760, { TemaTonada(Apariencia()) { SueltaAqui() } }) { escena -> fotos.resolve("9g-soltar.png").writeBytes(checkNotNull(escena.render().encodeToData()).bytes) }
      t.actualizador.mirar { VersionNueva("3.0", "https://github.com/Camilo13/tonada/releases/tag/v3.0") }
      if (deVerdad == null) {
        runBlocking { t.papelera.eliminar(cs.last()) }
        foto(t, "9f-eliminadas", Pagina.Eliminadas)
      }
    } finally {
      runBlocking { t.terminar() }
    }
  }

  /** La misma barrita del celular, con el ratón: la letra cambia al soltar, no mientras se arrastra. */
  @Test
  fun `el tamano de la letra se mueve con la bolita`() {
    val elegidas = mutableListOf<TamanoLetra>()
    var letra by mutableStateOf(TamanoLetra.MEDIANA)
    val barrita: @Composable () -> Unit = {
      TemaTonada(Apariencia(letra = letra)) {
        LineaDeLetra(letra, Modifier.width(420.dp)) {
          elegidas += it
          letra = it
        }
      }
    }
    dibujar(420, 200, barrita) { escena ->
      var reloj = 0L
      suspend fun raton(que: PointerEventType, x: Float) {
        escena.sendPointerEvent(que, Offset(x, 22f), type = PointerType.Mouse, button = PointerButton.Primary.takeIf { que != PointerEventType.Move })
        repeat(4) {
          reloj += 40_000_000L
          escena.render(reloj)
          delay(10)
        }
      }
      raton(PointerEventType.Move, 210f)
      raton(PointerEventType.Press, 210f)
      for (x in 230..415 step 20) raton(PointerEventType.Move, x.toFloat())
      assertEquals(emptyList(), elegidas)
      raton(PointerEventType.Release, 415f)
      assertEquals(listOf(TamanoLetra.entries.last()), elegidas)
      // Y con un clic en la línea.
      raton(PointerEventType.Press, 8f)
      raton(PointerEventType.Release, 8f)
      assertEquals(TamanoLetra.entries.first(), letra)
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
      val contenido = @Composable {
        TemaTonada(a) {
          Surface(Modifier.fillMaxSize()) {
            FlowRow(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(32.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
              for (m in momentos) PanelDeCuenta(m, ReglasDeCuenta(), conDatosMoviles = m.aviso != null, nada, Modifier.width(330.dp))
            }
          }
        }
      }
      dibujar(1500, 1100, contenido) { escena ->
        escena.render(0)
        fotos.resolve("$nombre.png").writeBytes(checkNotNull(escena.render(400_000_000).encodeToData()).bytes)
      }
    }
  }

  @Test
  fun `al abrir se ve el logo y despues la app`() {
    val musica = raiz.resolve("musica")
    poner("mp3", musica, "x")
    val t = TonadaPc(raiz.resolve("datos").createDirectories(), musica) { ParlantesDeMentira() }
    try {
      t.empezar()
      esperar("leer la carpeta") { t.biblioteca.vista.value?.canciones?.size == 1 }
      dibujar(1180, 760, { Aplicacion(t) }) { escena ->
        // Un cuadro cada 16 ms del reloj de la escena; la animación dura cerca de un segundo.
        val fotosDe = mapOf(5 to "a-entrada-blanco", 45 to "b-entrada-color", 220 to "c-entrada-fin")
        for (i in 1..220) {
          val imagen = escena.render(i * 16_000_000L)
          delay(8)
          fotosDe[i]?.let { fotos.resolve("$it.png").writeBytes(checkNotNull(imagen.encodeToData()).bytes) }
        }
      }
      // Al final ya no está el fondo de la entrada encima: se ve la barra de abajo.
      assertTrue(fotos.resolve("c-entrada-fin.png").fileSize() > 3 * fotos.resolve("a-entrada-blanco.png").fileSize() / 2)
    } finally {
      runBlocking { t.terminar() }
    }
  }

  @Test
  fun `la version nueva se ve en cada momento`() {
    val sigue = CountDownLatch(1)
    val quieto =
      object : Instalador {
        override val tipo = "msi"

        override fun preparar(bajada: Path, en: Path) = sigue.await()

        override fun instalarAlCerrarse(bajada: Path, en: Path, abrir: Boolean, proceso: Long) = Unit
      }
    val datos = raiz.resolve("datos").createDirectories()
    // Ya se había bajado: solo falta prepararla.
    val bajada = datos.resolve("versiones").createDirectories().resolve("Tonada-9.9.msi").apply { writeBytes(ByteArray(10)) }
    val t = TonadaPc(datos, raiz.resolve("musica").createDirectories(), instalador = quieto) { ParlantesDeMentira() }
    try {
      t.empezar()
      t.actualizador.mirar { VersionNueva("9.9", "la página", ArchivoPublicado("x", "x", huellaDe(bajada), 10)) }
      esperar("que se entere") { t.actualizador.novedad.value == Novedad.Hay("9.9") }
      foto(t, "f-version-hay", Pagina.Inicio)
      t.actualizador.actualizar()
      esperar("prepararla") { t.actualizador.novedad.value == Novedad.Revisando("9.9") }
      foto(t, "f-version-preparando", Pagina.Inicio, Apariencia(tema = Tema.SOL))
      sigue.countDown()
      esperar("que quede lista") { t.actualizador.novedad.value == Novedad.Lista("9.9") }
      foto(t, "f-version-lista", Pagina.Ajustes, alto = 1500)
    } finally {
      sigue.countDown()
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
