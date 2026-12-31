package io.github.camilo13.tonada.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.inicio.Explorar
import io.github.camilo13.tonada.inicio.Rincon
import io.github.camilo13.tonada.reglas.textoNoSeBusco
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/*
 * Explorar, al final del Inicio: lo que se ve igual en Android y en el computador. Las carátulas
 * las pone cada app, que las lee a su manera.
 */

enum class PestanaExplorar(val nombre: String) {
  GENEROS("Géneros"),
  ARTISTAS("Artistas"),
  MOMENTOS("Momentos"),
}

/** «Salió: Vallenato» mientras se arma lo de Sorpréndeme, y al sonar. */
sealed interface EstadoSorpresa {
  data object Nada : EstadoSorpresa

  data class Buscando(val salio: String) : EstadoSorpresa

  data class Salio(val salio: String) : EstadoSorpresa
}

/** Sorpréndeme: sale al azar un género, un momento o un artista, y suena. */
@Stable
class Sorprendeme(private val explorar: Explorar, private val alcance: CoroutineScope) {
  var estado by mutableStateOf<EstadoSorpresa>(EstadoSorpresa.Nada)
    private set

  /** [artistas]: entre cuáles puede salir uno. [sonar] recibe las canciones y de dónde salen; [decir], por qué no se pudo. */
  fun sorprender(artistas: List<String>, sonar: (List<EnInternet>, String) -> Unit, decir: (String) -> Unit) {
    if (estado is EstadoSorpresa.Buscando) return
    val r = explorar.sorprender(artistas)
    estado = EstadoSorpresa.Buscando(r.nombre)
    fun fallo(motivo: Motivo) {
      estado = EstadoSorpresa.Nada
      decir(textoNoSeBusco(motivo))
    }
    alcance.launch {
      try {
        val canciones = explorar.canciones(r)
        estado = EstadoSorpresa.Salio(r.nombre)
        sonar(canciones.shuffled(), "Sorpréndeme: salió ${r.nombre}")
      } catch (e: NoSePudo) {
        fallo(e.motivo)
      } catch (e: CancellationException) {
        throw e
      } catch (_: RuntimeException) {
        // NewPipe puede romperse de formas raras cuando YouTube cambia.
        fallo(Motivo.CAMBIO)
      }
    }
  }
}

@Composable
fun TarjetaSorprendeme(estado: EstadoSorpresa, modifier: Modifier = Modifier, alTocar: () -> Unit) {
  val acento = MaterialTheme.colorScheme.primary
  val hasta = girarTono(acento, 40f)
  val tinta = tintaSobre(acento, hasta)
  Row(
    modifier
      .fillMaxWidth()
      .clip(MaterialTheme.shapes.medium)
      .background(Brush.horizontalGradient(listOf(acento, hasta)))
      .clickable(enabled = estado !is EstadoSorpresa.Buscando, onClick = alTocar)
      .padding(16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(Modifier.size(48.dp).clip(CircleShape).background(tinta.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
      if (estado is EstadoSorpresa.Buscando) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = tinta)
      else Icon(Iconos.aleatorio, null, Modifier.size(26.dp), tint = tinta)
    }
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
      Text(if (estado is EstadoSorpresa.Salio) "Sorpréndeme otra vez" else "Sorpréndeme", color = tinta, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
      Text(
        when (estado) {
          EstadoSorpresa.Nada -> "Un toque y suena algo que no elegiste"
          is EstadoSorpresa.Buscando -> "Salió: ${estado.salio}…"
          is EstadoSorpresa.Salio -> "Salió: ${estado.salio}"
        },
        color = tinta.copy(alpha = 0.88f),
        fontSize = 14.sp,
      )
    }
  }
}

/** El color de la baldosa [i]: uno de los tonos del color de la app. [giro] separa unas filas de otras. */
fun colorDeBaldosa(acento: Color, i: Int, giro: Float = 0f): Color = girarTono(acento, giro + 30f * i, 0.2f + 0.04f * (i % 3))

/** Los géneros o los momentos en baldosas, [porFila] en cada fila, cada una de un tono del color de la app. */
@Composable
fun Baldosas(rincones: List<Rincon>, modifier: Modifier = Modifier, porFila: Int = 2, giro: Float = 0f, alTocar: (Rincon) -> Unit) {
  val acento = MaterialTheme.colorScheme.primary
  FlowRow(modifier.fillMaxWidth(), maxItemsInEachRow = porFila, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    rincones.forEachIndexed { i, r ->
      val fondo = colorDeBaldosa(acento, i, giro)
      Box(
        Modifier.weight(1f)
          .heightIn(min = 64.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(fondo)
          .clickable { alTocar(r) }
          .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
      ) {
        Text(r.nombre, color = tintaSobre(fondo), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
      }
    }
    // Las que faltan para llenar la última fila: si no, sus baldosas saldrían más anchas.
    repeat((porFila - rincones.size % porFila) % porFila) { Spacer(Modifier.weight(1f)) }
  }
}
