package io.github.camilo13.tonada.inicio

import io.github.camilo13.tonada.datos.EnYouTube
import io.github.camilo13.tonada.datos.EnYouTubeDao

/** Dónde se recuerda cuál video es cada canción tuya y cada una de Spotify (la tabla en_youtube). */
interface IdsDeYouTube {
  suspend fun de(cancionId: String): EnYouTube?

  suspend fun guardar(e: EnYouTube)
}

/** La de verdad: la base. */
class IdsEnLaBase(private val tabla: EnYouTubeDao) : IdsDeYouTube {
  override suspend fun de(cancionId: String) = tabla.de(cancionId)

  override suspend fun guardar(e: EnYouTube) = tabla.guardar(e)
}
