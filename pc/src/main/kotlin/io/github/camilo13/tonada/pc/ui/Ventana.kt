package io.github.camilo13.tonada.pc.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.pc.Escribiendo
import io.github.camilo13.tonada.pc.TonadaPc
import io.github.camilo13.tonada.pc.actualizar.Novedad
import io.github.camilo13.tonada.reproductor.EnLaCola
import io.github.camilo13.tonada.ui.Entrada
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.Logo
import io.github.camilo13.tonada.ui.TemaTonada
import io.github.camilo13.tonada.ui.colorAcentoTexto

/** Lo que hay en la ventana: la entrada con el logo, igual que en el celular, y detrás la app. */
@Composable
fun Aplicacion(tonada: TonadaPc) {
  val apariencia by tonada.preferencias.apariencia.collectAsState(null)
  val vista by tonada.biblioteca.vista.collectAsState()
  var entrada by remember { mutableStateOf(true) }
  Box(Modifier.fillMaxSize()) {
    // Hasta leer los ajustes (un instante) no se dibuja, para no mostrar otro color.
    apariencia?.let { a -> TemaTonada(a) { Ventana(tonada, a) } }
    if (entrada) {
      Entrada(acento = apariencia?.let { Color(it.acento.oscuro) }, listo = apariencia != null && vista != null) { entrada = false }
    }
  }
}

/**
 * La ventana entera: a la izquierda a dónde ir, en el centro la página y abajo lo que suena.
 * [alAbrir]: para que las pruebas la abran en otra página.
 */
@Composable
fun Ventana(tonada: TonadaPc, apariencia: Apariencia, alAbrir: EstadoDeVentana.() -> Unit = {}) {
  val alcance = rememberCoroutineScope()
  val estado = remember(tonada) { EstadoDeVentana(tonada, alcance).apply(alAbrir) }
  val vista by tonada.biblioteca.vista.collectAsState()
  val reproductor by tonada.reproductor.estado.collectAsState()
  LaunchedEffect(estado) { tonada.reproductor.mensajes.collect { estado.decir(it) } }
  LaunchedEffect(estado) { estado.mirarLaRed() }
  LaunchedEffect(estado) { tonada.teclas.collect(estado::alTeclear) }
  LaunchedEffect(estado) {
    tonada.avisos.collect { a -> if (a.porGuardar.isEmpty()) estado.decir(a.texto) else estado.decir(a.texto, "Guardar") { tonada.guardarDeAfuera(a.porGuardar) } }
  }
  val comoSeDejo = rememberSaveableStateHolder()
  LaunchedEffect(estado) {
    tonada.bajadas.avisos.collect { a ->
      val (cancion, otraVez) = a.cancion to a.otraVez
      when {
        cancion != null -> estado.decir(a.texto, "Oír") { tonada.reproductor.tocar(listOf(cancion), 0) }
        otraVez != null -> estado.decir(a.texto, "Reintentar") { tonada.bajadas.guardar(listOf(otraVez)) }
        else -> estado.decir(a.texto)
      }
    }
  }

  CompositionLocalProvider(LocalVentana provides estado) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
      RecibeArchivos(tonada::guardarDeAfuera) {
        Column {
          Row(Modifier.weight(1f)) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
              Row {
                Lateral(vista, Modifier.width(232.dp).fillMaxHeight())
                Box(Modifier.weight(1f)) {
                  // Cada página empieza arriba, y al volver a una sigue donde iba.
                  vista?.let { comoSeDejo.SaveableStateProvider(estado.paso) { PaginaActual(estado.pagina, it, reproductor.cola.idActual, apariencia) } }
                }
              }
              EnGrande(estado.grande, reproductor.cual(reproductor.cola.idActual, vista), reproductor.origen, vista)
              SnackbarHost(estado.avisos, Modifier.align(Alignment.BottomCenter).padding(12.dp).width(420.dp))
            }
            if (estado.colaAbierta) vista?.let { PanelDeCola(reproductor, it, Modifier.width(320.dp).fillMaxHeight()) }
          }
          TiraDeBajadas()
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          BarraDelReproductor(reproductor, vista)
        }
      }
      Dialogos(vista)
    }
  }
}

/** El reproductor grande sube desde abajo, encima de la página. */
@Composable
private fun EnGrande(abierto: Boolean, suena: EnLaCola?, origen: String?, vista: Vista?) {
  // Si se cierra porque ya no suena nada, baja con la última.
  var ultima by remember { mutableStateOf(suena) }
  if (suena != null) ultima = suena
  AnimatedVisibility(abierto && suena != null, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
    ultima?.let { ReproductorGrande(it, origen, vista, Modifier.fillMaxSize()) }
  }
}

@Composable
private fun Lateral(vista: Vista?, modifier: Modifier) {
  val v = LocalVentana.current
  Column(modifier.background(MaterialTheme.colorScheme.surface).padding(horizontal = 10.dp, vertical = 14.dp)) {
    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      Logo(MaterialTheme.colorScheme.primary, Modifier.size(34.dp))
      Spacer(Modifier.width(10.dp))
      Text("Tonada", fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(16.dp))
    Ir(Iconos.inicio, "Inicio", Pagina.Inicio)
    Ir(Iconos.buscar, "Buscar", Pagina.Buscar)
    Spacer(Modifier.height(10.dp))
    Ir(Iconos.nota, "Canciones", Pagina.Canciones)
    Ir(Iconos.persona, "Artistas", Pagina.Artistas)
    Ir(Iconos.disco, "Álbumes", Pagina.Albumes)
    Ir(Iconos.carpeta, "Carpetas", Pagina.Carpetas)
    Spacer(Modifier.height(10.dp))
    Ir(Iconos.corazon, "Me gusta", Pagina.Favoritas)
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
      Text("Tus listas", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
      BotonIcono(Iconos.agregar, "Crear una lista", { v.dialogo = Dialogo.CrearLista() })
    }
    LazyColumn(Modifier.weight(1f)) {
      items(vista?.listas.orEmpty(), key = { it.lista.id }) { l -> Ir(Iconos.lista, l.lista.nombre, Pagina.DeLista(l.lista.id)) }
    }
    val eliminadas by v.tonada.papelera.eliminadas.collectAsState()
    if (eliminadas.isNotEmpty() || v.pagina == Pagina.Eliminadas) Ir(Iconos.basura, "Eliminadas", Pagina.Eliminadas)
    VersionNueva()
    Ir(Iconos.ajustes, "Ajustes", Pagina.Ajustes)
  }
}

/** El aviso de una versión nueva. La que ya está lista se abre sola si no suena nada; si suena, espera el toque. */
@Composable
private fun VersionNueva() {
  val v = LocalVentana.current
  val a = v.tonada.actualizador
  val novedad by a.novedad.collectAsState()
  LaunchedEffect(novedad is Novedad.Lista) {
    if (novedad is Novedad.Lista && !v.tonada.reproductor.estado.value.sonando && v.dialogo == null && !Escribiendo.ahora) a.abrirLaNueva()
  }
  val n = novedad ?: return
  val ancho = Modifier.fillMaxWidth().padding(vertical = 4.dp)
  when (n) {
    is Novedad.EnLaPagina -> BotonConIcono(Iconos.descargar, "Bajar Tonada ${n.version}", ancho) { v.abrirEnlace(n.enlace) }
    is Novedad.Hay -> BotonConIcono(Iconos.descargar, "Actualizar a la ${n.version}", ancho) { a.actualizar() }
    is Novedad.Bajando -> AvanceDeLaNueva("Bajando la ${n.version}: ${(n.parte * 100).toInt()} %", n.parte)
    is Novedad.Revisando -> AvanceDeLaNueva("Preparando la ${n.version}…", 1f)
    is Novedad.Lista -> BotonConIcono(Iconos.descargar, "Abrir la ${n.version}", ancho, lleno = true) { a.abrirLaNueva() }
  }
}

@Composable
private fun AvanceDeLaNueva(texto: String, parte: Float) {
  Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(texto, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    LinearProgressIndicator({ parte }, Modifier.fillMaxWidth(), drawStopIndicator = {})
  }
}

@Composable
private fun Ir(icono: ImageVector, texto: String, a: Pagina) {
  val v = LocalVentana.current
  val aqui = v.pagina == a
  val color = if (aqui) colorAcentoTexto else MaterialTheme.colorScheme.onSurface
  Row(
    Modifier.fillMaxWidth()
      .clip(RoundedCornerShape(8.dp))
      .background(if (aqui) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
      .clickable { v.ir(a) }
      .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icono, null, Modifier.size(20.dp), tint = if (aqui) color else MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.width(12.dp))
    Text(texto, maxLines = 1, overflow = TextOverflow.Ellipsis, color = color, fontWeight = if (aqui) FontWeight.SemiBold else FontWeight.Normal)
  }
}
