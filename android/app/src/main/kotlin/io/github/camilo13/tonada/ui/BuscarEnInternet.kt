package io.github.camilo13.tonada.ui

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.reglas.BUSCAR_EN_VIDEOS
import io.github.camilo13.tonada.reglas.ESPERA_PARA_BUSCAR_MS
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.GASTO_EN_LINEA
import io.github.camilo13.tonada.reglas.SIN_INTERNET_TEXTO
import io.github.camilo13.tonada.reglas.SIN_INTERNET_TITULO
import io.github.camilo13.tonada.reglas.debeBuscarEnInternet
import io.github.camilo13.tonada.reglas.formatoTiempo
import io.github.camilo13.tonada.reglas.idEnLinea
import io.github.camilo13.tonada.reglas.imagenGrande
import io.github.camilo13.tonada.reglas.textoNadaEnCanciones
import io.github.camilo13.tonada.reglas.textoNadaEnInternet
import io.github.camilo13.tonada.reglas.textoNoSeBusco
import io.github.camilo13.tonada.youtube.BuscadorEnLinea
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.PaginaEnInternet
import io.github.camilo13.tonada.youtube.TipoDeBusqueda
import io.github.camilo13.tonada.youtube.cobraPorLoQueGasta
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

/** La conexión de ahora: si sirve para internet y si es con datos móviles. */
data class Red(val hayInternet: Boolean = false, val conDatos: Boolean = false)

/**
 * Si el celular tiene internet que sirve (Android ya comprobó que llega a algún lado) y si es con
 * datos móviles. Cambia solo cuando se va o vuelve la conexión, o pasa del Wi-Fi a los datos.
 */
@Composable
fun rememberRed(): Red {
  val contexto = LocalContext.current
  val conexiones = remember { contexto.getSystemService(ConnectivityManager::class.java) }
  var red by remember { mutableStateOf(conexiones?.let { c -> c.getNetworkCapabilities(c.activeNetwork)?.let(::redDe) } ?: Red()) }
  DisposableEffect(conexiones) {
    val llamada =
      object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capacidades: NetworkCapabilities) {
          red = redDe(capacidades)
        }

        override fun onLost(network: Network) {
          red = Red()
        }
      }
    val puesta = conexiones != null && runCatching { conexiones.registerDefaultNetworkCallback(llamada, Handler(Looper.getMainLooper())) }.isSuccess
    onDispose { if (puesta) runCatching { conexiones?.unregisterNetworkCallback(llamada) } }
  }
  return red
}

private fun redDe(c: NetworkCapabilities) =
  Red(
    hayInternet = c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
    conDatos = cobraPorLoQueGasta(c),
  )

/** Cómo va «En internet» para lo que se escribió. */
sealed interface EnLinea {
  data object Nada : EnLinea

  data object Buscando : EnLinea

  data class Listo(
    val consulta: String,
    val pagina: PaginaEnInternet,
    val trayendoMas: Boolean = false,
    val falloMas: Boolean = false,
    val tipo: TipoDeBusqueda = TipoDeBusqueda.CANCIONES,
  ) : EnLinea

  data class Fallo(val motivo: Motivo) : EnLinea
}

/** Lo que pasa en «En internet»: buscar cuando dejan de escribir, «Reintentar» y «Ver más». */
@Stable
class BusquedaEnLinea(
  private val buscador: BuscadorEnLinea,
  private val alcance: CoroutineScope,
  /** Lo que dice Android justo antes de cada pedido: sin red no se le pregunta nada a YouTube. */
  private val hayRed: () -> Boolean = { true },
) {
  var estado by mutableStateOf<EnLinea>(EnLinea.Nada)
    private set

  /** Cambia con «Reintentar», para que la búsqueda vuelva a correr con lo mismo escrito. */
  var intento by mutableIntStateOf(0)
    private set

  fun reintentar() {
    intento++
  }

  /** Corre dentro de un LaunchedEffect: si cambian lo escrito, se cancela y empieza otra. */
  suspend fun buscar(consulta: String, hayInternet: Boolean, t: TipoDeBusqueda) {
    if (!hayInternet || !debeBuscarEnInternet(consulta)) {
      estado = EnLinea.Nada
      return
    }
    buscador.yaBuscado(consulta, t)?.let {
      estado = EnLinea.Listo(consulta, it, tipo = t)
      return
    }
    estado = EnLinea.Buscando
    // Buscar ya esperó un poco por las de tu celular; aquí se espera el resto.
    delay(ESPERA_PARA_BUSCAR_MS - ESPERA_LOCAL_MS)
    // La red pudo irse mientras escribían (el aviso de Android llega con un poco de atraso).
    if (!hayRed()) {
      estado = EnLinea.Fallo(Motivo.SIN_INTERNET)
      return
    }
    estado =
      try {
        EnLinea.Listo(consulta, runInterruptible(Dispatchers.IO) { buscador.buscar(consulta, t) }, tipo = t)
      } catch (e: NoSePudo) {
        EnLinea.Fallo(e.motivo)
      }
  }

  fun verMas() {
    val e = estado as? EnLinea.Listo ?: return
    if (e.trayendoMas || !e.pagina.hayMas) return
    if (!hayRed()) {
      estado = e.copy(falloMas = true)
      return
    }
    estado = e.copy(trayendoMas = true, falloMas = false)
    alcance.launch {
      val despues =
        try {
          e.copy(pagina = runInterruptible(Dispatchers.IO) { buscador.masDe(e.consulta, e.pagina, e.tipo) }, trayendoMas = false)
        } catch (x: NoSePudo) {
          e.copy(trayendoMas = false, falloMas = true)
        }
      // Si entretanto escribieron otra cosa, esto ya no va.
      if ((estado as? EnLinea.Listo)?.let { it.consulta == e.consulta && it.tipo == e.tipo } == true) estado = despues
    }
  }

  companion object {
    /** Lo que Buscar espera antes de buscar en tu celular (Pantallas.kt). */
    const val ESPERA_LOCAL_MS = 150L
  }
}

/**
 * Lo que se ve de cada canción de internet, ya decidido en la pantalla. [otra]: tu otra versión
 * (la del video, por ejemplo), si no tienes la misma; suena esa y el ⬇ sigue para la de álbum.
 */
@Immutable
data class FilaDeInternet(val cancion: EnInternet, val estado: EstadoEnInternet, val tuya: Cancion?, val otra: Cancion? = null)

/**
 * La parte «En internet» de Buscar, después de lo de tu celular: el título, y según cómo vaya, las
 * canciones, «Buscando…», el error con «Reintentar» o «Ver más».
 */
fun LazyListScope.seccionEnInternet(
  estado: EnLinea,
  filas: List<FilaDeInternet>,
  /** El id de la que suena ahora (en línea, «yt:…», o del celular). */
  suena: String?,
  /** Cuánto va la que baja. Se lee solo en esa fila, para que las demás no se redibujen con cada avance. */
  fraccion: () -> Float?,
  /** «Canciones» o «Videos y mixes», y qué hacer al elegir. */
  tipo: TipoDeBusqueda,
  alElegir: (TipoDeBusqueda) -> Unit,
  alBoton: (FilaDeInternet) -> Unit,
  alTocar: (FilaDeInternet) -> Unit,
  reintentar: () -> Unit,
  verMas: () -> Unit,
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
      if (filas.isEmpty()) {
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
      items(filas, key = { "i:" + it.cancion.id }) { f ->
        val estaSonando = suena != null && (suena == idEnLinea(f.cancion.id) || suena == f.tuya?.id)
        FilaEnInternet(f, estaSonando, fraccion, { alTocar(f) }, { alBoton(f) })
      }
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
internal fun Cargando(texto: String) {
  Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    Spacer(Modifier.width(12.dp))
    Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

/**
 * Una canción de internet: su carátula, el nombre y el artista, y a la derecha lo que pasa con
 * ella (⬇, «En fila», cuánto va, «Guardada» o «Ya la tienes»). Tocarla la hace sonar en línea
 * (la tuya, si ya la tienes); si es la que suena, el nombre va del color de la app.
 */
@Composable
internal fun FilaEnInternet(f: FilaDeInternet, suena: Boolean, fraccion: () -> Float?, alTocar: () -> Unit, alBoton: () -> Unit) {
  val c = f.cancion
  val variante = MaterialTheme.colorScheme.onSurfaceVariant
  Row(
    Modifier.fillMaxWidth()
      .heightIn(min = 66.dp)
      .clickable(onClick = alTocar, role = Role.Button)
      .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    CaratulaDeInternet(c, Modifier.size(50.dp))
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
 * La carátula que trae YouTube Music; mientras llega (o si no hay), el color y la nota de siempre.
 * [grande] la pide de 544 px, para el reproductor grande.
 */
@Composable
fun CaratulaDeInternet(c: EnInternet, modifier: Modifier, forma: Shape = RoundedCornerShape(4.dp), grande: Boolean = false) {
  val (fondo, tinta) = colorDe(c.artista ?: c.titulo, LocalTemaClaro.current)
  Box(modifier.clip(forma).background(fondo), contentAlignment = Alignment.Center) {
    Icon(Iconos.nota, null, Modifier.fillMaxSize(0.42f), tint = tinta)
    c.imagen?.let { url ->
      AsyncImage(
        model = ImagenDeInternet(if (grande) imagenGrande(url) else url),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    }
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
 * solo para Wi-Fi. Cerrarlo sin elegir no cambia nada: vuelve a salir la próxima vez.
 */
@Composable
fun AvisoDeDatos(alEscuchar: () -> Unit, soloConWifi: () -> Unit, cerrar: () -> Unit) {
  AlertDialog(
    onDismissRequest = cerrar,
    title = { Text("¿Escuchar con datos móviles?") },
    text = { Text("$GASTO_EN_LINEA Lo que ya tienes en el celular no gasta nada. Puedes cambiarlo cuando quieras en Ajustes.") },
    confirmButton = { TextButton(onClick = alEscuchar) { Text("Escuchar") } },
    dismissButton = { TextButton(onClick = soloConWifi) { Text("Solo con Wi-Fi") } },
  )
}
