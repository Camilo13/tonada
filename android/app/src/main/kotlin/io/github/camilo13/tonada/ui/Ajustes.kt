package io.github.camilo13.tonada.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.reglas.Acento
import io.github.camilo13.tonada.reglas.Tema
import io.github.camilo13.tonada.reglas.formatoDuracionLarga
import io.github.camilo13.tonada.reglas.formatoTamano
import io.github.camilo13.tonada.reglas.plural
import kotlinx.coroutines.launch

/**
 * Ajustes, como en la web: el modo de la pantalla, el color de la app, si puede sonar con la
 * pantalla apagada, cuánta música hay y qué es Tonada. Se guarda al tocar, sin botón de guardar.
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
    item(key = "bateria") { Seccion("Con la pantalla apagada") { Bateria(sinRestriccion) } }
    item(key = "musica") { Seccion("Tu música") { TuMusica(vista) } }
    item(key = "acerca") { Seccion("Acerca de Tonada") { Acerca() } }
  }
}

/** Oscuro, Modo sol y Automático: tres botones grandes, el elegido con el borde del color de la app. */
@Composable
private fun OpcionesTema(elegido: Tema, alElegir: (Tema) -> Unit) {
  // Las tres del mismo alto aunque una ayuda ocupe dos renglones y otra uno.
  Row(
    Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(horizontal = 16.dp).selectableGroup(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Tema.entries.forEach { t ->
      val si = t == elegido
      val forma = RoundedCornerShape(16.dp)
      Column(
        Modifier.weight(1f)
          .fillMaxHeight()
          .clip(forma)
          .background(MaterialTheme.colorScheme.surfaceContainerHigh)
          .border(if (si) 2.5.dp else 0.dp, if (si) MaterialTheme.colorScheme.primary else Color.Transparent, forma)
          .selectable(selected = si, role = Role.RadioButton) { alElegir(t) }
          .padding(start = 6.dp, end = 6.dp, top = 16.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          when (t) {
            Tema.OSCURO -> Iconos.luna
            Tema.SOL -> Iconos.sol
            Tema.AUTO -> Iconos.auto
          },
          null,
          tint = if (si) colorAcentoTexto else MaterialTheme.colorScheme.onSurface,
        )
        Text(t.nombre, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        Text(t.ayuda, fontSize = 12.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
      }
    }
  }
}

/** Los seis colores, cada uno pintado como se ve en el modo de ahora; el elegido con un anillo y ✓. */
@Composable
private fun OpcionesAcento(elegido: Acento, alElegir: (Acento) -> Unit) {
  val claro = LocalTemaClaro.current
  val fondo = MaterialTheme.colorScheme.background
  // Como la web: seis columnas iguales con 4 de separación dentro del margen de la pantalla.
  Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Acento.entries.forEach { a ->
      val si = a == elegido
      val color = Color(if (claro) a.claro else a.oscuro)
      Column(
        Modifier.weight(1f)
          .clip(RoundedCornerShape(14.dp))
          .selectable(selected = si, role = Role.RadioButton) { alElegir(a) }
          .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Box(
          Modifier.size(52.dp).border(2.5.dp, if (si) color else Color.Transparent, CircleShape).padding(4.dp).background(fondo, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Box(Modifier.size(44.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
            if (si) Icon(Iconos.check, null, Modifier.size(22.dp), tint = Color(if (claro) a.claroSobre else a.oscuroSobre))
          }
        }
        Spacer(Modifier.height(6.dp))
        // Un solo renglón: si no cabe (letra grande del celular), se achica un poco en vez de partirse.
        Text(
          a.nombre,
          maxLines = 1,
          autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
          fontWeight = FontWeight.Bold,
          color = if (si) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

/** Si Android puede pararla con la pantalla apagada: lo que en la web era «Proteger mi música». */
@Composable
private fun Bateria(sinRestriccion: Boolean) {
  val contexto = LocalContext.current
  if (sinRestriccion) {
    Nota(Iconos.escudo, "Tonada puede seguir sonando con la pantalla apagada: el celular no la va a parar.", exito = true)
  } else {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(
        "Si la música se para sola con la pantalla apagada, abre los ajustes de Tonada → Batería y elige «Sin restricciones».",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Button(onClick = { abrirAjustesDeLaApp(contexto) }) {
        Icon(Iconos.escudo, null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("Abrir los ajustes de Tonada")
      }
    }
  }
}

@Composable
private fun TuMusica(vista: Vista) {
  Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Dato("Canciones", "${plural(vista.canciones.size, "canción", "canciones")} · ${formatoTamano(vista.tamanoTotal)}")
    Dato("Para escuchar todo", formatoDuracionLarga(vista.duracionTotalMs))
    Dato("Tus listas", plural(vista.listas.size, "lista", "listas"))
    Text(
      "Las canciones suenan desde donde ya están (WhatsApp, Bluetooth, Descargas o la tarjeta): Tonada no las copia ni ocupa más espacio.",
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun Dato(nombre: String, valor: String) {
  Column {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(nombre, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
      Text(valor, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
    }
    Spacer(Modifier.height(12.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
  }
}

@Composable
private fun Acerca() {
  val contexto = LocalContext.current
  val version = remember { runCatching { contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName }.getOrNull() }
  Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      "Una tonada es una canción del campo. Esta app es tuya: no tiene publicidad, ni cuentas, ni rastreo. Las canciones viven en tu celular y nunca salen de él; Tonada solo usa internet para ver si hay una versión nueva.",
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

/** Una nota con ícono, en verde si es una buena noticia, como .nota-exito de la web. */
@Composable
private fun Nota(icono: androidx.compose.ui.graphics.vector.ImageVector, texto: String, exito: Boolean) {
  val claro = LocalTemaClaro.current
  val verde = if (claro) Color(0xFF136C3A) else Color(0xFF6FD99B)
  val color = if (exito) verde else MaterialTheme.colorScheme.onSurfaceVariant
  Row(
    Modifier.fillMaxWidth()
      .padding(horizontal = 16.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(if (exito) verde.copy(alpha = if (claro) 0.10f else 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh)
      .padding(14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icono, null, Modifier.size(22.dp), tint = color)
    Spacer(Modifier.width(12.dp))
    Text(texto, color = color, fontWeight = FontWeight.SemiBold)
  }
}
