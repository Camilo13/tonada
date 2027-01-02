package io.github.camilo13.tonada.iphone.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.unit.dp
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.iphone.TonadaIphone
import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.ui.Entrada
import io.github.camilo13.tonada.ui.FONDO_ENTRADA
import io.github.camilo13.tonada.ui.TemaTonada
import io.github.camilo13.tonada.ui.colorAcentoTexto

/** Toda la app de iPhone. [conEntrada]: que empiece con el logo. [alEmpezar], para las pruebas: abre algo antes de mostrarse. */
@Composable
fun AppDeIphone(tonada: TonadaIphone, conEntrada: Boolean = true, alEmpezar: Acciones.() -> Unit = {}) {
  // null hasta leer los ajustes: así no se ve por un instante con otro color.
  val leida by tonada.preferencias.apariencia.collectAsState(null)
  val vista by tonada.biblioteca.vista.collectAsState()
  var entrando by remember { mutableStateOf(conEntrada) }
  Box(Modifier.fillMaxSize().background(FONDO_ENTRADA)) {
    val apariencia = leida
    if (apariencia != null) TemaTonada(apariencia) { Pantalla(tonada, vista, apariencia, alEmpezar) }
    if (entrando) TemaTonada(apariencia ?: Apariencia()) { Entrada(if (apariencia == null) null else MaterialTheme.colorScheme.primary, listo = vista != null) { entrando = false } }
  }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Pantalla(tonada: TonadaIphone, vista: Vista?, apariencia: Apariencia, alEmpezar: Acciones.() -> Unit) {
  val alcance = rememberCoroutineScope()
  val acciones = remember(tonada) { Acciones(tonada, alcance).apply(alEmpezar) }
  val caratulas = remember(tonada) { Caratulas(tonada.carpeta, tonada.youtube::caratula) }
  val e by tonada.reproductor.estado.collectAsState()
  val suena = remember(e.cola, e.origen) { LoQueSuena(e.cola.idActual, e.origen, e.cola.modo == Modo.ALEATORIO) }
  val c = e.cual(suena.id, vista)
  LaunchedEffect(tonada) { tonada.reproductor.mensajes.collect { acciones.decir(it) } }
  LaunchedEffect(tonada) {
    tonada.avisos.collect { a ->
      acciones.decir(a.texto, a.ms, if (a.escuchar.isEmpty()) null else "Escuchar") {
        val canciones = a.escuchar.mapNotNull { tonada.biblioteca.cancion(it) }
        if (canciones.isNotEmpty()) acciones.reproducir(canciones, 0, "Lo que llegó")
      }
    }
  }
  LaunchedEffect(tonada) {
    tonada.bajadas.avisos.collect { a ->
      val cancion = a.cancion
      val otraVez = a.otraVez
      when {
        cancion != null -> acciones.decir(a.texto, 8_000, "Escuchar") { acciones.reproducir(listOf(cancion), 0, "Lo que guardaste") }
        otraVez != null -> acciones.decir(a.texto, 10_000, "Reintentar") { tonada.bajadas.guardar(listOf(otraVez)) }
        else -> acciones.decir(a.texto, 6_000)
      }
    }
  }
  LaunchedEffect(tonada) { tonada.enlaces.collect(acciones::abrirEnlace) }
  LaunchedEffect(tonada) { acciones.mirarLaRed() }
  AvisarDatosAlSeguir(acciones, e, c)
  CompositionLocalProvider(LocalAcciones provides acciones, LocalCaratulas provides caratulas, LocalSuena provides suena) {
    Box(Modifier.fillMaxSize()) {
      BackHandler(enabled = acciones.nav.puedeVolver) { acciones.nav.volver() }
      Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(acciones.avisos) },
        bottomBar = {
          Column {
            LoQueSeGuarda()
            MiniReproductor(e, c, vista)
            PestanasDeAbajo(acciones.nav)
          }
        },
      ) { margen ->
        if (vista == null) {
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Buscando tu música…", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
          Lugares(acciones.nav.lugar, vista, apariencia, PaddingValues(bottom = margen.calculateBottomPadding() + 8.dp))
        }
      }
      ReproductorGrande(e, c, vista)
    }
    if (vista != null) Capas(vista)
  }
}

@Composable
private fun PestanasDeAbajo(nav: Navegador) {
  NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
    Pestana.entries.forEach { p ->
      NavigationBarItem(
        selected = nav.pestana == p,
        onClick = { nav.tocar(p) },
        icon = { Icon(p.icono, null) },
        label = { Text(p.nombre) },
        // La pestaña elegida lleva el ícono del color de la app.
        colors =
          NavigationBarItemDefaults.colors(
            selectedIconColor = colorAcentoTexto,
            selectedTextColor = MaterialTheme.colorScheme.onSurface,
            indicatorColor = MaterialTheme.colorScheme.surfaceContainerHigh,
          ),
      )
    }
  }
}

/** La pantalla donde está la persona. Al volver, cada una sigue donde iba. */
@Composable
private fun Lugares(lugar: Lugar, vista: Vista, apariencia: Apariencia, margen: PaddingValues) {
  val recuerdo = rememberSaveableStateHolder()
  AnimatedContent(
    lugar,
    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    transitionSpec = {
      val lado = if (targetState.pestana != initialState.pestana) 0 else if (targetState.hondo > initialState.hondo) 1 else -1
      if (lado == 0) fadeIn(tween(150)) togetherWith fadeOut(tween(100))
      else (slideInHorizontally(tween(260)) { lado * it / 4 } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(260)) { -lado * it / 4 } + fadeOut(tween(120)))
    },
    label = "pantallas",
  ) { l ->
    recuerdo.SaveableStateProvider("${l.pestana} ${l.hondo} ${l.ruta}") {
      when (val r = l.ruta) {
        Ruta.Inicio -> PantallaInicio(vista, margen)
        Ruta.Buscar -> PantallaBuscar(vista, margen)
        Ruta.Biblioteca -> PantallaBiblioteca(vista, margen)
        Ruta.Ajustes -> PantallaAjustes(vista, apariencia, margen)
        is Ruta.Artista -> PantallaArtista(vista, r.nombre, margen)
        is Ruta.Album -> PantallaAlbum(vista, r.nombre, margen)
        is Ruta.Carpeta -> PantallaCarpeta(vista, r.ruta, margen)
        is Ruta.Lista -> PantallaLista(vista, r.id, margen)
        is Ruta.DeYouTube,
        is Ruta.DeSpotify -> PantallaDeInternet(vista, r, margen)
        is Ruta.DeMezcla -> PantallaMezcla(vista, r.video, margen)
        is Ruta.DeRincon -> PantallaRincon(vista, r.rincon, margen)
        is Ruta.ArtistaDeInternet -> PantallaArtistaDeInternet(vista, r.nombre, margen)
      }
    }
  }
}
