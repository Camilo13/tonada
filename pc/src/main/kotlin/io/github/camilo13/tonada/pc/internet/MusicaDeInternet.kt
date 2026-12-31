package io.github.camilo13.tonada.pc.internet

import io.github.camilo13.tonada.reglas.EnlaceDeSpotify
import io.github.camilo13.tonada.reglas.enlaceDeLista
import io.github.camilo13.tonada.youtube.Buscador
import io.github.camilo13.tonada.youtube.BuscadorEnLinea
import io.github.camilo13.tonada.youtube.ConexionHttp
import io.github.camilo13.tonada.youtube.DeSpotify
import io.github.camilo13.tonada.youtube.Descubrir
import io.github.camilo13.tonada.youtube.LectorDeSpotify
import io.github.camilo13.tonada.youtube.LectorDeYouTube
import io.github.camilo13.tonada.youtube.ListaCompartida
import io.github.camilo13.tonada.youtube.Trozo
import io.github.camilo13.tonada.youtube.Video
import java.io.IOException
import java.io.UncheckedIOException
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress

/** Lo que Tonada le pide a YouTube y a Spotify. Todo bloquea. En las pruebas hay uno de mentiras. */
interface MusicaDeInternet {
  val buscador: Buscador

  fun hayRed(): Boolean

  fun video(id: String): Video

  /** Un pedazo de un audio. */
  fun trozo(url: String, desde: Long, hasta: Long): Trozo

  /** La imagen de un video, la más grande que haya. */
  fun imagen(video: Video): ByteArray?

  /** Una carátula, por su dirección. */
  fun caratula(url: String): ByteArray

  fun lista(id: String): ListaCompartida

  fun deSpotify(enlace: EnlaceDeSpotify): DeSpotify

  /** A dónde lleva un enlace corto de Spotify. */
  fun seguir(corto: String): EnlaceDeSpotify?
}

/** La de verdad. Todo se arma la primera vez que se usa: sin internet, no pesa. */
class InternetDeVerdad : MusicaDeInternet {
  private val conexion by lazy { ConexionHttp() }
  private val lector by lazy { LectorDeYouTube(conexion) }
  private val descubrir by lazy { Descubrir(conexion) }
  private val spotify by lazy { LectorDeSpotify() }
  override val buscador by lazy { BuscadorEnLinea(conexion) }

  override fun hayRed(): Boolean = hayCamino()

  override fun video(id: String) = lector.leer(id)

  override fun trozo(url: String, desde: Long, hasta: Long): Trozo = conexion.trozo(url, desde, hasta)

  override fun imagen(video: Video) = lector.imagen(video)

  override fun caratula(url: String): ByteArray = conexion.todo(url, MAXIMO_DE_CARATULA)

  override fun lista(id: String) = descubrir.listaCompartida(enlaceDeLista(id))

  override fun deSpotify(enlace: EnlaceDeSpotify) = spotify.leer(enlace)

  override fun seguir(corto: String) = spotify.seguir(corto)

  private companion object {
    const val MAXIMO_DE_CARATULA = 2 * 1024 * 1024
  }
}

/** Dos direcciones que siempre existen, una de las de antes y una de las nuevas (IPv6). */
private val AFUERA = listOf(byteArrayOf(8, 8, 8, 8), byteArrayOf(0x20, 0x01, 0x48, 0x60, 0x48, 0x60, 0, 0, 0, 0, 0, 0, 0, 0, 0x88.toByte(), 0x88.toByte()))

/**
 * Si el computador tiene por dónde salir a internet. No manda nada: solo le pregunta al sistema por
 * dónde iría un mensaje. No dice si anda bien, solo separa «no hay red» de «está lenta».
 */
internal fun hayCamino(): Boolean =
  AFUERA.any { ip ->
    try {
      DatagramSocket().use { s ->
        s.connect(InetSocketAddress(InetAddress.getByAddress(ip), 53))
        s.localAddress?.let { !it.isAnyLocalAddress && !it.isLoopbackAddress } == true
      }
    } catch (_: IOException) {
      false
    } catch (_: UncheckedIOException) {
      false
    }
  }
