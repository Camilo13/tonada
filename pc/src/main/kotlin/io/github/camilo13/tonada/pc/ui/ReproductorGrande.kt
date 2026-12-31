package io.github.camilo13.tonada.pc.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.reproductor.EnLaCola
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.LocalTemaClaro

/**
 * Lo que suena, en grande, sobre un color de su carátula. Los botones siguen abajo, en su sitio de
 * siempre. Se abre tocando la carátula de la barra y se cierra igual, con ⌄ o con Escape.
 */
@Composable
fun ReproductorGrande(c: EnLaCola, origen: String?, vista: Vista?, modifier: Modifier = Modifier) {
  val v = LocalVentana.current
  val fondo = MaterialTheme.colorScheme.background
  val color by animateColorAsState(colorDeLaPortada(c), tween(600))
  // Un Surface, para que los clics no pasen a la página que quedó debajo.
  Surface(modifier, color = fondo) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to lerp(fondo, color, if (LocalTemaClaro.current) 0.34f else 0.72f), 0.88f to fondo))) {
      Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          BotonIcono(Iconos.abajo, "Cerrar", { v.grande = false }, color = MaterialTheme.colorScheme.onBackground, tamano = 26.dp)
          Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Sonando desde", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(origen ?: "Tu música", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          // El mismo espacio que el botón, para que quede en el centro.
          Spacer(Modifier.size(36.dp))
        }
        BoxWithConstraints(Modifier.weight(1f).padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
          PortadaDe(c, Modifier.size(minOf(maxWidth, maxHeight, 520.dp)), grande = true, forma = RoundedCornerShape(12.dp))
        }
        Text(
          c.titulo,
          Modifier.widthIn(max = 720.dp),
          fontSize = 28.sp,
          lineHeight = 34.sp,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          c.artista,
          Modifier.clickable {
            v.grande = false
            v.ir(if (c.tuya != null) Pagina.Artista(c.artista.trim()) else Pagina.ArtistaDeInternet(c.artista.trim()))
          },
          fontSize = 17.sp,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.padding(vertical = 10.dp).height(40.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { LoQueSePuedeHacer(c, vista) }
      }
    }
  }
}

@Composable
private fun LoQueSePuedeHacer(c: EnLaCola, vista: Vista?) {
  val v = LocalVentana.current
  MeGustaOGuardar(c, vista)
  val tuya = c.tuya ?: return
  var menu by remember { mutableStateOf(false) }
  BotonIcono(Iconos.listaMas, "Agregar a una lista", { v.dialogo = Dialogo.AgregarALista(listOf(tuya)) })
  BotonIcono(Iconos.info, "Detalles", { v.dialogo = Dialogo.Detalles(tuya) })
  Box {
    BotonIcono(Iconos.mas, "Más opciones", { menu = true })
    MenuDeCancion(tuya, menu, enLista = null) { menu = false }
  }
}
