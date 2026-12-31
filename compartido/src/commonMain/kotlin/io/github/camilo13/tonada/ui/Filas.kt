package io.github.camilo13.tonada.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.reglas.formatoTiempo

/**
 * Una canción en una lista: carátula, nombre, ♥, artista y duración, y el menú ⋮. Tocarla la
 * pone a sonar; dejarla apretada abre el menú, igual que el ⋮.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilaDeCancion(
  c: Cancion,
  suena: Boolean,
  alTocar: () -> Unit,
  abrirMenu: () -> Unit,
  numero: Int? = null,
  margenDerecho: Dp = 4.dp,
  portada: (@Composable (Modifier) -> Unit)?,
) {
  Row(
    Modifier.fillMaxWidth()
      .combinedClickable(onClick = alTocar, onLongClick = abrirMenu, onLongClickLabel = "Más opciones")
      .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = margenDerecho),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (numero != null) {
      Text(
        numero.toString(),
        Modifier.width(32.dp),
        textAlign = TextAlign.Center,
        color = if (suena) colorAcentoTexto else MaterialTheme.colorScheme.outline,
      )
      Spacer(Modifier.width(8.dp))
    }
    if (portada != null) {
      portada(Modifier.size(50.dp))
      Spacer(Modifier.width(12.dp))
    }
    Column(Modifier.weight(1f)) {
      Text(
        c.titulo,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        fontWeight = FontWeight.SemiBold,
        color = if (suena) colorAcentoTexto else MaterialTheme.colorScheme.onSurface,
      )
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (c.favorita) {
          Icon(Iconos.corazonLleno, "Me gusta", Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
          Spacer(Modifier.width(4.dp))
        }
        Text(
          "${c.artista} · ${formatoTiempo(c.duracionMs)}",
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    IconButton(onClick = abrirMenu) {
      Icon(Iconos.mas, "Más opciones", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
  }
}

/** El botón de mezclar, prendido si el aleatorio está prendido. */
@Composable
fun BotonMezclar(alTocar: () -> Unit, habilitado: Boolean, aleatorio: Boolean, descripcion: String = "Reproducir en orden aleatorio") {
  IconButton(onClick = alTocar, enabled = habilitado, modifier = Modifier.size(52.dp)) {
    Icon(
      Iconos.aleatorio,
      descripcion,
      Modifier.size(30.dp),
      tint = if (aleatorio) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

/** Encima de Canciones y Recientes: cuántas son y los botones de mezclar y reproducir todas. */
@Composable
fun BarraTodas(canciones: List<Cancion>, aleatorio: Boolean, mezclar: () -> Unit, reproducir: () -> Unit) {
  Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(resumen(canciones), color = MaterialTheme.colorScheme.outline, modifier = Modifier.weight(1f))
    BotonMezclar(mezclar, canciones.isNotEmpty(), aleatorio, "Reproducir todas en orden aleatorio")
    Spacer(Modifier.width(8.dp))
    BotonPlay(reproducir, canciones.isNotEmpty(), "Reproducir todas")
  }
}

/**
 * La cabecera de un artista, álbum, carpeta o lista: la carátula grande, qué es, el nombre,
 * cuántas canciones y los botones de mezclar y reproducir.
 */
@Composable
fun CabeceraColeccion(
  tipo: String,
  titulo: String,
  sub: String?,
  hayCanciones: Boolean,
  aleatorio: Boolean,
  mezclar: () -> Unit,
  reproducir: () -> Unit,
  arte: @Composable (Modifier) -> Unit,
) {
  Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
    arte(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 250.dp).fillMaxWidth(0.64f).aspectRatio(1f).shadow(16.dp, RoundedCornerShape(8.dp)))
    Spacer(Modifier.height(20.dp))
    Text(tipo, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(titulo, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 32.sp)
    if (sub != null) Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      Spacer(Modifier.weight(1f))
      BotonMezclar(mezclar, hayCanciones, aleatorio)
      Spacer(Modifier.width(8.dp))
      BotonPlay(reproducir, hayCanciones, "Reproducir $titulo")
    }
  }
}

/**
 * Arriba de cada pestaña: el título grande y a la derecha un botón.
 * El margen de la barra del celular lo pone la pantalla, para que al bajar nada pase por debajo de la hora.
 */
@Composable
fun CabeceraDePestana(titulo: String, boton: (@Composable () -> Unit)? = null) {
  Row(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 16.dp, bottom = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(titulo, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
    boton?.invoke()
  }
}

@Composable
fun TituloDeGrupo(texto: String) {
  Text(texto, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 8.dp))
}

/** Una opción del ⋮ de arriba. */
class Opcion(val icono: ImageVector, val texto: String, val peligro: Boolean = false, val accion: () -> Unit)

/** Volver y, si hay [opciones], el ⋮ que las muestra. */
@Composable
fun BarraSuperior(volver: () -> Unit, opciones: List<Opcion>) {
  var abierto by remember { mutableStateOf(false) }
  Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    IconButton(onClick = volver) { Icon(Iconos.atras, "Volver") }
    Spacer(Modifier.weight(1f))
    if (opciones.isNotEmpty()) {
      Box {
        IconButton(onClick = { abierto = true }) { Icon(Iconos.mas, "Más opciones") }
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
          opciones.forEach { o ->
            val color = if (o.peligro) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            DropdownMenuItem(
              text = { Text(o.texto, color = color) },
              leadingIcon = { Icon(o.icono, null, tint = if (o.peligro) color else MaterialTheme.colorScheme.onSurfaceVariant) },
              onClick = {
                abierto = false
                o.accion()
              },
            )
          }
        }
      }
    }
  }
}

/** Un ajuste que se prende o se apaga. El toque lo recibe toda la fila; el interruptor solo lo muestra. */
@Composable
fun Interruptor(titulo: String, prendido: Boolean, texto: String, arriba: Dp, alCambiar: (Boolean) -> Unit) {
  Row(
    Modifier.fillMaxWidth()
      .toggleable(value = prendido, role = Role.Switch, onValueChange = alCambiar)
      .padding(start = 16.dp, end = 16.dp, top = arriba, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(titulo, fontWeight = FontWeight.SemiBold)
      Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.width(16.dp))
    Switch(checked = prendido, onCheckedChange = null)
  }
}

@Composable
fun DatoDeAjustes(nombre: String, valor: String) {
  Column {
    // En un renglón si caben; con la letra grande el dato baja al siguiente en vez de partir palabras.
    FlowRow(
      Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(nombre, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
      Text(valor, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
    }
    Spacer(Modifier.height(12.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
  }
}

/** Lo que falta y el botón para arreglarlo. */
@Composable
fun NotaConBoton(icono: ImageVector, texto: String, boton: String, alTocar: () -> Unit) {
  Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Button(onClick = alTocar) {
      Icon(icono, null, Modifier.size(20.dp))
      Spacer(Modifier.width(8.dp))
      Text(boton)
    }
  }
}

/** Una buena noticia con ícono, del color de la app (con el acento en Rosa, también es rosa). */
@Composable
fun Nota(icono: ImageVector, texto: String) {
  val color = colorAcentoTexto
  Row(
    Modifier.fillMaxWidth()
      .padding(horizontal = 16.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(color.copy(alpha = if (LocalTemaClaro.current) 0.10f else 0.14f))
      .padding(14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icono, null, Modifier.size(22.dp), tint = color)
    Spacer(Modifier.width(12.dp))
    Text(texto, color = color, fontWeight = FontWeight.SemiBold)
  }
}
