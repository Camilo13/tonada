package io.github.camilo13.tonada.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.datos.AjustesEnLinea
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Preferencias
import io.github.camilo13.tonada.importar.Importador
import io.github.camilo13.tonada.inicio.Falta
import io.github.camilo13.tonada.inicio.GENEROS
import io.github.camilo13.tonada.inicio.MOMENTOS
import io.github.camilo13.tonada.inicio.Mezcla
import io.github.camilo13.tonada.inicio.ParaTi
import io.github.camilo13.tonada.inicio.Parecido
import io.github.camilo13.tonada.inicio.Rincon
import io.github.camilo13.tonada.inicio.laTienes
import io.github.camilo13.tonada.reglas.AlEscuchar
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.TEXTO_SOLO_CON_WIFI
import io.github.camilo13.tonada.reglas.alEscucharEnLinea
import io.github.camilo13.tonada.reglas.estadoEnInternet
import io.github.camilo13.tonada.reglas.idEnLinea
import io.github.camilo13.tonada.reglas.letraDe
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.textoNoSeBusco
import io.github.camilo13.tonada.reproductor.ColaQueCrece
import io.github.camilo13.tonada.reproductor.comoItem
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.EnInternet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * El texto que más se lee sobre [fondo] (o sobre un degradado de [fondo] a [otro]): blanco o casi
 * negro, el que tenga más contraste con el lado que peor se lee. El de encima del color de la app
 * (onPrimary) no sirve sobre sus tonos girados y oscurecidos.
 */
fun tintaSobre(fondo: Color, otro: Color = fondo): Color {
  fun contraste(a: Float, b: Float) = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
  val luces = listOf(fondo.luminance(), otro.luminance())
  val blanco = luces.minOf { contraste(1f, it) }
  val oscuro = luces.minOf { contraste(OSCURO.luminance(), it) }
  return if (blanco >= oscuro) Color.White else OSCURO
}

private val OSCURO = Color(0xFF15171C)

// ---------- Para que suene lo de internet ----------

/**
 * Lo que suena desde el Inicio y Explorar, como en Buscar: las que ya tienes suenan del celular,
 * sin gastar internet; con datos, la primera vez se dice cuánto gasta; y si escuchar en línea es
 * solo para Wi-Fi, suenan las tuyas o se dice por qué no suena.
 */
@Stable
class SonarEnLinea internal constructor(private val acciones: Acciones, private val alcance: CoroutineScope, private val preferencias: Preferencias, private val cola: ColaQueCrece) {
  internal var red = Red()
  internal var ajustes = AjustesEnLinea()
  internal var pendiente by mutableStateOf<(() -> Unit)?>(null)

  /** [lista]: cada canción de internet con la tuya, si ya la tienes. */
  fun sonar(lista: List<Pair<EnInternet, Cancion?>>, desde: Int, origen: String) {
    if (lista.isEmpty()) return
    val i = desde.coerceIn(0, lista.lastIndex)
    when (alEscucharEnLinea(red.conDatos, ajustes.conDatos, ajustes.avisado)) {
      AlEscuchar.ESCUCHAR -> ya(lista, i, origen)
      AlEscuchar.AVISAR_GASTO -> pendiente = { ya(lista, i, origen) }
      AlEscuchar.SOLO_CON_WIFI -> {
        val tuyas = lista.filter { it.second != null }
        if (lista[i].second != null) ya(tuyas, tuyas.indexOf(lista[i]), origen)
        else acciones.decir(TEXTO_SOLO_CON_WIFI, 6_000, "Ajustes") { acciones.navegador.ir(Ruta.Ajustes) }
      }
    }
  }

  private fun ya(lista: List<Pair<EnInternet, Cancion?>>, desde: Int, origen: String) =
    acciones.reproducirItems(lista.map { (e, tuya) -> tuya?.comoItem() ?: e.comoItem() }, desde, origen)

  /**
   * Lo de una página de Spotify ([lista]: cada una con la tuya, si la tienes), desde [desde]: las
   * tuyas suenan del celular y las otras se buscan en YouTube Music mientras suena (ver
   * [ColaQueCrece]). Con datos y solo para Wi-Fi, como [sonar].
   */
  fun sonarDeSpotify(lista: List<Pair<CancionDeSpotify, Cancion?>>, desde: Int, origen: String, buscar: suspend (CancionDeSpotify) -> EnInternet?) {
    if (lista.isEmpty()) return
    val i = desde.coerceIn(0, lista.lastIndex)
    val desdeAqui = lista.drop(i)
    fun armar(de: List<Pair<CancionDeSpotify, Cancion?>>) =
      cola.empezar(de.map { (c, tuya) -> suspend { tuya?.comoItem() ?: buscar(c)?.comoItem() } }, origen, { acciones.decir(NINGUNA_EN_YOUTUBE, 6_000) }) { e -> acciones.decir(textoNoSeBusco(e.motivo), 8_000) }
    when (alEscucharEnLinea(red.conDatos, ajustes.conDatos, ajustes.avisado)) {
      AlEscuchar.ESCUCHAR -> armar(desdeAqui)
      AlEscuchar.AVISAR_GASTO -> pendiente = { armar(desdeAqui) }
      AlEscuchar.SOLO_CON_WIFI ->
        if (lista[i].second != null) armar(desdeAqui.filter { it.second != null })
        else acciones.decir(TEXTO_SOLO_CON_WIFI, 6_000, "Ajustes") { acciones.navegador.ir(Ruta.Ajustes) }
    }
  }

  internal fun escuchar(p: () -> Unit) {
    pendiente = null
    // Primero se anota que ya se preguntó, y después suena (como en Buscar).
    alcance.launch {
      preferencias.marcarAvisoDeDatos()
      p()
    }
  }

  internal fun soloConWifi() {
    pendiente = null
    alcance.launch { preferencias.ponerEnLineaConDatos(false) }
    acciones.decir("Listo: escuchas en línea solo con Wi-Fi. Lo cambias en Ajustes.")
  }
}

@Composable
fun rememberSonarEnLinea(red: Red): SonarEnLinea {
  val contenedor = LocalContext.current.contenedor
  val acciones = LocalAcciones.current
  val alcance = rememberCoroutineScope()
  val ajustes by contenedor.preferencias.ajustesEnLinea.collectAsStateWithLifecycle(AjustesEnLinea())
  val s = remember(acciones) { SonarEnLinea(acciones, alcance, contenedor.preferencias, contenedor.colaQueCrece) }
  SideEffect {
    s.red = red
    s.ajustes = ajustes
  }
  s.pendiente?.let { p -> AvisoDeDatos(alEscuchar = { s.escuchar(p) }, soloConWifi = s::soloConWifi, cerrar = { s.pendiente = null }) }
  return s
}

/** Cada una con la tuya, si la tienes. */
fun conLasTuyas(canciones: List<EnInternet>, tuyas: List<Cancion>): List<Pair<EnInternet, Cancion?>> = canciones.map { it to laTienes(tuyas, it) }

/**
 * Las filas de canciones de internet con su botón ⬇ al día (en la fila, bajando, guardada…).
 * [tuyaDe] dice cuál de las tuyas es cada una (las de Spotify se comparan distinto) y [otraDe], tu
 * otra versión de las que no tienes.
 */
@Composable
fun rememberFilas(
  canciones: List<EnInternet>,
  tuyas: List<Cancion>,
  tuyaDe: (List<Cancion>, EnInternet) -> Cancion? = ::laTienes,
  otraDe: ((List<Cancion>, EnInternet) -> Cancion?)? = null,
): List<FilaDeInternet> {
  val importador = LocalContext.current.contenedor.importador
  val guardadas by importador.guardadas.collectAsStateWithLifecycle()
  val bajandoId by importador.bajandoId.collectAsStateWithLifecycle()
  val fila by importador.fila.collectAsStateWithLifecycle()
  val copias = remember(canciones, tuyas) { canciones.associate { it.id to tuyaDe(tuyas, it) } }
  val otras = remember(canciones, tuyas, copias) { if (otraDe == null) emptyMap() else canciones.filter { copias[it.id] == null }.associate { it.id to otraDe(tuyas, it) } }
  val enFila = remember(fila) { fila.map { it.id }.toSet() }
  return remember(canciones, copias, otras, guardadas, bajandoId, enFila) {
    canciones.map { e -> FilaDeInternet(e, estadoEnInternet(e.id, copias[e.id] != null, guardadas, bajandoId, enFila), copias[e.id], otras[e.id]) }
  }
}

/** ⬇: a la fila para guardar; en la fila o bajando, sale de la fila. */
fun alBotonDeInternet(importador: Importador, f: FilaDeInternet) {
  when (f.estado) {
    EstadoEnInternet.PARA_GUARDAR -> importador.guardarDeInternet(f.cancion.id, f.cancion.titulo)
    EstadoEnInternet.EN_FILA,
    EstadoEnInternet.BAJANDO -> importador.quitarDeFila(f.cancion.id)
    EstadoEnInternet.GUARDADA,
    EstadoEnInternet.YA_LA_TIENES -> Unit
  }
}

/** «Guardar las que no tengo»: todas a la fila, una tras otra. */
fun guardarLasQueFaltan(importador: Importador, acciones: Acciones, filas: List<FilaDeInternet>) {
  val faltan = filas.filter { it.estado == EstadoEnInternet.PARA_GUARDAR }
  faltan.forEach { importador.guardarDeInternet(it.cancion.id, it.cancion.titulo) }
  acciones.decir(if (faltan.isEmpty()) "Ya las tienes todas" else "${plural(faltan.size, "canción", "canciones")} a la fila para guardar")
}

/** Las filas, tocables, con la que suena en el color de la app. */
fun LazyListScope.filasDeInternet(llave: String, filas: List<FilaDeInternet>, suena: String?, fraccion: () -> Float?, alTocar: (Int) -> Unit, alBoton: (FilaDeInternet) -> Unit) {
  itemsIndexed(filas, key = { _, f -> "$llave:" + f.cancion.id }) { i, f ->
    val estaSonando = suena != null && (suena == idEnLinea(f.cancion.id) || suena == f.tuya?.id || suena == f.otra?.id)
    FilaEnInternet(f, estaSonando, fraccion, { alTocar(i) }, { alBoton(f) })
  }
}

// ---------- El Inicio con internet ----------

/** Arriba en el Inicio: «Tus mezclas» y «Canciones que no tienes». */
fun LazyListScope.paraTiArriba(p: ParaTi, filasNoTienes: List<FilaDeInternet>, todas: Boolean, verTodas: () -> Unit, suena: String?, fraccion: () -> Float?, alTocarNoTienes: (Int) -> Unit, alBoton: (FilaDeInternet) -> Unit) {
  if (p.mezclas.isNotEmpty()) {
    item(key = "mezclas") {
      val nav = LocalAcciones.current.navegador
      SeccionConLinea("Tus mezclas", "Hechas con tu música") {
        Carrusel(p.mezclas, { it.video }) { m ->
          Tarjeta(m.nombre, m.con, { nav.ir(Ruta.Mezcla(m.video)) }) { ArteDeMezcla(m, p.mezclas.indexOf(m), it) }
        }
      }
    }
  }
  if (filasNoTienes.isNotEmpty()) {
    item(key = "no-tienes") {
      SeccionConLinea("Canciones que no tienes", "De tus mezclas · tócala y suena en línea", verTodas = if (todas || filasNoTienes.size <= POCAS) null else verTodas) {}
    }
    filasDeInternet("nt", if (todas) filasNoTienes else filasNoTienes.take(POCAS), suena, fraccion, alTocarNoTienes, alBoton)
  }
}

/** Abajo en el Inicio: los artistas que te pueden gustar y lo que te falta de los tuyos. */
fun LazyListScope.paraTiAbajo(p: ParaTi) {
  if (p.parecidos.isNotEmpty()) {
    item(key = "parecidos") {
      val nav = LocalAcciones.current.navegador
      SeccionConLinea("Artistas que te pueden gustar", "Parecidos a los que escuchas") {
        Carrusel(p.parecidos, { it.artista.url }) { a: Parecido ->
          Tarjeta(a.artista.nombre, "Como ${a.como}", { nav.ir(Ruta.ArtistaDeInternet(a.artista.nombre)) }, redonda = true) {
            CaratulaDeArtista(a.artista.nombre, a.artista.imagen, it)
          }
        }
      }
    }
  }
  p.faltan.forEach { f -> item(key = "falta:" + f.artista) { TarjetaFalta(f) } }
}

@Composable
private fun TarjetaFalta(f: Falta) {
  val nav = LocalAcciones.current.navegador
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp).clip(MaterialTheme.shapes.medium).clickable { nav.ir(Ruta.ArtistaDeInternet(f.artista)) },
  ) {
    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
      CaratulaDeArtista(f.artista, f.canciones.firstOrNull()?.imagen, Modifier.size(52.dp))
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

/** La carátula de una mezcla: cuatro de sus canciones y la etiqueta «Mezcla» del color de la app. */
@Composable
fun ArteDeMezcla(m: Mezcla, n: Int, modifier: Modifier) {
  val acento = MaterialTheme.colorScheme.primary
  val desde = girarTono(acento, 24f * n)
  val hasta = girarTono(acento, 24f * n + 40f, 0.45f)
  val fondo = Brush.linearGradient(listOf(desde, hasta))
  val cuatro = m.canciones.drop(1).filter { it.imagen != null }.take(4)
  Box(modifier.clip(RoundedCornerShape(8.dp)).background(fondo)) {
    if (cuatro.size == 4) {
      Column(Modifier.fillMaxSize()) {
        for (fila in cuatro.chunked(2)) {
          Row(Modifier.weight(1f).fillMaxWidth()) {
            for (c in fila) {
              AsyncImage(model = ImagenDeInternet(c.imagen!!), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxSize())
            }
          }
        }
      }
    } else {
      Icon(Iconos.aleatorio, null, Modifier.align(Alignment.Center).size(48.dp), tint = tintaSobre(desde, hasta))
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

/** Un artista de internet en redondo: su foto si la trae; mientras, sus iniciales. */
@Composable
fun CaratulaDeArtista(nombre: String, imagen: String?, modifier: Modifier) {
  val (fondo, tinta) = colorDe(nombre, LocalTemaClaro.current)
  Box(modifier.clip(CircleShape).background(fondo), contentAlignment = Alignment.Center) {
    Text(iniciales(nombre), color = tinta, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    if (imagen != null) AsyncImage(model = ImagenDeInternet(imagen), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
  }
}

/** «Giovanny Ayala» → «GA»; «Alzate» → «A». */
fun iniciales(nombre: String): String =
  nombre.split(' ', '-', '&').map { it.trim() }.filter { it.isNotEmpty() && it.first().isLetterOrDigit() }.take(2).joinToString("") { letraDe(it) }.ifEmpty { letraDe(nombre) }

/** Como [Seccion], con una línea debajo del título que dice de dónde sale. */
@Composable
fun SeccionConLinea(titulo: String, linea: String, verTodas: (() -> Unit)? = null, textoVerTodas: String = "Ver todas", contenido: @Composable () -> Unit) {
  Column(Modifier.padding(top = 28.dp)) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text(titulo, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(linea, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
      }
      if (verTodas != null) TextButton(onClick = verTodas) { Text(textoVerTodas) }
    }
    Spacer(Modifier.height(12.dp))
    contenido()
  }
}

private const val POCAS = 4

// ---------- Explorar ----------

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

/** Explorar, al final del Inicio: Sorpréndeme y los géneros, artistas y momentos. */
fun LazyListScope.explorar(sorpresa: EstadoSorpresa, alSorprender: () -> Unit, tusArtistas: List<String>, unoAlAzar: () -> String?) {
  item(key = "explorar") {
    SeccionConLinea("Explorar", "Para cuando quieres algo distinto") {
      TarjetaSorprendeme(sorpresa, alSorprender)
    }
  }
  item(key = "explorar-pestanas") { PestanasExplorar(tusArtistas, unoAlAzar) }
}

@Composable
private fun TarjetaSorprendeme(estado: EstadoSorpresa, alTocar: () -> Unit) {
  val acento = MaterialTheme.colorScheme.primary
  val hasta = girarTono(acento, 40f)
  val tinta = tintaSobre(acento, hasta)
  Row(
    Modifier.fillMaxWidth()
      .padding(horizontal = 16.dp)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PestanasExplorar(tusArtistas: List<String>, unoAlAzar: () -> String?) {
  val nav = LocalAcciones.current.navegador
  var pestana by rememberSaveable { mutableStateOf(PestanaExplorar.GENEROS) }
  Column(Modifier.padding(top = 16.dp)) {
    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      PestanaExplorar.entries.forEach { p -> FilterChip(selected = pestana == p, onClick = { pestana = p }, label = { Text(p.nombre) }) }
    }
    Spacer(Modifier.height(12.dp))
    when (pestana) {
      PestanaExplorar.GENEROS -> Baldosas(GENEROS) { nav.ir(Ruta.Rincon(it.nombre, it.consulta)) }
      PestanaExplorar.MOMENTOS -> Baldosas(MOMENTOS, giro = 180f) { nav.ir(Ruta.Rincon(it.nombre, it.consulta)) }
      PestanaExplorar.ARTISTAS -> BuscarArtista(tusArtistas, unoAlAzar)
    }
  }
}

/** Los géneros o los momentos en baldosas de dos en dos, cada una de un tono del color de la app. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Baldosas(rincones: List<Rincon>, giro: Float = 0f, alTocar: (Rincon) -> Unit) {
  val acento = MaterialTheme.colorScheme.primary
  FlowRow(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    maxItemsInEachRow = 2,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    rincones.forEachIndexed { i, r ->
      val fondo = girarTono(acento, giro + 30f * i, 0.2f + 0.04f * (i % 3))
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
    if (rincones.size % 2 == 1) Spacer(Modifier.weight(1f))
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuscarArtista(tusArtistas: List<String>, unoAlAzar: () -> String?) {
  val nav = LocalAcciones.current.navegador
  val foco = LocalFocusManager.current
  var texto by rememberSaveable { mutableStateOf("") }
  fun ir(nombre: String) {
    if (nombre.isBlank()) return
    foco.clearFocus()
    nav.ir(Ruta.ArtistaDeInternet(nombre.trim()))
  }
  Column(Modifier.padding(horizontal = 16.dp)) {
    OutlinedTextField(
      value = texto,
      onValueChange = { texto = it },
      placeholder = { Text("Busca un artista") },
      leadingIcon = { Icon(Iconos.persona, null) },
      singleLine = true,
      shape = RoundedCornerShape(8.dp),
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
      keyboardActions = KeyboardActions(onSearch = { ir(texto) }),
      colors =
        OutlinedTextFieldDefaults.colors(
          unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
      modifier = Modifier.fillMaxWidth(),
    )
    TextButton(onClick = { unoAlAzar()?.let(::ir) }) {
      Icon(Iconos.aleatorio, null, Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
      Text("Uno al azar")
    }
    if (tusArtistas.isNotEmpty()) {
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tusArtistas.forEach { a -> SuggestionChip(onClick = { ir(a) }, label = { Text(a) }) }
      }
    }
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

private const val NINGUNA_EN_YOUTUBE = "No encontré esas canciones en YouTube Music."
