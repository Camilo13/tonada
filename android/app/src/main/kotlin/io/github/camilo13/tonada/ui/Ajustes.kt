package io.github.camilo13.tonada.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.datos.AjustesEnLinea
import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.reglas.GASTO_EN_LINEA
import io.github.camilo13.tonada.reglas.formatoDuracionLarga
import io.github.camilo13.tonada.reglas.formatoTamano
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.textoLoQueSono
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Ajustes: el modo de la pantalla, el color de la app, el tamaño de la letra, si
 * puede sonar con la pantalla apagada, si escucha en línea con datos móviles, cuánta música hay
 * y qué es Tonada. Se guarda al tocar, sin botón de guardar.
 */
@Composable
fun PantallaAjustes(vista: Vista, apariencia: Apariencia, sinRestriccion: Boolean, margen: PaddingValues) {
  val contexto = LocalContext.current
  val preferencias = contexto.contenedor.preferencias
  val alcance = rememberCoroutineScope()
  val nav = LocalAcciones.current.navegador
  LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = margen) {
    item(key = "arriba") {
      Column {
        IconButton(onClick = { nav.volver() }, modifier = Modifier.padding(4.dp)) { Icon(Iconos.atras, "Volver") }
        Text("Ajustes", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 16.dp))
      }
    }
    item(key = "cuenta") {
      Seccion("Tu cuenta") { PanelDeCuenta(contexto.contenedor.cuenta, preferencias, conDatosMoviles = true, Modifier.padding(horizontal = 16.dp)) }
    }
    item(key = "modo") {
      Seccion("Modo") {
        OpcionesTema(apariencia.tema) { t -> alcance.launch { preferencias.ponerTema(t) } }
      }
    }
    item(key = "color") {
      Seccion("Color") {
        OpcionesAcento(apariencia.acento) { a -> alcance.launch { preferencias.ponerAcento(a) } }
      }
    }
    item(key = "letra") {
      Seccion("Tamaño de la letra") {
        LineaDeLetra(apariencia.letra) { l -> alcance.launch { preferencias.ponerLetra(l) } }
      }
    }
    item(key = "bateria") { Seccion("Con la pantalla apagada") { Bateria(sinRestriccion) } }
    item(key = "avisos") { Seccion("Avisos") { Notificaciones() } }
    item(key = "internet") {
      val enLinea by preferencias.ajustesEnLinea.collectAsStateWithLifecycle(AjustesEnLinea())
      Seccion("Internet") {
        Interruptor(
          "Escuchar en línea con datos móviles",
          enLinea.conDatos,
          if (enLinea.conDatos) GASTO_EN_LINEA else "Apagado: escuchas en línea solo con Wi-Fi. Lo que ya tienes en el celular suena siempre.",
          arriba = 4.dp,
        ) { si -> alcance.launch { preferencias.ponerEnLineaConDatos(si) } }
        // Apagado, el Inicio no le pide nada a YouTube Music.
        Interruptor(
          "Mezclas y Explorar en el Inicio",
          enLinea.inicio,
          if (enLinea.inicio) INICIO_CON_INTERNET_PRENDIDO else "Apagado: el Inicio muestra solo lo de tu celular y no le pide nada a YouTube Music.",
          arriba = 12.dp,
        ) { si -> alcance.launch { preferencias.ponerInicioConInternet(si) } }
        LoQueSonoEnLinea()
      }
    }
    item(key = "musica") { Seccion("Tu música") { TuMusica(vista) } }
    item(key = "acerca") { Seccion("Acerca de Tonada") { Acerca() } }
  }
}

/** Si Android puede pararla con la pantalla apagada. */
@Composable
private fun Bateria(sinRestriccion: Boolean) {
  val contexto = LocalContext.current
  if (sinRestriccion) Nota(Iconos.escudo, "Tonada puede seguir sonando con la pantalla apagada: el celular no la va a parar.")
  else
    NotaConBoton(
      Iconos.escudo,
      "Si la música se para sola con la pantalla apagada, abre los ajustes de Tonada → Batería y elige «Sin restricciones».",
      "Abrir los ajustes de Tonada",
    ) {
      abrirAjustesDeLaApp(contexto)
    }
}

/** Si Tonada puede avisar (lo que baja de YouTube, las versiones nuevas); si no, cómo prenderlo. */
@Composable
private fun Notificaciones() {
  val contexto = LocalContext.current
  val avisos = contexto.contenedor.avisos
  var permitidos by remember { mutableStateOf(avisos.permitidos()) }
  // Al volver de los ajustes del celular se revisa otra vez.
  LifecycleResumeEffect(Unit) {
    permitidos = avisos.permitidos()
    onPauseOrDispose {}
  }
  if (permitidos) Nota(Iconos.campana, "Tonada te avisa cómo va lo que baja de YouTube y cuándo hay una versión nueva lista para instalar.")
  else
    NotaConBoton(
      Iconos.campana,
      "Los avisos están apagados: no vas a ver cómo va lo que baja de YouTube ni cuándo hay una versión nueva.",
      "Prender los avisos",
    ) {
      abrirAvisosDeLaApp(contexto)
    }
}

/** Lo que se le cuenta a YouTube Music para armar el Inicio, dicho en Ajustes. */
private const val INICIO_CON_INTERNET_PRENDIDO =
  "Con internet, el Inicio trae mezclas hechas con lo que más escuchas y Explorar. Para eso busca en YouTube Music, sin cuenta, el artista y el nombre de algunas de tus canciones; nada más sale del celular."

/** Cuánto ocupa lo que ya sonó en línea, con «Borrar». */
@Composable
private fun LoQueSonoEnLinea() {
  val cache = LocalContext.current.contenedor.cacheEnLinea
  val alcance = rememberCoroutineScope()
  var ocupa by remember { mutableStateOf<Long?>(null) }
  LaunchedEffect(cache) { ocupa = withContext(Dispatchers.IO) { cache.ocupa() } }
  Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text("Lo que ya sonó en línea", fontWeight = FontWeight.SemiBold)
      Text(textoLoQueSono(ocupa?.takeIf { it > 0 }?.let(::formatoTamano)), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.width(8.dp))
    TextButton(
      onClick = {
        alcance.launch {
          ocupa = withContext(Dispatchers.IO) {
            cache.borrar()
            cache.ocupa()
          }
        }
      },
      enabled = (ocupa ?: 0L) > 0L,
    ) {
      Text("Borrar", fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
private fun TuMusica(vista: Vista) {
  Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    DatoDeAjustes("Canciones", "${plural(vista.canciones.size, "canción", "canciones")} · ${formatoTamano(vista.tamanoTotal)}")
    DatoDeAjustes("Para escuchar todo", formatoDuracionLarga(vista.duracionTotalMs))
    DatoDeAjustes("Tus listas", plural(vista.listas.size, "lista", "listas"))
    Text(
      "Las canciones suenan desde donde ya están (WhatsApp, Bluetooth, Descargas o la tarjeta): Tonada no las copia ni ocupa más espacio.",
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun Acerca() {
  val contexto = LocalContext.current
  val version = remember { runCatching { contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName }.getOrNull() }
  Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      "Una tonada es una canción del campo. Esta app es tuya: no tiene publicidad ni rastreo. Las canciones viven en tu celular, y solo si entras con tu cuenta se guarda una copia en tu Google Drive, para tus otros aparatos. Tonada usa internet para eso, para buscar, escuchar y bajar de YouTube lo que le pides y para ver si hay una versión nueva.",
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    // El logo, del color que se eligió arriba.
    Logo(MaterialTheme.colorScheme.primary, Modifier.size(88.dp).align(Alignment.CenterHorizontally).padding(top = 8.dp))
    if (version != null) {
      Text(
        "Versión $version",
        color = MaterialTheme.colorScheme.outline,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
      )
    }
  }
}

