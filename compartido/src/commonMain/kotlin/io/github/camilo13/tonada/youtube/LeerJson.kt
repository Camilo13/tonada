package io.github.camilo13.tonada.youtube

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/*
 * Leer el JSON de YouTube y de Spotify, que cambia sin avisar: lo que no esté, o sea de otro tipo,
 * es null o vacío, y quien lo lee decide si eso es una falla.
 */

/** Lo que hay siguiendo esos nombres, uno dentro de otro. */
fun JsonElement?.en(vararg camino: String): JsonElement? = camino.fold(this) { e, nombre -> (e as? JsonObject)?.get(nombre) }

val JsonElement?.lista: List<JsonElement>
  get() = (this as? JsonArray).orEmpty()

/** El texto, o el número escrito. */
val JsonElement?.texto: String?
  get() = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content

val JsonElement?.numero: Long?
  get() = texto?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }

val JsonElement?.esVerdad: Boolean
  get() = texto == "true"
