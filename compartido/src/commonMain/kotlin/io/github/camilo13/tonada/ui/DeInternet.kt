package io.github.camilo13.tonada.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.importar.Bajada
import io.github.camilo13.tonada.reglas.BUSCAR_EN_VIDEOS
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.GASTO_EN_LINEA
import io.github.camilo13.tonada.reglas.SIN_INTERNET_TEXTO
import io.github.camilo13.tonada.reglas.SIN_INTERNET_TITULO
import io.github.camilo13.tonada.reglas.detalleYaLaTienes
import io.github.camilo13.tonada.reglas.formatoTiempo
import io.github.camilo13.tonada.reglas.textoDespues
import io.github.camilo13.tonada.reglas.textoNadaEnCanciones
import io.github.camilo13.tonada.reglas.textoNadaEnInternet
import io.github.camilo13.tonada.reglas.textoNoSeBusco
import io.github.camilo13.tonada.reglas.textoYaLaTienes
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.TipoDeBusqueda

/*
 * Las piezas de lo que llega de internet, iguales en el celular y en el iPhone: las filas de Buscar, las
 * páginas de álbumes y listas, y lo que se está guardando. Cada app pone las carátulas a su modo.
 */

/**
 * La parte «En internet» de Buscar, después de lo tuyo: el título, y según cómo vaya, las canciones
 * ([filas]), «Buscando…», el error con «Reintentar» o «Ver más».
 */
fun LazyListScope.seccionEnInternet(
  estado: EnLinea,
  /** «Canciones» o «Videos y mixes», y qué hacer al elegir. */
  tipo: TipoDeBusqueda,
  alElegir: (TipoDeBusqueda) -> Unit,
  reintentar: () -> Unit,
  verMas: () -> Unit,
  filas: LazyListScope.() -> Unit,
) {
  if (estado == EnLinea.Nada) return
  item(key = "t-internet") { TituloEnInternet(tipo, alElegir) }
  when (estado) {
    EnLinea.Nada -> Unit
    EnLinea.Buscando -> item(key = "i-buscando") { Cargando("Buscando en internet…") }
    is EnLinea.Fallo ->
      item(key = "i-fallo") {
        Column(Modifier.padding(start = 16.dp, end = 8.dp)) {
          Text(textoNoSeBusco(estado.motivo), color = MaterialTheme.colorScheme.onSurfaceVariant)
          TextButton(onClick = reintentar) { Text("Reintentar") }
        }
      }
    is EnLinea.Listo -> {
      if (estado.pagina.canciones.isEmpty()) {
        item(key = "i-nada") {
          if (estado.tipo == TipoDeBusqueda.CANCIONES) {
            Column(Modifier.padding(start = 16.dp, end = 8.dp)) {
              Text(textoNadaEnCanciones(estado.consulta), color = MaterialTheme.colorScheme.onSurfaceVariant)
              TextButton(onClick = { alElegir(TipoDeBusqueda.VIDEOS) }) { Text(BUSCAR_EN_VIDEOS) }
            }
          } else {
            Text(textoNadaEnInternet(estado.consulta), Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
      filas()
      when {
        estado.trayendoMas -> item(key = "i-mas") { Cargando("Trayendo más…") }
        estado.falloMas ->
          item(key = "i-mas") {
            Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
              Text("No se pudo traer más.", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
              TextButton(onClick = verMas) { Text("Reintentar") }
            }
          }
        estado.pagina.hayMas -> item(key = "i-mas") { TextButton(onClick = verMas, Modifier.padding(start = 4.dp)) { Text("Ver más") } }
      }
    }
  }
}

@Composable
private fun TituloEnInternet(tipo: TipoDeBusqueda, alElegir: (TipoDeBusqueda) -> Unit) {
  Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 4.dp)) {
    Row(verticalAlignment = Alignment.Bottom) {
      Text("En internet", fontSize = 22.sp, fontWeight = FontWeight.Bold)
      Spacer(Modifier.width(10.dp))
      Text(
        if (tipo == TipoDeBusqueda.CANCIONES) "YouTube Music" else "YouTube",
        Modifier.padding(bottom = 3.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    // Los mixes casi nunca están en las canciones de YouTube Music: están en los videos.
    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      FilterChip(selected = tipo == TipoDeBusqueda.CANCIONES, onClick = { alElegir(TipoDeBusqueda.CANCIONES) }, label = { Text("Canciones") })
      FilterChip(selected = tipo == TipoDeBusqueda.VIDEOS, onClick = { alElegir(TipoDeBusqueda.VIDEOS) }, label = { Text("Videos y mixes") })
    }
  }
}

@Composable
fun Cargando(texto: String) {
  Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    Spacer(Modifier.width(12.dp))
    Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

/**
 * Una canción de internet: su carátula, el nombre y el artista, y a la derecha lo que pasa con
 * ella (⬇, «En fila», cuánto va, «Guardada» o «Ya la tienes»). Tocarla la hace sonar en línea
 * (la tuya, si ya la tienes); si es la que suena, el nombre va del color de la app. [fraccion]
 * se lee solo en la que baja, para que las demás no se redibujen con cada avance.
 */
@Composable
fun FilaEnInternet(f: FilaDeInternet, suena: Boolean, fraccion: () -> Float?, alTocar: () -> Unit, alBoton: () -> Unit, portada: @Composable (Modifier) -> Unit) {
  val c = f.cancion
  val variante = MaterialTheme.colorScheme.onSurfaceVariant
  Row(
    Modifier.fillMaxWidth()
      .heightIn(min = 66.dp)
      .clickable(onClick = alTocar, role = Role.Button)
      .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    portada(Modifier.size(50.dp))
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
      Text(
        c.titulo,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        fontWeight = FontWeight.SemiBold,
        color = if (suena) colorAcentoTexto else MaterialTheme.colorScheme.onSurface,
      )
      Text(
        listOfNotNull(c.artista, c.duracionMs.takeIf { it > 0 }?.let(::formatoTiempo)).joinToString(" · "),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodySmall,
        color = variante,
      )
      val otra = f.otra
      if (otra != null && f.estado == EstadoEnInternet.PARA_GUARDAR) {
        Text(
          "Tienes otra versión · ${formatoTiempo(otra.duracionMs)}",
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
    when (f.estado) {
      EstadoEnInternet.PARA_GUARDAR ->
        IconButton(onClick = alBoton) { Icon(Iconos.descargar, "Guardar «${c.titulo}» en tu música", tint = variante) }
      EstadoEnInternet.EN_FILA -> Etiqueta(Iconos.reloj, "En fila", variante, "Quitar «${c.titulo}» de la fila", alBoton)
      EstadoEnInternet.BAJANDO -> IconButton(onClick = alBoton) { AnilloDeBajada(fraccion(), "Cancelar la bajada de «${c.titulo}»") }
      EstadoEnInternet.GUARDADA -> Etiqueta(Iconos.check, "Guardada", MaterialTheme.colorScheme.primary)
      EstadoEnInternet.YA_LA_TIENES -> Etiqueta(null, "Ya la tienes", variante)
    }
  }
}

/** Cuánto va la bajada (o que empieza, si [fraccion] es null), con una × porque tocarlo la cancela. */
@Composable
fun AnilloDeBajada(fraccion: Float?, descripcion: String, tamano: Dp = 26.dp) {
  Box(contentAlignment = Alignment.Center) {
    val acento = MaterialTheme.colorScheme.primary
    val variante = MaterialTheme.colorScheme.onSurfaceVariant
    val pista = variante.copy(alpha = 0.25f)
    if (fraccion == null) {
      CircularProgressIndicator(Modifier.size(tamano), color = acento, strokeWidth = 2.5.dp, trackColor = pista)
    } else {
      CircularProgressIndicator(progress = { fraccion }, Modifier.size(tamano), color = acento, strokeWidth = 2.5.dp, trackColor = pista)
    }
    Icon(Iconos.cerrar, descripcion, Modifier.size(tamano * 0.46f), tint = variante)
  }
}

/** Un texto corto a la derecha de la fila, que se puede tocar si trae [alTocar]. */
@Composable
private fun Etiqueta(icono: ImageVector?, texto: String, color: Color, descripcion: String? = null, alTocar: (() -> Unit)? = null) {
  val toque = if (alTocar != null) Modifier.clip(RoundedCornerShape(50)).clickable(onClick = alTocar, onClickLabel = descripcion, role = Role.Button) else Modifier
  Row(toque.heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    if (icono != null) Icon(icono, null, Modifier.size(16.dp), tint = color)
    Text(texto, color = color, style = MaterialTheme.typography.labelLarge)
  }
}

/**
 * La carátula de una de internet: mientras llega (o si no hay), el color y la nota de siempre.
 * [imagen]: cómo la trae y la dibuja cada app, por su dirección.
 */
@Composable
fun MarcoDeInternet(c: EnInternet, modifier: Modifier, forma: Shape, imagen: @Composable (String) -> Unit) {
  val (fondo, tinta) = colorDe(c.artista ?: c.titulo, LocalTemaClaro.current)
  Box(modifier.clip(forma).background(fondo), contentAlignment = Alignment.Center) {
    Icon(Iconos.nota, null, Modifier.fillMaxSize(0.42f), tint = tinta)
    c.imagen?.let { imagen(it) }
  }
}

/** Sin conexión: se busca solo en tu música, y se dice por qué no sale «En internet». */
@Composable
fun CajaSinInternet() {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp),
  ) {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
      Icon(Iconos.sinInternet, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
      Spacer(Modifier.width(14.dp))
      Column(Modifier.weight(1f)) {
        Text(SIN_INTERNET_TITULO, fontWeight = FontWeight.SemiBold)
        Text(SIN_INTERNET_TEXTO, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
  }
}

/**
 * La primera vez que se escucha en línea con datos móviles: cuánto gasta, y si seguir o dejarlo
 * solo para Wi-Fi. Cerrarlo sin elegir no cambia nada: vuelve a salir la próxima vez. [enDonde]:
 * «en el celular» o «en el iPhone».
 */
@Composable
fun AvisoDeDatos(enDonde: String, alEscuchar: () -> Unit, soloConWifi: () -> Unit, cerrar: () -> Unit) {
  AlertDialog(
    onDismissRequest = cerrar,
    title = { Text("¿Escuchar con datos móviles?") },
    text = { Text("$GASTO_EN_LINEA Lo que ya tienes $enDonde no gasta nada. Puedes cambiarlo cuando quieras en Ajustes.") },
    confirmButton = { TextButton(onClick = alEscuchar) { Text("Escuchar") } },
    dismissButton = { TextButton(onClick = soloConWifi) { Text("Solo con Wi-Fi") } },
  )
}

// ---------- Una página: un álbum, una lista… ----------

/** Mientras se trae, o por qué no se pudo, con Reintentar. */
fun LazyListScope.mientras(estado: Traido<*>, reintentar: () -> Unit, trayendo: String = "Trayendo de YouTube Music…", textoDeFalla: (Motivo) -> String = ::textoNoSeBusco) {
  when (estado) {
    Traido.Cargando -> item(key = "cargando") { Cargando(trayendo) }
    is Traido.Fallo ->
      item(key = "fallo") {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp)) {
          Text(if (estado.motivo == Motivo.SIN_INTERNET) "Sin internet. Cuando vuelva, se trae solo." else textoDeFalla(estado.motivo), color = MaterialTheme.colorScheme.onSurfaceVariant)
          if (estado.motivo != Motivo.SIN_INTERNET) TextButton(onClick = reintentar) { Text("Reintentar") }
        }
      }
    is Traido.Listo<*> -> Unit
  }
}

/** Arriba de una página de internet: la carátula, qué es, el nombre, de dónde sale y los botones. */
@Composable
fun CabeceraEnInternet(tipo: String, titulo: String, sub: String?, arte: @Composable (Modifier) -> Unit, botones: @Composable () -> Unit) {
  Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
    arte(Modifier.align(Alignment.CenterHorizontally).widthIn(max = 230.dp).fillMaxWidth(0.6f).aspectRatio(1f))
    Spacer(Modifier.height(20.dp))
    Text(tipo, style = MaterialTheme.typography.labelLarge, color = colorAcentoTexto, fontWeight = FontWeight.Bold)
    Text(titulo, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 32.sp)
    if (sub != null) Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    FlowRow(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { botones() }
  }
}

@Composable
fun BotonEscuchar(texto: String, habilitado: Boolean = true, alTocar: () -> Unit) {
  Button(onClick = alTocar, enabled = habilitado, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
    Icon(Iconos.play, null, Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(texto)
  }
}

@Composable
fun BotonAlAzar(texto: String = "Al azar", habilitado: Boolean = true, alTocar: () -> Unit) {
  FilledTonalButton(onClick = alTocar, enabled = habilitado) {
    Icon(Iconos.aleatorio, null, Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(texto)
  }
}

@Composable
fun BotonLasQueNoTengo(faltan: Int, habilitado: Boolean = true, alTocar: () -> Unit) {
  TextButton(enabled = habilitado, onClick = alTocar) {
    Icon(Iconos.descargar, null, Modifier.size(18.dp))
    Spacer(Modifier.width(6.dp))
    Text(if (faltan == 1) "La que no tengo" else "Las $faltan que no tengo")
  }
}

/** Un texto chico debajo, como las notas de Ajustes. */
@Composable
fun Nota(texto: String) {
  Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
}

// ---------- En el reproductor ----------

private const val EN_LINEA = "En línea"

/**
 * El artista de una que suena de internet, con «En línea» delante: no está en tu música,
 * llega de internet mientras suena. En el reproductor grande ([grande]) va en un chip; en lo
 * angosto (el mini reproductor, la cola) va como texto, «En línea · Artista», y lo que se corta
 * es el artista.
 */
@Composable
fun ArtistaEnLinea(artista: String?, estilo: TextStyle, color: Color, modifier: Modifier = Modifier, grande: Boolean = false) {
  val acento = colorAcentoTexto
  if (grande) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
      Text(
        EN_LINEA,
        Modifier.clip(RoundedCornerShape(50)).background(acento.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 1.dp),
        color = acento,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
      )
      artista?.let {
        Spacer(Modifier.width(8.dp))
        Text(it, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, style = estilo, color = color)
      }
    }
  } else {
    val texto =
      remember(artista, acento) {
        buildAnnotatedString {
          withStyle(SpanStyle(color = acento, fontWeight = FontWeight.Bold)) { append(EN_LINEA) }
          artista?.let { append(" · $it") }
        }
      }
    Text(texto, modifier, maxLines = 1, overflow = TextOverflow.Ellipsis, style = estilo, color = color)
  }
}

/**
 * El ⬇ de una que suena en línea: la guarda en tu música como desde Buscar, sin cortar lo que
 * suena. Mientras baja muestra cuánto va (tocarlo cancela), en la fila muestra el reloj (tocarlo
 * la quita) y al final ✓.
 */
@Composable
fun BotonGuardarLaQueSuena(titulo: String, estado: EstadoEnInternet, fraccion: () -> Float?, tamano: Dp, guardar: () -> Unit, quitar: () -> Unit) {
  val variante = MaterialTheme.colorScheme.onSurfaceVariant
  when (estado) {
    EstadoEnInternet.PARA_GUARDAR -> IconButton(onClick = guardar) { Icon(Iconos.descargar, "Guardar «$titulo» en tu música", Modifier.size(tamano), tint = variante) }
    EstadoEnInternet.EN_FILA -> IconButton(onClick = quitar) { Icon(Iconos.reloj, "«$titulo» está en la fila para guardar. Quitarla de la fila", Modifier.size(tamano), tint = variante) }
    EstadoEnInternet.BAJANDO -> IconButton(onClick = quitar) { AnilloDeBajada(fraccion(), "Cancelar la bajada de «$titulo»", tamano + 2.dp) }
    EstadoEnInternet.GUARDADA,
    EstadoEnInternet.YA_LA_TIENES ->
      Box(Modifier.minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
        Icon(Iconos.checkCirculo, "«$titulo» ya está en tu música", Modifier.size(tamano), tint = MaterialTheme.colorScheme.primary)
      }
  }
}

// ---------- Lo que se está guardando ----------

/**
 * Lo que se está bajando de YouTube, encima del mini reproductor: el nombre, cuánto va y
 * «Cancelar». Se ve como los avisos de siempre, pero se queda hasta que termina. [siguen]: los
 * nombres de las que esperan; [siNada]: qué decir si no hay nada más que decir.
 */
@Composable
fun TarjetaDeBajada(b: Bajada, siguen: List<String>, siNada: String, cancelar: () -> Unit) {
  val texto = MaterialTheme.colorScheme.inverseOnSurface
  val acento = MaterialTheme.colorScheme.inversePrimary
  Row(
    Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.inverseSurface, RoundedCornerShape(12.dp))
      .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
      Text(b.texto, color = texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
      // Si pasa algo (la conexión lenta, el turno con YouTube), eso primero: la fila puede esperar.
      Text(b.nota ?: textoDespues(siguen) ?: siNada, color = texto.copy(alpha = 0.75f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
      val f = b.fraccion
      val pista = texto.copy(alpha = 0.15f)
      if (f == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 3.dp), color = acento, trackColor = pista)
      } else {
        LinearProgressIndicator(progress = { f }, Modifier.fillMaxWidth().padding(top = 3.dp), color = acento, trackColor = pista)
      }
    }
    TextButton(onClick = cancelar) { Text("Cancelar", color = acento, fontWeight = FontWeight.Bold) }
  }
}

/**
 * Antes de bajar de YouTube una que ya estaba: cuál es, dónde está y desde cuándo, y la
 * pregunta. Se queda hasta que respondan o compartan otra.
 */
@Composable
fun TarjetaYaLaTienes(c: Cancion, responder: (Boolean) -> Unit) {
  val texto = MaterialTheme.colorScheme.inverseOnSurface
  val acento = MaterialTheme.colorScheme.inversePrimary
  Column(
    Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.inverseSurface, RoundedCornerShape(12.dp))
      .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 2.dp)
  ) {
    Text(textoYaLaTienes(c.titulo), color = texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Text(
      detalleYaLaTienes(c.artista, c.carpeta, c.nombreArchivo, c.agregada),
      Modifier.padding(top = 3.dp, end = 12.dp),
      color = texto.copy(alpha = 0.75f),
      fontSize = 13.sp,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
      TextButton(onClick = { responder(false) }) { Text("No", color = acento, fontWeight = FontWeight.Bold) }
      TextButton(onClick = { responder(true) }) { Text("Bajarla igual", color = acento, fontWeight = FontWeight.Bold) }
    }
  }
}
