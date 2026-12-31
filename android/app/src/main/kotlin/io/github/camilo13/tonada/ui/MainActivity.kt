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
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import io.github.camilo13.tonada.R
import io.github.camilo13.tonada.actualizar.Novedad
import io.github.camilo13.tonada.actualizar.RevisorDiario
import io.github.camilo13.tonada.avisos.Avisos
import io.github.camilo13.tonada.contenedor
import io.github.camilo13.tonada.cuenta.AlDia
import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.PERMISO_MUSICA
import io.github.camilo13.tonada.datos.puedeLeerMusica
import io.github.camilo13.tonada.importar.Evento
import io.github.camilo13.tonada.importar.Pedido
import io.github.camilo13.tonada.importar.Pregunta
import io.github.camilo13.tonada.importar.pedidoDe
import io.github.camilo13.tonada.reglas.Apagado
import io.github.camilo13.tonada.reglas.GASTO_EN_LINEA
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.TEXTO_CONEXION_LENTA
import io.github.camilo13.tonada.reglas.TEXTO_SE_FUE_EL_INTERNET
import io.github.camilo13.tonada.reglas.TEXTO_SOLO_CON_WIFI
import io.github.camilo13.tonada.reglas.UsoDeLaRed
import io.github.camilo13.tonada.reglas.avisoDePausa
import io.github.camilo13.tonada.reglas.detalleYaLaTienes
import io.github.camilo13.tonada.reglas.enlaceDeLista
import io.github.camilo13.tonada.reglas.enlaceSeguro
import io.github.camilo13.tonada.reglas.esAlbumDeYouTube
import io.github.camilo13.tonada.reglas.esEnLinea
import io.github.camilo13.tonada.reglas.puedeUsarLaRed
import io.github.camilo13.tonada.reglas.textoDespues
import io.github.camilo13.tonada.reglas.textoVersionLista
import io.github.camilo13.tonada.reglas.textoVersionNueva
import io.github.camilo13.tonada.reglas.textoYaLaTienes
import io.github.camilo13.tonada.reproductor.Comandos
import io.github.camilo13.tonada.youtube.Parada
import io.github.camilo13.tonada.youtube.conDatosMoviles
import io.github.camilo13.tonada.youtube.paradaDe
import java.util.Date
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
    // La entrada con el logo, cada vez que se abre la app (no al girar la pantalla).
    val conEntrada = savedInstanceState == null
    // Android 12 o más nuevo quita su pantalla de inicio desvaneciéndola; se quita de una, porque
    // debajo ya está el mismo logo en el mismo lugar y el desvanecido se vería como un parpadeo.
    if (conEntrada && Build.VERSION.SDK_INT >= 31) splashScreen.setOnExitAnimationListener { it.remove() }
    // El logo del fondo de la ventana se queda hasta que termina la entrada, por si su primer
    // cuadro tarda; sin entrada, de una vez el fondo liso.
    if (!conEntrada) fondoLiso()
    // Al girar o al volver después de que Android cerró la app, lo compartido ya se guardó.
    if (savedInstanceState == null) recibir(intent)
    val preferencias = contenedor.preferencias
    val biblioteca = contenedor.biblioteca
    setContent {
      // El modo y el color guardados llegan en un instante; mientras, se ve la entrada.
      val apariencia by preferencias.apariencia.collectAsStateWithLifecycle(initialValue = null)
      val vista by biblioteca.vista.collectAsStateWithLifecycle()
      var entrada by rememberSaveable { mutableStateOf(conEntrada) }
      Box(Modifier.fillMaxSize()) {
        apariencia?.let { a ->
          TemaTonada(a) {
            BarrasDelSistema()
            Pantalla(a)
          }
        }
        if (entrada) {
          val listo = apariencia != null && (vista != null || !puedeLeerMusica(this@MainActivity))
          Entrada(acento = apariencia?.let { Color(it.acento.oscuro) }, listo = listo) {
            entrada = false
            fondoLiso()
          }
        }
      }
    }
  }

  // Mientras se ve Tonada, lo de YouTube lo dice la app y no una notificación.
  override fun onStart() {
    super.onStart()
    contenedor.puertaDeCuenta.pantalla = this
    contenedor.avisos.enPantalla = true
    contenedor.avisos.quitarDeYouTube()
  }

  override fun onStop() {
    contenedor.avisos.enPantalla = false
    contenedor.alcance.launch { AlDia.programar(contenedor) }
    super.onStop()
  }

  override fun onDestroy() {
    if (contenedor.puertaDeCuenta.pantalla === this) contenedor.puertaDeCuenta.pantalla = null
    super.onDestroy()
  }

  /** El fondo de la ventana sin el logo de la entrada. */
  private fun fondoLiso() = window.setBackgroundDrawable(getColor(R.color.fondo).toDrawable())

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
    // «Escuchar» en la notificación de «Agregada a tu música»: solo la canción que se avisó.
    if (intent.action == Avisos.ESCUCHAR) {
      val id = intent.getStringExtra(Avisos.CANCION)
      if (id != null && contenedor.avisos.tomarParaEscuchar(id)) contenedor.importador.escuchar(id)
      return
    }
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

/** Los avisos de Tonada en los ajustes del celular, para prenderlos si dijeron que no. */
fun abrirAvisosDeLaApp(c: Context) {
  val avisos = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  runCatching { c.startActivity(avisos) }.onFailure { abrirAjustesDeLaApp(c) }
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
      Logo(MaterialTheme.colorScheme.primary, Modifier.size(112.dp))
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
  // Lo de la papelera que ya cumplió la semana se borra del todo al abrir.
  LaunchedEffect(Unit) { contexto.contenedor.papelera.purgar() }
  // Lo que quedó en la fila de Buscar (HiOS cerró Tonada a la mitad) sigue bajando.
  LaunchedEffect(Unit) { contexto.contenedor.importador.reanudarFila() }
  // Al abrir se pone al día con lo que hay en el celular, y mientras se ve, también cuando
  // llega algo nuevo por WhatsApp o Bluetooth.
  LifecycleStartEffect(Unit) {
    val trabajo =
      alcance.launch {
        biblioteca.sincronizar()
        contexto.contenedor.cuenta.pedir()
        biblioteca.cambios().debounce(1_500).collect { biblioteca.sincronizar() }
      }
    onStopOrDispose { trabajo.cancel() }
  }
  val vista by biblioteca.vista.collectAsStateWithLifecycle()
  var apagado by remember { mutableStateOf(Apagado()) }
  val controlador = rememberControlador { apagado = it }
  val controladorActual by rememberUpdatedState(controlador)
  val estado = rememberEstado(controlador)
  // Uno solo para el mini y el grande, y el mismo mientras no cambie lo que suena: así no se
  // vuelven a dibujar cada vez que cambia otra cosa de la pantalla.
  val sonando = remember(estado, vista) { estado.sonando(vista) }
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
      Acciones({ controladorActual }, biblioteca, alcance, navegador, avisar)
    }
  AvisarSiSeParo(controlador, acciones)
  AvisarDatosAlSeguir(estado, acciones)
  RecibirCompartido(acciones, navegador, { controladorActual }, avisar)
  AvisarVersionNueva(avisos, avisar)
  PedirAvisos()

  CompositionLocalProvider(LocalAcciones provides acciones, LocalEstado provides estado) {
   Box(Modifier.fillMaxSize()) {
    Scaffold(
      contentWindowInsets = WindowInsets(0),
      snackbarHost = { SnackbarHost(avisos) },
      bottomBar = {
        Column {
          TarjetaDeBajada()
          MiniReproductor(controlador, estado, sonando, vista?.canciones.orEmpty())
          NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
            Pestanas.forEach { (ruta, nombre, icono) ->
              NavigationBarItem(
                selected = estadoNav.pestana == ruta,
                onClick = { navegador.tocarPestana(ruta) },
                icon = { Icon(icono, null) },
                label = { Text(nombre) },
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
                entry<Ruta.Mezcla> { PantallaMezcla(v, it.video, abajo) }
                entry<Ruta.Rincon> { PantallaRincon(v, it.nombre, it.consulta, abajo) }
                entry<Ruta.ArtistaDeInternet> { PantallaArtistaDeInternet(v, it.nombre, abajo) }
                entry<Ruta.ListaDeInternet> { PantallaListaDeInternet(v, it, abajo) }
                entry<Ruta.DeSpotify> { PantallaDeSpotify(v, it, abajo) }
              }
            ),
          onBack = { navegador.volver() },
        )
      }
    }
    ReproductorGrande(
      controlador,
      estado,
      sonando = sonando,
      apagado = apagado,
      cancion = { id -> vista?.cancion(id) },
      canciones = vista?.canciones.orEmpty(),
      avisos = avisos,
    )
   }
    acciones.menu?.let { c -> MenuCancion(vista?.cancion(c.id) ?: c, acciones.menuEnLista) { acciones.menu = null } }
    vista?.let { Capas(it) }
  }
}

/**
 * Lo que se está bajando de YouTube, encima del mini reproductor: el nombre, cuánto va y
 * «Cancelar». Se ve como los avisos de siempre, pero se queda hasta que termina.
 */
@Composable
private fun TarjetaDeBajada() {
  val importador = LocalContext.current.contenedor.importador
  val bajada by importador.bajada.collectAsStateWithLifecycle()
  val pregunta by importador.pregunta.collectAsStateWithLifecycle()
  val fila by importador.fila.collectAsStateWithLifecycle()
  val bajandoId by importador.bajandoId.collectAsStateWithLifecycle()
  val texto = MaterialTheme.colorScheme.inverseOnSurface
  val acento = MaterialTheme.colorScheme.inversePrimary
  val b = bajada
  if (b == null) {
    pregunta?.let { TarjetaYaLaTienes(it, texto, acento) { bajar -> importador.responder(bajar) } }
    return
  }
  Row(
    Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.inverseSurface, RoundedCornerShape(12.dp))
      .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
      Text(b.texto, color = texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
      val despues = textoDespues(fila.filter { it.id != bajandoId }.map { it.titulo })
      // Si pasa algo (la conexión lenta, el turno con YouTube), eso primero: la fila puede esperar.
      Text(b.nota ?: despues ?: "Sigue aunque salgas de Tonada", color = texto.copy(alpha = 0.75f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
      val f = b.fraccion
      val pista = texto.copy(alpha = 0.15f)
      if (f == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 3.dp), color = acento, trackColor = pista)
      } else {
        LinearProgressIndicator(progress = { f }, Modifier.fillMaxWidth().padding(top = 3.dp), color = acento, trackColor = pista)
      }
    }
    TextButton(onClick = { importador.cancelarBajada() }) { Text("Cancelar", color = acento, fontWeight = FontWeight.Bold) }
  }
}

/**
 * Antes de bajar de YouTube una que ya estaba: cuál es, dónde está y desde cuándo, y la
 * pregunta. Se queda hasta que respondan o compartan otra.
 */
@Composable
private fun TarjetaYaLaTienes(p: Pregunta, texto: Color, acento: Color, responder: (Boolean) -> Unit) {
  val c = p.cancion
  Column(
    Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.inverseSurface, RoundedCornerShape(12.dp))
      .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 2.dp)
  ) {
    Text(textoYaLaTienes(c.titulo), color = texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Text(
      detalleYaLaTienes(c.artista, c.carpeta, c.nombreArchivo, c.agregada),
      Modifier.padding(top = 3.dp, end = 12.dp),
      color = texto.copy(alpha = 0.75f),
      fontSize = 13.sp,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
      TextButton(onClick = { responder(false) }) { Text("No", color = acento, fontWeight = FontWeight.Bold) }
      TextButton(onClick = { responder(true) }) { Text("Bajarla igual", color = acento, fontWeight = FontWeight.Bold) }
    }
  }
}

/** De dónde viene lo que suena, cuando llega compartido. */
private const val ORIGEN_COMPARTIDA = "Compartida contigo"

/**
 * Al abrir la app, si hay internet y en GitHub hay una versión más nueva, lo dice con un botón
 * para bajarla en el navegador. Espera a que se vaya la entrada y no tapa otro aviso (por
 * ejemplo, el de la canción que acaban de compartir).
 */
@Composable
private fun AvisarVersionNueva(avisos: SnackbarHostState, avisar: (String, Long, String?, () -> Unit) -> Unit) {
  val contexto = LocalContext.current
  LaunchedEffect(Unit) {
    delay(3_000)
    // La de cada día, con la app cerrada (una vez; si ya estaba, sigue su reloj).
    RevisorDiario.programar(contexto)
    val actualizador = contexto.contenedor.actualizador
    val n = actualizador.alAbrir() ?: return@LaunchedEffect
    snapshotFlow { avisos.currentSnackbarData }.first { it == null }
    if (n is Novedad.Lista) {
      avisar(textoVersionLista(n.version), 20_000, "Instalar") {
        if (!actualizador.sigue(n) || runCatching { contexto.startActivity(actualizador.instalar(n.archivo)) }.isFailure) {
          avisar("No se pudo abrir el instalador. Tonada ${n.version} está en GitHub, en Releases de Tonada.", 8_000, null) {}
        }
      }
      return@LaunchedEffect
    }
    val nueva = n as Novedad.Nueva
    avisar(textoVersionNueva(nueva.version), 20_000, "Descargar") {
      // El enlace ya se revisó al leerlo; se revisa otra vez justo antes de abrirlo.
      if (enlaceSeguro(nueva.enlace)) {
        val abrir = Intent(Intent.ACTION_VIEW, nueva.enlace.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        runCatching { contexto.startActivity(abrir) }
          .onFailure { avisar("No hay un navegador para bajarla. Está en GitHub, en Releases de Tonada.", 8_000, null) {} }
      }
    }
  }
}

/**
 * El permiso de avisos (Android 13 o más nuevo), una sola vez, un momento después de abrir:
 * es para ver cómo va lo que baja de YouTube y cuándo hay una versión nueva. Si dicen que no,
 * se puede dar después en Ajustes → Avisos.
 */
@Composable
private fun PedirAvisos() {
  if (Build.VERSION.SDK_INT < 33) return
  val contexto = LocalContext.current
  val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
  LaunchedEffect(Unit) {
    val c = contexto.contenedor
    if (c.avisos.permitidos() || c.preferencias.pidioAvisos()) return@LaunchedEffect
    delay(1_500)
    c.preferencias.marcarPidioAvisos()
    pedir.launch(Manifest.permission.POST_NOTIFICATIONS)
  }
}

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
        is Evento.Escuchar -> {
          acciones.menu = null
          acciones.capa = null
          snapshotFlow { controlador() }.first { it != null }
          acciones.reproducir(listOf(e.cancion), 0, ORIGEN_COMPARTIDA)
          acciones.reproductorAbierto = true
        }
        is Evento.AbrirDeSpotify -> {
          acciones.menu = null
          acciones.capa = null
          acciones.reproductorAbierto = false
          navegador.ir(Ruta.DeSpotify(e.enlace.tipo.name, e.enlace.id))
        }
        is Evento.AbrirListaDeYouTube -> {
          acciones.menu = null
          acciones.capa = null
          acciones.reproductorAbierto = false
          // Sin nombre: la página lo saca de la lista.
          navegador.ir(Ruta.ListaDeInternet(enlaceDeLista(e.lista), "", null, if (esAlbumDeYouTube(e.lista)) "Álbum de YouTube" else "Lista de YouTube"))
        }
        // El avance va en la tarjeta de arriba del reproductor (TarjetaDeBajada).
        is Evento.Bajando ->
          if (e.irAlInicio) {
            acciones.menu = null
            acciones.capa = null
            acciones.reproductorAbierto = false
            navegador.alInicio()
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
          when {
            c != null && !e.abrir -> avisar(e.texto, e.ms, "Escuchar") { acciones.reproducir(listOf(c), 0, ORIGEN_COMPARTIDA) }
            e.reintentarEnFila != null -> avisar(e.texto, e.ms, "Reintentar") { importador.volverALaFila(e.reintentarEnFila) }
            e.reintentar != null -> avisar(e.texto, e.ms, "Reintentar") { importador.recibir(Pedido(emptyList(), abrir = false, texto = e.reintentar)) }
            else -> avisar(e.texto, e.ms, null) {}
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

/**
 * Si una cola en línea empezó con Wi-Fi y siguió con datos móviles (saliste de la casa), la
 * pregunta de Buscar no salió nunca: la primera vez se dice cuánto gasta, sin pararla, con
 * «Solo con Wi-Fi» por si no quieres. Después ya no vuelve a salir.
 */
@Composable
private fun AvisarDatosAlSeguir(estado: Estado, acciones: Acciones) {
  val preferencias = LocalContext.current.contenedor.preferencias
  val alcance = rememberCoroutineScope()
  val red = rememberRed()
  val ajustes by preferencias.ajustesEnLinea.collectAsStateWithLifecycle(null)
  val toca = red.conDatos && estado.enLinea != null && estado.quiereSonar && ajustes?.let { it.conDatos && !it.avisado } == true
  LaunchedEffect(toca) {
    if (!toca) return@LaunchedEffect
    // Se lee otra vez: la pregunta de Buscar pudo anotarlo recién.
    if (preferencias.ajustesEnLinea.first().avisado) return@LaunchedEffect
    preferencias.marcarAvisoDeDatos()
    acciones.decir("Sigues escuchando en línea con datos móviles. $GASTO_EN_LINEA", 10_000, "Solo con Wi-Fi") {
      alcance.launch { preferencias.ponerEnLineaConDatos(false) }
    }
  }
}

/**
 * Si lo que sonaba en línea se paró sin pasar a la siguiente, se dice por qué: se fue el internet
 * («Reintentar» sigue donde iba), el celular está con datos móviles y escuchar en línea es solo
 * para Wi-Fi (el reproductor no gasta datos ni a mitad de canción), o YouTube pide comprobar.
 */
@Composable
private fun AvisarSiSeParo(controlador: MediaController?, acciones: Acciones) {
  val contexto = LocalContext.current
  val ajustes by contexto.contenedor.preferencias.ajustesEnLinea.collectAsStateWithLifecycle(null)
  val conDatosPermitido by rememberUpdatedState(ajustes?.conDatos == true)
  DisposableEffect(controlador, acciones) {
    val oyente =
      object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
          val c = controlador ?: return
          when (paradaDe(error.errorCode, esEnLinea(c.currentMediaItem?.mediaId))) {
            Parada.FALLA -> {}
            // Con el reproductor de cuando se toque (si la pantalla se volvió a armar, es otro).
            Parada.SIN_INTERNET -> acciones.decir(TEXTO_SE_FUE_EL_INTERNET, 8_000, "Reintentar") { acciones.playPausa(sonando = false, hayCola = true) }
            Parada.LENTA -> acciones.decir(TEXTO_CONEXION_LENTA, 8_000, "Reintentar") { acciones.playPausa(sonando = false, hayCola = true) }
            // Sin «Reintentar»: Tonada vuelve a probar sola al terminar la pausa.
            Parada.YOUTUBE_PIDE_COMPROBAR -> {
              val hasta = contexto.contenedor.guardia.pausaHasta()
              acciones.decir(avisoDePausa(hasta?.let { DateFormat.getTimeFormat(contexto).format(Date(it)) }), 12_000)
            }
            // Si ya volvió el Wi-Fi (o se prendió el ajuste), el servicio la retoma solo: no se
            // dice que estás con datos.
            Parada.SOLO_CON_WIFI ->
              if (puedeUsarLaRed(conDatosMoviles(contexto), conDatosPermitido) != UsoDeLaRed.PUEDE) acciones.decir(TEXTO_SOLO_CON_WIFI, 8_000, "Ajustes") {
                acciones.reproductorAbierto = false
                acciones.navegador.ir(Ruta.Ajustes)
              }
          }
        }
      }
    controlador?.addListener(oyente)
    onDispose { controlador?.removeListener(oyente) }
  }
}

/** El mini reproductor de abajo: la que suena, ♥, anterior, play, siguiente y el modo. */
@Composable
private fun MiniReproductor(controlador: MediaController?, estado: Estado, sonando: Sonando?, canciones: List<Cancion>) {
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
            .clickable(enabled = sonando != null, onClickLabel = "Abrir el reproductor") { acciones.reproductorAbierto = true }
            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
        if (sonando != null) {
          PortadaDe(sonando, Modifier.size(44.dp))
          Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
          Text(
            estado.titulo ?: "Toca una canción para empezar",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.SemiBold,
          )
          val variante = MaterialTheme.colorScheme.onSurfaceVariant
          if (sonando is Sonando.EnLinea) {
            ArtistaDe(sonando, MaterialTheme.typography.bodySmall, variante)
          } else {
            estado.artista?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = variante) }
          }
        }
        }
        val listo = controlador != null
        // Las en línea no están en tu música: en vez del ♥ traen ⬇ para guardarlas.
        if (sonando is Sonando.EnLinea) {
          BotonGuardarEnLinea(sonando.cancion, canciones)
        } else {
          val actual = (sonando as? Sonando.Tuya)?.cancion
          val favorita = actual?.favorita == true
          Boton(
            if (favorita) Iconos.corazonLleno else Iconos.corazon,
            if (favorita) "Quitar de Me gusta" else "Me gusta",
            activo = favorita,
            habilitado = actual != null,
          ) {
            actual?.let(acciones::alternarFavorita)
          }
        }
        Boton(Iconos.anterior, "Anterior", habilitado = listo && estado.hayCola) { acciones.anterior() }
        FilledIconButton(
          enabled = listo,
          onClick = { acciones.playPausa(estado.quiereSonar, estado.hayCola) },
        ) {
          IconoPlayPausa(estado, 24.dp, pausa = "Pausa")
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
    Modo.EN_ORDEN -> Iconos.cola
    Modo.ALEATORIO -> Iconos.aleatorio
    Modo.REPETIR_TODO -> Iconos.repetir
    Modo.REPETIR_UNA -> Iconos.repetirUna
  }
