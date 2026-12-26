package io.github.camilo13.tonada.ui

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.datos.copiasDe
import io.github.camilo13.tonada.datos.uriDe
import io.github.camilo13.tonada.importar.LectorOpus
import io.github.camilo13.tonada.reglas.dondeEsta
import io.github.camilo13.tonada.reglas.enlaceDeVideo
import io.github.camilo13.tonada.reglas.fechaCorta
import io.github.camilo13.tonada.reglas.fechaYHora
import io.github.camilo13.tonada.reglas.formatoTamano
import io.github.camilo13.tonada.reglas.formatoTiempo
import io.github.camilo13.tonada.reglas.idDeVideo
import io.github.camilo13.tonada.reglas.nombreDeFormato
import io.github.camilo13.tonada.reglas.textoEscuchas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * «Detalles»: cuándo llegó, dónde está, en qué formato y calidad, cuántas veces sonó y, si
 * hay, las otras copias del mismo audio, para saber cuál es la nueva y cuál borrar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HojaDeDetalles(c: Cancion, vista: Vista, cerrar: () -> Unit) {
  val acciones = LocalAcciones.current
  val contexto = LocalContext.current
  // Lo que hay que leer del archivo llega un instante después.
  var calidad by remember(c.id) { mutableStateOf<String?>(null) }
  var video by remember(c.id) { mutableStateOf<String?>(null) }
  LaunchedEffect(c.id) {
    withContext(Dispatchers.IO) {
      calidad = calidadDe(contexto, c)
      video = videoDe(contexto, c)
    }
  }
  val copias = remember(c.id, vista) { copiasDe(vista.canciones, c) }
  ModalBottomSheet(
    onDismissRequest = cerrar,
    sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
  ) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
      Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Portada(c, Modifier.size(56.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
          Text(c.titulo, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
          Text(c.artista, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
      Spacer(Modifier.height(8.dp))
      Dato("Agregada", fechaYHora(c.agregada))
      Dato("Escuchada", textoEscuchas(c.reproducciones, c.ultimaVez))
      Dato("Duración", formatoTiempo(c.duracionMs))
      Dato("Formato", listOfNotNull(nombreDeFormato(c.nombreArchivo), calidad).joinToString(" · "))
      Dato("Tamaño", formatoTamano(c.tamano))
      c.album?.let { Dato("Álbum", it) }
      Dato("Carpeta", c.carpeta.ifEmpty { "La memoria del celular" })
      Dato("Archivo", c.nombreArchivo)
      video?.let { enlace ->
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Etiqueta("De dónde vino")
            Text("La bajó Tonada de un video de YouTube")
          }
          TextButton(onClick = { abrir(contexto, enlace) }) { Text("Ver el video") }
        }
      }
      if (copias.isNotEmpty()) {
        Text(
          if (copias.size == 1) "También la tienes" else "También la tienes ${copias.size} veces más",
          fontWeight = FontWeight.Bold,
          fontSize = 16.sp,
          modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 4.dp),
        )
        copias.forEach { o ->
          Column(Modifier.fillMaxWidth().clickable { acciones.capa = Capa.Detalles(o) }.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("${dondeEsta(o.carpeta).replaceFirstChar { it.uppercase() }} · ${nombreDeFormato(o.nombreArchivo)}", fontWeight = FontWeight.SemiBold)
            Text(
              "Desde el ${fechaCorta(o.agregada)} · ${formatoTamano(o.tamano)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun Dato(etiqueta: String, valor: String) {
  Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
    Etiqueta(etiqueta)
    Text(valor)
  }
}

@Composable
private fun Etiqueta(texto: String) {
  Text(texto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** «160 kbps»: lo que dice el archivo o, si no dice, el promedio por tamaño y duración. */
private fun calidadDe(contexto: Context, c: Cancion): String? {
  val numero = c.mediaStoreId ?: return null
  val dicho =
    try {
      MediaMetadataRetriever().run {
        try {
          setDataSource(contexto, uriDe(numero))
          extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.takeIf { it > 0 }
        } finally {
          release()
        }
      }
    } catch (e: RuntimeException) {
      null
    }
  val kbps = dicho?.let { it / 1000 } ?: if (c.duracionMs > 0) c.tamano * 8 / c.duracionMs else return null
  return "$kbps kbps"
}

/** El enlace del video si la bajó Tonada de YouTube: va en la etiqueta PURL del .opus. */
private fun videoDe(contexto: Context, c: Cancion): String? {
  val numero = c.mediaStoreId ?: return null
  if (!c.nombreArchivo.endsWith(".opus", ignoreCase = true)) return null
  val purl =
    try {
      contexto.contentResolver.openInputStream(uriDe(numero))?.use { LectorOpus.etiquetas(it)["PURL"] }
    } catch (e: Exception) {
      null
    }
  // Solo se abre un enlace de YouTube, y armado de nuevo con su id.
  return idDeVideo(purl)?.let(::enlaceDeVideo)
}

private fun abrir(contexto: Context, enlace: String) {
  runCatching { contexto.startActivity(Intent(Intent.ACTION_VIEW, enlace.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)) }
}
