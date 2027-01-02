package io.github.camilo13.tonada.pc.internet

import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.reglas.listaDeYouTube
import io.github.camilo13.tonada.youtube.ArtistaEnInternet
import io.github.camilo13.tonada.youtube.Buscador
import io.github.camilo13.tonada.youtube.ConexionHttp
import io.github.camilo13.tonada.youtube.DeSpotify
import io.github.camilo13.tonada.youtube.Descubridor
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.ListaCompartida
import io.github.camilo13.tonada.youtube.ListaEnInternet
import io.github.camilo13.tonada.youtube.Motivo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.PaginaEnInternet
import io.github.camilo13.tonada.youtube.Pista
import io.github.camilo13.tonada.youtube.TipoDeBusqueda
import io.github.camilo13.tonada.youtube.Trozo
import io.github.camilo13.tonada.youtube.Video
import java.io.InputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

fun deRecurso(nombre: String): ByteArray = checkNotNull(object {}.javaClass.getResourceAsStream("/sonidos/$nombre")) { "Falta $nombre" }.use { it.readBytes() }

/** Un YouTube y un Spotify en la memoria. El audio es de verdad: un tono de 2 segundos. */
class InternetDeMentira(private val audio: ByteArray = deRecurso("tono.webm"), private val opus: Boolean = true) : MusicaDeInternet {
  /** Lo que se busca y sale. */
  @Volatile var resultados = listOf<EnInternet>()

  /** Los videos que no salen, y por qué. */
  val fallan = mutableMapOf<String, Motivo>()
  @Volatile var conRed = true

  /** Espera antes de dar cada pedazo. */
  @Volatile var demoraMs = 0L

  /** Cuántas veces se rechaza la dirección, como cuando vence. */
  val rechazos = AtomicInteger(0)
  @Volatile var listas = mapOf<String, ListaCompartida>()
  @Volatile var deSpotify = mapOf<EnlaceDeSpotify, DeSpotify>()
  @Volatile var artistas = listOf<ArtistaEnInternet>()
  @Volatile var albumes = listOf<ListaEnInternet>()
  @Volatile var deLaGente = listOf<ListaEnInternet>()
  @Volatile var imagen: ByteArray? = null

  val leidos = CopyOnWriteArrayList<String>()
  val pedidos = CopyOnWriteArrayList<LongRange>()
  val busquedas = CopyOnWriteArrayList<String>()

  override fun hayRed() = conRed

  override fun video(id: String): Video {
    leidos += id
    fallan[id]?.let { throw NoSePudo(it) }
    val e = resultados.firstOrNull { it.id == id }
    return Video(id, e?.titulo ?: "Cancion $id", e?.artista ?: "Los Tales", e?.duracionMs ?: 2_000, Pista("https://audio/$id/${leidos.size}", audio.size.toLong(), opus, 96), emptyList())
  }

  override fun trozo(url: String, desde: Long, hasta: Long): Trozo {
    if (rechazos.getAndUpdate { maxOf(0, it - 1) } > 0) throw ConexionHttp.CodigoHttp(403)
    pedidos += desde..hasta
    if (demoraMs > 0) Thread.sleep(demoraMs)
    val fin = minOf(hasta + 1, audio.size.toLong()).toInt()
    return object : Trozo {
      override val datos: InputStream = audio.inputStream(desde.toInt(), fin - desde.toInt())
      override val total: Long = audio.size.toLong()

      override fun close() {}
    }
  }

  override fun imagen(video: Video) = imagen

  override fun caratula(url: String): ByteArray = imagen ?: throw java.io.IOException("Sin imagen")

  /** Lo de Explorar: las listas salen por su id; lo demás, siempre lo mismo. */
  override val descubrir =
    object : Descubridor {
      override suspend fun mezcla(video: String) = resultados

      override suspend fun deLista(lista: String) = listaCompartida(lista).canciones

      override suspend fun listaCompartida(lista: String) = listas[listaDeYouTube(lista)] ?: throw NoSePudo(Motivo.NO_SE_PUEDE)

      override suspend fun artistas(texto: String) = artistas

      override suspend fun albumes(texto: String) = albumes

      override suspend fun listasDeLaGente(texto: String) = deLaGente
    }

  override fun deSpotify(enlace: EnlaceDeSpotify) = deSpotify[enlace] ?: throw NoSePudo(Motivo.NO_SE_PUEDE)

  override fun seguir(corto: String): EnlaceDeSpotify? = deSpotify.keys.firstOrNull()

  override val buscador =
    object : Buscador {
      override fun yaBuscado(texto: String, tipo: TipoDeBusqueda): PaginaEnInternet? = null

      override fun buscar(texto: String, tipo: TipoDeBusqueda): PaginaEnInternet {
        busquedas += texto
        return PaginaEnInternet(resultados, null)
      }

      override fun masDe(texto: String, antes: PaginaEnInternet, tipo: TipoDeBusqueda) = antes
    }
}
