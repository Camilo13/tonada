package io.github.camilo13.tonada.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.uriDe
import io.github.camilo13.tonada.importar.LectorOpus
import io.github.camilo13.tonada.inicio.sinArtista
import io.github.camilo13.tonada.reglas.busquedaDeVideo
import io.github.camilo13.tonada.reglas.consultaDeVideo
import io.github.camilo13.tonada.reglas.elVideo
import io.github.camilo13.tonada.reglas.enlaceDelVideo
import io.github.camilo13.tonada.reglas.idDeVideo
import io.github.camilo13.tonada.reglas.nombreParaVideo
import io.github.camilo13.tonada.reglas.segundoDelVideo
import io.github.camilo13.tonada.youtube.NoSePudo
import io.github.camilo13.tonada.youtube.VideoDeLaCancion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/** Dónde ver el video de lo que suena: el video (en su segundo), la búsqueda de YouTube, o nada. */
sealed interface DondeVer {
  data class Video(val enlace: String) : DondeVer

  /** No salió un video que se llame igual y dure parecido: se elige en la búsqueda de YouTube. */
  data class Busqueda(val enlace: String) : DondeVer

  data object SinInternet : DondeVer
}

/** El id del video del que la bajó Tonada, si la bajó de YouTube: va en la etiqueta PURL del .opus. */
fun videoDeLaTuya(contexto: Context, c: Cancion): String? {
  val numero = c.mediaStoreId ?: return null
  if (!c.nombreArchivo.endsWith(".opus", ignoreCase = true)) return null
  val purl =
    try {
      contexto.contentResolver.openInputStream(uriDe(numero))?.use { LectorOpus.etiquetas(it)["PURL"] }
    } catch (e: Exception) {
      null
    }
  // Solo un enlace de YouTube, y armado de nuevo con su id.
  return idDeVideo(purl)
}

/**
 * Qué abrir con «Video»: el video de donde salió lo que suena, en el mismo segundo, si es un video
 * de verdad. Si es solo el audio (las de YouTube Music casi siempre) o no se sabe de qué video es
 * (las de Snaptube, por ejemplo), se busca el video que se llama igual y dura parecido; en el mismo
 * segundo si dura igual, y si no desde el principio. Si no sale ninguno, la búsqueda de YouTube.
 */
suspend fun dondeVer(contexto: Context, s: Sonando, posicionMs: Long, hayInternet: Boolean, videos: VideoDeLaCancion): DondeVer =
  withContext(Dispatchers.IO) {
    val titulo: String
    val artista: String?
    val duracionMs: Long
    val propio: String?
    when (s) {
      is Sonando.Tuya -> {
        titulo = s.cancion.titulo
        artista = s.cancion.artista.takeUnless(::sinArtista)
        duracionMs = s.cancion.duracionMs
        propio = videoDeLaTuya(contexto, s.cancion)
      }
      is Sonando.EnLinea -> {
        titulo = s.cancion.titulo
        artista = s.cancion.artista?.takeUnless(::sinArtista)
        duracionMs = s.cancion.duracionMs
        propio = s.cancion.id
      }
    }
    if (propio != null) {
      // Sin internet la app de YouTube dice lo suyo; con internet, se mira si es solo el audio.
      if (!hayInternet || runInterruptible { videos.soloTieneAudio(propio) } != true) return@withContext DondeVer.Video(enlaceDelVideo(propio, posicionMs / 1000))
    }
    if (!hayInternet) return@withContext DondeVer.SinInternet
    val nombre = nombreParaVideo(titulo, artista)
    val texto = consultaDeVideo(nombre)
    val encontrados =
      try {
        runInterruptible { videos.buscar(texto) }
      } catch (e: NoSePudo) {
        return@withContext DondeVer.Busqueda(busquedaDeVideo(texto))
      }
    val v = elVideo(nombre.titulo, nombre.artista, duracionMs, encontrados) ?: return@withContext DondeVer.Busqueda(busquedaDeVideo(texto))
    DondeVer.Video(enlaceDelVideo(v.id, segundoDelVideo(posicionMs, duracionMs, v.duracionMs)))
  }

/** Abre el enlace en la app de YouTube (o en el navegador, si no está). false si nada lo abre. */
fun abrirEnYouTube(contexto: Context, enlace: String): Boolean =
  try {
    contexto.startActivity(Intent(Intent.ACTION_VIEW, enlace.toUri()).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    true
  } catch (e: ActivityNotFoundException) {
    false
  }
