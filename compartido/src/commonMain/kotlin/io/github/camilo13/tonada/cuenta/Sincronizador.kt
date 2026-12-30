package io.github.camilo13.tonada.cuenta

import io.github.camilo13.tonada.datos.ArchivoDeCancion
import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.CuentaDao
import io.github.camilo13.tonada.datos.EnCuenta
import io.github.camilo13.tonada.datos.EstadoEnCuenta
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.HashingSource
import okio.IOException
import okio.Path
import okio.Source
import okio.blackholeSink
import okio.buffer
import okio.use

/** Los archivos de música del aparato, para subirlos y para guardar lo que baja. MediaStore en Android; una carpeta en PC. */
interface ArchivosDelAparato {
  /** Si se sube sola: lo que está en la carpeta de Tonada. */
  suspend fun esDeTonada(c: Cancion): Boolean

  /** El archivo de [c] desde el principio, o null si ya no está. */
  fun abrir(c: Cancion): Source?

  /** Sale con una falla si no hay dónde o no caben [bytes] más. */
  suspend fun comprobarQueCaben(bytes: Long)

  /** Pone [bajado] en la carpeta de Tonada con ese nombre (o uno parecido, si ya hay otro) y dice dónde quedó. */
  suspend fun guardar(cancionId: String, nombre: String, bajado: Path): ArchivoDeCancion
}

/** Lo que se eligió en Ajustes para la cuenta en este aparato. */
data class ReglasDeCuenta(
  /** Que la música de la cuenta baje sola aquí. */
  val bajarSola: Boolean = true,
  /** Subir todo lo de este aparato y no solo lo de la carpeta de Tonada. */
  val subirTodo: Boolean = false,
  /** Usar también los datos móviles. */
  val conDatos: Boolean = false,
)

/** Quién escribe cada cuaderno. [id] no cambia mientras Tonada esté instalada. */
@Serializable data class Aparato(val id: String, val nombre: String)

/** Lo que va haciendo, para mostrarlo. */
sealed interface Paso {
  data object Mirando : Paso

  data class Subiendo(val titulo: String, val van: Int, val son: Int, val parte: Float = 0f) : Paso

  data class Bajando(val titulo: String, val van: Int, val son: Int, val parte: Float = 0f) : Paso
}

/** Cómo quedó: [porBajar], las de la cuenta que no están en este aparato; [conProblema], las que no se pudieron y se intentan la próxima. */
@Serializable
data class Balance(val enLaCuenta: Int = 0, val pesan: Long = 0, val porBajar: Int = 0, val conProblema: Int = 0, val aparatos: List<String> = emptyList())

@Serializable private data class Hoja(val formato: Int, val aparato: Aparato, val cuaderno: Cuaderno)

private const val FORMATO = 1

/**
 * Pone de acuerdo este aparato con la cuenta. Se puede cortar en cualquier momento y repetir:
 * mira qué hay en cada lado y hace solo lo que falta, sin llevar la cuenta de por dónde iba.
 *
 * Nunca borra música de un aparato. Lo que se borra aquí sigue en la cuenta y en los demás; lo
 * que se quita de la cuenta sigue en los aparatos que ya la tenían.
 *
 * [carpeta] es para lo que va bajando y las copias de los cuadernos: se puede borrar sin perder nada.
 */
class Sincronizador(
  private val aparato: Aparato,
  private val biblioteca: Biblioteca,
  private val dao: CuentaDao,
  private val archivos: ArchivosDelAparato,
  private val disco: FileSystem,
  private val carpeta: Path,
  private val ahora: () -> Long,
) {
  private val bajando = carpeta / "bajando"
  private val copias = carpeta / "cuadernos"

  suspend fun sincronizar(almacen: Almacen, reglas: ReglasDeCuenta, contar: (Paso) -> Unit): Balance {
    contar(Paso.Mirando)
    var guardados = almacen.listar()
    guardados = devolverLasPedidas(almacen, guardados)
    marcarLasQueQuitaronAfuera(guardados)

    val hojas = leerHojas(almacen, guardados)
    var unido = biblioteca.sinSincronizar { dao.juntar(aparato.id, hojas.map { it.cuaderno }) }
    val cuadernoDeAqui = CuadernoDeAqui(almacen, guardados, hojas.firstOrNull { it.aparato.id == aparato.id })
    cuadernoDeAqui.publicar(unido)

    var conProblema = 0
    val subidas = subir(almacen, guardados, unido, reglas, contar)
    conProblema += subidas.conProblema
    if (subidas.cambioAlgo) {
      guardados = guardados + subidas.nuevos
      unido = biblioteca.sinSincronizar { dao.juntar(aparato.id, hojas.filter { it.aparato.id != aparato.id }.map { it.cuaderno } + unido) }
      cuadernoDeAqui.publicar(unido)
    }

    val vivos = limpiar(almacen, guardados, unido)
    val faltan = faltanAqui(unido, vivos)
    var porBajar = faltan.size
    if (reglas.bajarSola) {
      val nuncaEstuvieron = faltan.filter { it.nuncaEstuvo }
      for ((i, f) in nuncaEstuvieron.withIndex()) {
        val titulo = unido.canciones.getValue(f.id).titulo
        contar(Paso.Bajando(titulo, i + 1, nuncaEstuvieron.size))
        val listo = unaPorUna { bajar(almacen, f) { parte -> contar(Paso.Bajando(titulo, i + 1, nuncaEstuvieron.size, parte)) } }
        if (listo) porBajar-- else conProblema++
      }
      if (porBajar < faltan.size) biblioteca.sincronizar()
    }
    return Balance(
      enLaCuenta = vivos.size,
      pesan = vivos.values.sumOf { it.tamano },
      porBajar = porBajar,
      conProblema = conProblema,
      aparatos = (hojas.map { it.aparato } + aparato).distinctBy { it.id }.map { it.nombre }.sorted(),
    )
  }

  // ---------- Los cuadernos ----------

  private suspend fun leerHojas(almacen: Almacen, guardados: List<Guardado>): List<Hoja> {
    val cuadernos = guardados.filter { it.clase == Clase.CUADERNO && !it.enPapelera }
    disco.createDirectories(copias)
    val sirven = cuadernos.map { copiaDe(it) }.toSet()
    disco.list(copias).filter { it !in sirven }.forEach { disco.delete(it) }
    return cuadernos.mapNotNull { g ->
      val copia = copiaDe(g)
      val texto = if (disco.exists(copia)) disco.read(copia) { readUtf8() } else almacen.leerCuaderno(g).also { t -> disco.write(copia) { writeUtf8(t) } }
      leerHoja(texto)
    }
  }

  /** Lleva la huella: si el cuaderno cambia, es otra copia. */
  private fun copiaDe(g: Guardado): Path = copias / "${g.ref}-${g.huella}".filter { it.isLetterOrDigit() || it in "-_" }

  /** null si está dañado. Uno de una Tonada más nueva no se puede saltar: se perdería lo que dice. */
  private fun leerHoja(texto: String): Hoja? {
    val hoja =
      try {
        JSON.decodeFromString<Hoja>(texto)
      } catch (_: IllegalArgumentException) {
        return null
      }
    if (hoja.formato > FORMATO) throw FallaDeCuenta(Motivo.OTRO, "Otro aparato tiene una Tonada más nueva: actualiza esta.")
    return hoja
  }

  private inner class CuadernoDeAqui(private val almacen: Almacen, guardados: List<Guardado>, private var dice: Hoja?) {
    private val mios = guardados.filter { it.clase == Clase.CUADERNO && it.id == aparato.id && !it.enPapelera }.sortedBy { it.ref }
    private var mio = mios.firstOrNull()

    /** Lo escribe, si dice algo que no decía. */
    suspend fun publicar(unido: Cuaderno) {
      val hoja = Hoja(FORMATO, aparato, unido)
      if (hoja != dice) {
        val texto = JSON.encodeToString(hoja)
        val escrito = almacen.escribirCuaderno(aparato, mio, texto)
        disco.write(copiaDe(escrito)) { writeUtf8(texto) }
        mio = escrito
        dice = hoja
      }
      // Dos, si se cortó justo al crear el primero.
      for (sobra in mios.drop(1)) almacen.quitar(sobra)
    }
  }

  // ---------- Lo que se pidió o se hizo afuera ----------

  /** Las que se pidió volver a subir y todavía están en la papelera del almacén: salen de ahí, sin subirlas otra vez. */
  private suspend fun devolverLasPedidas(almacen: Almacen, guardados: List<Guardado>): List<Guardado> {
    val pedidas = dao.enCuenta().filter { it.estado == EstadoEnCuenta.POR_SUBIR && it.huella.isNotEmpty() }
    if (pedidas.isEmpty()) return guardados
    val devueltos = HashMap<String, Guardado>()
    for (e in pedidas) {
      val g = guardados.firstOrNull { it.clase == Clase.CANCION && it.huella == e.huella } ?: continue
      if (g.enPapelera) {
        almacen.recuperar(g)
        devueltos[g.ref] = g.copy(enPapelera = false)
      }
      dao.ponerEnCuenta(listOf(e.copy(estado = EstadoEnCuenta.EN_LA_CUENTA, cambio = ahora())))
    }
    return guardados.map { devueltos[it.ref] ?: it }
  }

  /** Si la persona la botó desde la página del almacén, también se quitó de la cuenta. */
  private suspend fun marcarLasQueQuitaronAfuera(guardados: List<Guardado>) {
    val canciones = guardados.filter { it.clase == Clase.CANCION }
    val vivas = canciones.filter { !it.enPapelera }.map { it.huella }.toSet()
    val botadas = canciones.filter { it.enPapelera }.map { it.huella }.toSet() - vivas
    val marcas = dao.enCuenta().filter { it.estado == EstadoEnCuenta.EN_LA_CUENTA && it.huella in botadas }
    if (marcas.isNotEmpty()) dao.ponerEnCuenta(marcas.map { it.copy(estado = EstadoEnCuenta.QUITADA, cambio = ahora()) })
  }

  /** Bota las quitadas y las copias de más. Devuelve el archivo de cada canción que sigue en la cuenta. */
  private suspend fun limpiar(almacen: Almacen, guardados: List<Guardado>, unido: Cuaderno): Map<String, Guardado> {
    val porHuella = unido.canciones.entries.associate { it.value.huella to it.key }
    val vivos = HashMap<String, Guardado>()
    for (g in guardados.filter { it.clase == Clase.CANCION && !it.enPapelera }.distinctBy { it.ref }.sortedBy { it.ref }) {
      // Una que ningún cuaderno nombra: otro aparato la está subiendo y todavía no lo ha escrito.
      val id = porHuella[g.huella] ?: continue
      if (unido.canciones.getValue(id).quitada || id in vivos) almacen.quitar(g) else vivos[id] = g
    }
    return vivos
  }

  // ---------- Subir ----------

  private class Subidas(val nuevos: List<Guardado>, val cambioAlgo: Boolean, val conProblema: Int)

  private suspend fun subir(almacen: Almacen, guardados: List<Guardado>, unido: Cuaderno, reglas: ReglasDeCuenta, contar: (Paso) -> Unit): Subidas {
    val enCuenta = dao.enCuenta().associateBy { it.cancionId }
    val vivos = guardados.filter { it.clase == Clase.CANCION && !it.enPapelera }.associateBy { it.huella }.toMutableMap()
    val canciones = biblioteca.cancionesAhora().filter { it.disponible }.sortedByDescending { it.agregada }
    val aqui = canciones.map { it.id }.toSet()
    val deHuella = unido.canciones.entries.associate { it.value.huella to it.key }.toMutableMap()
    val porSubir =
      canciones.filter { c ->
        val e = enCuenta[c.id]
        when (e?.estado) {
          null -> reglas.subirTodo || archivos.esDeTonada(c)
          EstadoEnCuenta.POR_SUBIR -> true
          // Su archivo ya no está en el almacén y no lo botó nadie: se vuelve a subir.
          EstadoEnCuenta.EN_LA_CUENTA -> e.huella !in vivos
          EstadoEnCuenta.QUITADA,
          EstadoEnCuenta.REPETIDA -> false
        }
      }
    val nuevos = mutableListOf<Guardado>()
    var cambioAlgo = false
    var conProblema = 0
    for ((i, c) in porSubir.withIndex()) {
      val listo = unaPorUna {
        val pedida = enCuenta[c.id]?.estado == EstadoEnCuenta.POR_SUBIR
        val (huella, tamano) = huellaDe(c) ?: return@unaPorUna
        val conocida = deHuella[huella]
        val estado =
          when {
            // La misma, dos veces en este aparato.
            conocida != null && conocida != c.id && conocida in aqui -> EnCuenta(c.id, huella, EstadoEnCuenta.REPETIDA, 0)
            // Se quitó de la cuenta desde otro aparato, y aquí nadie ha pedido que vuelva.
            conocida != null && !pedida && unido.canciones[conocida]?.quitada == true ->
              EnCuenta(c.id, huella, EstadoEnCuenta.QUITADA, unido.canciones.getValue(conocida).cambio)
            else -> {
              if (huella !in vivos) {
                contar(Paso.Subiendo(c.titulo, i + 1, porSubir.size))
                val g =
                  almacen.subir(PorSubir(c.id, c.nombreArchivo, huella, tamano) { archivos.abrir(c) ?: throw IOException("Ya no está") }) { van ->
                    contar(Paso.Subiendo(c.titulo, i + 1, porSubir.size, if (tamano > 0) van.toFloat() / tamano else 0f))
                  }
                nuevos += g
                vivos[huella] = g
              }
              EnCuenta(c.id, huella, EstadoEnCuenta.EN_LA_CUENTA, ahora())
            }
          }
        if (estado.estado != EstadoEnCuenta.REPETIDA) {
          if (conocida == null) deHuella[huella] = c.id
          cambioAlgo = true
        }
        dao.ponerEnCuenta(listOf(estado))
      }
      if (!listo) conProblema++
    }
    return Subidas(nuevos, cambioAlgo, conProblema)
  }

  /** SHA-256 y tamaño de lo que hay ahora en el archivo. */
  private fun huellaDe(c: Cancion): Pair<String, Long>? {
    val fuente = HashingSource.sha256(archivos.abrir(c) ?: return null)
    val tamano = fuente.buffer().use { it.readAll(blackholeSink()) }
    return fuente.hash.hex() to tamano
  }

  // ---------- Bajar ----------

  private class Falta(val id: String, val guardado: Guardado, val nuncaEstuvo: Boolean)

  private suspend fun faltanAqui(unido: Cuaderno, vivos: Map<String, Guardado>): List<Falta> {
    val aqui = dao.archivos().associateBy { it.cancionId }
    return vivos
      .filter { aqui[it.key]?.disponible != true }
      .map { Falta(it.key, it.value, nuncaEstuvo = it.key !in aqui) }
      .sortedByDescending { unido.canciones.getValue(it.id).agregada }
  }

  private suspend fun bajar(almacen: Almacen, f: Falta, avance: (Float) -> Unit) {
    val g = f.guardado
    disco.createDirectories(bajando)
    val aMedias = bajando / g.huella
    val lleva = disco.metadataOrNull(aMedias)?.size ?: 0
    if (lleva > g.tamano) disco.delete(aMedias)
    val desde = if (lleva > g.tamano) 0 else lleva
    // Dos veces: la copia a medias y la que queda en la carpeta de música.
    archivos.comprobarQueCaben(2 * g.tamano - desde)
    if (desde < g.tamano) {
      disco.appendingSink(aMedias).buffer().use { a -> almacen.bajar(g, desde, a) { van -> avance(if (g.tamano > 0) van.toFloat() / g.tamano else 0f) } }
    }
    val huella = HashingSource.sha256(disco.source(aMedias)).let { h -> h.buffer().use { it.readAll(blackholeSink()) }.let { _ -> h.hash.hex() } }
    if (huella != g.huella) {
      disco.delete(aMedias)
      throw IOException("Llegó dañada: se vuelve a bajar")
    }
    // Sin leer la carpeta mientras tanto: si no, el archivo nuevo entraría como otra canción.
    biblioteca.sinSincronizar { dao.ponerArchivo(archivos.guardar(f.id, nombreSeguro(g.nombre), aMedias)) }
    disco.delete(aMedias)
  }

  /** Una canción con un archivo raro no detiene a las demás; quedarse sin internet, sin permiso o sin espacio, sí. */
  private suspend fun unaPorUna(hacer: suspend () -> Unit): Boolean =
    try {
      hacer()
      true
    } catch (e: CancellationException) {
      throw e
    } catch (e: FallaDeCuenta) {
      if (e.motivo != Motivo.OTRO) throw e
      false
    } catch (_: IOException) {
      false
    }

  private companion object {
    val JSON = Json {
      ignoreUnknownKeys = true
      encodeDefaults = false
    }
  }
}

/** El nombre viene de afuera: sin nada que lo saque de la carpeta ni que Windows no acepte. */
internal fun nombreSeguro(nombre: String): String {
  val limpio = nombre.map { if (it < ' ' || it in "\\/:*?\"<>|") '_' else it }.joinToString("").trim().trimStart('.').trimEnd('.', ' ')
  // Cabe en cualquier sistema (255 bytes) con lugar para un « (1)».
  val extension = limpio.substringAfterLast('.', "").takeIf { it.length in 1..5 }.orEmpty()
  val base = (if (extension.isEmpty()) limpio else limpio.dropLast(extension.length + 1)).ifBlank { "Canción" }
  var corto = base
  while (corto.encodeToByteArray().size > 200) corto = corto.dropLast(1)
  return if (extension.isEmpty()) corto else "$corto.$extension"
}
