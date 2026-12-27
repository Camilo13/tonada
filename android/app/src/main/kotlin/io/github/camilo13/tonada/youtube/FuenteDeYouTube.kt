package io.github.camilo13.tonada.youtube

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import io.github.camilo13.tonada.reglas.venceDireccion
import io.github.camilo13.tonada.reglas.videoDeDireccion
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Las direcciones del audio de cada video, mientras sirven: YouTube las da por unas 6 horas.
 * Volver a una canción o adelantarla no le pregunta otra vez a YouTube. Al otro día (o si Android
 * cerró Tonada) se piden de nuevo. Bloquea: se llama fuera del hilo principal.
 */
class DireccionesDeAudio(private val lector: LectorDeYouTube = LectorDeYouTube(), private val reloj: () -> Long = System::currentTimeMillis) {
  private class Guardada(val pista: Pista, val vence: Long)

  private val guardadas =
    object : LinkedHashMap<String, Guardada>(16, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Guardada>?) = size > GUARDADAS
    }

  /** La pista de audio del video. Lanza NoSePudo como LectorDeYouTube. */
  fun de(video: String): Pista {
    synchronized(this) { guardadas[video]?.takeIf { reloj() < it.vence }?.let { return it.pista } }
    val pista = lector.leer(video).audio
    synchronized(this) { guardadas[video] = Guardada(pista, venceDireccion(pista.url, reloj())) }
    return pista
  }

  /** YouTube ya no acepta la que había: la próxima vez se pide otra. */
  fun olvidar(video: String) {
    synchronized(this) { guardadas.remove(video) }
  }

  private companion object {
    /** Una cola larga de «En internet» cabe de sobra. */
    const val GUARDADAS = 100
  }
}

/**
 * Lo que el reproductor lee para sonar una canción en línea (tonada-yt://ID): el audio de YouTube,
 * pedido por pedazos de 1 MB como la bajada, porque YouTube frena a quien pide el archivo entero.
 * Si la dirección venció a la mitad (YouTube responde 403), pide otra y sigue donde iba.
 *
 * Solo abre tonada-yt://: cualquier otra dirección que llegue aquí (http, por ejemplo) se rechaza.
 * Antes de cada pedido revisa [puedeUsarLaRed]: con datos móviles y el ajuste apagado no pide nada
 * (ni a mitad de canción, si el celular pasó del Wi-Fi a los datos) y lanza [SoloConWifi].
 */
@OptIn(UnstableApi::class)
class FuenteDeYouTube(
  private val direcciones: DireccionesDeAudio,
  private val conexion: ConexionHttp,
  private val puedeUsarLaRed: () -> Boolean = { true },
) : BaseDataSource(/* isNetwork= */ true) {
  private var uri: Uri? = null
  private var video: String? = null
  private var pista: Pista? = null
  private var lectura: LecturaPorPedazos? = null
  private var abierta = false

  override fun open(dataSpec: DataSpec): Long {
    uri = dataSpec.uri
    val v = videoDeDireccion(dataSpec.uri.toString()) ?: throw AudioQueNoSale("No es una canción en línea de Tonada")
    video = v
    transferInitializing(dataSpec)
    revisarLaRed()
    val p = pistaDe(v)
    pista = p
    val total = p.bytes
    if (total != null && dataSpec.position > total) throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
    val fin = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.position + dataSpec.length else null
    val l = LecturaPorPedazos(::abrirTrozo, dataSpec.position, fin, total, TROZO)
    lectura = l
    conRed { l.empezar() }
    abierta = true
    transferStarted(dataSpec)
    return l.faltan ?: C.LENGTH_UNSET.toLong()
  }

  override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
    val l = lectura ?: throw AudioQueNoSale("Sin abrir")
    val n = conRed { l.leer(buffer, offset, length) }
    if (n < 0) return C.RESULT_END_OF_INPUT
    if (n > 0) bytesTransferred(n)
    return n
  }

  override fun getUri(): Uri? = uri

  override fun close() {
    lectura?.cerrar()
    lectura = null
    uri = null
    if (abierta) {
      abierta = false
      transferEnded()
    }
  }

  /** Pide a YouTube un pedazo. Si la dirección venció (403), una vez pide otra y vuelve a probar. */
  private fun abrirTrozo(desde: Long, hasta: Long): Trozo {
    val v = video ?: throw AudioQueNoSale("Sin canción")
    revisarLaRed()
    var renovada = false
    while (true) {
      val p = pista ?: pistaDe(v).also { pista = it }
      try {
        return conexion.trozo(p.url, desde, hasta)
      } catch (e: ConexionHttp.CodigoHttp) {
        if (e.codigo == 416) throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        if (renovada || (e.codigo != 403 && e.codigo != 410)) throw sinInternet(e)
        renovada = true
        direcciones.olvidar(v)
        pista = null
      }
    }
  }

  /** Lo de la red que se corta es «sin internet» (el reproductor reintenta solo); lo demás pasa tal cual. */
  private inline fun <T> conRed(hacer: () -> T): T =
    try {
      hacer()
    } catch (e: DataSourceException) {
      throw e
    } catch (e: FileNotFoundException) {
      throw e
    } catch (e: IOException) {
      throw sinInternet(e)
    }

  private fun pistaDe(v: String): Pista =
    try {
      direcciones.de(v)
    } catch (e: NoSePudo) {
      if (e.motivo == Motivo.SIN_INTERNET) throw sinInternet(e) else throw AudioQueNoSale(e.motivo.name, e)
    }

  private fun sinInternet(causa: Throwable) = DataSourceException(causa, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)

  private fun revisarLaRed() {
    if (!puedeUsarLaRed()) throw SoloConWifi()
  }

  /**
   * Con datos móviles y «Escuchar en línea con datos móviles» apagado. Llega a la pantalla como el
   * error [ERROR_SOLO_CON_WIFI], que avisa; no se reintenta ni se salta a la siguiente.
   */
  class SoloConWifi : DataSourceException("Con datos móviles no se escucha en línea", ERROR_SOLO_CON_WIFI)

  /** El video no se puede oír (privado, con edad, YouTube cambió algo): el reproductor no reintenta y pasa a la siguiente. */
  class AudioQueNoSale(motivo: String, causa: Throwable? = null) : FileNotFoundException(motivo) {
    init {
      if (causa != null) initCause(causa)
    }
  }

  class Factory(
    private val direcciones: DireccionesDeAudio,
    private val conexion: ConexionHttp = ConexionHttp(),
    private val puedeUsarLaRed: () -> Boolean = { true },
  ) : DataSource.Factory {
    override fun createDataSource(): DataSource = FuenteDeYouTube(direcciones, conexion, puedeUsarLaRed)
  }

  /**
   * Los reintentos de Media3 para lo que no carga, menos «solo con Wi-Fi»: reintentarlo no cambia
   * nada hasta que vuelva el Wi-Fi, y el reproductor se queda parado con su aviso.
   */
  class Reintentos : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
      if (generateSequence<Throwable>(info.exception) { it.cause }.any { it is SoloConWifi }) C.TIME_UNSET else super.getRetryDelayMsFor(info)
  }

  companion object {
    /** El error que ve la pantalla cuando no suena por estar con datos móviles. */
    const val ERROR_SOLO_CON_WIFI = PlaybackException.CUSTOM_ERROR_CODE_BASE + 1

    /** Como la bajada: 1 MB por pedido, más o menos un minuto de canción. */
    private const val TROZO = 1024L * 1024
  }
}

/** Por qué se paró una canción: si pasar a la siguiente o quedarse donde iba. */
enum class Parada {
  /** No sale (borrada, dañada, o YouTube no la da): se pasa a la siguiente. */
  FALLA,

  /**
   * Una en línea, sin internet: las siguientes en línea tampoco sonarían. Antes suena lo que
   * alcanzó a cargar; después se queda donde iba y la pantalla avisa «Se fue el internet».
   */
  SIN_INTERNET,

  /** Con datos móviles y «Escuchar en línea con datos móviles» apagado: se queda y avisa. */
  SOLO_CON_WIFI,
}

/** La [Parada] para el error [codigo] de Media3. Las del celular no usan internet: siempre es FALLA. */
fun paradaDe(codigo: Int, enLinea: Boolean): Parada =
  when {
    !enLinea -> Parada.FALLA
    codigo == FuenteDeYouTube.ERROR_SOLO_CON_WIFI -> Parada.SOLO_CON_WIFI
    codigo == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED || codigo == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
      Parada.SIN_INTERNET
    else -> Parada.FALLA
  }

