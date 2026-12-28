package io.github.camilo13.tonada.inicio

import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonParserException
import com.grack.nanojson.JsonWriter
import io.github.camilo13.tonada.youtube.ArtistaEnInternet
import io.github.camilo13.tonada.youtube.EnInternet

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

fun ParaTi.comoJson(): String {
  val w = JsonWriter.string().`object`().value("version", VERSION).value("cuando", cuando)
  w.array("mezclas")
  for (m in mezclas) {
    w.`object`().value("nombre", m.nombre).value("origen", m.origen).value("video", m.video).value("con", m.con)
    canciones(w, "canciones", m.canciones)
    w.end()
  }
  w.end()
  canciones(w, "noTienes", noTienes)
  w.array("parecidos")
  for (p in parecidos) {
    w.`object`().value("nombre", p.artista.nombre).value("url", p.artista.url).value("imagen", p.artista.imagen).value("como", p.como)
    p.artista.suscriptores?.let { w.value("suscriptores", it) }
    w.end()
  }
  w.end()
  w.array("faltan")
  for (f in faltan) {
    w.`object`().value("artista", f.artista).value("tienes", f.tienes)
    canciones(w, "canciones", f.canciones)
    w.end()
  }
  w.end()
  return w.end().done()
}

private fun canciones(w: com.grack.nanojson.JsonStringWriter, nombre: String, lista: List<EnInternet>) {
  w.array(nombre)
  for (c in lista) {
    w.`object`().value("id", c.id).value("titulo", c.titulo).value("artista", c.artista).value("ms", c.duracionMs).value("imagen", c.imagen).end()
  }
  w.end()
}

/** null si está dañado o es de otra versión: entonces se trae de nuevo. */
fun paraTiDeJson(texto: String): ParaTi? =
  try {
    val o = JsonParser.`object`().from(texto)
    if (o.getInt("version", 0) != VERSION) {
      null
    } else {
      ParaTi(
        cuando = o.getLong("cuando", 0),
        mezclas =
          objetos(o.getArray("mezclas")).mapNotNull { m ->
            val video = m.getString("video") ?: return@mapNotNull null
            Mezcla(m.getString("nombre", ""), m.getString("origen", ""), video, m.getString("con"), canciones(m.getArray("canciones")))
          },
        noTienes = canciones(o.getArray("noTienes")),
        parecidos =
          objetos(o.getArray("parecidos")).mapNotNull { p ->
            val nombre = p.getString("nombre") ?: return@mapNotNull null
            val url = p.getString("url") ?: return@mapNotNull null
            val suscriptores = if (p.has("suscriptores")) p.getLong("suscriptores") else null
            Parecido(ArtistaEnInternet(nombre, url, p.getString("imagen"), suscriptores), p.getString("como", ""))
          },
        faltan =
          objetos(o.getArray("faltan")).mapNotNull { f ->
            Falta(f.getString("artista") ?: return@mapNotNull null, f.getInt("tienes", 0), canciones(f.getArray("canciones")))
          },
      )
    }
  } catch (_: JsonParserException) {
    null
  } catch (_: ClassCastException) {
    null
  }

private fun objetos(a: JsonArray?): List<JsonObject> = a?.filterIsInstance<JsonObject>().orEmpty()

private fun canciones(a: JsonArray?): List<EnInternet> =
  objetos(a).mapNotNull { c ->
    val id = c.getString("id") ?: return@mapNotNull null
    EnInternet(id, c.getString("titulo", ""), c.getString("artista"), c.getLong("ms", 0), c.getString("imagen"))
  }
