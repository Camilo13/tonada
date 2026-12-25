package io.github.camilo13.tonada.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.session.MediaController
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.PERMISO_MUSICA
import io.github.camilo13.tonada.datos.puedeLeerMusica
import io.github.camilo13.tonada.importar.Evento
import io.github.camilo13.tonada.importar.Pedido
import io.github.camilo13.tonada.importar.pedidoDe
import io.github.camilo13.tonada.reglas.Apagado
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reproductor.Comandos
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * La única ventana de Tonada. Pide el permiso de la música la primera vez y después muestra
 * Inicio, Buscar y Biblioteca, con el mini reproductor siempre abajo.
 */
class MainActivity : ComponentActivity() {
  /** En Android 9 o antes, lo compartido espera aquí mientras se pide el permiso de guardar. */
  private var esperando: Pedido? = null

  private val pedirGuardar =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { dio ->
      val pedido = esperando ?: return@registerForActivityResult
      esperando = null
      if (dio) contenedor.importador.recibir(pedido) else contenedor.importador.sinPermisoParaGuardar()
    }

  override fun onCreate(savedInstanceState: Bundle?) {
    // Barras del sistema transparentes y con íconos claros, sobre el fondo oscuro.
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    super.onCreate(savedInstanceState)
    // Al girar o al volver después de que Android cerró la app, lo compartido ya se guardó.
    if (savedInstanceState == null) recibir(intent)
    val preferencias = contenedor.preferencias
    setContent {
      // El modo y el color guardados llegan en un instante; mientras, se ve el fondo de la ventana.
      val apariencia by preferencias.apariencia.collectAsStateWithLifecycle(initialValue = null)
      apariencia?.let { a ->
        TemaTonada(a) {
          BarrasDelSistema()
          Pantalla(a)
        }
      }
    }
  }

  /** Si Tonada ya estaba abierta, lo compartido llega aquí, con las mismas revisiones. */
  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    recibir(intent)
  }

  /** Compartir → Tonada y Abrir con → Tonada. Lo demás (el ícono, el panel de música) no trae nada. */
  private fun recibir(intent: Intent) {
    // Desde «Recientes» Android repite lo que abrió la app la primera vez: eso ya se guardó.
    if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
    val pedido = pedidoDe(this, intent) ?: return
    val permiso = Manifest.permission.WRITE_EXTERNAL_STORAGE
    if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(this, permiso) != PackageManager.PERMISSION_GRANTED) {
      esperando = pedido
      pedirGuardar.launch(permiso)
    } else {
      contenedor.importador.recibir(pedido)
    }
  }

  /** Los íconos de arriba y de abajo, oscuros sobre el modo sol y claros sobre el oscuro. */
  @Composable
  private fun BarrasDelSistema() {
    val claro = LocalTemaClaro.current
    DisposableEffect(claro) {
      val transparente = android.graphics.Color.TRANSPARENT
      val estilo =
        if (claro) SystemBarStyle.light(transparente, transparente) else SystemBarStyle.dark(transparente)
      enableEdgeToEdge(statusBarStyle = estilo, navigationBarStyle = estilo)
      onDispose {}
    }
  }
}

fun abrirAjustesDeLaApp(c: Context) {
  c.startActivity(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.packageName, null))
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  )
}

@Composable
private fun Pantalla(apariencia: Apariencia) {
  val contexto = LocalContext.current
  var permiso by remember { mutableStateOf(puedeLeerMusica(contexto)) }
  var sinRestriccion by remember { mutableStateOf(true) }
  // Al volver de los ajustes del celular se revisa otra vez.
  LifecycleResumeEffect(Unit) {
    permiso = puedeLeerMusica(contexto)
    sinRestriccion = contexto.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(contexto.packageName)
    onPauseOrDispose {}
  }
  if (permiso) App(sinRestriccion, apariencia) else PedirPermiso { permiso = it }
}

@Composable
private fun PedirPermiso(alResponder: (Boolean) -> Unit) {
  val contexto = LocalContext.current
  var negado by remember { mutableStateOf(false) }
  val pedir =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { dio ->
      negado = !dio
      alResponder(dio)
    }
  Surface(Modifier.fillMaxSize()) {
    Column(
      Modifier.fillMaxSize().padding(32.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(Iconos.nota, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
      Spacer(Modifier.size(24.dp))
      Text("Tu música, sin copiar nada", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
      Spacer(Modifier.size(12.dp))
      Text(
        "Tonada necesita ver la música y el audio del celular para mostrarte tus canciones. " +
          "Suenan desde donde ya están: WhatsApp, Bluetooth, Descargas o la tarjeta.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
      Spacer(Modifier.size(28.dp))
      if (!negado) {
        Button(onClick = { pedir.launch(PERMISO_MUSICA) }) { Text("Ver mi música") }
      } else {
        Text(
          "Sin ese permiso no se ve ninguna canción. Puedes darlo en los ajustes de Tonada → Permisos → Música y audio.",
          style = MaterialTheme.typography.bodyMedium,
          textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(16.dp))
        Button(onClick = { abrirAjustesDeLaApp(contexto) }) { Text("Abrir ajustes") }
        TextButton(onClick = { pedir.launch(PERMISO_MUSICA) }) { Text("Preguntar otra vez") }
      }
    }
  }
}

@OptIn(FlowPreview::class)
@Composable
private fun App(sinRestriccion: Boolean, apariencia: Apariencia) {
  val contexto = LocalContext.current
  val biblioteca = contexto.contenedor.biblioteca
  val alcance = rememberCoroutineScope()
  // Al abrir se pone al día con lo que hay en el celular, y mientras se ve, también cuando
  // llega algo nuevo por WhatsApp o Bluetooth.
  LifecycleStartEffect(Unit) {
    val trabajo =
      alcance.launch {
        biblioteca.sincronizar()
        biblioteca.cambios().debounce(1_500).collect { biblioteca.sincronizar() }
      }
    onStopOrDispose { trabajo.cancel() }
  }
  val vista by biblioteca.vista.collectAsStateWithLifecycle()
  var apagado by remember { mutableStateOf(Apagado()) }
  val controlador = rememberControlador { apagado = it }
  val controladorActual by rememberUpdatedState(controlador)
  val estado = rememberEstado(controlador)
  val avisos = remember { SnackbarHostState() }
  val estadoNav = rememberEstadoNavegacion()
  val navegador = remember(estadoNav) { Navegador(estadoNav) }
  // Un aviso nuevo reemplaza al que se ve, aunque lleguen los dos en el mismo instante (si no,
  // el segundo esperaría en fila a que se acabe el primero). Se quita solo a los [ms].
  val avisar: (String, Long, String?, () -> Unit) -> Unit =
    remember(avisos) {
      var ultimo: Job? = null
      { texto, ms, accion, alTocar ->
        ultimo?.cancel()
        ultimo =
          alcance.launch {
            val r =
              withTimeoutOrNull(ms) { avisos.showSnackbar(texto, actionLabel = accion, duration = SnackbarDuration.Indefinite) }
            if (r == SnackbarResult.ActionPerformed) alTocar()
          }
      }
    }
  val acciones =
    remember(navegador) {
      Acciones({ controladorActual }, biblioteca, alcance, navegador) { texto, ms -> avisar(texto, ms, null) {} }
    }
  RecibirCompartido(acciones, navegador, { controladorActual }, avisar)

  CompositionLocalProvider(LocalAcciones provides acciones, LocalEstado provides estado) {
   Box(Modifier.fillMaxSize()) {
    Scaffold(
      contentWindowInsets = WindowInsets(0),
      snackbarHost = { SnackbarHost(avisos) },
      bottomBar = {
        Column {
          val actual = estado.idActual?.let { id -> vista?.cancion(id) }
          MiniReproductor(controlador, estado, actual)
          NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
            Pestanas.forEach { (ruta, nombre, icono) ->
              NavigationBarItem(
                selected = estadoNav.pestana == ruta,
                onClick = { navegador.tocarPestana(ruta) },
                icon = { Icon(icono, null) },
                label = { Text(nombre) },
                // Como en la web: la pestaña elegida lleva el ícono del color de la app.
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
      },
    ) { margen ->
      val v = vista
      val abajo = PaddingValues(bottom = margen.calculateBottomPadding() + 8.dp)
      if (v == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text("Buscando tu música…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      } else {
        NavDisplay(
          entries =
            estadoNav.entradas(
              entryProvider {
                entry<Ruta.Inicio> { PantallaInicio(v, sinRestriccion, abajo) }
                entry<Ruta.Buscar> { PantallaBuscar(v, abajo) }
                entry<Ruta.Biblioteca> { PantallaBiblioteca(v, abajo) }
                entry<Ruta.Artista> { PantallaArtista(v, it.nombre, abajo) }
                entry<Ruta.Album> { PantallaAlbum(v, it.nombre, abajo) }
                entry<Ruta.Carpeta> { PantallaCarpeta(v, it.ruta, abajo) }
                entry<Ruta.Lista> { PantallaLista(v, it.id, abajo) }
                entry<Ruta.Ajustes> { PantallaAjustes(v, apariencia, sinRestriccion, abajo) }
              }
            ),
          onBack = { navegador.volver() },
        )
      }
    }
    ReproductorGrande(
      controlador,
      estado,
      actual = estado.idActual?.let { id -> vista?.cancion(id) },
      apagado = apagado,
      cancion = { id -> vista?.cancion(id) },
      avisos = avisos,
    )
   }
    acciones.menu?.let { c -> MenuCancion(vista?.cancion(c.id) ?: c, acciones.menuEnLista) { acciones.menu = null } }
    vista?.let { Capas(it) }
  }
}

/** Cómo dice la web de dónde viene lo que suena, cuando llega compartido. */
private const val ORIGEN_COMPARTIDA = "Compartida contigo"

/**
 * Lo que llega por Compartir o Abrir con: se va a Inicio con todo cerrado y se dice qué pasó,
 * con «Escuchar» si fue una sola. Si fue «Abrir con», suena enseguida en el reproductor grande.
 */
@Composable
private fun RecibirCompartido(
  acciones: Acciones,
  navegador: Navegador,
  controlador: () -> MediaController?,
  avisar: (String, Long, String?, () -> Unit) -> Unit,
) {
  val importador = LocalContext.current.contenedor.importador
  LaunchedEffect(importador) {
    importador.eventos.collect { e ->
      when (e) {
        is Evento.Guardando -> {
          acciones.menu = null
          acciones.capa = null
          acciones.reproductorAbierto = false
          navegador.alInicio()
          // Se queda hasta que llega el resultado, que lo reemplaza.
          avisar(e.texto, 120_000, null) {}
        }
        is Evento.Listo -> {
          val c = e.cancion
          if (e.abrir && c != null) {
            // Recién abierta, la conexión con el reproductor tarda un instante.
            snapshotFlow { controlador() }.first { it != null }
            acciones.reproducir(listOf(c), 0, ORIGEN_COMPARTIDA)
            acciones.reproductorAbierto = true
          }
          // El resultado reemplaza al «Guardando…». Si ya suena, no hace falta el botón.
          if (c != null && !e.abrir) {
            avisar(e.texto, e.ms, "Escuchar") { acciones.reproducir(listOf(c), 0, ORIGEN_COMPARTIDA) }
          } else {
            avisar(e.texto, e.ms, null) {}
          }
        }
      }
    }
  }
}

private data class PestanaDeAbajo(val ruta: NavKey, val nombre: String, val icono: ImageVector)

private val Pestanas =
  listOf(
    PestanaDeAbajo(Ruta.Inicio, "Inicio", Iconos.inicio),
    PestanaDeAbajo(Ruta.Buscar, "Buscar", Iconos.buscar),
    PestanaDeAbajo(Ruta.Biblioteca, "Biblioteca", Iconos.biblioteca),
  )

@Composable
fun AvisoBateria() {
  val contexto = LocalContext.current
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
  ) {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
      Icon(Iconos.info, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.secondary)
      Spacer(Modifier.width(12.dp))
      Text(
        "Si la música se para con la pantalla apagada, pon la batería de Tonada en «Sin restricciones».",
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.weight(1f),
      )
      TextButton(onClick = { abrirAjustesDeLaApp(contexto) }) { Text("Ajustes") }
    }
  }
}

/** El mini reproductor de abajo: la que suena, ♥, anterior, play, siguiente y el modo. */
@Composable
private fun MiniReproductor(controlador: MediaController?, estado: Estado, actual: Cancion?) {
  val acciones = LocalAcciones.current
  Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
    Column {
      Avance(controlador, estado)
      Row(
        Modifier.fillMaxWidth().padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Tocar la canción abre el reproductor grande.
        Row(
          Modifier.weight(1f)
            .clickable(enabled = actual != null, onClickLabel = "Abrir el reproductor") { acciones.reproductorAbierto = true }
            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
        if (actual != null) {
          Portada(actual, Modifier.size(44.dp))
          Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
          Text(
            estado.titulo ?: "Toca una canción para empezar",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.SemiBold,
          )
          estado.artista?.let {
            Text(
              it,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        }
        val listo = controlador != null
        val favorita = actual?.favorita == true
        Boton(
          if (favorita) Iconos.corazonLleno else Iconos.corazon,
          if (favorita) "Quitar de Me gusta" else "Me gusta",
          activo = favorita,
          habilitado = actual != null,
        ) {
          actual?.let(acciones::alternarFavorita)
        }
        Boton(Iconos.anterior, "Anterior", habilitado = listo && estado.hayCola) { acciones.anterior() }
        FilledIconButton(
          enabled = listo,
          onClick = { acciones.playPausa(estado.sonando, estado.hayCola) },
        ) {
          Icon(if (estado.sonando) Iconos.pausa else Iconos.play, if (estado.sonando) "Pausa" else "Reproducir")
        }
        Boton(Iconos.siguiente, "Siguiente", habilitado = listo && estado.hayCola) { acciones.siguiente() }
        Boton(
          iconoDe(estado.modo),
          "Modo: ${estado.modo.nombre}",
          activo = estado.modo != Modo.EN_ORDEN,
          habilitado = listo,
        ) {
          controlador?.sendCustomCommand(Comandos.modo, Bundle.EMPTY)
        }
      }
    }
  }
}

/** La rayita de avance. Solo se actualiza mientras suena y se ve la pantalla. */
@Composable
private fun Avance(controlador: MediaController?, estado: Estado) {
  var avance by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(controlador, estado.idActual, estado.sonando, estado.duracionMs) {
    while (true) {
      val c = controlador
      avance =
        if (c == null || estado.duracionMs <= 0) 0f else (c.currentPosition.toFloat() / estado.duracionMs).coerceIn(0f, 1f)
      if (!estado.sonando) break
      delay(500)
    }
  }
  LinearProgressIndicator(
    progress = { avance },
    modifier = Modifier.fillMaxWidth(),
    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    drawStopIndicator = {},
    gapSize = 0.dp,
  )
}

@Composable
private fun Boton(
  icono: ImageVector,
  descripcion: String,
  activo: Boolean = false,
  habilitado: Boolean = true,
  alTocar: () -> Unit,
) {
  IconButton(onClick = alTocar, enabled = habilitado) {
    Icon(
      icono,
      descripcion,
      tint = if (activo) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

private fun iconoDe(m: Modo) =
  when (m) {
    Modo.EN_ORDEN -> Iconos.enOrden
    Modo.ALEATORIO -> Iconos.aleatorio
    Modo.REPETIR_TODO -> Iconos.repetir
    Modo.REPETIR_UNA -> Iconos.repetirUna
  }
