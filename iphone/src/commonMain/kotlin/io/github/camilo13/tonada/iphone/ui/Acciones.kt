package io.github.camilo13.tonada.iphone.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.datos.AjustesEnLinea
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Lista
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.inicio.Tuyas
import io.github.camilo13.tonada.inicio.puedeRenovarAMano
import io.github.camilo13.tonada.inicio.textoNoSeRenovo
import io.github.camilo13.tonada.iphone.TonadaIphone
import io.github.camilo13.tonada.reglas.AlEscuchar
import io.github.camilo13.tonada.reglas.EnFila
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.NO_SE_PUDO_ELIMINAR
import io.github.camilo13.tonada.reglas.NO_ES_UN_ENLACE
import io.github.camilo13.tonada.reglas.NO_SE_PUDO_RECUPERAR
import io.github.camilo13.tonada.reglas.TEXTO_SOLO_CON_WIFI
import io.github.camilo13.tonada.reglas.VIDEO_QUE_NO_SE_PUEDE
import io.github.camilo13.tonada.reglas.alEscucharEnLinea
import io.github.camilo13.tonada.reglas.avisoAgregadas
import io.github.camilo13.tonada.reglas.laTienes
import io.github.camilo13.tonada.reglas.loQueTraeElEnlace
import io.github.camilo13.tonada.reglas.nombreDeVideo
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.textoEliminada
import io.github.camilo13.tonada.reglas.textoNoSeBusco
import io.github.camilo13.tonada.reproductor.ParaSonar
import io.github.camilo13.tonada.ui.BusquedaEnLinea
import io.github.camilo13.tonada.ui.FilaDeInternet
import io.github.camilo13.tonada.ui.ListaTraida
import io.github.camilo13.tonada.ui.Sorprendeme
import io.github.camilo13.tonada.ui.deSpotify
import io.github.camilo13.tonada.ui.deYouTube
import io.github.camilo13.tonada.ui.imagenDeVideo
import io.github.camilo13.tonada.youtube.CancionDeSpotify
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.Prioridad
import io.github.camilo13.tonada.youtube.TipoDeBusqueda
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Lo que se abre encima de la pantalla. */
sealed interface Capa {
  /** El menú de una canción. [enLista]: la lista de la persona desde donde se abrió, para «Quitar de esta lista». */
  data class Menu(val cancion: Cancion, val enLista: String? = null) : Capa

  data class NuevaLista(val ids: List<String> = emptyList(), val abrir: Boolean = false) : Capa

  data class RenombrarLista(val lista: Lista) : Capa

  data class EliminarLista(val lista: Lista) : Capa

  data class ElegirLista(val ids: List<String>) : Capa

  data class AgregarCanciones(val listaId: String) : Capa

  data class EditarCancion(val cancion: Cancion) : Capa

  data class Detalles(val cancion: Cancion) : Capa

  data class Eliminar(val cancion: Cancion) : Capa

  data object Eliminadas : Capa

  /** La primera vez que se oye algo de internet con datos móviles: cuánto gasta. [que]: lo que espera la respuesta. */
  class AntesDeOir(val que: () -> Unit) : Capa
}

/** Lo que se puede hacer desde cualquier pantalla, con sus avisos. Las mismas palabras que en Android. */
class Acciones(val tonada: TonadaIphone, private val alcance: CoroutineScope) {
  private val biblioteca = tonada.biblioteca
  private val reproductor = tonada.reproductor
  val nav = Navegador()
  val avisos = SnackbarHostState()
  var capa by mutableStateOf<Capa?>(null)
  var reproductorAbierto by mutableStateOf(false)

  private var ultimo: Job? = null

  /** Un aviso nuevo reemplaza al que se ve. */
  fun decir(texto: String, ms: Long = 3_500, boton: String? = null, alTocar: () -> Unit = {}) {
    ultimo?.cancel()
    ultimo =
      alcance.launch {
        val r = withTimeoutOrNull(ms) { avisos.showSnackbar(texto, actionLabel = boton, duration = SnackbarDuration.Indefinite) }
        if (r == SnackbarResult.ActionPerformed) alTocar()
      }
  }

  /** Desde un menú o desde el reproductor grande, que se cierra. */
  fun ir(ruta: Ruta) {
    reproductorAbierto = false
    nav.ir(ruta)
  }

  // ---------- Que suene ----------

  fun reproducir(canciones: List<Cancion>, desde: Int, origen: String) {
    reproductor.tocar(canciones, desde, origen)
  }

  /** Si ya suena esto mismo en aleatorio, lo pasa a en orden; si no, pone a sonar todo mezclado. */
  fun mezclar(canciones: List<Cancion>, origen: String) {
    val e = reproductor.estado.value
    if (e.cola.modo == Modo.ALEATORIO && e.origen == origen) {
      reproductor.ponerModo(Modo.EN_ORDEN)
      decir("En orden", 1_600)
    } else {
      reproductor.mezclar(canciones, origen)
    }
  }

  /** El ▶ del reproductor. Sin nada en la cola, mezcla toda la música. */
  fun playPausa() {
    if (reproductor.estado.value.cola.ids.isEmpty()) reproductor.mezclar(biblioteca.vista.value?.canciones.orEmpty(), TODA) else reproductor.playPausa()
  }

  fun sonarDespues(canciones: List<Cancion>) {
    reproductor.agregar(canciones, despues = true)
    decir(if (canciones.size == 1) "Suena después de la actual" else "${canciones.size} suenan después de la actual")
  }

  fun aLaCola(canciones: List<Cancion>) {
    reproductor.agregar(canciones, despues = false)
    decir(if (canciones.size == 1) "Añadida a la cola" else "${canciones.size} añadidas a la cola")
  }

  fun apagarEn(minutos: Int) {
    if (minutos > 0) reproductor.apagarEn(minutos) else reproductor.apagarAlTerminar()
    decir(if (minutos > 0) "La música se apagará en $minutos minutos" else "Se detendrá al terminar esta canción")
  }

  fun quitarApagado() {
    reproductor.noApagar()
    decir("Temporizador quitado")
  }

  // ---------- Listas y nombres ----------

  /** Crea la lista, mete las [ids] y, si se pidió, la abre cuando ya aparece en la biblioteca. */
  fun crearLista(nombre: String, ids: List<String>, abrir: Boolean) {
    alcance.launch {
      val l = biblioteca.crearLista(nombre)
      if (ids.isNotEmpty()) decir(avisoAgregadas(ids.size, biblioteca.agregarALista(l.id, ids), l.nombre))
      if (abrir) {
        withTimeoutOrNull(2_000) { biblioteca.vista.first { v -> v?.listas?.any { it.lista.id == l.id } == true } }
        nav.ir(Ruta.Lista(l.id))
      }
    }
  }

  fun renombrarLista(l: Lista, nombre: String) {
    alcance.launch { biblioteca.renombrarLista(l.id, nombre) }
  }

  /** Se llama desde la pantalla de la lista: primero se sale de ella y después se borra. */
  fun eliminarLista(l: Lista) {
    nav.volver()
    alcance.launch {
      biblioteca.eliminarLista(l.id)
      decir("Lista eliminada")
    }
  }

  fun agregarALista(l: Lista, ids: List<String>) {
    alcance.launch { decir(avisoAgregadas(ids.size, biblioteca.agregarALista(l.id, ids), l.nombre)) }
  }

  /** El botón de cada canción en «Agregar canciones»: la mete o la saca, sin aviso. */
  fun alternarEnLista(listaId: String, cancionId: String, yaEsta: Boolean) {
    alcance.launch { if (yaEsta) biblioteca.quitarDeLista(listaId, cancionId) else biblioteca.agregarALista(listaId, listOf(cancionId)) }
  }

  fun quitarDeLista(listaId: String, c: Cancion) {
    alcance.launch {
      biblioteca.quitarDeLista(listaId, c.id)
      decir("Quitada de la lista")
    }
  }

  fun editarCancion(c: Cancion, titulo: String, artista: String, album: String?) {
    alcance.launch {
      biblioteca.editarCancion(c.id, titulo, artista, album)
      decir("Cambios guardados")
    }
  }

  fun alternarFavorita(c: Cancion) {
    alcance.launch { decir(if (biblioteca.alternarFavorita(c.id)) "Añadida a Me gusta" else "Quitada de Me gusta") }
  }

  // ---------- Eliminar ----------

  fun eliminar(c: Cancion) {
    alcance.launch {
      if (tonada.papelera.eliminar(c)) decir(textoEliminada(c.titulo), 10_000, "Deshacer") { recuperar(c.id) } else decir(NO_SE_PUDO_ELIMINAR, 6_000)
    }
  }

  fun recuperar(cancionId: String) {
    alcance.launch {
      val titulo = tonada.papelera.recuperar(cancionId)
      decir(if (titulo != null) "«$titulo» volvió a tu música" else NO_SE_PUDO_RECUPERAR, 5_000)
    }
  }

  // ---------- Lo de internet ----------

  /** La conexión de ahora. */
  var red by mutableStateOf(tonada.apple.red())
    private set

  val hayInternet: Boolean
    get() = red != Red.NINGUNA

  /** Lo escrito en Buscar y lo que se encontró en internet. Viven aquí para que al volver a Buscar sigan ahí. */
  var busqueda by mutableStateOf("")

  /** Lo que mandó otra app con «Compartir» se abre en Buscar, como si se hubiera pegado. No suena sola. */
  fun abrirEnlace(texto: String) {
    if (loQueTraeElEnlace(texto) == null) return decir(NO_ES_UN_ENLACE, 5_000)
    capa = null
    reproductorAbierto = false
    nav.abrir(Pestana.BUSCAR)
    busqueda = texto
  }

  val enLinea = BusquedaEnLinea(tonada.youtube, alcance) { tonada.apple.red() != Red.NINGUNA }
  var tipoDeBusqueda by mutableStateOf(TipoDeBusqueda.CANCIONES)

  /** Las listas de internet que ya se trajeron: volver a una no la pide otra vez. */
  private val traidas = HashMap<Ruta, ListaTraida>()

  /** Se le pregunta al iPhone cada tanto, sin gastar nada. */
  suspend fun mirarLaRed() {
    while (true) {
      red = tonada.apple.red()
      delay(2_000)
    }
  }

  private val ajustes: AjustesEnLinea
    get() = tonada.ajustesEnLinea.value ?: AjustesEnLinea()

  /** Antes de oír algo de internet: con datos móviles se pregunta la primera vez, o no se puede si es solo para Wi-Fi. */
  private fun siSePuede(alternativa: (() -> Unit)?, oir: () -> Unit) {
    when (alEscucharEnLinea(red == Red.COBRA, ajustes.conDatos, ajustes.avisado)) {
      AlEscuchar.ESCUCHAR -> oir()
      AlEscuchar.AVISAR_GASTO -> capa = Capa.AntesDeOir(oir)
      AlEscuchar.SOLO_CON_WIFI -> alternativa?.invoke() ?: decir(TEXTO_SOLO_CON_WIFI, 6_000, "Ajustes") { ir(Ruta.Ajustes) }
    }
  }

  /** «Escuchar», en el aviso de cuánto gasta. */
  fun conDatos(c: Capa.AntesDeOir) {
    capa = null
    alcance.launch {
      tonada.preferencias.marcarAvisoDeDatos()
      c.que()
    }
  }

  fun soloConWifi() {
    capa = null
    alcance.launch { tonada.preferencias.ponerEnLineaConDatos(false) }
    decir("Listo: escuchas en línea solo con Wi-Fi. Lo cambias en Ajustes.")
  }

  /** Suena la de [i] y siguen las demás. Las que tienes, aunque sea en otra versión, suenan de tu música. */
  fun oir(filas: List<FilaDeInternet>, i: Int, origen: String, spotify: Map<String, CancionDeSpotify> = emptyMap()) {
    val f = filas.getOrNull(i) ?: return
    // Sin gastar datos, suenan las tuyas.
    val tuyas = filas.filter { it.suya != null }
    siSePuede(if (f.suya == null) null else ({ yaOir(tuyas, tuyas.indexOf(f), origen, spotify) })) { yaOir(filas, i, origen, spotify) }
  }

  private fun yaOir(filas: List<FilaDeInternet>, i: Int, origen: String, spotify: Map<String, CancionDeSpotify>) {
    fun paraSonar(f: FilaDeInternet) = ParaSonar(f.cancion, f.suya)
    if (spotify.isEmpty()) {
      reproductor.tocarDeInternet(filas.map(::paraSonar), i, origen)
      return
    }
    // Cada una de Spotify hay que buscarla en YouTube Music: se van buscando mientras suena.
    val pasos = filas.drop(i).map { f -> suspend { if (f.suya != null) paraSonar(f) else spotify[f.cancion.id]?.let { tonada.spotifyEnYouTube.video(it) }?.let { ParaSonar(it) } } }
    if (filas[i].suya == null) decir("Buscándola en YouTube Music…")
    reproductor.tocarBuscando(pasos, origen, { decir("No encontré ninguna de esas canciones en YouTube Music.", 6_000) }) { e -> decir(textoNoSeBusco(e.motivo), 8_000) }
  }

  /** Lo que no está en ninguna pantalla: una mezcla recién armada o Sorpréndeme. */
  fun oirMezcla(canciones: List<EnInternet>, origen: String) {
    val tuyas = biblioteca.vista.value?.canciones.orEmpty()
    oir(canciones.map { FilaDeInternet(it, EstadoEnInternet.PARA_GUARDAR, laTienes(tuyas, it)) }, 0, origen)
  }

  val sorprendeme = Sorprendeme(tonada.explorar, alcance)

  /** Bajar el dedo en el Inicio: mezclas nuevas. */
  fun renovarInicio(tuyas: Tuyas) {
    val conDatos = red == Red.COBRA
    when {
      !ajustes.inicio -> decir("Las mezclas del Inicio están apagadas en Ajustes.", 5_000, "Ajustes") { ir(Ruta.Ajustes) }
      !hayInternet -> decir("Sin internet: aquí está lo de tu iPhone.")
      !puedeRenovarAMano(hayInternet, conDatos, ajustes.conDatos) -> decir(TEXTO_SOLO_CON_WIFI, 6_000, "Ajustes") { ir(Ruta.Ajustes) }
      // Termina por detrás: el aviso se da en el hilo de la pantalla.
      else -> tonada.inicioEnLinea.renovar(tuyas) { motivo -> if (motivo != null) alcance.launch { decir(textoNoSeRenovo(motivo), 5_000) } }
    }
  }

  /** El video de un enlace pegado que se está leyendo para oírlo. */
  var preparando by mutableStateOf<String?>(null)
    private set

  /** Oír el video de un enlace pegado: su nombre se sabe al leerlo, que es lo mismo que hace falta para oírlo. */
  fun oirVideo(id: String) {
    siSePuede(null) {
      preparando = id
      alcance.launch {
        try {
          val v = tonada.lecturas.video(id, Prioridad.ESCUCHAR)
          val (titulo, artista) = nombreDeVideo(v.titulo, v.canal)
          val e = EnInternet(id, titulo, artista, v.duracionMs, imagenDeVideo(id))
          reproductor.tocarDeInternet(listOf(ParaSonar(e, laTienes(biblioteca.vista.value?.canciones.orEmpty(), e))), 0, "Un enlace de YouTube")
        } catch (e: NoSePudo) {
          decir(if (e.motivo == Motivo.NO_SE_PUEDE) VIDEO_QUE_NO_SE_PUEDE else textoNoSeBusco(e.motivo), 8_000)
        } finally {
          preparando = null
        }
      }
    }
  }

  /** ⬇: a la fila para guardar; en la fila o bajando, sale de la fila. */
  fun alBoton(f: FilaDeInternet, spotify: CancionDeSpotify? = null) {
    when (f.estado) {
      EstadoEnInternet.PARA_GUARDAR -> tonada.bajadas.guardar(listOf(EnFila(f.cancion.id, f.cancion.titulo, spotify)))
      EstadoEnInternet.EN_FILA,
      EstadoEnInternet.BAJANDO -> tonada.bajadas.quitar(f.cancion.id)
      EstadoEnInternet.GUARDADA,
      EstadoEnInternet.YA_LA_TIENES -> Unit
    }
  }

  /** «Las que no tengo» de una mezcla o de un artista: a la fila, una tras otra. */
  fun guardarLasQueFaltan(filas: List<FilaDeInternet>) {
    val faltan = filas.filter { it.estado == EstadoEnInternet.PARA_GUARDAR }
    tonada.bajadas.guardar(faltan.map { EnFila(it.cancion.id, it.cancion.titulo) })
    decir("${plural(faltan.size, "canción", "canciones")} a la fila para guardar")
  }

  /**
   * «Las que no tengo» de una lista: a la fila en su orden, y van quedando en una lista de Tonada con el mismo
   * nombre. Las que ya tienes también entran, sin bajarlas, cuando les llega el turno.
   */
  suspend fun guardarComoLista(l: ListaTraida, filas: List<FilaDeInternet>, faltan: Int, vista: Vista) {
    val lista = vista.listas.firstOrNull { it.lista.nombre == l.nombre }?.lista ?: biblioteca.crearLista(l.nombre)
    tonada.bajadas.guardar(filas.map { EnFila(it.cancion.id, it.cancion.titulo, l.deSpotify[it.cancion.id], lista.id, it.suya?.id) })
    decir("${plural(faltan, "canción", "canciones")} a la fila. Van quedando en la lista «${lista.nombre}».", 8_000, "Ver lista") { ir(Ruta.Lista(lista.id)) }
  }

  fun yaTraida(r: Ruta): ListaTraida? = traidas[r]

  /** Las canciones de una lista de internet. Lanza NoSePudo. */
  suspend fun traer(r: Ruta): ListaTraida =
    traidas[r]
      ?: when (r) {
          is Ruta.DeYouTube -> deYouTube(r.lista, tonada.youtube.lista(r.lista))
          is Ruta.DeSpotify -> deSpotify(tonada.spotify.leer(r.enlace))
          else -> error("Esa pantalla no es de internet")
        }
        .also { traidas[r] = it }

  private companion object {
    const val TODA = "Toda tu música"
  }
}

val LocalAcciones = staticCompositionLocalOf<Acciones> { error("Sin acciones") }

/** Lo que suena, para marcarlo en las listas. */
data class LoQueSuena(val id: String? = null, val origen: String? = null, val aleatorio: Boolean = false)

val LocalSuena = staticCompositionLocalOf { LoQueSuena() }
