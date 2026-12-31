package io.github.camilo13.tonada.pc.sistema

import io.github.camilo13.tonada.pc.TonadaPc
import io.github.camilo13.tonada.pc.audio.leerCaratula
import io.github.camilo13.tonada.pc.rutaDe
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reproductor.EnLaCola
import io.github.camilo13.tonada.reproductor.EstadoDelReproductor
import java.io.Closeable
import java.io.IOException
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.writeBytes
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Los controles de música del escritorio de Linux (MPRIS): lo que suena sale en la barra y en la
 * pantalla bloqueada, y las teclas de música le llegan a Tonada aunque la ventana esté atrás.
 * Lo que se responde está en https://specifications.freedesktop.org/mpris-spec/latest/
 */
class Mpris(private val tonada: TonadaPc, direccion: Path, private val caratulas: Path) : Closeable {
  private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val r = tonada.reproductor

  /** La carátula de lo que suena, guardada donde el escritorio la pueda abrir. */
  @Volatile private var caratula: Pair<String, String>? = null
  @Volatile private var dicho = delReproductor()

  private val bus = BusDeLinux(direccion, ::atender)

  init {
    try {
      bus.llamarse(NOMBRE)
    } catch (e: IOException) {
      bus.close()
      throw e
    }
    alcance.launch {
      combine(r.estado, tonada.biblioteca.vista) { e, vista -> e.cual(e.cola.idActual, vista) to e.copy(apagado = SIN_APAGADO) }
        .distinctUntilChanged()
        .collect { (c, _) ->
          sacarCaratula(c)
          avisarLoQueCambio()
        }
    }
    alcance.launch { vigilarSaltos() }
  }

  override fun close() {
    alcance.cancel()
    bus.close()
  }

  private fun suena(): EnLaCola? = r.estado.value.let { it.cual(it.cola.idActual, tonada.biblioteca.vista.value) }

  private fun avisarLoQueCambio() {
    val ahora = delReproductor()
    val cambio = ahora.filter { (que, valor) -> dicho[que] != valor }
    dicho = ahora
    if (cambio.isNotEmpty()) mandar(PROPIEDADES, "PropertiesChanged", "sa{sv}as", listOf(REPRODUCTOR, cambio, emptyList<String>()))
  }

  /** El escritorio calcula solo por dónde va la canción: hay que decirle cuando no fue de seguido. */
  private suspend fun vigilarSaltos() {
    var antes = r.posicionMs
    while (true) {
      delay(CADA_MS)
      val ahora = r.posicionMs
      val esperada = if (r.estado.value.sonando) antes + CADA_MS else antes
      if (abs(ahora - esperada) > SALTO_MS) mandar(REPRODUCTOR, "Seeked", "x", listOf(ahora * 1000))
      antes = ahora
    }
  }

  private fun mandar(interfaz: String, senal: String, firma: String, cuerpo: List<Any>) {
    try {
      bus.senal(RUTA, interfaz, senal, firma, cuerpo)
    } catch (_: IOException) {
      // El escritorio se fue. La música sigue.
      alcance.cancel()
    }
  }

  // ---------- Lo que pregunta y pide el escritorio ----------

  private fun atender(m: Mensaje): Mensaje? {
    val a = m.cuerpo
    return when (m.interfaz to m.miembro) {
      PROPIEDADES to "Get" -> deInterfaz(a[0])[a[1]]?.let { listo("v", it) }
      PROPIEDADES to "GetAll" -> listo("a{sv}", deInterfaz(a[0]))
      PROPIEDADES to "Set" -> listo().also { cambiar(a[1] as String, (a[2] as Variante).valor) }
      "org.freedesktop.DBus.Introspectable" to "Introspect" -> listo("s", DESCRIPCION)
      "org.freedesktop.DBus.Peer" to "Ping" -> listo()
      APLICACION to "Raise" -> listo().also { tonada.traerAlFrente() }
      APLICACION to "Quit" -> listo()
      REPRODUCTOR to "PlayPause" -> listo().also { r.playPausa() }
      REPRODUCTOR to "Play" -> listo().also { r.ponerASonar(true) }
      REPRODUCTOR to "Pause",
      REPRODUCTOR to "Stop" -> listo().also { r.ponerASonar(false) }
      REPRODUCTOR to "Next" -> listo().also { r.siguiente() }
      REPRODUCTOR to "Previous" -> listo().also { r.anterior() }
      REPRODUCTOR to "Seek" -> listo().also { irA(r.posicionMs + (a[0] as Long) / 1000) }
      REPRODUCTOR to "SetPosition" -> listo().also { if (a[0] == suena()?.let { c -> rutaEnElBus(c.id) }) irA((a[1] as Long) / 1000) }
      else -> null
    }
  }

  private fun listo(firma: String = "", vararg cuerpo: Any) = Mensaje(Mensaje.RESPUESTA, firma = firma, cuerpo = cuerpo.toList())

  private fun irA(ms: Long) {
    val dura = suena()?.duracionMs ?: return
    if (ms >= dura) r.siguiente() else r.irA(ms.coerceAtLeast(0))
  }

  private fun cambiar(que: String, a: Any) {
    val modo = r.estado.value.cola.modo
    when (que) {
      "Volume" -> r.ponerVolumen(((a as Double) * 100).toInt())
      "Shuffle" -> if (a == true) r.ponerModo(Modo.ALEATORIO) else if (modo == Modo.ALEATORIO) r.ponerModo(Modo.EN_ORDEN)
      "LoopStatus" ->
        when (a) {
          "Track" -> r.ponerModo(Modo.REPETIR_UNA)
          "Playlist" -> r.ponerModo(Modo.REPETIR_TODO)
          else -> if (modo != Modo.ALEATORIO) r.ponerModo(Modo.EN_ORDEN)
        }
    }
  }

  private fun deInterfaz(cual: Any): Map<String, Variante> =
    when (cual) {
      APLICACION ->
        mapOf(
          "Identity" to texto("Tonada"),
          "DesktopEntry" to texto("tonada"),
          "CanRaise" to siONo(true),
          "CanQuit" to siONo(false),
          "HasTrackList" to siONo(false),
          "SupportedUriSchemes" to Variante("as", emptyList<String>()),
          "SupportedMimeTypes" to Variante("as", emptyList<String>()),
        )
      REPRODUCTOR -> delReproductor() + ("Position" to Variante("x", r.posicionMs * 1000))
      else -> emptyMap()
    }

  private fun delReproductor(): Map<String, Variante> {
    val e = r.estado.value
    val c = suena()
    return mapOf(
      "PlaybackStatus" to texto(if (c == null) "Stopped" else if (e.sonando) "Playing" else "Paused"),
      "LoopStatus" to texto(if (e.cola.modo == Modo.REPETIR_UNA) "Track" else if (e.cola.modo == Modo.REPETIR_TODO) "Playlist" else "None"),
      "Shuffle" to siONo(e.cola.modo == Modo.ALEATORIO),
      "Metadata" to Variante("a{sv}", c?.let(::deLaCancion) ?: emptyMap<String, Variante>()),
      "Volume" to Variante("d", e.volumen / 100.0),
      "Rate" to Variante("d", 1.0),
      "MinimumRate" to Variante("d", 1.0),
      "MaximumRate" to Variante("d", 1.0),
      "CanGoNext" to siONo(e.cola.siguiente() != null),
      "CanGoPrevious" to siONo(c != null),
      "CanPlay" to siONo(c != null),
      "CanPause" to siONo(c != null),
      "CanSeek" to siONo(c != null),
      "CanControl" to siONo(true),
    )
  }

  private fun deLaCancion(c: EnLaCola): Map<String, Variante> = buildMap {
    put("mpris:trackid", Variante("o", rutaEnElBus(c.id)))
    put("mpris:length", Variante("x", c.duracionMs * 1000))
    put("xesam:title", texto(c.titulo))
    put("xesam:artist", Variante("as", listOf(c.artista)))
    c.archivo?.album?.let { put("xesam:album", texto(it)) }
    (c.deInternet?.imagen ?: caratula?.takeIf { it.first == c.id }?.second)?.let { put("mpris:artUrl", texto(it)) }
  }

  /** En [caratulas] solo queda la de la que suena. */
  private fun sacarCaratula(c: EnLaCola?) {
    val archivo = c?.archivo ?: return
    if (caratula?.first == c.id) return
    try {
      val imagen = leerCaratula(rutaDe(archivo.rutaRelativa, archivo.nombreArchivo))
      caratulas.createDirectories()
      val donde = caratulas.resolve(rutaEnElBus(c.id).substringAfterLast('/').take(100))
      if (imagen != null && !donde.exists()) donde.writeBytes(imagen)
      caratulas.listDirectoryEntries().forEach { if (it != donde) it.deleteIfExists() }
      caratula = imagen?.let { c.id to donde.toUri().toString() }
    } catch (_: IOException) {
      caratula = null
    }
  }

  private fun texto(t: String) = Variante("s", t)

  private fun siONo(b: Boolean) = Variante("b", b)

  private companion object {
    const val NOMBRE = "org.mpris.MediaPlayer2.tonada"
    const val RUTA = "/org/mpris/MediaPlayer2"
    const val APLICACION = "org.mpris.MediaPlayer2"
    const val REPRODUCTOR = "org.mpris.MediaPlayer2.Player"
    const val PROPIEDADES = "org.freedesktop.DBus.Properties"
    const val CADA_MS = 1_000L
    const val SALTO_MS = 1_500L

    /** El apagado no se le cuenta al escritorio: que no parezca un cambio. */
    val SIN_APAGADO = EstadoDelReproductor().apagado

    val DESCRIPCION =
      """
      <!DOCTYPE node PUBLIC "-//freedesktop//DTD D-BUS Object Introspection 1.0//EN" "http://www.freedesktop.org/standards/dbus/1.0/introspect.dtd">
      <node>
        <interface name="org.freedesktop.DBus.Properties">
          <method name="Get"><arg type="s" direction="in"/><arg type="s" direction="in"/><arg type="v" direction="out"/></method>
          <method name="GetAll"><arg type="s" direction="in"/><arg type="a{sv}" direction="out"/></method>
          <method name="Set"><arg type="s" direction="in"/><arg type="s" direction="in"/><arg type="v" direction="in"/></method>
          <signal name="PropertiesChanged"><arg type="s"/><arg type="a{sv}"/><arg type="as"/></signal>
        </interface>
        <interface name="$APLICACION">
          <method name="Raise"/><method name="Quit"/>
          ${propiedades("CanQuit" to "b", "CanRaise" to "b", "HasTrackList" to "b", "Identity" to "s", "DesktopEntry" to "s", "SupportedUriSchemes" to "as", "SupportedMimeTypes" to "as")}
        </interface>
        <interface name="$REPRODUCTOR">
          <method name="Next"/><method name="Previous"/><method name="Pause"/><method name="PlayPause"/><method name="Stop"/><method name="Play"/>
          <method name="Seek"><arg type="x" direction="in"/></method>
          <method name="SetPosition"><arg type="o" direction="in"/><arg type="x" direction="in"/></method>
          <signal name="Seeked"><arg type="x"/></signal>
          ${propiedades("PlaybackStatus" to "s", "Metadata" to "a{sv}", "Position" to "x", "Rate" to "d", "MinimumRate" to "d", "MaximumRate" to "d", "CanGoNext" to "b", "CanGoPrevious" to "b", "CanPlay" to "b", "CanPause" to "b", "CanSeek" to "b", "CanControl" to "b")}
          ${propiedades("LoopStatus" to "s", "Shuffle" to "b", "Volume" to "d", acceso = "readwrite")}
        </interface>
      </node>
      """
        .trimIndent()

    fun propiedades(vararg cuales: Pair<String, String>, acceso: String = "read") = cuales.joinToString("") { (nombre, tipo) -> "<property name=\"$nombre\" type=\"$tipo\" access=\"$acceso\"/>" }
  }
}

/** Una canción, como la nombra D-Bus: solo letras, números y «_». */
internal fun rutaEnElBus(id: String) =
  "/io/github/camilo13/tonada/c" + id.encodeToByteArray().joinToString("") { b -> b.toInt().toChar().takeIf { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }?.toString() ?: "_${b.toHexString()}" }
