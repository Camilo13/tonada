package io.github.camilo13.tonada.datos

import io.github.camilo13.tonada.reglas.compararEspanol
import io.github.camilo13.tonada.reglas.normalizar

/**
 * Las consultas de la biblioteca de la web (js/biblioteca.js), en Kotlin puro: agrupar por
 * artista, álbum y carpeta, buscar y ordenar. Sin Android, para poder probarlas.
 */

/** Un artista o un álbum con sus canciones. La primera sirve de muestra para la carátula. */
data class Grupo(val nombre: String, val canciones: List<Cancion>, val artista: String = "") {
  val muestra: Cancion
    get() = canciones.first()
}

data class Carpeta(val ruta: String, val nombre: String, val padre: String, val canciones: List<Cancion>)

data class ListaArmada(val lista: Lista, val canciones: List<Cancion>)

data class Resultados(
  val canciones: List<Cancion> = emptyList(),
  val artistas: List<Grupo> = emptyList(),
  val albumes: List<Grupo> = emptyList(),
  val listas: List<ListaArmada> = emptyList(),
) {
  val vacio: Boolean
    get() = canciones.isEmpty() && artistas.isEmpty() && albumes.isEmpty() && listas.isEmpty()
}

const val VARIOS_ARTISTAS = "Varios artistas"

private val porTituloComparador = Comparator<Cancion> { a, b -> compararEspanol(a.titulo, b.titulo) }

/** Como en un álbum: por número de pista, y las que no tienen número al final, por título. */
val ordenAlbum: Comparator<Cancion> = compareBy<Cancion> { it.pista ?: 999 }.then(porTituloComparador)

fun porTitulo(canciones: List<Cancion>): List<Cancion> = canciones.sortedWith(porTituloComparador)

fun recienAgregadas(canciones: List<Cancion>): List<Cancion> = canciones.sortedByDescending { it.agregada }

private fun agrupar(canciones: List<Cancion>, clave: (Cancion) -> String?): Map<String, List<Cancion>> =
  canciones.mapNotNull { c -> clave(c)?.trim()?.takeIf { it.isNotEmpty() }?.let { it to c } }.groupBy({ it.first }, { it.second })

fun artistas(canciones: List<Cancion>): List<Grupo> =
  agrupar(canciones) { it.artista }
    .map { (nombre, cs) -> Grupo(nombre, cs) }
    .sortedWith { a, b -> compararEspanol(a.nombre, b.nombre) }

fun albumes(canciones: List<Cancion>): List<Grupo> =
  agrupar(canciones) { it.album }
    .map { (nombre, cs) ->
      val quienes = cs.map { it.artista }.toSet()
      Grupo(nombre, cs.sortedWith(ordenAlbum), artista = quienes.singleOrNull() ?: VARIOS_ARTISTAS)
    }
    .sortedWith { a, b -> compararEspanol(a.nombre, b.nombre) }

/** Las carpetas del celular de donde vienen las canciones, con las de cada una como en el administrador de archivos. */
fun carpetas(canciones: List<Cancion>): List<Carpeta> =
  agrupar(canciones) { it.carpeta }
    .map { (ruta, cs) ->
      val partes = ruta.split('/')
      Carpeta(
        ruta = ruta,
        nombre = partes.last(),
        padre = partes.dropLast(1).joinToString(" / "),
        canciones = cs.sortedWith { a, b -> compararEspanol(a.nombreArchivo, b.nombreArchivo) },
      )
    }
    .sortedWith { a, b -> compararEspanol(a.nombre, b.nombre).takeIf { it != 0 } ?: compararEspanol(a.ruta, b.ruta) }

/** Las de un artista, álbum por álbum (las sueltas al final). */
fun deArtista(canciones: List<Cancion>, nombre: String): List<Cancion> =
  canciones
    .filter { it.artista.trim() == nombre }
    .sortedWith(
      compareBy<Cancion> { it.album == null }
        .then { a, b -> if (a.album != null && b.album != null) compararEspanol(a.album, b.album) else 0 }
        .then(ordenAlbum)
    )

fun favoritas(canciones: List<Cancion>): List<Cancion> =
  canciones.filter { it.favorita }.sortedByDescending { it.favoritaEn }

fun recientes(canciones: List<Cancion>, n: Int = 50): List<Cancion> =
  canciones.filter { it.ultimaVez > 0 }.sortedByDescending { it.ultimaVez }.take(n)

fun masEscuchadas(canciones: List<Cancion>, n: Int = 50): List<Cancion> =
  canciones
    .filter { it.reproducciones > 0 }
    .sortedWith(compareByDescending<Cancion> { it.reproducciones }.thenByDescending { it.ultimaVez })
    .take(n)

/** Cada palabra tiene que aparecer, sin importar tildes, mayúsculas ni el orden. */
fun buscar(
  texto: String,
  canciones: List<Cancion>,
  artistas: List<Grupo>,
  albumes: List<Grupo>,
  listas: List<ListaArmada>,
): Resultados {
  val palabras = normalizar(texto).split(Regex("\\s+")).filter { it.isNotEmpty() }
  if (palabras.isEmpty()) return Resultados()
  fun coincide(vararg campos: String?): Boolean {
    val todo = normalizar(campos.filterNotNull().joinToString(" "))
    return palabras.all { it in todo }
  }
  return Resultados(
    canciones = porTitulo(canciones.filter { coincide(it.titulo, it.artista, it.album) }),
    artistas = artistas.filter { coincide(it.nombre) },
    albumes = albumes.filter { coincide(it.nombre, it.artista) },
    listas = listas.filter { coincide(it.lista.nombre) },
  )
}

/**
 * Los puestos nuevos al agregar canciones a una lista, como en la web: las que ya estaban no
 * se repiten y las nuevas van al final, en el orden en que llegaron.
 */
fun nuevosPuestos(listaId: String, yaEstan: Collection<String>, ids: List<String>, desde: Int): List<ListaCancion> {
  val vistas = HashSet(yaEstan)
  return ids.filter { vistas.add(it) }.mapIndexed { i, id -> ListaCancion(listaId, desde + i, id) }
}

/** Lo que hay que escribir en la base para que quede igual a MediaStore. */
data class Fusion(
  /** Primero: soltar los números de MediaStore que cambian (en la base cada número es de una sola fila). */
  val antes: List<Cancion>,
  /** Después: las nuevas, las que cambiaron y las que ya no se encuentran. */
  val despues: List<Cancion>,
) {
  val vacia: Boolean
    get() = antes.isEmpty() && despues.isEmpty()
}

/**
 * Junta lo que ya sabe Tonada con lo que hay hoy en MediaStore. Una canción se reconoce por su
 * número de MediaStore (si sigue siendo el mismo archivo: mismo nombre o mismo tamaño) o, si
 * Android se lo cambió, por su carpeta, nombre y tamaño: así no se pierden ♥ ni conteos. Las
 * que ya no aparecen quedan como no encontradas, sin borrarse.
 */
fun fusionar(actuales: List<Cancion>, archivos: List<Archivo>, nuevoId: () -> String): Fusion {
  val porNumero = actuales.filter { it.mediaStoreId != null }.associateBy { it.mediaStoreId!! }
  val porArchivo = actuales.associateBy { Triple(it.rutaRelativa, it.nombreArchivo, it.tamano) }
  val usadas = HashSet<String>()
  val despues = mutableListOf<Cancion>()
  for (a in archivos) {
    val previa =
      porNumero[a.mediaStoreId]?.takeIf { it.id !in usadas && (it.nombreArchivo == a.nombreArchivo || it.tamano == a.tamano) }
        ?: porArchivo[Triple(a.rutaRelativa, a.nombreArchivo, a.tamano)]?.takeIf { it.id !in usadas }
    val c =
      if (previa == null) {
        Cancion(
          id = nuevoId(),
          mediaStoreId = a.mediaStoreId,
          rutaRelativa = a.rutaRelativa,
          nombreArchivo = a.nombreArchivo,
          tamano = a.tamano,
          titulo = a.titulo,
          artista = a.artista,
          album = a.album,
          albumId = a.albumId,
          pista = a.pista,
          duracionMs = a.duracionMs,
          agregada = a.agregada,
        )
      } else {
        previa.copy(
          mediaStoreId = a.mediaStoreId,
          rutaRelativa = a.rutaRelativa,
          nombreArchivo = a.nombreArchivo,
          tamano = a.tamano,
          titulo = if (previa.editada) previa.titulo else a.titulo,
          artista = if (previa.editada) previa.artista else a.artista,
          album = if (previa.editada) previa.album else a.album,
          albumId = a.albumId,
          pista = a.pista,
          duracionMs = a.duracionMs,
          disponible = true,
        )
      }
    usadas += c.id
    if (c != previa) despues += c
  }
  for (c in actuales) {
    if (c.id !in usadas && c.origen == Cancion.ORIGEN_CELULAR && (c.disponible || c.mediaStoreId != null)) {
      despues += c.copy(disponible = false, mediaStoreId = null)
    }
  }
  val previas = actuales.associateBy { it.id }
  val antes =
    despues.mapNotNull { c ->
      previas[c.id]?.takeIf { it.mediaStoreId != null && it.mediaStoreId != c.mediaStoreId }?.copy(mediaStoreId = null)
    }
  return Fusion(antes, despues)
}

/** La carpeta donde Tonada guarda lo que le comparten: Música/Tonada. */
const val CARPETA_TONADA = "Music/Tonada"

private val GUION_DE_TITULO = Regex("\\s+[-–—]\\s+")
private val ENTRE_SIGNOS = Regex("[(\\[][^)\\]]*[)\\]]")
private val NO_LETRAS = Regex("[^\\p{L}\\p{N}]+")

/** Cuánto pueden diferir en duración dos copias del mismo audio (Snaptube y YouTube difieren en milésimas). */
const val MARGEN_DE_DURACION = 2_500L

/** El título para comparar: sin tildes, mayúsculas, lo que va entre paréntesis ni signos. */
private fun claveDeTitulo(t: String): String = NO_LETRAS.replace(normalizar(ENTRE_SIGNOS.replace(t, " ")), " ").trim()

/** El título entero y cada lado de sus guiones: «Por Que Me Haces Llorar - Grupo X» trae los tres. */
private fun clavesDe(t: String): Set<String> =
  (listOf(t) + t.split(GUION_DE_TITULO)).map(::claveDeTitulo).filter { it.isNotEmpty() }.toSet()

/**
 * Antes de bajar de YouTube: la canción que ya hay en el celular con el mismo audio. Dura lo
 * mismo (con [MARGEN_DE_DURACION]) y se llama igual, aunque venga de Snaptube con el artista
 * pegado al título o con «(Audio Oficial)». Si hay varias, la de duración más parecida.
 */
fun parecida(canciones: List<Cancion>, titulo: String, duracionMs: Long): Cancion? = parecidas(canciones, titulo, duracionMs).firstOrNull()

/**
 * Si dos nombres son de la misma canción (sin mirar la duración): el nombre entero de uno es el
 * otro o uno de sus lados del guion. «Aventura - La Boda» es «La Boda», pero «Me Voy - Live» no es
 * «José - Live» aunque los dos terminen igual (eso [parecida] lo deja pasar porque también pide la
 * misma duración).
 */
fun mismoNombre(a: String, b: String): Boolean {
  val enteroA = claveDeTitulo(a)
  val enteroB = claveDeTitulo(b)
  return enteroA.isNotEmpty() && enteroB.isNotEmpty() && (enteroA in clavesDe(b) || enteroB in clavesDe(a))
}

/** Todas las del mismo audio, la de duración más parecida primero. */
fun parecidas(canciones: List<Cancion>, titulo: String, duracionMs: Long): List<Cancion> {
  val buscadas = clavesDe(titulo)
  if (buscadas.isEmpty()) return emptyList()
  return canciones
    .filter { it.disponible && it.mediaStoreId != null && kotlin.math.abs(it.duracionMs - duracionMs) <= MARGEN_DE_DURACION }
    .filter { c -> clavesDe(c.titulo).any { it in buscadas } }
    .sortedBy { kotlin.math.abs(it.duracionMs - duracionMs) }
}

/** Para los detalles: las otras copias de [c] que hay en el celular, la más vieja primero. */
fun copiasDe(canciones: List<Cancion>, c: Cancion): List<Cancion> =
  parecidas(canciones, c.titulo, c.duracionMs).filter { it.id != c.id }.sortedBy { it.agregada }

/**
 * La canción de la biblioteca que ya es este audio que llegó compartido: mismo tamaño y mismo
 * nombre de archivo, o mismo tamaño, título y artista, como en la web (js/biblioteca.js, igual).
 * Las que ya no se encuentran en el celular no cuentan: así se pueden volver a traer.
 */
fun yaLaTiene(canciones: List<Cancion>, tamano: Long?, nombreArchivo: String?, titulo: String? = null, artista: String? = null): Cancion? {
  if (tamano == null || tamano <= 0) return null
  val mismoTamano = canciones.filter { it.disponible && it.tamano == tamano }
  return mismoTamano.firstOrNull { nombreArchivo != null && it.nombreArchivo.equals(nombreArchivo, ignoreCase = true) }
    ?: mismoTamano.firstOrNull {
      titulo != null && normalizar(it.titulo) == normalizar(titulo) && normalizar(it.artista) == normalizar(artista)
    }
}

private val NUMERO_DE_COPIA = Regex(" \\(\\d+\\)(?=\\.[^.]+$)")

/**
 * Para los videos, que se guardan convertidos y por eso pesan distinto: el mismo nombre en
 * Música/Tonada (aunque Android le haya puesto « (1)») y casi la misma duración.
 */
fun yaLaConvirtio(canciones: List<Cancion>, nombreArchivo: String, duracionMs: Long): Cancion? {
  val buscado = NUMERO_DE_COPIA.replace(nombreArchivo, "")
  return canciones.firstOrNull {
    it.disponible &&
      it.carpeta.equals(CARPETA_TONADA, ignoreCase = true) &&
      NUMERO_DE_COPIA.replace(it.nombreArchivo, "").equals(buscado, ignoreCase = true) &&
      kotlin.math.abs(it.duracionMs - duracionMs) <= 2_000
  }
}
