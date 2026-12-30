package io.github.camilo13.tonada.datos

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import io.github.camilo13.tonada.importar.guardarEnMusica
import io.github.camilo13.tonada.importar.hayEspacioPara
import io.github.camilo13.tonada.importar.nombreYTamano
import io.github.camilo13.tonada.importar.tipoDeAudio
import io.github.camilo13.tonada.reglas.DatosDeEliminada
import io.github.camilo13.tonada.reglas.escribirDatos
import io.github.camilo13.tonada.reglas.leerDatos
import io.github.camilo13.tonada.reglas.vencida
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/** Una canción eliminada que todavía se puede recuperar: sus datos y su carpeta en la papelera. */
data class Eliminada(val datos: DatosDeEliminada, val carpeta: File) {
  val audio: File
    get() = File(carpeta, AUDIO)
}

/** La copia hecha antes de borrar el original. Sin [carpeta] es «eliminar del todo». */
class Copia internal constructor(val cancion: Cancion, internal val numero: Long, internal val carpeta: File?, internal val mime: String) {
  /** Si se guardó para la semana (y entonces hay «Deshacer»). */
  val guardada: Boolean
    get() = carpeta != null
}

sealed interface Copiado {
  data class Lista(val copia: Copia) : Copiado

  /** No cabe la copia: la persona decide si la elimina del todo. */
  data object SinEspacio : Copiado

  data object NoSePudo : Copiado
}

sealed interface Borrado {
  data object Listo : Borrado

  /** El archivo no es de Tonada: Android le pregunta a la persona con este permiso. */
  data class Pedir(val permiso: IntentSender) : Borrado

  data object NoSePudo : Borrado
}

/**
 * La papelera de Tonada. Al eliminar, el audio se copia aquí (en los archivos de la app, que
 * nadie más ve) y se borra el del celular. Una semana después se borra del todo. Al recuperar,
 * vuelve a Música/Tonada y su fila de la base se apunta al archivo nuevo: conserva el ♥, las
 * escuchas y sus puestos en las listas.
 */
class Papelera(private val contexto: Context, private val biblioteca: Biblioteca) {
  private val raiz = File(contexto.filesDir, "papelera")

  private val ahora = MutableStateFlow<List<Eliminada>>(emptyList())

  /** Las que se pueden recuperar, la más reciente primero. */
  val eliminadas: StateFlow<List<Eliminada>> = ahora

  /** Al abrir y una vez al día: borra del todo las de hace una semana y lo que quedó a medias. */
  suspend fun purgar() =
    withContext(Dispatchers.IO) {
      val hoy = System.currentTimeMillis()
      raiz.listFiles()?.forEach { carpeta ->
        val d = leer(carpeta)
        // Sin datos: una que se estaba eliminando y no terminó. Se espera una hora, por si
        // Android todavía le está preguntando a la persona.
        val aMedias = d == null && hoy - carpeta.lastModified() > TimeUnit.HOURS.toMillis(1)
        if (aMedias || (d != null && vencida(d.eliminadaEn, hoy))) carpeta.deleteRecursively()
      }
      ahora.value = todas()
    }

  /** Primero la copia, para no perder nada aunque falle lo que sigue. */
  suspend fun copiar(c: Cancion): Copiado =
    withContext(Dispatchers.IO) {
      val numero = c.numero ?: return@withContext Copiado.NoSePudo
      if (!hayEspacioPara(c.tamano)) return@withContext Copiado.SinEspacio
      val carpeta = File(raiz, c.id)
      carpeta.deleteRecursively()
      try {
        if (!carpeta.mkdirs()) throw IOException("No se pudo crear la carpeta")
        val entrada = contexto.contentResolver.openInputStream(uriDe(numero)) ?: throw IOException("No se pudo abrir")
        entrada.use { e -> File(carpeta, AUDIO).outputStream().use { e.copyTo(it) } }
        Copiado.Lista(Copia(c, numero, carpeta, mimeDe(numero, c.nombreArchivo)))
      } catch (e: IOException) {
        Log.w(TAG, "No se pudo copiar a la papelera: ${e.javaClass.simpleName}")
        carpeta.deleteRecursively()
        if (!hayEspacioPara(c.tamano)) Copiado.SinEspacio else Copiado.NoSePudo
      } catch (e: SecurityException) {
        carpeta.deleteRecursively()
        Copiado.NoSePudo
      }
    }

  /** Para eliminarla del todo, sin copia (no había espacio y la persona dijo que sí). */
  fun sinCopia(c: Cancion): Copia? = c.numero?.let { Copia(c, it, null, "") }

  /** Borra el archivo del celular. Si no es de Tonada, Android pide permiso. */
  suspend fun borrar(copia: Copia): Borrado =
    withContext(Dispatchers.IO) {
      val uri = uriDe(copia.numero)
      val resolver = contexto.contentResolver
      try {
        // Hasta Android 9, MediaStore solo lo olvida: el archivo se queda y la canción volvería a salir.
        if (Build.VERSION.SDK_INT < 29 && rutaVieja(uri)?.let { it.exists() && !it.delete() } == true) return@withContext Borrado.NoSePudo
        resolver.delete(uri, null, null)
        when {
          !existe(uri) -> Borrado.Listo
          Build.VERSION.SDK_INT >= 30 -> Borrado.Pedir(MediaStore.createDeleteRequest(resolver, listOf(uri)).intentSender)
          else -> Borrado.NoSePudo
        }
      } catch (e: SecurityException) {
        when {
          Build.VERSION.SDK_INT >= 30 -> Borrado.Pedir(MediaStore.createDeleteRequest(resolver, listOf(uri)).intentSender)
          Build.VERSION.SDK_INT == 29 && e is RecoverableSecurityException -> Borrado.Pedir(e.userAction.actionIntent.intentSender)
          else -> Borrado.NoSePudo
        }
      }
    }

  /** Dónde está el archivo de verdad. Solo sirve hasta Android 9; después, las apps no usan rutas. */
  private fun rutaVieja(uri: Uri): File? =
    contexto.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0)?.let(::File) else null }

  /** Después de que la persona le dijo que sí a Android: si ya no está, se borró. */
  suspend fun despuesDelPermiso(copia: Copia): Boolean =
    withContext(Dispatchers.IO) {
      val uri = uriDe(copia.numero)
      // En Android 10 el permiso es para volver a intentarlo; desde el 11 Android ya la borró.
      if (Build.VERSION.SDK_INT == 29) runCatching { contexto.contentResolver.delete(uri, null, null) }
      !existe(uri)
    }

  /** Ya se borró: queda en la papelera con la fecha de hoy, y la biblioteca se pone al día. */
  suspend fun terminar(copia: Copia) {
    withContext(Dispatchers.IO) {
      copia.carpeta?.let { carpeta ->
        val c = copia.cancion
        val d = DatosDeEliminada(c.id, c.titulo, c.artista, c.nombreArchivo, copia.mime, c.rutaRelativa, c.tamano, c.duracionMs, System.currentTimeMillis())
        try {
          File(carpeta, DATOS).writer(Charsets.UTF_8).use { escribirDatos(d, it) }
        } catch (e: IOException) {
          Log.w(TAG, "No se pudo guardar en la papelera: ${e.javaClass.simpleName}")
        }
      }
      ahora.value = todas()
    }
    biblioteca.sincronizar()
  }

  /** La persona dijo que no (o no se pudo borrar): la copia sobra. */
  suspend fun descartar(copia: Copia) =
    withContext(Dispatchers.IO) {
      copia.carpeta?.deleteRecursively()
      Unit
    }

  /** Vuelve a Música/Tonada. false si no hay espacio o la copia ya no está. */
  suspend fun recuperar(cancionId: String): Boolean {
    val e = ahora.value.firstOrNull { it.datos.cancionId == cancionId } ?: return false
    val d = e.datos
    val listo =
      withContext(Dispatchers.IO) {
        if (!e.audio.isFile || !hayEspacioPara(d.tamano)) return@withContext false
        try {
          // Sin sincronizar mientras tanto: si no, el archivo nuevo entraría como otra canción.
          biblioteca.sinSincronizar {
            val numero =
              guardarEnMusica(contexto, d.nombreArchivo, d.mime) { destino ->
                FileOutputStream(destino.fileDescriptor).buffered(64 * 1024).use { salida -> e.audio.inputStream().use { it.copyTo(salida) } }
              }
            val (nombre, tamano) = nombreYTamano(contexto, uriDe(numero)) ?: (d.nombreArchivo to d.tamano)
            biblioteca.apuntar(d.cancionId, numero, "$CARPETA_TONADA/", nombre, tamano)
          }
          e.carpeta.deleteRecursively()
          true
        } catch (ex: IOException) {
          Log.w(TAG, "No se pudo recuperar: ${ex.javaClass.simpleName}")
          false
        } catch (ex: SecurityException) {
          Log.w(TAG, "Sin permiso para recuperar")
          false
        }
      }
    ahora.value = withContext(Dispatchers.IO) { todas() }
    if (listo) biblioteca.sincronizar()
    return listo
  }

  private fun todas(): List<Eliminada> =
    raiz.listFiles().orEmpty().mapNotNull { carpeta -> leer(carpeta)?.let { Eliminada(it, carpeta) } }.sortedByDescending { it.datos.eliminadaEn }

  private fun leer(carpeta: File): DatosDeEliminada? {
    val datos = File(carpeta, DATOS)
    if (!datos.isFile || !File(carpeta, AUDIO).isFile) return null
    return try {
      datos.reader(Charsets.UTF_8).use(::leerDatos)
    } catch (e: IOException) {
      null
    }
  }

  private fun existe(uri: Uri): Boolean =
    try {
      contexto.contentResolver.query(uri, arrayOf(MediaStore.Audio.Media._ID), null, null, null)?.use { it.count > 0 } ?: false
    } catch (e: RuntimeException) {
      false
    }

  /** El tipo que dice Android o, si no dice, el de la extensión. */
  private fun mimeDe(numero: Long, nombreArchivo: String): String {
    val dicho =
      try {
        contexto.contentResolver.query(uriDe(numero), arrayOf(MediaStore.Audio.Media.MIME_TYPE), null, null, null)?.use { c ->
          if (c.moveToFirst()) c.getString(0) else null
        }
      } catch (e: RuntimeException) {
        null
      }
    if (dicho != null && dicho.startsWith("audio/")) return dicho
    return tipoDeAudio(nombreArchivo)
  }

  private companion object {
    const val TAG = "TonadaPapelera"
  }
}

private const val AUDIO = "audio"
private const val DATOS = "datos.properties"
