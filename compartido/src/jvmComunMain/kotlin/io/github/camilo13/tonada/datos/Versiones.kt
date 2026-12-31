package io.github.camilo13.tonada.datos

import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import io.github.camilo13.tonada.reglas.Publicacion
import io.github.camilo13.tonada.reglas.VersionNueva
import io.github.camilo13.tonada.reglas.versionNueva
import io.github.camilo13.tonada.youtube.leerHasta
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Le pregunta a GitHub qué versiones de Tonada hay publicadas. No manda nada del aparato (ni
 * canciones, ni listas, ni ajustes): solo pide la lista pública de versiones, como cuando se abre
 * la página de Releases.
 * [alFallar]: para anotar por qué no se pudo.
 */
class Versiones(private val alFallar: (Throwable) -> Unit = {}) {
  /**
   * La versión más nueva que [instalada], o null. Sin internet, o si GitHub no responde a
   * tiempo, también null: no se avisa nada. [elegir]: las que le sirven a este aparato.
   */
  suspend fun consultar(instalada: String, elegir: (List<Publicacion>) -> List<Publicacion> = { it }): VersionNueva? =
    withContext(Dispatchers.IO) { runCatching { versionNueva(instalada, elegir(leer())) }.onFailure(alFallar).getOrNull() }

  private fun leer(): List<Publicacion> {
    val conexion = URI(DIRECCION).toURL().openConnection() as HttpURLConnection
    try {
      conexion.connectTimeout = 8_000
      conexion.readTimeout = 8_000
      conexion.useCaches = false
      conexion.setRequestProperty("Accept", "application/vnd.github+json")
      conexion.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
      conexion.setRequestProperty("User-Agent", "Tonada")
      if (conexion.responseCode != HttpURLConnection.HTTP_OK) return emptyList()
      return conexion.inputStream.use { publicacionesDe(String(it.leerHasta(MAXIMO_BYTES), Charsets.UTF_8)) }
    } finally {
      conexion.disconnect()
    }
  }

  private companion object {
    /** Las últimas 20 publicaciones del repositorio (las v1.x de la Tonada vieja también llegan). */
    const val DIRECCION = "https://api.github.com/repos/Camilo13/tonada/releases?per_page=20"
    /** La lista pesa unas decenas de KB; más de 1 MB sería algo raro y no se lee. */
    const val MAXIMO_BYTES = 1 shl 20
  }
}

/** Lo que hace falta de cada publicación de la respuesta de GitHub. */
internal fun publicacionesDe(json: String): List<Publicacion> =
  JsonParser.array().from(json).filterIsInstance<JsonObject>().map { p ->
    Publicacion(
      etiqueta = p.getString("tag_name", ""),
      // Si no dice, se toma como borrador: no se avisa de algo que no se sabe si está publicado.
      borrador = p.getBoolean("draft", true),
      pagina = p.getString("html_url", ""),
      archivos = p.getArray("assets", JsonArray()).filterIsInstance<JsonObject>().map { it.getString("name", "") to it.getString("browser_download_url", "") },
    )
  }
