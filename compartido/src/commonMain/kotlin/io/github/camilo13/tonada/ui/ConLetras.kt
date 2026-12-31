package io.github.camilo13.tonada.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.reglas.letraDe
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Canciones de la A a la Z con la barra de letras a la derecha: tocar o arrastrar sobre una
 * letra salta a las canciones que empiezan por ella.
 */
@Composable
fun ConLetras(canciones: List<Cancion>, margen: PaddingValues, lista: @Composable (LazyListState, hayLetras: Boolean) -> Unit) {
  val estadoLista = rememberLazyListState()
  val alcance = rememberCoroutineScope()
  val primeras = remember(canciones) { LinkedHashMap<String, Int>().apply { canciones.forEachIndexed { i, c -> letraDe(c.titulo).let { if (it !in this) put(it, i) } } } }
  val letras = primeras.keys.toList()
  var burbuja by remember { mutableStateOf<String?>(null) }
  Box(Modifier.fillMaxSize()) {
    lista(estadoLista, letras.size >= 3)
    if (letras.size >= 3) {
      var alto by remember { mutableIntStateOf(1) }
      fun ir(y: Float) {
        val i = (y / alto * letras.size).toInt().coerceIn(0, letras.lastIndex)
        val l = letras[i]
        burbuja = l
        // +1 por la barra de arriba (cuántas son y los botones).
        alcance.launch { estadoLista.scrollToItem(primeras.getValue(l) + 1) }
      }
      Column(
        Modifier.align(Alignment.CenterEnd)
          .padding(top = 56.dp, bottom = margen.calculateBottomPadding() + 8.dp, end = 2.dp)
          .fillMaxHeight()
          .width(24.dp)
          .onSizeChanged { alto = it.height.coerceAtLeast(1) }
          .pointerInput(letras) {
            detectVerticalDragGestures(
              onDragStart = { ir(it.y) },
              onDragEnd = { burbuja = null },
              onDragCancel = { burbuja = null },
            ) { cambio, _ -> ir(cambio.position.y) }
          }
          .pointerInput(letras) {
            detectTapGestures(onTap = {
              ir(it.y)
              alcance.launch {
                delay(500)
                burbuja = null
              }
            })
          },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        letras.forEach { l -> Text(l, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant) }
      }
      burbuja?.let { l ->
        Box(
          Modifier.align(Alignment.Center).size(72.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
          contentAlignment = Alignment.Center,
        ) {
          Text(l, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
        }
      }
    }
  }
}
