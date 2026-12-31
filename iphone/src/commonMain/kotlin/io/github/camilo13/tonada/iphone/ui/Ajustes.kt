package io.github.camilo13.tonada.iphone.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.reglas.formatoDuracionLarga
import io.github.camilo13.tonada.reglas.formatoTamano
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.ui.DatoDeAjustes
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.LineaDeLetra
import io.github.camilo13.tonada.ui.Logo
import io.github.camilo13.tonada.ui.OpcionesAcento
import io.github.camilo13.tonada.ui.OpcionesTema
import io.github.camilo13.tonada.ui.PanelDeCuenta
import io.github.camilo13.tonada.ui.Seccion
import kotlinx.coroutines.launch

/** La cuenta, cómo se ve Tonada y cuánta música hay. Se guarda al tocar, sin botón de guardar. */
@Composable
fun PantallaAjustes(vista: Vista, apariencia: Apariencia, margen: PaddingValues) {
  val acciones = LocalAcciones.current
  val tonada = acciones.tonada
  val preferencias = tonada.preferencias
  val alcance = rememberCoroutineScope()
  LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = margen) {
    item(key = "arriba") {
      Column {
        IconButton(onClick = acciones.nav::volver, modifier = Modifier.padding(4.dp)) { Icon(Iconos.atras, "Volver") }
        Text("Ajustes", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 16.dp))
      }
    }
    item(key = "cuenta") { Seccion("Tu cuenta") { PanelDeCuenta(tonada.cuenta, preferencias, conDatosMoviles = true, Modifier.padding(horizontal = 16.dp)) } }
    item(key = "modo") { Seccion("Modo") { OpcionesTema(apariencia.tema) { t -> alcance.launch { preferencias.ponerTema(t) } } } }
    item(key = "color") { Seccion("Color") { OpcionesAcento(apariencia.acento) { a -> alcance.launch { preferencias.ponerAcento(a) } } } }
    item(key = "letra") { Seccion("Tamaño de la letra") { LineaDeLetra(apariencia.letra) { l -> alcance.launch { preferencias.ponerLetra(l) } } } }
    item(key = "musica") { Seccion("Tu música") { TuMusica(vista, tonada.apple.elegirAudios) } }
    item(key = "acerca") { Seccion("Acerca de Tonada") { Acerca(tonada.apple.version) } }
  }
}

@Composable
private fun TuMusica(vista: Vista, elegirAudios: () -> Unit) {
  Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    DatoDeAjustes("Canciones", "${plural(vista.canciones.size, "canción", "canciones")} · ${formatoTamano(vista.tamanoTotal)}")
    DatoDeAjustes("Para escuchar todo", formatoDuracionLarga(vista.duracionTotalMs))
    DatoDeAjustes("Tus listas", plural(vista.listas.size, "lista", "listas"))
    Text(
      "Está en la app Archivos, en «En mi iPhone» → «Tonada». Lo que pongas en esa carpeta aparece aquí, y desde otra app puedes compartir un audio con Tonada.",
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedButton(onClick = elegirAudios) {
      Icon(Iconos.agregar, null, Modifier.size(20.dp))
      Spacer(Modifier.width(8.dp))
      Text("Elegir audios en Archivos")
    }
  }
}

@Composable
private fun Acerca(version: String) {
  Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      "Una tonada es una canción del campo. Esta app es tuya: no tiene publicidad ni rastreo. Las canciones viven en tu iPhone, y solo si entras con tu cuenta se guarda una copia en tu Google Drive, para tus otros aparatos. Buscar y bajar de YouTube todavía es cosa del celular Android y del computador: lo que bajes allá llega aquí con tu cuenta.",
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    // El logo, del color que se eligió arriba.
    Logo(MaterialTheme.colorScheme.primary, Modifier.size(88.dp).align(Alignment.CenterHorizontally).padding(top = 8.dp))
    Text("Versión $version", color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp))
  }
}
