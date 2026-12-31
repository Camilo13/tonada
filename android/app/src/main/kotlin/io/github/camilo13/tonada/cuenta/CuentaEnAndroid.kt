package io.github.camilo13.tonada.cuenta

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import io.github.camilo13.tonada.cuenta.google.PermisoDeGoogle
import io.github.camilo13.tonada.datos.ArchivoDeCancion
import io.github.camilo13.tonada.datos.CARPETA_TONADA
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.uriDe
import io.github.camilo13.tonada.importar.guardarEnMusica
import io.github.camilo13.tonada.importar.hayEspacioPara
import io.github.camilo13.tonada.importar.nombreYTamano
import io.github.camilo13.tonada.importar.tipoDeAudio
import io.github.camilo13.tonada.youtube.conDatosMoviles
import io.github.camilo13.tonada.youtube.hayRed
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import okio.IOException
import okio.Path
import okio.Source
import okio.source

/** Música/Tonada: lo que está ahí sube a la cuenta, y ahí queda lo que baja, a la vista de cualquier reproductor. */
class ArchivosDeAndroid(private val contexto: Context) : ArchivosDelAparato {
  override suspend fun esDeTonada(c: Cancion): Boolean = c.carpeta.equals(CARPETA_TONADA, ignoreCase = true)

  override fun abrir(c: Cancion): Source? =
    try {
      c.numero?.let { contexto.contentResolver.openInputStream(uriDe(it)) }?.source()
    } catch (e: FileNotFoundException) {
      null
    } catch (e: SecurityException) {
      // Le quitaron a Tonada el permiso de ver la música.
      null
    }

  override suspend fun comprobarQueCaben(bytes: Long) {
    if (!withContext(Dispatchers.IO) { hayEspacioPara(bytes) }) throw FallaDeCuenta(Motivo.APARATO_LLENO, "No hay espacio en el celular para bajar más música.")
  }

  override suspend fun guardar(cancionId: String, nombre: String, bajado: Path): ArchivoDeCancion =
    withContext(Dispatchers.IO) {
      val archivo = bajado.toFile()
      val numero =
        try {
          guardarEnMusica(contexto, nombre, tipoDeAudio(nombre)) { destino ->
            FileOutputStream(destino.fileDescriptor).buffered(64 * 1024).use { salida -> archivo.inputStream().use { it.copyTo(salida) } }
          }
        } catch (e: SecurityException) {
          throw IOException("Sin permiso para guardar en Música", e)
        } catch (e: IllegalArgumentException) {
          // MediaStore no acepta ese nombre o ese tipo.
          throw IOException("Android no aceptó el archivo", e)
        }
      val (quedo, tamano) = nombreYTamano(contexto, uriDe(numero)) ?: (nombre to archivo.length())
      ArchivoDeCancion(cancionId, numero, "$CARPETA_TONADA/", quedo, tamano, albumId = 0, disponible = true)
    }
}

/**
 * La llave de la cuenta, cifrada. Con qué se cifra lo guarda Android (en su chip de seguridad, si lo
 * hay) y no sale de ahí: ni copiando el archivo se puede leer en otro celular.
 */
class CajaDeAndroid(contexto: Context) : Caja {
  private val archivo = File(contexto.noBackupFilesDir, "cuenta")

  override suspend fun leer(): String? =
    withContext(Dispatchers.IO) {
      if (!archivo.exists()) return@withContext null
      try {
        val todo = archivo.readBytes()
        val c = Cipher.getInstance(CIFRADO).apply { init(Cipher.DECRYPT_MODE, llave(), GCMParameterSpec(128, todo, 0, LARGO_IV)) }
        c.doFinal(todo, LARGO_IV, todo.size - LARGO_IV).decodeToString()
      } catch (e: GeneralSecurityException) {
        // Android perdió la llave (pasa en algunos celulares al restaurarlos): hay que entrar otra vez.
        Log.w(TAG, "No se pudo leer la cuenta: ${e.javaClass.simpleName}")
        archivo.delete()
        null
      } catch (e: IllegalArgumentException) {
        archivo.delete()
        null
      }
    }

  override suspend fun guardar(secreto: String) {
    withContext(Dispatchers.IO) {
      try {
        val c = Cipher.getInstance(CIFRADO).apply { init(Cipher.ENCRYPT_MODE, llave()) }
        archivo.writeBytes(c.iv + c.doFinal(secreto.encodeToByteArray()))
      } catch (e: GeneralSecurityException) {
        throw FallaDeCuenta(Motivo.OTRO, "El celular no pudo guardar la cuenta de forma segura.", e)
      }
    }
  }

  override suspend fun vaciar() {
    withContext(Dispatchers.IO) { archivo.delete() }
  }

  private fun llave(): SecretKey {
    val almacen = KeyStore.getInstance(ALMACEN).apply { load(null) }
    (almacen.getKey(ALIAS, null) as? SecretKey)?.let { return it }
    val como =
      KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ALMACEN).apply { init(como) }.generateKey()
  }

  private companion object {
    const val TAG = "TonadaCuenta"
    const val ALMACEN = "AndroidKeyStore"
    const val ALIAS = "cuenta"
    const val CIFRADO = "AES/GCM/NoPadding"
    const val LARGO_IV = 12
  }
}

/**
 * Entra con el navegador del celular, en una ventana que deja ver a Tonada detrás. Tapada del todo,
 * algunos celulares la congelan a los 5 segundos (visto en un TECNO con Android 14, aun con
 * [ServicioDeEntrada]) y la página de Google se queda cargando hasta que la persona vuelve.
 */
class PuertaDeAndroid(private val contexto: Context) : Puerta {
  /** La ventana de Tonada: la página se abre encima de ella. */
  @Volatile var pantalla: Activity? = null

  private val navegador = PuertaDelNavegador(::abrir, volver = "${contexto.packageName}://cuenta")

  override suspend fun entrar(permiso: PermisoDeGoogle): String {
    ServicioDeEntrada.empezar(contexto)
    try {
      return navegador.entrar(permiso)
    } finally {
      // Ya entró, o se arrepintió: la página se cierra sola.
      withContext(NonCancellable + Dispatchers.Main) { pantalla?.finishActivity(PAGINA) }
    }
  }

  private suspend fun abrir(url: String) =
    withContext(Dispatchers.Main) {
      try {
        val sobre = pantalla
        if (sobre != null) {
          val alto = sobre.resources.displayMetrics.heightPixels * 85 / 100
          val pagina = CustomTabsIntent.Builder().setInitialActivityHeightPx(alto).setShareState(CustomTabsIntent.SHARE_STATE_OFF).build().intent
          // Solo la que se abre esperando un resultado puede ocupar una parte de la pantalla.
          sobre.startActivityForResult(pagina.setData(url.toUri()), PAGINA)
        } else {
          contexto.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
      } catch (e: ActivityNotFoundException) {
        throw IOException("No hay navegador", e)
      }
    }

  private companion object {
    const val PAGINA = 51
  }
}

fun redDe(contexto: Context): Red =
  when {
    !hayRed(contexto) -> Red.NINGUNA
    conDatosMoviles(contexto) == true -> Red.COBRA
    else -> Red.LIBRE
  }

/** «TECNO KL4», como sale en la caja. */
fun nombreDelCelular(): String = if (Build.MODEL.startsWith(Build.MANUFACTURER, ignoreCase = true)) Build.MODEL else "${Build.MANUFACTURER} ${Build.MODEL}"
