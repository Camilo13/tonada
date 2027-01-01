package io.github.camilo13.tonada.pc.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.Lista
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.inicio.Mezcla
import io.github.camilo13.tonada.inicio.Rincon
import io.github.camilo13.tonada.inicio.Tuyas
import io.github.camilo13.tonada.inicio.textoNoSeRenovo
import io.github.camilo13.tonada.pc.ComoSeElimino
import io.github.camilo13.tonada.pc.Tecla
import io.github.camilo13.tonada.pc.TonadaPc
import io.github.camilo13.tonada.pc.abrirEnElNavegador
import io.github.camilo13.tonada.pc.rutaDe
import io.github.camilo13.tonada.reglas.EnFila
import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.reglas.EstadoEnInternet
import io.github.camilo13.tonada.reglas.NO_SE_PUDO_ELIMINAR
import io.github.camilo13.tonada.reglas.NO_SE_PUDO_RECUPERAR
import io.github.camilo13.tonada.reglas.VIDEO_QUE_NO_SE_PUEDE
import io.github.camilo13.tonada.reglas.avisoAgregadas
import io.github.camilo13.tonada.reglas.enlaceDeLista
import io.github.camilo13.tonada.reglas.laTienes
import io.github.camilo13.tonada.reglas.limpiarNombre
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
import io.github.camilo13.tonada.youtube.TipoDeBusqueda
import io.github.camilo13.tonada.youtube.conEspera
import java.awt.Desktop
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/** Lo que puede verse en el centro de la ventana. */
sealed interface Pagina {
  data object Inicio : Pagina

  data object Buscar : Pagina

  data object Canciones : Pagina

  data object Artistas : Pagina

  data object Albumes : Pagina

  data object Carpetas : Pagina

  data object Favoritas : Pagina

  data object Recientes : Pagina

  data object MasEscuchadas : Pagina

  /** La papelera. */
  data object Eliminadas : Pagina

  data object Ajustes : Pagina

  data class Artista(val nombre: String) : Pagina

  data class Album(val nombre: String) : Pagina

  data class DeCarpeta(val ruta: String) : Pagina

  data class DeLista(val id: String) : Pagina

  /** Una lista o un álbum de YouTube, por su id. */
  data class DeYouTube(val lista: String) : Pagina

  /** Un álbum o una lista de Spotify. */
  data class DeSpotify(val enlace: EnlaceDeSpotify) : Pagina

  /** Una de «Tus mezclas». */
  data class DeMezcla(val mezcla: Mezcla) : Pagina

  /** Un género o un momento de Explorar. */
  data class DeRincon(val rincon: Rincon) : Pagina

  /** Un artista de YouTube Music, lo tengas o no. */
  data class ArtistaDeInternet(val nombre: String) : Pagina
}

/** La ventanita que está abierta encima. */
sealed interface Dialogo {
  /** Con [canciones], se agregan a la lista apenas se crea. */
  data class CrearLista(val canciones: List<Cancion> = emptyList()) : Dialogo

  data class RenombrarLista(val lista: Lista) : Dialogo

  data class EliminarLista(val lista: Lista) : Dialogo

  data class AgregarALista(val canciones: List<Cancion>) : Dialogo

  data class Editar(val cancion: Cancion) : Dialogo

  data class Detalles(val cancion: Cancion) : Dialogo

  /** Buscar entre las tuyas y meterlas en la lista [id], una por una. */
  data class AgregarCanciones(val id: String) : Dialogo

  /** [sinCopia]: no cabe en la papelera, y se pregunta si se borra del todo. */
  data class Eliminar(val cancion: Cancion, val sinCopia: Boolean = false) : Dialogo
}

/** Dónde está la ventana y lo que se puede hacer desde cualquier parte de ella. */
class EstadoDeVentana(val tonada: TonadaPc, private val alcance: CoroutineScope) {
  /** Una página abierta. Al volver a ella se ve como se dejó, y [numero] es para recordar eso. */
  private class Paso(val pagina: Pagina, val numero: Int)

  private var cuantosPasos = 0
  private val historia = mutableStateListOf(Paso(Pagina.Inicio, 0))

  val pagina: Pagina
    get() = historia.last().pagina

  val paso: Int
    get() = historia.last().numero

  val puedeVolver: Boolean
    get() = historia.size > 1

  var dialogo by mutableStateOf<Dialogo?>(null)
  var colaAbierta by mutableStateOf(false)

  /** El reproductor grande, encima de la página. */
  var grande by mutableStateOf(false)
  var busqueda by mutableStateOf("")

  /** En Canciones: por nombre o lo último que llegó. */
  var nuevasPrimero by mutableStateOf(false)

  /** Si hay internet; null mientras se sabe. */
  var hayRed by mutableStateOf<Boolean?>(null)
    private set

  val ajustesEnLinea = tonada.preferencias.ajustesEnLinea.stateIn(alcance, SharingStarted.Eagerly, null)

  /** Sorpréndeme, del Inicio. Vive aquí para que siga buscando si cambian de página. */
  val sorprendeme by lazy { Sorprendeme(tonada.explorar, alcance) }

  /** Lo que se está buscando en internet. Vive aquí para que al volver a Buscar siga ahí. */
  val enLinea = BusquedaEnLinea(tonada.internet.buscador.conEspera(), alcance, tonada.internet::hayRed)
  var tipoDeBusqueda by mutableStateOf(TipoDeBusqueda.CANCIONES)

  /** Las listas de internet que ya se trajeron: volver a una no la pide otra vez. */
  private val traidas = mutableMapOf<Pagina, ListaTraida>()

  val avisos = SnackbarHostState()

  fun ir(p: Pagina) {
    grande = false
    if (p != pagina) historia += Paso(p, ++cuantosPasos)
  }

  fun volver() {
    if (puedeVolver) historia.removeAt(historia.lastIndex)
  }

  fun alTeclear(t: Tecla) {
    when (t) {
      // Con algo encima, Escape cierra eso.
      Tecla.ESCAPE -> if (dialogo == null) grande = false
      Tecla.VOLVER -> if (grande) grande = false else volver()
    }
  }

  /** El sistema no avisa cuando se va o vuelve la red: se le pregunta cada tanto, sin gastar nada. */
  suspend fun mirarLaRed() {
    while (true) {
      hayRed = withContext(Dispatchers.IO) { tonada.internet.hayRed() }
      delay(3_000)
    }
  }

  suspend fun avisar(texto: String, boton: String? = null, alTocarlo: () -> Unit = {}) {
    avisos.currentSnackbarData?.dismiss()
    val r = avisos.showSnackbar(texto, boton, duration = if (boton != null || texto.length > 70) SnackbarDuration.Long else SnackbarDuration.Short)
    if (r == SnackbarResult.ActionPerformed) alTocarlo()
  }

  fun decir(texto: String, boton: String? = null, alTocarlo: () -> Unit = {}) {
    alcance.launch { avisar(texto, boton, alTocarlo) }
  }

  private fun hacer(bloque: suspend () -> String?) {
    alcance.launch { bloque()?.let { avisar(it) } }
  }

  fun alternarFavorita(c: Cancion) = hacer { if (tonada.biblioteca.alternarFavorita(c.id)) "Agregada a Me gusta" else "Quitada de Me gusta" }

  fun ponerDespues(c: List<Cancion>) {
    tonada.reproductor.agregar(c, despues = true)
    hacer { "Sonará después de esta" }
  }

  fun agregarALaCola(c: List<Cancion>) {
    tonada.reproductor.agregar(c, despues = false)
    hacer { "Agregada al final de la cola" }
  }

  fun crearLista(nombre: String, canciones: List<Cancion>) = hacer {
    val limpio = limpiarNombre(nombre) ?: return@hacer null
    val lista = tonada.biblioteca.crearLista(limpio)
    if (canciones.isEmpty()) {
      ir(Pagina.DeLista(lista.id))
      "Creaste «$limpio»"
    } else {
      avisoAgregadas(canciones.size, tonada.biblioteca.agregarALista(lista.id, canciones.map { it.id }), limpio)
    }
  }

  fun agregarALista(lista: Lista, canciones: List<Cancion>) = hacer {
    avisoAgregadas(canciones.size, tonada.biblioteca.agregarALista(lista.id, canciones.map { it.id }), lista.nombre)
  }

  fun quitarDeLista(listaId: String, c: Cancion) = hacer {
    tonada.biblioteca.quitarDeLista(listaId, c.id)
    "Quitada de la lista"
  }

  /** Desde «Agregar canciones»: entra o sale de la lista, sin aviso, que ya se ve ahí mismo. */
  fun alternarEnLista(listaId: String, c: Cancion, esta: Boolean) = hacer {
    if (esta) tonada.biblioteca.quitarDeLista(listaId, c.id) else tonada.biblioteca.agregarALista(listaId, listOf(c.id))
    null
  }

  fun eliminar(c: Cancion, sinCopia: Boolean) = hacer {
    when (tonada.papelera.eliminar(c, delTodo = sinCopia)) {
      ComoSeElimino.LISTA -> if (sinCopia) return@hacer textoEliminada(c.titulo) else decir(textoEliminada(c.titulo), "Deshacer") { recuperar(c.id, c.titulo) }
      ComoSeElimino.SIN_ESPACIO -> dialogo = Dialogo.Eliminar(c, sinCopia = true)
      ComoSeElimino.NO_SE_PUDO -> return@hacer NO_SE_PUDO_ELIMINAR
    }
    null
  }

  fun recuperar(cancionId: String, titulo: String) = hacer { if (tonada.papelera.recuperar(cancionId)) "«$titulo» volvió a tu música" else NO_SE_PUDO_RECUPERAR }

  fun renombrarLista(lista: Lista, nombre: String) = hacer {
    limpiarNombre(nombre)?.let { tonada.biblioteca.renombrarLista(lista.id, it) }
    null
  }

  fun eliminarLista(lista: Lista) = hacer {
    historia.removeAll { it.pagina == Pagina.DeLista(lista.id) }
    if (historia.isEmpty()) historia += Paso(Pagina.Inicio, ++cuantosPasos)
    tonada.biblioteca.eliminarLista(lista.id)
    "Eliminaste la lista «${lista.nombre}»"
  }

  fun editar(c: Cancion, titulo: String, artista: String, album: String) = hacer {
    val t = limpiarNombre(titulo) ?: return@hacer null
    tonada.biblioteca.editarCancion(c.id, t, limpiarNombre(artista) ?: c.artista, limpiarNombre(album))
    "Guardado"
  }

  // ---------- Lo de internet ----------

  /** Suena la de [i] y siguen las demás. Las que tienes, aunque sea en otra versión, suenan de tu música. */
  fun oir(filas: List<FilaDeInternet>, i: Int, origen: String?, spotify: Map<String, CancionDeSpotify> = emptyMap()) {
    val r = tonada.reproductor
    if (spotify.isEmpty()) {
      r.tocarDeInternet(filas.map(::paraSonar), i, origen)
      return
    }
    // Cada una de Spotify hay que buscarla en YouTube Music: se van buscando mientras suena.
    val pasos = filas.drop(i).map { f -> suspend { if (f.tuya ?: f.otra != null) paraSonar(f) else spotify[f.cancion.id]?.let { tonada.spotifyEnYouTube.video(it) }?.let { ParaSonar(it) } } }
    if (filas.getOrNull(i)?.let { it.tuya ?: it.otra } == null) decir("Buscándola en YouTube Music…")
    r.tocarBuscando(pasos, origen, { decir("No encontré ninguna de esas canciones en YouTube Music.") }) { e -> decir(textoNoSeBusco(e.motivo)) }
  }

  /** Una mezcla recién armada, desde la primera. */
  fun oirMezcla(canciones: List<EnInternet>, origen: String, vista: Vista) {
    tonada.reproductor.tocarDeInternet(canciones.map { ParaSonar(it, laTienes(vista.canciones, it)) }, 0, origen)
  }

  /** «Traer mezclas nuevas» en el Inicio. */
  fun renovarInicio(tuyas: Tuyas) = tonada.inicioEnLinea.renovar(tuyas) { motivo -> motivo?.let { decir(textoNoSeRenovo(it)) } }

  private fun paraSonar(f: FilaDeInternet) = ParaSonar(f.cancion, f.tuya ?: f.otra)

  fun ponerDeInternet(f: FilaDeInternet, despues: Boolean) {
    tonada.reproductor.agregarDeInternet(paraSonar(f), despues)
    decir(if (despues) "Sonará después de esta" else "Agregada al final de la cola")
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

  /** Todas a la fila para guardar, una tras otra. */
  fun guardar(filas: List<FilaDeInternet>) {
    tonada.bajadas.guardar(filas.map { EnFila(it.cancion.id, it.cancion.titulo) })
    decir("${plural(filas.size, "canción", "canciones")} a la fila.")
  }

  /**
   * «Las que no tengo»: a la fila en su orden, y van quedando en una lista de Tonada con el mismo
   * nombre. Las que ya tienes también entran, sin bajarlas, cuando les llega el turno.
   */
  fun guardarComoLista(l: ListaTraida, filas: List<FilaDeInternet>, faltan: Int, vista: Vista) = hacer {
    val lista = vista.listas.firstOrNull { it.lista.nombre == l.nombre }?.lista ?: tonada.biblioteca.crearLista(l.nombre)
    tonada.bajadas.guardar(filas.map { EnFila(it.cancion.id, it.cancion.titulo, l.deSpotify[it.cancion.id], lista.id, (it.tuya ?: it.otra)?.id) })
    decir("${plural(faltan, "canción", "canciones")} a la fila. Van quedando en la lista «${lista.nombre}».", "Ver lista") { ir(Pagina.DeLista(lista.id)) }
    null
  }

  /** Oír el video de un enlace pegado: su nombre se sabe al leerlo, que es lo mismo que hace falta para oírlo. */
  suspend fun oirVideo(id: String) {
    try {
      val v = runInterruptible(Dispatchers.IO) { tonada.direcciones.video(id) }
      val (titulo, artista) = nombreDeVideo(v.titulo, v.canal)
      val e = EnInternet(id, titulo, artista, v.duracionMs, imagenDeVideo(id))
      tonada.reproductor.tocarDeInternet(listOf(ParaSonar(e, laTienes(tonada.biblioteca.vista.value?.canciones.orEmpty(), e))), 0, "Un enlace de YouTube")
    } catch (e: NoSePudo) {
      decir(if (e.motivo == Motivo.NO_SE_PUEDE) VIDEO_QUE_NO_SE_PUEDE else textoNoSeBusco(e.motivo))
    }
  }

  fun yaTraida(p: Pagina): ListaTraida? = traidas[p]

  /** Las canciones de una lista de internet. Lanza NoSePudo. */
  suspend fun traer(p: Pagina): ListaTraida =
    traidas[p]
      ?: runInterruptible(Dispatchers.IO) {
          when (p) {
            is Pagina.DeYouTube -> deYouTube(p.lista, tonada.internet.descubrir.listaCompartida(enlaceDeLista(p.lista)))
            is Pagina.DeSpotify -> deSpotify(tonada.internet.deSpotify(p.enlace))
            else -> error("Esa página no es de internet")
          }
        }
        .also { traidas[p] = it }

  fun abrirEnlace(url: String) {
    alcance.launch(Dispatchers.IO) {
      try {
        abrirEnElNavegador(url)
      } catch (_: IOException) {
        avisar("No se pudo abrir el navegador")
      } catch (_: UnsupportedOperationException) {
        avisar("No se pudo abrir el navegador")
      }
    }
  }

  /** Abre el administrador de archivos donde está la canción. */
  fun abrirCarpeta(c: Cancion) {
    alcance.launch(Dispatchers.IO) {
      try {
        Desktop.getDesktop().open(rutaDe(c.rutaRelativa, c.nombreArchivo).parent.toFile())
      } catch (_: IOException) {
        avisar("No se pudo abrir la carpeta")
      } catch (_: UnsupportedOperationException) {
        avisar("Está en ${c.rutaRelativa}")
      }
    }
  }
}

val LocalVentana = staticCompositionLocalOf<EstadoDeVentana> { error("Falta la ventana") }
