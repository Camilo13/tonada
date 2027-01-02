package io.github.camilo13.tonada.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.datos.AjustesEnLinea
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Preferencias
import io.github.camilo13.tonada.importar.Importador
import io.github.camilo13.tonada.inicio.Mezcla
import io.github.camilo13.tonada.inicio.ParaTi
import io.github.camilo13.tonada.reglas.AlEscuchar
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.TEXTO_SOLO_CON_WIFI
import io.github.camilo13.tonada.reglas.alEscucharEnLinea
import io.github.camilo13.tonada.reglas.estadoEnInternet
import io.github.camilo13.tonada.reglas.idEnLinea
import io.github.camilo13.tonada.reglas.laTienes
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.textoNoSeBusco
import io.github.camilo13.tonada.reproductor.ColaQueCrece
import io.github.camilo13.tonada.reproductor.comoItem
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.EnInternet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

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
  s.pendiente?.let { p -> AvisoDeDatos("en el celular", alEscuchar = { s.escuchar(p) }, soloConWifi = s::soloConWifi, cerrar = { s.pendiente = null }) }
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
    FilaEnInternet(f, estaSonando, fraccion, { alTocar(i) }, { alBoton(f) }) { CaratulaDeInternet(f.cancion, it) }
  }
}

// ---------- El Inicio con internet ----------

/** Arriba en el Inicio: «Tus mezclas» y «Canciones que no tienes». */
fun LazyListScope.paraTiArriba(p: ParaTi, abrirMezcla: (Mezcla) -> Unit, filasNoTienes: List<FilaDeInternet>, todas: Boolean, verTodas: () -> Unit, suena: String?, fraccion: () -> Float?, alTocarNoTienes: (Int) -> Unit, alBoton: (FilaDeInternet) -> Unit) {
  tusMezclas(p.mezclas, abrirMezcla) { c, m -> ImagenDe(c.imagen, m) }
  if (filasNoTienes.isNotEmpty()) {
    item(key = "no-tienes") {
      Seccion("Canciones que no tienes", "De tus mezclas · tócala y suena en línea", verTodas = if (todas || filasNoTienes.size <= POCAS) null else verTodas) {}
    }
    filasDeInternet("nt", if (todas) filasNoTienes else filasNoTienes.take(POCAS), suena, fraccion, alTocarNoTienes, alBoton)
  }
}

/** La carátula de una mezcla: cuatro de sus canciones. */
@Composable
fun ArteDeMezcla(m: Mezcla, n: Int, modifier: Modifier) = ArteDeMezcla(m, n, modifier) { c, suyo -> ImagenDe(c.imagen, suyo) }

/** Un artista de internet en redondo: su foto si la trae; mientras, sus iniciales. */
@Composable
fun CaratulaDeArtista(nombre: String, imagen: String?, modifier: Modifier) = MarcoDeArtista(nombre, modifier) { ImagenDe(imagen, Modifier.fillMaxSize()) }

@Composable
private fun ImagenDe(url: String?, modifier: Modifier) {
  if (url != null) AsyncImage(model = ImagenDeInternet(url), contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
}

private const val POCAS = 4

private const val NINGUNA_EN_YOUTUBE = "No encontré esas canciones en YouTube Music."
