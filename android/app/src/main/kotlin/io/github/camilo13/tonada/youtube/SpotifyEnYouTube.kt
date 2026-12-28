package io.github.camilo13.tonada.youtube

import io.github.camilo13.tonada.datos.EnYouTube
import io.github.camilo13.tonada.inicio.IdsDeYouTube
import io.github.camilo13.tonada.reglas.consultaDeSpotify
import io.github.camilo13.tonada.reglas.idDeSpotify
import io.github.camilo13.tonada.reglas.laDeYouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Encuentra en YouTube Music cada canción de Spotify y lo recuerda en la base (la tabla
 * en_youtube, con la llave «sp:» y el id de Spotify): una búsqueda por canción, solo cuando hace
 * falta (al sonar o al guardarla), y nunca dos a la vez.
 */
class SpotifyEnYouTube(
  private val buscar: (String) -> List<EnInternet>,
  private val ids: IdsDeYouTube,
  private val enPausa: () -> Boolean,
  private val reloj: () -> Long = System::currentTimeMillis,
  private val respiro: Long = RESPIRO_MS,
) {
  private val turno = Mutex()
  private var ultima = 0L

  private val encontradasAhora = MutableStateFlow<Map<String, String>>(emptyMap())

  /** Las de Spotify ya encontradas (su id → el del video): la página marca la que suena. */
  val encontradas: StateFlow<Map<String, String>> = encontradasAhora

  /**
   * La misma canción en YouTube, con el nombre y el artista de Spotify (son los oficiales), o null
   * si no está. Si una no se encontró, se vuelve a buscar al mes.
   *
   * @throws NoSePudo si no hay internet, si YouTube pidió una pausa o si cambió algo.
   */
  suspend fun video(c: CancionDeSpotify): EnInternet? {
    val llave = idDeSpotify(c.id)
    val guardado = ids.de(llave)
    if (guardado?.video != null) return comoEnInternet(c, guardado.video, null).also { anotar(c, it) }
    if (guardado != null && reloj() - guardado.buscada in 0 until VOLVER_A_BUSCAR_MS) return null
    if (enPausa()) throw NoSePudo(Motivo.ROBOT)
    val resultados =
      turno.withLock {
        val espera = ultima + respiro - reloj()
        if (espera > 0) delay(espera)
        try {
          runInterruptible(Dispatchers.IO) { buscar(consultaDeSpotify(c)) }
        } finally {
          ultima = reloj()
        }
      }
    val la = laDeYouTube(c, resultados)
    ids.guardar(EnYouTube(llave, la?.id, reloj()))
    return la?.let { comoEnInternet(c, it.id, it.imagen) }?.also { anotar(c, it) }
  }

  private fun anotar(c: CancionDeSpotify, e: EnInternet) = encontradasAhora.update { it + (c.id to e.id) }

  /** Lo que ya se encontró, sin buscar: para marcar las filas y para «Reintentar». */
  suspend fun yaEncontrado(c: CancionDeSpotify): EnInternet? = ids.de(idDeSpotify(c.id))?.video?.let { comoEnInternet(c, it, null) }?.also { anotar(c, it) }

  private fun comoEnInternet(c: CancionDeSpotify, video: String, imagen: String?) =
    EnInternet(video, c.titulo, c.artista, c.duracionMs, c.imagen ?: imagen ?: "https://i.ytimg.com/vi/$video/hqdefault.jpg")

  private companion object {
    /** Entre una búsqueda y otra: lo que se le pide a YouTube va espaciado. */
    const val RESPIRO_MS = 1_200L
    const val VOLVER_A_BUSCAR_MS = 30L * 24 * 60 * 60 * 1000
  }
}
