package io.github.camilo13.tonada.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onSizeChanged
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
import io.github.camilo13.tonada.reglas.Acento
import io.github.camilo13.tonada.reglas.TamanoLetra
import io.github.camilo13.tonada.reglas.Tema
import kotlin.math.roundToInt

/** Oscuro, Modo sol y Automático: tres botones grandes, el elegido con el borde del color de la app. */
@Composable
fun OpcionesTema(elegido: Tema, alElegir: (Tema) -> Unit) {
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
fun OpcionesAcento(elegido: Acento, alElegir: (Acento) -> Unit) {
  val nombresDeColores = remember { Acento.entries.map { it.nombre } }
  val claro = LocalTemaClaro.current
  val fondo = MaterialTheme.colorScheme.background
  // Seis columnas iguales con 4 de separación dentro del margen de la pantalla.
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
fun LineaDeLetra(elegido: TamanoLetra, modifier: Modifier = Modifier.padding(horizontal = 16.dp), alElegir: (TamanoLetra) -> Unit) {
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
    Column(modifier.fillMaxWidth()) {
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
