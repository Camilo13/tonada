package io.github.camilo13.tonada.datos

import android.util.Log
import io.github.camilo13.tonada.reglas.Publicacion
import io.github.camilo13.tonada.reglas.VersionNueva
import io.github.camilo13.tonada.reglas.versionNueva
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * Le pregunta a GitHub qué versiones de Tonada hay publicadas. Es lo único de la app que usa
 * internet, y no manda nada del celular (ni canciones, ni listas, ni ajustes): solo pide la
 * lista pública de versiones, como cuando se abre la página de Releases.
 */
class Versiones {
  @Volatile private var buscada = false

  /**
   * Una vez cada vez que se abre la app (las demás, null). Sin internet, o si GitHub no
   * responde a tiempo, también null: no se avisa nada.
   */
  suspend fun buscarNueva(instalada: String): VersionNueva? {
    if (buscada) return null
    buscada = true
    return withContext(Dispatchers.IO) {
      runCatching { versionNueva(instalada, leer()) }
        .onFailure { Log.i(ETIQUETA, "No se pudo ver si hay versión nueva (${it.javaClass.simpleName})") }
        .getOrNull()
    }
  }

  private fun leer(): List<Publicacion> {
    val conexion = URL(DIRECCION).openConnection() as HttpURLConnection
    try {
      conexion.connectTimeout = 8_000
      conexion.readTimeout = 8_000
      conexion.useCaches = false
      conexion.setRequestProperty("Accept", "application/vnd.github+json")
      conexion.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
      conexion.setRequestProperty("User-Agent", "Tonada")
      if (conexion.responseCode != HttpURLConnection.HTTP_OK) return emptyList()
      return conexion.inputStream.use { publicacionesDe(String(leerHasta(it, MAXIMO_BYTES), Charsets.UTF_8)) }
    } finally {
      conexion.disconnect()
    }
  }

  private companion object {
    const val ETIQUETA = "Tonada"
    /** Las últimas 20 publicaciones del repositorio (las v1.x de la Tonada vieja también llegan). */
    const val DIRECCION = "https://api.github.com/repos/Camilo13/tonada/releases?per_page=20"
    /** La lista pesa unas decenas de KB; más de 1 MB sería algo raro y no se lee. */
    const val MAXIMO_BYTES = 1 shl 20
  }
}

/** Lo que hace falta de cada publicación de la respuesta de GitHub. */
private fun publicacionesDe(json: String): List<Publicacion> {
  val lista = JSONArray(json)
  return (0 until lista.length()).mapNotNull { i ->
    val p = lista.optJSONObject(i) ?: return@mapNotNull null
    val archivos = p.optJSONArray("assets")
    Publicacion(
      etiqueta = p.optString("tag_name"),
      // Si no dice, se toma como borrador: no se avisa de algo que no se sabe si está publicado.
      borrador = p.optBoolean("draft", true),
      pagina = p.optString("html_url"),
      archivos =
        (0 until (archivos?.length() ?: 0)).mapNotNull { j ->
          archivos?.optJSONObject(j)?.let { it.optString("name") to it.optString("browser_download_url") }
        },
    )
  }
}

private fun leerHasta(entrada: InputStream, maximo: Int): ByteArray {
  val salida = ByteArrayOutputStream()
  val pedazo = ByteArray(8 * 1024)
  while (true) {
    val n = entrada.read(pedazo)
    if (n < 0) return salida.toByteArray()
    if (salida.size() + n > maximo) throw IOException("La respuesta es demasiado grande")
    salida.write(pedazo, 0, n)
  }
}
