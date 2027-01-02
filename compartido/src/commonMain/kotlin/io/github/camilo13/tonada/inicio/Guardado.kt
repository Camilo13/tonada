package io.github.camilo13.tonada.inicio

import io.github.camilo13.tonada.youtube.ArtistaEnInternet
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.en
import io.github.camilo13.tonada.youtube.lista
import io.github.camilo13.tonada.youtube.numero
import io.github.camilo13.tonada.youtube.texto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Una de «Tus mezclas»: la radio de YouTube Music de [video], una canción tuya. */
data class Mezcla(val nombre: String, val origen: String, val video: String, val con: String?, val canciones: List<EnInternet>)

/** «De Jhonny Rivera te faltan 14 · Tienes 6 de sus canciones». */
data class Falta(val artista: String, val tienes: Int, val canciones: List<EnInternet>)

/** Lo que trajo el Inicio con internet la última vez, y cuándo. Se muestra al abrir, sin esperar. */
data class ParaTi(
  val cuando: Long,
  val mezclas: List<Mezcla> = emptyList(),
  val noTienes: List<EnInternet> = emptyList(),
  val parecidos: List<Parecido> = emptyList(),
  val faltan: List<Falta> = emptyList(),
) {
  val vacio: Boolean get() = mezclas.isEmpty() && noTienes.isEmpty() && parecidos.isEmpty() && faltan.isEmpty()

  fun mezcla(video: String): Mezcla? = mezclas.firstOrNull { it.video == video }
}

private const val VERSION = 1

fun ParaTi.comoJson(): String =
  buildJsonObject {
      put("version", VERSION)
      put("cuando", cuando)
      cada("mezclas", mezclas) { m ->
        put("nombre", m.nombre)
        put("origen", m.origen)
        put("video", m.video)
        put("con", m.con)
        canciones("canciones", m.canciones)
      }
      canciones("noTienes", noTienes)
      cada("parecidos", parecidos) { p ->
        put("nombre", p.artista.nombre)
        put("url", p.artista.url)
        put("imagen", p.artista.imagen)
        put("como", p.como)
        // Con su nombre de antes, para leer lo que ya está guardado.
        p.artista.oyentes?.let { put("suscriptores", it) }
      }
      cada("faltan", faltan) { f ->
        put("artista", f.artista)
        put("tienes", f.tienes)
        canciones("canciones", f.canciones)
      }
    }
    .toString()

private fun <T> JsonObjectBuilder.cada(nombre: String, lista: List<T>, escribir: JsonObjectBuilder.(T) -> Unit) {
  putJsonArray(nombre) { for (x in lista) addJsonObject { escribir(x) } }
}

private fun JsonObjectBuilder.canciones(nombre: String, lista: List<EnInternet>) =
  cada(nombre, lista) { c ->
    put("id", c.id)
    put("titulo", c.titulo)
    put("artista", c.artista)
    put("ms", c.duracionMs)
    put("imagen", c.imagen)
  }

/** null si está dañado o es de otra versión: entonces se trae de nuevo. */
fun paraTiDeJson(texto: String): ParaTi? {
  val o =
    try {
      Json.parseToJsonElement(texto)
    } catch (_: IllegalArgumentException) {
      return null
    }
  if (o.en("version").numero != VERSION.toLong()) return null
  return ParaTi(
    cuando = o.en("cuando").numero ?: 0,
    mezclas =
      o.en("mezclas").lista.mapNotNull { m ->
        val video = m.en("video").texto ?: return@mapNotNull null
        Mezcla(m.en("nombre").texto.orEmpty(), m.en("origen").texto.orEmpty(), video, m.en("con").texto, canciones(m.en("canciones")))
      },
    noTienes = canciones(o.en("noTienes")),
    parecidos =
      o.en("parecidos").lista.mapNotNull { p ->
        val nombre = p.en("nombre").texto ?: return@mapNotNull null
        val url = p.en("url").texto ?: return@mapNotNull null
        Parecido(ArtistaEnInternet(nombre, url, p.en("imagen").texto, p.en("suscriptores").numero), p.en("como").texto.orEmpty())
      },
    faltan =
      o.en("faltan").lista.mapNotNull { f ->
        Falta(f.en("artista").texto ?: return@mapNotNull null, f.en("tienes").numero?.toInt() ?: 0, canciones(f.en("canciones")))
      },
  )
}

private fun canciones(a: JsonElement?): List<EnInternet> =
  a.lista.mapNotNull { c ->
    val id = c.en("id").texto ?: return@mapNotNull null
    EnInternet(id, c.en("titulo").texto.orEmpty(), c.en("artista").texto, c.en("ms").numero ?: 0, c.en("imagen").texto)
  }
