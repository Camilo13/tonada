package io.github.camilo13.tonada.iphone.audio

import io.github.camilo13.tonada.iphone.enBytes
import io.github.camilo13.tonada.iphone.url
import kotlinx.cinterop.ExperimentalForeignApi
import okio.Path
import platform.AVFoundation.AVMetadataCommonIdentifierAlbumName
import platform.AVFoundation.AVMetadataCommonIdentifierArtist
import platform.AVFoundation.AVMetadataCommonIdentifierArtwork
import platform.AVFoundation.AVMetadataCommonIdentifierTitle
import platform.AVFoundation.AVMetadataIdentifierID3MetadataTrackNumber
import platform.AVFoundation.AVMetadataIdentifieriTunesMetadataTrackNumber
import platform.AVFoundation.AVMetadataItem
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.commonMetadata
import platform.AVFoundation.dataValue
import platform.AVFoundation.duration
import platform.AVFoundation.metadata
import platform.AVFoundation.metadataItemsFromArray
import platform.AVFoundation.numberValue
import platform.AVFoundation.stringValue
import platform.CoreMedia.CMTimeGetSeconds

/** Las de un .mp3, .m4a, .flac o .wav, que las lee Apple. null si el iPhone no lo puede abrir. Se llama fuera del hilo principal: espera al disco. */
@OptIn(ExperimentalForeignApi::class)
fun etiquetasDeApple(ruta: Path): Etiquetas? {
  val audio = AVURLAsset(uRL = ruta.url, options = null)
  val segundos = CMTimeGetSeconds(audio.duration)
  if (segundos.isNaN() || segundos <= 0) return null
  val comunes = audio.commonMetadata
  fun una(de: List<*>, cual: String?): AVMetadataItem? = cual?.let { AVMetadataItem.metadataItemsFromArray(de, filteredByIdentifier = it).firstOrNull() as? AVMetadataItem }
  fun texto(cual: String?) = una(comunes, cual)?.stringValue?.trim()?.ifEmpty { null }
  return Etiquetas(
    titulo = texto(AVMetadataCommonIdentifierTitle),
    artista = texto(AVMetadataCommonIdentifierArtist),
    album = texto(AVMetadataCommonIdentifierAlbumName),
    pista = una(audio.metadata, AVMetadataIdentifierID3MetadataTrackNumber)?.stringValue?.substringBefore('/')?.trim()?.toIntOrNull() ?: una(audio.metadata, AVMetadataIdentifieriTunesMetadataTrackNumber)?.let(::pistaDeItunes),
    duracionMs = (segundos * 1000).toLong(),
    caratula = una(comunes, AVMetadataCommonIdentifierArtwork)?.dataValue?.enBytes(),
  )
}

/** En los .m4a viene como «0 0 0 3 0 12 0 0»: la 3 de 12. */
private fun pistaDeItunes(m: AVMetadataItem): Int? =
  (m.numberValue?.intValue ?: m.dataValue?.enBytes()?.takeIf { it.size >= 4 }?.let { ((it[2].toInt() and 0xff) shl 8) or (it[3].toInt() and 0xff) })?.takeIf { it > 0 }
