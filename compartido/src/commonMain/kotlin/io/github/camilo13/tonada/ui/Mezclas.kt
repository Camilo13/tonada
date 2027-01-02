package io.github.camilo13.tonada.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.inicio.Falta
import io.github.camilo13.tonada.inicio.Mezcla
import io.github.camilo13.tonada.inicio.ParaTi
import io.github.camilo13.tonada.youtube.EnInternet

/*
 * El Inicio con internet en los celulares: las mezclas, los artistas parecidos y lo que te falta.
 * Las imágenes las trae y las dibuja cada app, que lo hace a su manera.
 */

/** «Tus mezclas». [imagen]: dibuja la de una canción. */
fun LazyListScope.tusMezclas(mezclas: List<Mezcla>, abrir: (Mezcla) -> Unit, imagen: @Composable (EnInternet, Modifier) -> Unit) {
  if (mezclas.isEmpty()) return
  item(key = "mezclas") {
    Seccion("Tus mezclas", "Hechas con tu música") {
      Carrusel(mezclas, { it.video }) { m -> Tarjeta(m.nombre, m.con, { abrir(m) }) { ArteDeMezcla(m, mezclas.indexOf(m), it, imagen) } }
    }
  }
}

/** Los artistas que te pueden gustar y lo que te falta de los tuyos. [abrir]: la página de un artista. [retrato]: el nombre y la dirección de su imagen. */
fun LazyListScope.tePuedenGustar(p: ParaTi, abrir: (String) -> Unit, retrato: @Composable (String, String?, Modifier) -> Unit) {
  if (p.parecidos.isNotEmpty()) {
    item(key = "parecidos") {
      Seccion("Artistas que te pueden gustar", "Parecidos a los que escuchas") {
        Carrusel(p.parecidos, { it.artista.url }) { a ->
          Tarjeta(a.artista.nombre, "Como ${a.como}", { abrir(a.artista.nombre) }, redonda = true) { retrato(a.artista.nombre, a.artista.imagen, it) }
        }
      }
    }
  }
  p.faltan.forEach { f -> item(key = "falta:" + f.artista) { TarjetaFalta(f, { abrir(f.artista) }) { retrato(f.artista, f.canciones.firstOrNull()?.imagen, it) } } }
}

@Composable
private fun TarjetaFalta(f: Falta, alTocar: () -> Unit, arte: @Composable (Modifier) -> Unit) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = alTocar),
  ) {
    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
      arte(Modifier.size(52.dp))
      Spacer(Modifier.width(14.dp))
      Column(Modifier.weight(1f)) {
        Text("De ${f.artista} te faltan ${f.canciones.size}", fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
          if (f.tienes > 0) "Tienes ${f.tienes} de sus canciones" else "Todavía no tienes ninguna",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Icon(Iconos.adelante, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.outline)
    }
  }
}

/** La carátula de una mezcla: cuatro de sus canciones y la etiqueta «Mezcla» del color de la app. [n]: cuál de las mezclas es. */
@Composable
fun ArteDeMezcla(m: Mezcla, n: Int, modifier: Modifier, imagen: @Composable (EnInternet, Modifier) -> Unit) {
  val acento = MaterialTheme.colorScheme.primary
  val desde = girarTono(acento, 24f * n)
  val hasta = girarTono(acento, 24f * n + 40f, 0.45f)
  val cuatro = m.canciones.drop(1).filter { it.imagen != null }.take(4)
  Box(modifier.clip(RoundedCornerShape(8.dp)).background(Brush.linearGradient(listOf(desde, hasta))), contentAlignment = Alignment.Center) {
    if (cuatro.size == 4) {
      Column(Modifier.fillMaxSize()) { for (fila in cuatro.chunked(2)) Row(Modifier.weight(1f).fillMaxWidth()) { for (c in fila) imagen(c, Modifier.weight(1f).fillMaxSize()) } }
    } else {
      Icon(Iconos.aleatorio, null, Modifier.fillMaxSize(0.42f), tint = tintaSobre(desde, hasta))
    }
    Text(
      "Mezcla",
      color = MaterialTheme.colorScheme.onPrimary,
      fontSize = 12.sp,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(4.dp)).background(acento).padding(horizontal = 6.dp, vertical = 2.dp),
    )
  }
}

/** Un artista de internet en redondo: sus iniciales y, cuando llega, su foto encima. */
@Composable
fun MarcoDeArtista(nombre: String, modifier: Modifier, foto: @Composable () -> Unit) {
  val (fondo, tinta) = colorDe(nombre, LocalTemaClaro.current)
  Box(modifier.clip(CircleShape).background(fondo), contentAlignment = Alignment.Center) {
    Text(iniciales(nombre), color = tinta, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    foto()
  }
}

/** Sin internet, o con datos y escuchar en línea solo para Wi-Fi: una línea arriba, y lo de siempre. */
@Composable
fun LineaSinInternet(texto: String, alTocar: (() -> Unit)? = null) {
  Row(
    Modifier.fillMaxWidth()
      .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp)
      .clip(MaterialTheme.shapes.small)
      .let { if (alTocar != null) it.clickable(onClick = alTocar) else it }
      .background(MaterialTheme.colorScheme.surfaceContainerHigh)
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(Iconos.sinInternet, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.width(10.dp))
    Text(texto, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
    if (alTocar != null) Icon(Iconos.adelante, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.outline)
  }
}
