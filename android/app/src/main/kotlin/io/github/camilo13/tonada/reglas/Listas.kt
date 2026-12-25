package io.github.camilo13.tonada.reglas

/** Lo que dice el aviso al agregar canciones a una lista, como en la web (js/componentes.js). */
fun avisoAgregadas(pedidas: Int, nuevas: Int, lista: String): String =
  when {
    nuevas == 0 -> if (pedidas == 1) "Ya estaba en «$lista»" else "Ya estaban en «$lista»"
    pedidas == 1 -> "Agregada a «$lista»"
    else -> "${plural(nuevas, "canción agregada", "canciones agregadas")} a «$lista»"
  }

/** Un nombre que escribió la persona (de una lista, una canción o un artista): vacío no vale. */
fun limpiarNombre(texto: String): String? = texto.trim().takeIf { it.isNotEmpty() }
