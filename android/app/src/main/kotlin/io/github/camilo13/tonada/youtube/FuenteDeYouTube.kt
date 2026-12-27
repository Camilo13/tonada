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
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import io.github.camilo13.tonada.reglas.UsoDeLaRed
import io.github.camilo13.tonada.reglas.videoDeDireccion
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

/**
 * Lo que el reproductor lee para sonar una canción en línea (tonada-yt://ID): el audio de YouTube,
 * pedido por pedazos de 1 MB como la bajada, porque YouTube frena a quien pide el archivo entero.
 * Si la dirección venció a la mitad (YouTube responde 403), pide otra y sigue donde iba.
 *
 * Solo abre tonada-yt://: cualquier otra dirección que llegue aquí (http, por ejemplo) se rechaza.
 * Antes de cada pedido revisa [puedeUsarLaRed]: con datos móviles y el ajuste apagado no pide nada
 * (ni a mitad de canción, si el celular pasó del Wi-Fi a los datos) y lanza [SoloConWifi].
 *
 * Si la red falla a la mitad, decide [Paciencia]: mientras Android diga que hay red, sigue
 * intentando (con lo que alcanzó a cargar la canción no se corta); «sin internet» es solo sin red.
 */
@OptIn(UnstableApi::class)
class FuenteDeYouTube(
  private val direcciones: DireccionesDeAudio,
  private val conexion: ConexionHttp,
  private val puedeUsarLaRed: () -> UsoDeLaRed = { UsoDeLaRed.PUEDE },
  private val hayRed: () -> Boolean = { true },
  /** Lo que ya sonó (CacheEnLinea), si esto va detrás de él: para no mezclar dos archivos. */
  private val cache: Cache? = null,
) : BaseDataSource(/* isNetwork= */ true) {
  private var uri: Uri? = null
  private var video: String? = null
  private var pista: Pista? = null
  private var lectura: LecturaPorPedazos? = null
  private var abierta = false

  /** Cuándo llegó algo por última vez: con 2 minutos sin nada, la conexión está demasiado lenta. */
  @Volatile private var ultimoAvance = System.currentTimeMillis()
  private val paciencia = Paciencia(hayRed, ultimoAvance = { ultimoAvance }, seguir = { !Thread.currentThread().isInterrupted })

  override fun open(dataSpec: DataSpec): Long {
    uri = dataSpec.uri
    val v = videoDeDireccion(dataSpec.uri.toString()) ?: throw AudioQueNoSale("No es una canción en línea de Tonada")
    video = v
    transferInitializing(dataSpec)
    revisarLaRed()
    ultimoAvance = System.currentTimeMillis()
    // Cada intento de leer es un pedido de los que YouTube vigila: hasta 3, no 2 minutos.
    val p = conPaciencia(INTENTOS_DE_LEER) { pistaDe(v) }
    pista = p
    revisarLoQueSono(dataSpec, p)
    val total = p.bytes
    if (total != null && dataSpec.position > total) throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
    val fin = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.position + dataSpec.length else null
    val l = LecturaPorPedazos(::abrirTrozo, dataSpec.position, fin, total, TROZO)
    lectura = l
    conPaciencia { l.empezar() }
    abierta = true
    transferStarted(dataSpec)
    return l.faltan ?: C.LENGTH_UNSET.toLong()
  }

  override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
    val l = lectura ?: throw AudioQueNoSale("Sin abrir")
    val n = conPaciencia { l.leer(buffer, offset, length) }
    if (n < 0) return C.RESULT_END_OF_INPUT
    if (n > 0) {
      ultimoAvance = System.currentTimeMillis()
      paciencia.avanzo()
      bytesTransferred(n)
    }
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

  /**
   * Pide a YouTube un pedazo. Si la dirección venció (403), una vez pide otra y vuelve a probar.
   * Si YouTube responde con un error, internet hay: la canción no sale (o se reintenta, si es de
   * esos que pasan), pero no es «se fue el internet».
   */
  private fun abrirTrozo(desde: Long, hasta: Long): Trozo {
    val v = video ?: throw AudioQueNoSale("Sin canción")
    revisarLaRed()
    var renovada = false
    while (true) {
      val p = pista ?: pistaDe(v).also { pista = it }
      try {
        return conexion.trozo(p.url, desde, hasta)
      } catch (e: ConexionHttp.CodigoHttp) {
        when (anteLaRespuesta(e.codigo, desde, renovada)) {
          AnteLaRespuesta.RENOVAR_DIRECCION -> {
            renovada = true
            direcciones.olvidar(v)
            pista = null
          }
          AnteLaRespuesta.FIN_DEL_ARCHIVO -> return TrozoVacio(desde)
          AnteLaRespuesta.FUERA_DE_RANGO -> throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
          AnteLaRespuesta.REINTENTAR -> throw DataSourceException(e, PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
          AnteLaRespuesta.NO_SALE -> throw AudioQueNoSale("YouTube respondió ${e.codigo}", e)
        }
      }
    }
  }

  /** Lo que llega tras el último byte (YouTube responde 416): el final del archivo. */
  private class TrozoVacio(override val total: Long?) : Trozo {
    override val datos: InputStream = ByteArrayInputStream(ByteArray(0))

    override fun close() {}
  }

  /**
   * Lo de la red que se corta se vuelve a intentar mientras haya red. Sin red es «sin internet», y
   * 2 minutos sin que llegue nada, «conexión lenta» (el reproductor reintenta solo un par de veces
   * más y luego avisa). Lo demás pasa tal cual.
   */
  private inline fun <T> conPaciencia(intentos: Int = Int.MAX_VALUE, hacer: () -> T): T {
    var fallas = 0
    while (true) {
      try {
        return hacer()
      } catch (e: DataSourceException) {
        throw e
      } catch (e: FileNotFoundException) {
        throw e
      } catch (e: IOException) {
        try {
          if (++fallas >= intentos) throw NoSePudo(if (hayRed()) Motivo.LENTA else Motivo.SIN_INTERNET, e)
          paciencia.trasFalla(e)
        } catch (n: NoSePudo) {
          throw if (n.motivo == Motivo.LENTA) ConexionLenta(e) else sinInternet(e)
        }
      }
    }
  }

  private fun pistaDe(v: String): Pista {
    val p =
      try {
        direcciones.de(v, Prioridad.ESCUCHAR)
      } catch (e: NoSePudo) {
        when (e.motivo) {
          // Como IOException, para que [conPaciencia] decida si hay que esperar la red.
          Motivo.SIN_INTERNET -> throw IOException("Sin respuesta de YouTube", e)
          Motivo.LENTA -> throw ConexionLenta(e)
          Motivo.ROBOT -> throw YouTubePideComprobar(e)
          else -> throw AudioQueNoSale(e.motivo.name, e)
        }
      }
    // Una dirección nueva (venció, o se volvió a abrir) puede ser de otro archivo del mismo video:
    // seguir leyendo desde la misma posición en otro archivo revuelve el audio. Mejor no sale.
    val antes = archivo
    if (antes == null || antes.first != v) archivo = Triple(v, p.opus, p.bytes)
    else if (antes.second != p.opus || (antes.third != null && p.bytes != null && antes.third != p.bytes)) {
      direcciones.olvidar(v)
      throw AudioQueNoSale("YouTube cambió el archivo de la canción")
    }
    return p
  }

  /**
   * Si lo que ya sonó es de otro archivo del mismo video (YouTube lo cambió), juntarlo con este
   * revuelve el audio: se borra y la canción no sale esta vez. La próxima suena entera, nueva.
   */
  private fun revisarLoQueSono(dataSpec: DataSpec, p: Pista) {
    val c = cache ?: return
    val bytes = p.bytes ?: return
    val clave = dataSpec.key ?: dataSpec.uri.toString()
    val largo = ContentMetadata.getContentLength(c.getContentMetadata(clave))
    if (largo == C.LENGTH_UNSET.toLong() || largo == bytes) return
    c.removeResource(clave)
    throw AudioQueNoSale("YouTube cambió el archivo de la canción")
  }

  /** El video y el archivo que se empezó a leer: si es Opus y cuánto pesa. */
  private var archivo: Triple<String, Boolean, Long?>? = null

  private fun sinInternet(causa: Throwable) = DataSourceException(causa, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)

  private fun revisarLaRed() {
    when (puedeUsarLaRed()) {
      UsoDeLaRed.PUEDE -> Unit
      UsoDeLaRed.SOLO_CON_WIFI -> throw SoloConWifi()
      UsoDeLaRed.SIN_RED -> throw sinInternet(IOException("Sin ninguna red"))
    }
  }

  /**
   * Con datos móviles y «Escuchar en línea con datos móviles» apagado. Llega a la pantalla como el
   * error [ERROR_SOLO_CON_WIFI], que avisa; no se reintenta ni se salta a la siguiente.
   */
  class SoloConWifi : DataSourceException("Con datos móviles no se escucha en línea", ERROR_SOLO_CON_WIFI)

  /**
   * YouTube pide comprobar que no es un robot: las siguientes en línea tampoco saldrían por un
   * rato. Llega a la pantalla como [ERROR_YOUTUBE_PIDE_COMPROBAR]; no se reintenta ni se salta.
   */
  class YouTubePideComprobar(causa: Throwable) : DataSourceException(causa, ERROR_YOUTUBE_PIDE_COMPROBAR)

  /** Hay red, pero en 2 minutos no llegó nada. Llega a la pantalla como [ERROR_CONEXION_LENTA]. */
  class ConexionLenta(causa: Throwable) : DataSourceException(causa, ERROR_CONEXION_LENTA)

  /** El video no se puede oír (privado, con edad, YouTube cambió algo): el reproductor no reintenta y pasa a la siguiente. */
  class AudioQueNoSale(motivo: String, causa: Throwable? = null) : FileNotFoundException(motivo) {
    init {
      if (causa != null) initCause(causa)
    }
  }

  class Factory(
    private val direcciones: DireccionesDeAudio,
    private val conexion: ConexionHttp = ConexionHttp(),
    private val puedeUsarLaRed: () -> UsoDeLaRed = { UsoDeLaRed.PUEDE },
    private val hayRed: () -> Boolean = { true },
    private val cache: Cache? = null,
  ) : DataSource.Factory {
    override fun createDataSource(): DataSource = FuenteDeYouTube(direcciones, conexion, puedeUsarLaRed, hayRed, cache)
  }

  /**
   * Los reintentos de Media3 para lo que no carga, menos «solo con Wi-Fi», la pausa que pidió
   * YouTube y la conexión lenta: reintentarlos no cambia nada por un rato (la lenta ya se intentó
   * 2 minutos), y el reproductor se queda parado con su aviso.
   */
  class Reintentos : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
      if (generateSequence<Throwable>(info.exception) { it.cause }.any { it is SoloConWifi || it is YouTubePideComprobar || it is ConexionLenta }) C.TIME_UNSET
      else super.getRetryDelayMsFor(info)
  }

  companion object {
    /** El error que ve la pantalla cuando no suena por estar con datos móviles. */
    const val ERROR_SOLO_CON_WIFI = PlaybackException.CUSTOM_ERROR_CODE_BASE + 1

    /** El error que ve la pantalla cuando YouTube pide comprobar que no es un robot. */
    const val ERROR_YOUTUBE_PIDE_COMPROBAR = PlaybackException.CUSTOM_ERROR_CODE_BASE + 2

    /** El error que ve la pantalla cuando hay red pero no llega nada. */
    const val ERROR_CONEXION_LENTA = PlaybackException.CUSTOM_ERROR_CODE_BASE + 3

    /** Como la bajada: 1 MB por pedido, más o menos un minuto de canción. */
    private const val TROZO = 1024L * 1024

    private const val INTENTOS_DE_LEER = 3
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

  /**
   * YouTube pidió una pausa (quería comprobar que no es un robot): las siguientes tampoco
   * saldrían. Se queda, avisa hasta qué hora y al terminar la pausa vuelve a probar sola.
   */
  YOUTUBE_PIDE_COMPROBAR,

  /** Hay red, pero no llega nada: se queda donde iba y avisa, con «Reintentar». */
  LENTA,
}

/** La [Parada] para el error [codigo] de Media3. Las del celular no usan internet: siempre es FALLA. */
fun paradaDe(codigo: Int, enLinea: Boolean): Parada =
  when {
    !enLinea -> Parada.FALLA
    codigo == FuenteDeYouTube.ERROR_SOLO_CON_WIFI -> Parada.SOLO_CON_WIFI
    codigo == FuenteDeYouTube.ERROR_YOUTUBE_PIDE_COMPROBAR -> Parada.YOUTUBE_PIDE_COMPROBAR
    codigo == FuenteDeYouTube.ERROR_CONEXION_LENTA -> Parada.LENTA
    codigo == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED || codigo == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
      Parada.SIN_INTERNET
    else -> Parada.FALLA
  }

/** Qué hacer cuando YouTube responde con un error al pedir un pedazo del audio. */
enum class AnteLaRespuesta {
  /** La dirección venció (403 o 410): se pide otra, una vez. */
  RENOVAR_DIRECCION,

  /** 416 desde la mitad: se pidió desde el último byte, o sea que se acabó. */
  FIN_DEL_ARCHIVO,

  /** 416 desde el principio: no hay nada que leer. */
  FUERA_DE_RANGO,

  /** Pasa a ratos (YouTube ocupado, demasiados pedidos, respuesta rara): el reproductor reintenta. */
  REINTENTAR,

  /** No se la da (404, o 403 otra vez con la dirección nueva): la canción no sale. */
  NO_SALE,
}

fun anteLaRespuesta(codigo: Int, desde: Long, yaRenovada: Boolean): AnteLaRespuesta =
  when {
    codigo == 416 -> if (desde > 0) AnteLaRespuesta.FIN_DEL_ARCHIVO else AnteLaRespuesta.FUERA_DE_RANGO
    (codigo == 403 || codigo == 410) && !yaRenovada -> AnteLaRespuesta.RENOVAR_DIRECCION
    codigo == 200 || codigo == 408 || codigo == 429 || codigo >= 500 -> AnteLaRespuesta.REINTENTAR
    else -> AnteLaRespuesta.NO_SALE
  }

