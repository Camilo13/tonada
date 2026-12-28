package io.github.camilo13.tonada.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.datos.AjustesEnLinea
import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.reglas.Acento
import io.github.camilo13.tonada.reglas.GASTO_EN_LINEA
import io.github.camilo13.tonada.reglas.TamanoLetra
import io.github.camilo13.tonada.reglas.Tema
import io.github.camilo13.tonada.reglas.formatoDuracionLarga
import io.github.camilo13.tonada.reglas.formatoTamano
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.textoLoQueSono
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Ajustes, como en la web: el modo de la pantalla, el color de la app, el tamaño de la letra, si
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
      Seccion("Internet") {
        EnLineaConDatos()
        InicioConInternet()
        LoQueSonoEnLinea()
      }
    }
    item(key = "musica") { Seccion("Tu música") { TuMusica(vista) } }
    item(key = "acerca") { Seccion("Acerca de Tonada") { Acerca() } }
  }
}

/** Oscuro, Modo sol y Automático: tres botones grandes, el elegido con el borde del color de la app. */
@Composable
private fun OpcionesTema(elegido: Tema, alElegir: (Tema) -> Unit) {
  val nombresDeModos = remember { Tema.entries.map { it.nombre } }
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
        // En un renglón y los tres del mismo tamaño: con la letra grande «Automático» se partía.
        TextoQueCabe(
          t.nombre,
          parejoCon = nombresDeModos,
          maximo = 15.sp,
          minimo = 10.sp,
          fontWeight = FontWeight.ExtraBold,
          color = Color.Unspecified,
        )
        Text(t.ayuda, fontSize = 12.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
      }
    }
  }
}

/** Los seis colores, cada uno pintado como se ve en el modo de ahora; el elegido con un anillo y ✓. */
@Composable
private fun OpcionesAcento(elegido: Acento, alElegir: (Acento) -> Unit) {
  val nombresDeColores = remember { Acento.entries.map { it.nombre } }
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
        // Un solo renglón: si no cabe (letra grande del celular o de Tonada), se achica en vez de
        // partirse, y los seis del mismo tamaño.
        TextoQueCabe(
          a.nombre,
          parejoCon = nombresDeColores,
          maximo = 12.sp,
          minimo = 7.sp,
          fontWeight = FontWeight.Bold,
          color = if (si) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

/**
 * Una línea con un punto: Pequeña a la izquierda, Mediana en el medio y Grande a la derecha, con
 * cinco paradas. Mientras se arrastra, la muestra de abajo cambia; al soltar, cambia la letra de
 * toda la app (si cambiara mientras se arrastra, la línea se movería debajo del dedo). La línea
 * y sus nombres van con la letra del celular, para que no crezcan ni se achiquen al usarla.
 */
@Composable
private fun LineaDeLetra(elegido: TamanoLetra, alElegir: (TamanoLetra) -> Unit) {
  val celular = LocalDensidadDelCelular.current ?: LocalDensity.current
  val tamanos = TamanoLetra.entries
  val ultimo = tamanos.lastIndex
  val barra = remember { SliderState(elegido.ordinal.toFloat(), ultimo - 1, 0f..ultimo.toFloat()) }
  var arrastrando by remember { mutableStateOf(false) }
  // Si lo guardado cambia por otro lado, el punto va a su sitio.
  LaunchedEffect(elegido) { if (!arrastrando) barra.value = elegido.ordinal.toFloat() }
  val actual = tamanos[barra.value.roundToInt().coerceIn(0, ultimo)]
  val acento = MaterialTheme.colorScheme.primary
  val apagado = if (LocalTemaClaro.current) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.18f)
  val fondo = MaterialTheme.colorScheme.background
  CompositionLocalProvider(LocalDensity provides celular) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
      Slider(
        state = barra,
        onValueChange = { v ->
          arrastrando = true
          barra.value = v
        },
        onValueChangeFinished = {
          arrastrando = false
          alElegir(tamanos[barra.value.roundToInt().coerceIn(0, ultimo)])
        },
        modifier =
          Modifier.fillMaxWidth().semantics {
            contentDescription = "Tamaño de la letra"
            stateDescription = actual.nombre
          },
        thumb = {
          // El punto: del color de la app, con un aro del fondo para que se despegue de la línea.
          Box(Modifier.size(26.dp).shadow(4.dp, CircleShape).background(fondo, CircleShape).padding(3.dp).background(acento, CircleShape))
        },
        track = { s ->
          Canvas(Modifier.fillMaxWidth().height(26.dp)) {
            val y = size.height / 2
            val grueso = 4.dp.toPx()
            val hasta = size.width * s.coercedValueAsFraction
            drawLine(apagado, Offset(0f, y), Offset(size.width, y), grueso, StrokeCap.Round)
            drawLine(acento, Offset(0f, y), Offset(hasta, y), grueso, StrokeCap.Round)
            // Una marquita en cada parada: del color las que ya pasó el punto.
            for (i in 0..ultimo) {
              val x = size.width * i / ultimo
              drawCircle(if (x <= hasta + 0.5f) acento else apagado, radius = 4.dp.toPx(), center = Offset(x, y))
            }
          }
        },
      )
      Box(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        NombreDeParada(tamanos.first(), actual, Modifier.align(Alignment.CenterStart))
        NombreDeParada(tamanos[ultimo / 2], actual, Modifier.align(Alignment.Center))
        NombreDeParada(tamanos.last(), actual, Modifier.align(Alignment.CenterEnd))
      }
      Spacer(Modifier.height(14.dp))
      MuestraDeLetra(actual, celular)
    }
  }
}

@Composable
private fun NombreDeParada(t: TamanoLetra, actual: TamanoLetra, modifier: Modifier) {
  val si = t == actual
  Text(
    t.nombre,
    modifier,
    fontSize = 14.sp,
    fontWeight = if (si) FontWeight.ExtraBold else FontWeight.SemiBold,
    color = if (si) colorAcentoTexto else MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

/** Cómo se ve una canción con la letra [t]: la del celular por la de Tonada, como en toda la app. */
@Composable
private fun MuestraDeLetra(t: TamanoLetra, celular: Density) {
  val densidad = remember(celular, t) { Density(celular.density, t.escalaCon(celular.fontScale)) }
  CompositionLocalProvider(LocalDensity provides densidad) {
    Row(
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .padding(12.dp)
        .clearAndSetSemantics {},
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ArteDe(ArteEspecial.FAVORITAS, Modifier.size(48.dp))
      Spacer(Modifier.width(12.dp))
      Column(Modifier.weight(1f)) {
        Text("Así se verá la letra", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text("Canciones, artistas y menús", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
  }
}

/**
 * Un texto que se achica hasta caber a lo ancho, sin partir palabras (cada renglón va separado
 * con \n). Con [parejoCon], toma el tamaño con que caben todos esos, para que una fila de nombres
 * quede pareja. Se mide con la misma letra con que se dibuja: el autoSize de Compose se equivoca cuando
 * la letra va a más de 1,03 veces (Android agranda menos las letras grandes que las chicas) y
 * dejaba nombres cortados.
 */
@Composable
private fun TextoQueCabe(
  texto: String,
  parejoCon: List<String> = listOf(texto),
  maximo: TextUnit,
  minimo: TextUnit,
  fontWeight: FontWeight,
  color: Color,
) {
  val medidor = rememberTextMeasurer()
  val estilo = LocalTextStyle.current.merge(TextStyle(fontWeight = fontWeight, textAlign = TextAlign.Center))
  var ancho by remember { mutableIntStateOf(0) }
  val renglones = texto.count { it == '\n' } + 1
  val tamano =
    remember(parejoCon, ancho, estilo, maximo, minimo, medidor) {
      fun cabe(t: Float) =
        parejoCon.all { medidor.measure(it, estilo.copy(fontSize = t.sp), softWrap = false).size.width <= ancho }
      var t = maximo.value
      if (ancho > 0) while (t > minimo.value && !cabe(t)) t -= 0.25f
      t.coerceAtLeast(minimo.value).sp
    }
  Text(
    texto,
    Modifier.fillMaxWidth().onSizeChanged { ancho = it.width },
    color = color,
    fontSize = tamano,
    lineHeight = 1.2.em,
    maxLines = renglones,
    softWrap = false,
    style = estilo,
  )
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
  if (permitidos) {
    Nota(Iconos.campana, "Tonada te avisa cómo va lo que baja de YouTube y cuándo hay una versión nueva lista para instalar.", exito = true)
  } else {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(
        "Los avisos están apagados: no vas a ver cómo va lo que baja de YouTube ni cuándo hay una versión nueva.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Button(onClick = { abrirAvisosDeLaApp(contexto) }) {
        Icon(Iconos.campana, null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("Prender los avisos")
      }
    }
  }
}

/** «Escuchar en línea con datos móviles»: apagado, en línea suena solo con Wi-Fi. */
@Composable
private fun EnLineaConDatos() {
  val preferencias = LocalContext.current.contenedor.preferencias
  val alcance = rememberCoroutineScope()
  val ajustes by preferencias.ajustesEnLinea.collectAsStateWithLifecycle(AjustesEnLinea())
  Row(
    Modifier.fillMaxWidth()
      .toggleable(value = ajustes.conDatos, role = Role.Switch) { si -> alcance.launch { preferencias.ponerEnLineaConDatos(si) } }
      .padding(horizontal = 16.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text("Escuchar en línea con datos móviles", fontWeight = FontWeight.SemiBold)
      Text(
        if (ajustes.conDatos) GASTO_EN_LINEA else "Apagado: escuchas en línea solo con Wi-Fi. Lo que ya tienes en el celular suena siempre.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(Modifier.width(16.dp))
    // El toque lo recibe toda la fila; el interruptor solo lo muestra.
    Switch(checked = ajustes.conDatos, onCheckedChange = null)
  }
}

/** «Mezclas y Explorar en el Inicio»: apagado, el Inicio no le pide nada a YouTube Music. */
@Composable
private fun InicioConInternet() {
  val preferencias = LocalContext.current.contenedor.preferencias
  val alcance = rememberCoroutineScope()
  val ajustes by preferencias.ajustesEnLinea.collectAsStateWithLifecycle(AjustesEnLinea())
  Row(
    Modifier.fillMaxWidth()
      .toggleable(value = ajustes.inicio, role = Role.Switch) { si -> alcance.launch { preferencias.ponerInicioConInternet(si) } }
      .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text("Mezclas y Explorar en el Inicio", fontWeight = FontWeight.SemiBold)
      Text(
        if (ajustes.inicio) INICIO_CON_INTERNET_PRENDIDO else "Apagado: el Inicio muestra solo lo de tu celular y no le pide nada a YouTube Music.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(Modifier.width(16.dp))
    Switch(checked = ajustes.inicio, onCheckedChange = null)
  }
}

/** Lo que se le cuenta a YouTube Music para armar el Inicio, dicho en Ajustes. */
const val INICIO_CON_INTERNET_PRENDIDO =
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

@Composable
private fun Acerca() {
  val contexto = LocalContext.current
  val version = remember { runCatching { contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName }.getOrNull() }
  Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      "Una tonada es una canción del campo. Esta app es tuya: no tiene publicidad, ni cuentas, ni rastreo. Las canciones viven en tu celular y nunca salen de él. Tonada usa internet solo para buscar, escuchar y bajar de YouTube lo que le pides y para ver si hay una versión nueva.",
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

/**
 * Una nota con ícono, del color de la app si es una buena noticia (como .nota-exito de la web,
 * que era verde): con el acento en Rosa, la buena noticia también es rosa.
 */
@Composable
private fun Nota(icono: androidx.compose.ui.graphics.vector.ImageVector, texto: String, exito: Boolean) {
  val claro = LocalTemaClaro.current
  val bueno = colorAcentoTexto
  val color = if (exito) bueno else MaterialTheme.colorScheme.onSurfaceVariant
  Row(
    Modifier.fillMaxWidth()
      .padding(horizontal = 16.dp)
      .clip(RoundedCornerShape(12.dp))
      .background(if (exito) bueno.copy(alpha = if (claro) 0.10f else 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh)
      .padding(14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icono, null, Modifier.size(22.dp), tint = color)
    Spacer(Modifier.width(12.dp))
    Text(texto, color = color, fontWeight = FontWeight.SemiBold)
  }
}
