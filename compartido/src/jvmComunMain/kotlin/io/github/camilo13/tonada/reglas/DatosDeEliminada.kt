package io.github.camilo13.tonada.reglas

import java.io.Reader
import java.io.Writer
import java.util.Properties

/** Se guarda como texto «clave=valor» (Properties), que se lee igual en cualquier versión. */
fun escribirDatos(d: DatosDeEliminada, salida: Writer) {
  val p = Properties()
  p["cancion"] = d.cancionId
  p["titulo"] = d.titulo
  p["artista"] = d.artista
  p["archivo"] = d.nombreArchivo
  p["mime"] = d.mime
  p["carpeta"] = d.carpeta
  p["tamano"] = d.tamano.toString()
  p["duracion"] = d.duracionMs.toString()
  p["eliminada"] = d.eliminadaEn.toString()
  p.store(salida, null)
}

/** null si falta algo: esa no se muestra (y se borra con las vencidas). */
fun leerDatos(entrada: Reader): DatosDeEliminada? {
  val p = Properties()
  try {
    p.load(entrada)
  } catch (e: IllegalArgumentException) {
    return null
  }
  return DatosDeEliminada(
    cancionId = p.getProperty("cancion")?.takeIf { it.isNotBlank() } ?: return null,
    titulo = p.getProperty("titulo") ?: return null,
    artista = p.getProperty("artista") ?: return null,
    nombreArchivo = p.getProperty("archivo")?.takeIf { it.isNotBlank() } ?: return null,
    mime = p.getProperty("mime")?.takeIf { it.startsWith("audio/") } ?: "audio/mpeg",
    carpeta = p.getProperty("carpeta").orEmpty(),
    tamano = p.getProperty("tamano")?.toLongOrNull() ?: return null,
    duracionMs = p.getProperty("duracion")?.toLongOrNull() ?: 0,
    eliminadaEn = p.getProperty("eliminada")?.toLongOrNull() ?: return null,
  )
}
