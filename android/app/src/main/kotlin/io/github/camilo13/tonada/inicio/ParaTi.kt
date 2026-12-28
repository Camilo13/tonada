package io.github.camilo13.tonada.inicio

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.parecida
import io.github.camilo13.tonada.reglas.YOUTUBE_PIDE_COMPROBAR
import io.github.camilo13.tonada.reglas.nombreDeVideo
import io.github.camilo13.tonada.reglas.normalizar
import io.github.camilo13.tonada.youtube.ArtistaEnInternet
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.Motivo
import kotlin.random.Random

/** Un rincón de Explorar (un género o un momento): lo que se ve y lo que se busca en YouTube Music. */
data class Rincon(val nombre: String, val consulta: String)

val GENEROS: List<Rincon> =
  listOf(
    Rincon("Cumbia", "cumbia"),
    Rincon("Vallenato", "vallenato"),
    Rincon("Popular", "música popular colombiana"),
    Rincon("Salsa", "salsa"),
    Rincon("Merengue", "merengue"),
    Rincon("Bachata", "bachata"),
    Rincon("Reguetón", "reguetón"),
    Rincon("Rancheras", "rancheras"),
    Rincon("Champeta", "champeta"),
    Rincon("Baladas", "baladas en español"),
    Rincon("Rock en español", "rock en español"),
    Rincon("Tropical", "música tropical"),
  )

val MOMENTOS: List<Rincon> =
  listOf(
    Rincon("Para bailar", "música para bailar"),
    Rincon("Despecho", "despecho"),
    Rincon("Para relajarse", "música para relajarse"),
    Rincon("De viaje", "música para viajar"),
    Rincon("Fiesta", "música de fiesta"),
    Rincon("Para trabajar", "música para trabajar"),
    Rincon("Los 80", "éxitos de los 80 en español"),
    Rincon("Los 90", "éxitos de los 90 en español"),
    Rincon("Los 2000", "éxitos de los 2000 en español"),
  )

/** Por qué una canción tuya da una mezcla. */
enum class PorQue(val texto: String) {
  MAS_ESCUCHADA("la que más escuchas"),
  FAVORITA("una de tus ♥"),
  NUEVA("de lo que agregaste hace poco"),
  /** Para completar, cuando hay poco escuchado: otra de lo nuevo, que lleva el nombre de su artista. */
  DE_TU_MUSICA("de tu música"),
}

data class Semilla(val cancion: Cancion, val porQue: PorQue)

/**
 * Las canciones tuyas de donde salen las mezclas, hasta [cuantas]: primero tres de las que más
 * escuchas, dos de tus ♥ y una de lo que agregaste hace poco; si no alcanza, más de las mismas.
 * Cada una de un artista distinto, para que las mezclas no se parezcan entre ellas.
 */
fun semillas(masEscuchadas: List<Cancion>, favoritas: List<Cancion>, nuevas: List<Cancion>, cuantas: Int = MEZCLAS): List<Semilla> {
  val elegidas = mutableListOf<Semilla>()
  val artistas = mutableSetOf<String>()
  fun tomar(lista: List<Cancion>, porQue: PorQue, hasta: Int) {
    var tomadas = 0
    for (c in lista) {
      if (elegidas.size >= cuantas || tomadas >= hasta) return
      // Sin artista, cada canción cuenta como de uno distinto.
      val artista = if (sinArtista(c.artista)) "canción:" + c.id else normalizar(c.artista)
      if (artista in artistas || elegidas.any { it.cancion.id == c.id }) continue
      elegidas += Semilla(c, porQue)
      artistas += artista
      tomadas++
    }
  }
  tomar(masEscuchadas, PorQue.MAS_ESCUCHADA, 3)
  tomar(favoritas, PorQue.FAVORITA, 2)
  tomar(nuevas, PorQue.NUEVA, 1)
  tomar(masEscuchadas, PorQue.MAS_ESCUCHADA, cuantas)
  tomar(favoritas, PorQue.FAVORITA, cuantas)
  tomar(nuevas, PorQue.DE_TU_MUSICA, cuantas)
  return elegidas
}

/** El nombre de la tarjeta: la del artista, o «Lo que agregaste» si salió de lo nuevo. */
fun nombreDeMezcla(s: Semilla): String =
  when {
    s.porQue == PorQue.NUEVA -> "Lo que agregaste"
    sinArtista(s.cancion.artista) -> s.cancion.titulo
    else -> s.cancion.artista.trim()
  }

/** «Hecha con «Celos», la que más escuchas». */
fun origenDeMezcla(s: Semilla): String = "Hecha con «${s.cancion.titulo}», ${s.porQue.texto}"

/** «Con Rhapsodia, Los Melódicos y más»: dos de los otros artistas de la mezcla. */
fun conQuien(canciones: List<EnInternet>, sin: String?): String? {
  val fuera = normalizar(sin)
  val otros = canciones.mapNotNull { it.artista }.distinctBy(::normalizar).filter { normalizar(it) != fuera && normalizar(it).isNotEmpty() }
  return when {
    otros.isEmpty() -> null
    otros.size == 1 -> "Con ${otros[0]}"
    otros.size == 2 -> "Con ${otros[0]} y ${otros[1]}"
    else -> "Con ${otros[0]}, ${otros[1]} y más"
  }
}

/** La canción del celular que es esta de internet, si la tienes (como en Buscar). */
fun laTienes(canciones: List<Cancion>, e: EnInternet): Cancion? = parecida(canciones, nombreDeVideo(e.titulo, e.artista).titulo, e.duracionMs)

/**
 * Cuál de lo que trajo YouTube Music al buscar [c] es esa misma canción: se llama igual y dura lo
 * mismo (con el margen de siempre); si ninguna, una del mismo artista con el mismo nombre que dure
 * casi lo mismo (otra grabación del mismo tema sirve para su mezcla). null si ninguna.
 */
fun esLaTuya(c: Cancion, resultados: List<EnInternet>): EnInternet? {
  fun mismoNombre(r: EnInternet, ms: Long) =
    parecida(listOf(c.copy(duracionMs = ms)), r.titulo, r.duracionMs) != null ||
      parecida(listOf(c.copy(duracionMs = ms)), nombreDeVideo(r.titulo, r.artista).titulo, r.duracionMs) != null
  return resultados.firstOrNull { mismoNombre(it, c.duracionMs) }
    ?: resultados.firstOrNull { r -> esDe(r, c.artista) && kotlin.math.abs(r.duracionMs - c.duracionMs) <= CASI_LO_MISMO_MS && mismoNombre(r, r.duracionMs) }
}

private const val CASI_LO_MISMO_MS = 15_000L

/** Lo que se busca en YouTube Music para encontrar [c]. */
fun consultaDe(c: Cancion): String = listOf(c.artista.takeUnless(::sinArtista), c.titulo).filterNotNull().filter { it.isNotBlank() }.joinToString(" ")

/**
 * «Canciones que no tienes»: de todas las mezclas, las que no están en el celular, tomando una de
 * cada mezcla por turno para que no salgan todas del mismo lado. Sin repetir.
 */
fun noTienes(canciones: List<Cancion>, mezclas: List<List<EnInternet>>, cuantas: Int = NO_TIENES): List<EnInternet> {
  val vistas = mutableSetOf<String>()
  val nombres = mutableSetOf<String>()
  val salida = mutableListOf<EnInternet>()
  val filas = mezclas.map { it.iterator() }
  var quedan = true
  while (quedan && salida.size < cuantas) {
    quedan = false
    for (fila in filas) {
      while (fila.hasNext()) {
        quedan = true
        val e = fila.next()
        val nombre = normalizar(nombreDeVideo(e.titulo, e.artista).titulo) + "|" + normalizar(e.artista)
        if (!vistas.add(e.id) || !nombres.add(nombre) || laTienes(canciones, e) != null) continue
        salida += e
        break
      }
      if (salida.size >= cuantas) break
    }
  }
  return salida
}

/** Un artista que te puede gustar, y a cuál de los tuyos se parece. */
data class Parecido(val artista: ArtistaEnInternet, val como: String)

/**
 * «Artistas que te pueden gustar»: al buscar a cada uno de los tuyos, YouTube Music lo trae
 * primero y luego a los parecidos. Se quitan los que ya tienes y se toma uno de cada búsqueda por
 * turno.
 */
fun parecidos(tuyos: List<String>, busquedas: List<Pair<String, List<ArtistaEnInternet>>>, cuantos: Int = PARECIDOS): List<Parecido> {
  val tienes = tuyos.map(::normalizar).toSet()
  val vistos = mutableSetOf<String>()
  val filas = busquedas.map { (como, lista) -> como to lista.filter { normalizar(it.nombre) !in tienes && !soloElNombre(como, it.nombre) }.iterator() }
  val salida = mutableListOf<Parecido>()
  var quedan = true
  while (quedan && salida.size < cuantos) {
    quedan = false
    for ((como, fila) in filas) {
      while (fila.hasNext()) {
        quedan = true
        val a = fila.next()
        if (!vistos.add(normalizar(a.nombre))) continue
        salida += Parecido(a, como)
        break
      }
      if (salida.size >= cuantos) break
    }
  }
  return salida
}

/**
 * Al buscar un artista por su nombre, YouTube Music también trae a los que solo llevan ese nombre
 * («Iván Aventura», «Hora de Aventura Latino» al buscar «Aventura»): no son parecidos. Cuenta por
 * palabras enteras, para que «Romana» no se tome por «Maná».
 */
fun soloElNombre(buscado: String, nombre: String): Boolean {
  val b = palabras(buscado)
  val n = palabras(nombre)
  if (b.sumOf { it.length } < 4 || n.size <= b.size) return false
  return n.windowed(b.size).any { it == b }
}

private val NO_LETRAS = Regex("[^\\p{L}\\p{N}]+")

private fun palabras(t: String): List<String> = normalizar(t).split(NO_LETRAS).filter { it.isNotEmpty() }

/** Si [e] es de [artista]: lo dice el canal, aunque venga con otros («Alzate, Yeison Jiménez»). */
fun esDe(e: EnInternet, artista: String): Boolean {
  val buscado = normalizar(artista)
  return buscado.isNotEmpty() && normalizar(e.artista).split(",", "&", " y ", " ft. ", " feat. ").any { it.trim() == buscado }
}

/** De lo que trajo buscar a [artista], las suyas que no tienes. */
fun faltanDe(artista: String, resultados: List<EnInternet>, canciones: List<Cancion>): List<EnInternet> =
  resultados.filter { esDe(it, artista) && laTienes(canciones, it) == null }

/** Para Sorpréndeme: los géneros, los momentos y algunos artistas, tuyos y parecidos. */
fun opcionesDeSorpresa(artistas: List<String>): List<Rincon> = GENEROS + MOMENTOS + artistas.distinctBy(::normalizar).map { Rincon(it, it) }

/** Algo al azar que no haya salido en las últimas [RECUERDA_SORPRESAS] veces. */
fun sorpresa(opciones: List<Rincon>, antes: List<String>, azar: Random = Random.Default): Rincon {
  val libres = opciones.filter { it.nombre !in antes }.ifEmpty { opciones }
  return libres.random(azar)
}

fun recordarSorpresa(antes: List<String>, nombre: String): List<String> = (antes.filter { it != nombre } + nombre).takeLast(RECUERDA_SORPRESAS)

/**
 * Si el Inicio se renueva solo ahora: con Wi-Fi, si nunca se trajo o ya pasaron 12 horas (o la hora
 * del celular se atrasó). Con datos móviles se muestra lo guardado.
 */
fun debeRenovar(ultima: Long?, ahora: Long, conWifi: Boolean): Boolean = conWifi && (ultima == null || ahora - ultima >= RENOVAR_CADA_MS || ahora < ultima)

/** Bajar el dedo arriba: con Wi-Fi siempre; con datos, solo si se dejó escuchar con datos. */
fun puedeRenovarAMano(hayInternet: Boolean, conDatos: Boolean, permitidoConDatos: Boolean): Boolean = hayInternet && (!conDatos || permitidoConDatos)

/** «7,8 M de suscriptores», «447 mil suscriptores», «950 suscriptores». */
fun suscriptores(n: Long): String {
  fun decimal(x: Double) = String.format(java.util.Locale.forLanguageTag("es-CO"), "%.1f", x).removeSuffix(",0")
  return when {
    n >= 1_000_000 -> "${decimal(n / 1_000_000.0)} M de suscriptores"
    n >= 1_000 -> "${n / 1_000} mil suscriptores"
    else -> "$n suscriptores"
  }
}

/** Bajaron el dedo para renovar el Inicio y no se pudo. */
fun textoNoSeRenovo(motivo: Motivo): String =
  when (motivo) {
    Motivo.SIN_INTERNET,
    Motivo.LENTA -> "No se pudo traer lo nuevo. Revisa la conexión."
    Motivo.ROBOT -> YOUTUBE_PIDE_COMPROBAR
    Motivo.CAMBIO,
    Motivo.NO_SE_PUEDE -> "YouTube cambió algo y no se pudo traer lo nuevo. Puede haber una versión nueva."
  }

/** «Mezcla de Los Fantasmas del Caribe»; la de lo nuevo, «Mezcla de lo que agregaste». */
fun tituloDeMezcla(m: Mezcla): String = if (m.nombre == "Lo que agregaste") "Mezcla de lo que agregaste" else "Mezcla de ${m.nombre}"

/** «25 canciones de 15 artistas». */
fun cuantasDeCuantos(canciones: List<EnInternet>): String {
  val artistas = canciones.mapNotNull { it.artista }.map(::normalizar).filter { it.isNotEmpty() }.toSet().size
  val n = canciones.size
  val de = if (artistas > 1) " de $artistas artistas" else ""
  return (if (n == 1) "1 canción" else "$n canciones") + de
}

const val MEZCLAS = 6
const val NO_TIENES = 20
const val PARECIDOS = 8
const val RECUERDA_SORPRESAS = 5
const val RENOVAR_CADA_MS = 12 * 60 * 60 * 1000L
