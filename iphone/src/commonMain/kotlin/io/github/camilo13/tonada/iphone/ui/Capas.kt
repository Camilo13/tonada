package io.github.camilo13.tonada.iphone.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.camilo13.tonada.cuenta.EnElMenu
import io.github.camilo13.tonada.cuenta.enElMenu
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.EstadoEnCuenta
import io.github.camilo13.tonada.datos.ListaArmada
import io.github.camilo13.tonada.datos.Vista
import io.github.camilo13.tonada.datos.buscar
import io.github.camilo13.tonada.datos.copiasDe
import io.github.camilo13.tonada.reglas.DIAS_EN_PAPELERA
import io.github.camilo13.tonada.reglas.ahoraMs
import io.github.camilo13.tonada.reglas.detalleEliminar
import io.github.camilo13.tonada.reglas.dondeEsta
import io.github.camilo13.tonada.reglas.enlaceDeVideo
import io.github.camilo13.tonada.reglas.fechaCorta
import io.github.camilo13.tonada.reglas.fechaYHora
import io.github.camilo13.tonada.reglas.formatoTamano
import io.github.camilo13.tonada.reglas.formatoTiempo
import io.github.camilo13.tonada.reglas.idDeVideo
import io.github.camilo13.tonada.reglas.nombreDeFormato
import io.github.camilo13.tonada.reglas.plural
import io.github.camilo13.tonada.reglas.textoEliminar
import io.github.camilo13.tonada.reglas.textoEscuchas
import io.github.camilo13.tonada.reglas.textoQueda
import io.github.camilo13.tonada.ui.AvisoDeDatos
import io.github.camilo13.tonada.ui.Campo
import io.github.camilo13.tonada.ui.CampoDeBusqueda
import io.github.camilo13.tonada.ui.Confirmar
import io.github.camilo13.tonada.ui.CuadroTonal
import io.github.camilo13.tonada.ui.FilaHoja
import io.github.camilo13.tonada.ui.Formulario
import io.github.camilo13.tonada.ui.Iconos
import io.github.camilo13.tonada.ui.OpcionMenu
import io.github.camilo13.tonada.ui.TituloHoja
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/** Lo que esté abierto encima de la pantalla. */
@Composable
fun Capas(vista: Vista) {
  val acciones = LocalAcciones.current
  val cerrar = { acciones.capa = null }
  when (val c = acciones.capa) {
    null -> {}
    is Capa.Menu -> MenuCancion(vista.cancion(c.cancion.id) ?: c.cancion, c.enLista, c, cerrar)
    is Capa.NuevaLista ->
      Formulario("Nueva lista", listOf(Campo("Nombre de la lista", ayuda = "Por ejemplo: Para el trabajo")), boton = "Crear", cerrar = cerrar) { (nombre) ->
        acciones.crearLista(nombre, c.ids, c.abrir)
      }
    is Capa.RenombrarLista ->
      Formulario("Cambiar el nombre", listOf(Campo("Nombre de la lista", c.lista.nombre)), cerrar = cerrar) { (nombre) -> acciones.renombrarLista(c.lista, nombre) }
    is Capa.EliminarLista ->
      Confirmar("¿Eliminar «${c.lista.nombre}»?", "Solo se borra la lista. Las canciones siguen en el iPhone.", "Eliminar", peligro = true, cerrar = cerrar) {
        acciones.eliminarLista(c.lista)
      }
    is Capa.EditarCancion ->
      Formulario(
        "Cambiar nombre o artista",
        listOf(Campo("Nombre de la canción", c.cancion.titulo), Campo("Artista", c.cancion.artista), Campo("Álbum (opcional)", c.cancion.album.orEmpty(), requerido = false)),
        cerrar = cerrar,
      ) { (titulo, artista, album) ->
        acciones.editarCancion(c.cancion, titulo, artista, album.ifEmpty { null })
      }
    is Capa.ElegirLista -> HojaElegirLista(vista.listas, c.ids, cerrar)
    is Capa.AgregarCanciones -> {
      val l = vista.listas.firstOrNull { it.lista.id == c.listaId }
      if (l == null) LaunchedEffect(Unit) { cerrar() } else HojaAgregarCanciones(vista, l, cerrar)
    }
    is Capa.Detalles -> HojaDeDetalles(vista.cancion(c.cancion.id) ?: c.cancion, vista, cerrar)
    is Capa.Eliminar -> {
      val enLaCuenta by acciones.tonada.cuenta.canciones.collectAsState()
      val sigueEnLaCuenta = enLaCuenta[c.cancion.id] == EstadoEnCuenta.EN_LA_CUENTA
      Confirmar(textoEliminar(c.cancion.titulo), detalleEliminar(c.cancion.rutaRelativa, sigueEnLaCuenta, "del iPhone"), "Eliminar", peligro = true, cerrar = cerrar) {
        acciones.eliminar(c.cancion)
      }
    }
    Capa.Eliminadas -> HojaEliminadas(cerrar)
    is Capa.AntesDeOir -> AvisoDeDatos("en el iPhone", { acciones.conDatos(c) }, acciones::soloConWifi, cerrar)
  }
}

/** Una hoja que se abre entera desde abajo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Hoja(cerrar: () -> Unit, contenido: @Composable ColumnScope.() -> Unit) {
  ModalBottomSheet(
    onDismissRequest = cerrar,
    sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)),
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    content = contenido,
  )
}

@Composable
private fun EncabezadoDeCancion(c: Cancion) {
  Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Portada(c, Modifier.size(52.dp))
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
      Text(c.titulo, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
      Text(c.artista, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
  Spacer(Modifier.height(8.dp))
}

/** Lo que se puede hacer con una canción. */
@Composable
private fun MenuCancion(c: Cancion, enLista: String?, esta: Capa, cerrar: () -> Unit) {
  val acciones = LocalAcciones.current
  // Si lo que se tocó abrió otra cosa encima, esa se queda.
  fun hacer(accion: () -> Unit) = {
    accion()
    if (acciones.capa === esta) cerrar()
  }
  Hoja(cerrar) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
      EncabezadoDeCancion(c)
      OpcionMenu(Iconos.despues, "Que suene después de la actual", hacer { acciones.sonarDespues(listOf(c)) })
      OpcionMenu(Iconos.cola, "Añadir a la cola", hacer { acciones.aLaCola(listOf(c)) })
      OpcionMenu(Iconos.listaMas, "Agregar a una lista", hacer { acciones.capa = Capa.ElegirLista(listOf(c.id)) })
      OpcionMenu(if (c.favorita) Iconos.corazonLleno else Iconos.corazon, if (c.favorita) "Quitar de Me gusta" else "Me gusta", hacer { acciones.alternarFavorita(c) }, activo = c.favorita)
      if (enLista != null) OpcionMenu(Iconos.quitar, "Quitar de esta lista", hacer { acciones.quitarDeLista(enLista, c) })
      OpcionMenu(Iconos.persona, "Ver artista", hacer { acciones.ir(Ruta.Artista(c.artista.trim())) })
      c.album?.let { a -> OpcionMenu(Iconos.disco, "Ver álbum", hacer { acciones.ir(Ruta.Album(a.trim())) }) }
      OpcionMenu(Iconos.editar, "Cambiar nombre o artista", hacer { acciones.capa = Capa.EditarCancion(c) })
      val cuenta = acciones.tonada.cuenta
      val estado by cuenta.estado.collectAsState()
      val enLaCuenta by cuenta.canciones.collectAsState()
      when (estado.enElMenu(enLaCuenta[c.id])) {
        EnElMenu.SUBIR -> OpcionMenu(Iconos.subirANube, EnElMenu.SUBIR.texto, hacer { cuenta.hacer { subir(c.id) } })
        EnElMenu.QUITAR -> OpcionMenu(Iconos.quitarDeNube, EnElMenu.QUITAR.texto, hacer { cuenta.hacer { quitar(c.id) } })
        null -> {}
      }
      OpcionMenu(Iconos.info, "Detalles", hacer { acciones.capa = Capa.Detalles(c) })
      OpcionMenu(Iconos.basura, "Eliminar", hacer { acciones.capa = Capa.Eliminar(c) }, peligro = true)
      Spacer(Modifier.height(16.dp))
    }
  }
}

/** «Agregar a una lista»: una nueva o una de las que ya hay. */
@Composable
private fun HojaElegirLista(listas: List<ListaArmada>, ids: List<String>, cerrar: () -> Unit) {
  val acciones = LocalAcciones.current
  Hoja(cerrar) {
    TituloHoja("Agregar a una lista")
    LazyColumn {
      item(key = "nueva") { FilaHoja("Nueva lista", null, { acciones.capa = Capa.NuevaLista(ids) }) { CuadroTonal(Iconos.agregar, it) } }
      items(listas, key = { it.lista.id }) { l ->
        val meter = {
          cerrar()
          acciones.agregarALista(l.lista, ids)
        }
        FilaHoja(l.lista.nombre, plural(l.canciones.size, "canción", "canciones"), meter) { ArteDeLista(l.canciones, it) }
      }
      item(key = "pie") { Spacer(Modifier.height(16.dp)) }
    }
  }
}

/** «Agregar canciones» de una lista: buscar en toda la música y meter o sacar cada una, sin salir de la hoja. */
@Composable
private fun HojaAgregarCanciones(vista: Vista, l: ListaArmada, cerrar: () -> Unit) {
  val acciones = LocalAcciones.current
  var texto by rememberSaveable { mutableStateOf("") }
  val canciones =
    remember(texto, vista) {
      val q = texto.trim()
      (if (q.isEmpty()) vista.porTitulo else buscar(q, vista.canciones, emptyList(), emptyList(), emptyList()).canciones).take(300)
    }
  val estan = remember(l) { l.canciones.mapTo(HashSet()) { it.id } }
  Hoja(cerrar) {
    Column(Modifier.fillMaxHeight(0.9f)) {
      TituloHoja("Agregar a «${l.lista.nombre}»")
      CampoDeBusqueda(texto, { texto = it }, "Buscar en tu música")
      Spacer(Modifier.height(8.dp))
      LazyColumn(Modifier.weight(1f)) {
        if (canciones.isEmpty()) {
          item(key = "nada") {
            Text(
              if (texto.isNotBlank()) "No hay canciones con ese nombre." else "Todavía no hay canciones en el iPhone.",
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(20.dp),
            )
          }
        }
        items(canciones, key = { it.id }) { c -> FilaParaAgregar(c, c.id in estan) { acciones.alternarEnLista(l.lista.id, c.id, c.id in estan) } }
      }
    }
  }
}

@Composable
private fun FilaParaAgregar(c: Cancion, esta: Boolean, alternar: () -> Unit) {
  Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Portada(c, Modifier.size(48.dp))
    Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) {
      Text(c.titulo, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(c.artista, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    IconButton(onClick = alternar) {
      Icon(
        if (esta) Iconos.checkCirculo else Iconos.agregar,
        if (esta) "Quitar ${c.titulo} de la lista" else "Agregar ${c.titulo} a la lista",
        tint = if (esta) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

// ---------- Detalles ----------

/** Cuándo llegó, en qué formato, cuántas veces sonó y las otras copias del mismo audio. */
@Composable
private fun HojaDeDetalles(c: Cancion, vista: Vista, cerrar: () -> Unit) {
  val acciones = LocalAcciones.current
  val navegador = LocalUriHandler.current
  // Lo que hay que leer del archivo llega un instante después.
  var video by remember(c.id) { mutableStateOf<String?>(null) }
  LaunchedEffect(c.id) {
    val carpeta = acciones.tonada.carpeta
    // Solo se abre un enlace de YouTube, y armado de nuevo con su id.
    video = withContext(Dispatchers.IO) { idDeVideo(carpeta.etiquetas(carpeta.rutaDe(c))?.enlace)?.let(::enlaceDeVideo) }
  }
  val copias = remember(c.id, vista) { copiasDe(vista.canciones, c) }
  Hoja(cerrar) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
      EncabezadoDeCancion(c)
      DatoDeCancion("Agregada", fechaYHora(c.agregada))
      DatoDeCancion("Escuchada", textoEscuchas(c.reproducciones, c.ultimaVez))
      DatoDeCancion("Duración", formatoTiempo(c.duracionMs))
      val kbps = if (c.duracionMs > 0) "${c.tamano * 8 / c.duracionMs} kbps" else null
      DatoDeCancion("Formato", listOfNotNull(nombreDeFormato(c.nombreArchivo), kbps).joinToString(" · "))
      DatoDeCancion("Tamaño", formatoTamano(c.tamano))
      c.album?.let { DatoDeCancion("Álbum", it) }
      DatoDeCancion("Carpeta", "Archivos → En mi iPhone → ${c.carpeta.replace("/", " → ")}")
      DatoDeCancion("Archivo", c.nombreArchivo)
      video?.let { enlace ->
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
          DatoDeCancion("De dónde vino", "La bajó Tonada de un video de YouTube", Modifier.weight(1f))
          TextButton(onClick = { runCatching { navegador.openUri(enlace) } }) { Text("Ver el video") }
        }
      }
      if (copias.isNotEmpty()) {
        Text(
          if (copias.size == 1) "También la tienes" else "También la tienes ${copias.size} veces más",
          fontWeight = FontWeight.Bold,
          fontSize = 16.sp,
          modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 4.dp),
        )
        copias.forEach { o ->
          Column(Modifier.fillMaxWidth().clickable { acciones.capa = Capa.Detalles(o) }.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("${dondeEsta(o.carpeta).replaceFirstChar { it.uppercase() }} · ${nombreDeFormato(o.nombreArchivo)}", fontWeight = FontWeight.SemiBold)
            Text("Desde el ${fechaCorta(o.agregada)} · ${formatoTamano(o.tamano)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }
  }
}

@Composable
private fun DatoDeCancion(etiqueta: String, valor: String, modifier: Modifier = Modifier) {
  Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
    Text(etiqueta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(valor)
  }
}

// ---------- Eliminadas ----------

/** Biblioteca → Listas → Eliminadas: lo de la papelera, cuánto le queda y «Recuperar». */
@Composable
private fun HojaEliminadas(cerrar: () -> Unit) {
  val acciones = LocalAcciones.current
  val eliminadas by acciones.tonada.papelera.eliminadas.collectAsState()
  val ahora = remember { ahoraMs() }
  Hoja(cerrar) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
      TituloHoja("Eliminadas")
      Text(
        "Se borran del todo a los $DIAS_EN_PAPELERA días. La que recuperes vuelve a tu música, con su ♥\uFE0E y en sus listas.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
      )
      if (eliminadas.isEmpty()) Text("No hay ninguna.", Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
      eliminadas.forEach { e ->
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text(e.titulo, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
              "${e.artista} · ${textoQueda(e.eliminadaEn, ahora)}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
          TextButton(onClick = { acciones.recuperar(e.cancionId) }) { Text("Recuperar") }
        }
      }
    }
  }
}
