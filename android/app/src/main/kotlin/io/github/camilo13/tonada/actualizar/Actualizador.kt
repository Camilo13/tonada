package io.github.camilo13.tonada.actualizar

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import io.github.camilo13.tonada.BuildConfig
import io.github.camilo13.tonada.avisos.Avisos
import io.github.camilo13.tonada.datos.Preferencias
import io.github.camilo13.tonada.datos.Versiones
import io.github.camilo13.tonada.reglas.DatosDeApk
import io.github.camilo13.tonada.reglas.SUFIJO_A_MEDIAS
import io.github.camilo13.tonada.reglas.VersionNueva
import io.github.camilo13.tonada.reglas.esActualizacion
import io.github.camilo13.tonada.reglas.esEnlaceDeApk
import io.github.camilo13.tonada.reglas.nombreDeApk
import io.github.camilo13.tonada.reglas.sobra
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Lo que hay de nuevo: lista para instalar con un toque, o solo el enlace para bajarla. */
sealed interface Novedad {
  val version: String

  data class Lista(override val version: String, val archivo: File) : Novedad

  data class Nueva(override val version: String, val enlace: String) : Novedad
}

/**
 * Las versiones nuevas sin ir a buscarlas: una vez al día (RevisorDiario) y al abrir se le
 * pregunta a GitHub; con Wi-Fi se baja sola la APK, se revisa que sea esta Tonada, más nueva y
 * firmada con la misma llave, y queda «lista» para instalarla con un toque. Instalarla siempre
 * lo decide la persona: Android pregunta, y Tonada se cierra un momento mientras se actualiza.
 * Con datos no se baja nada: se espera al Wi-Fi.
 */
class Actualizador(
  private val contexto: Context,
  private val versiones: Versiones,
  private val preferencias: Preferencias,
  private val avisos: Avisos,
) {
  private val candado = Mutex()

  @Volatile private var revisadaAlAbrir = false

  private val carpeta: File
    get() = File(contexto.cacheDir, CARPETA)

  /** Al abrir la app, una vez (las demás, null): para el aviso de adentro. */
  suspend fun alAbrir(): Novedad? {
    if (revisadaAlAbrir) return null
    revisadaAlAbrir = true
    return revisar()
  }

  /** La de cada día. Avisa con notificación una sola vez por versión (y por si quedó lista). */
  suspend fun deFondo() {
    val n = revisar() ?: return
    val marca = "${n.version}:${if (n is Novedad.Lista) "lista" else "nueva"}"
    // Con datos se espera al Wi-Fi para avisar ya lista; no se avisa dos veces.
    if (n is Novedad.Nueva && esEnlaceDeApk(n.enlace) && preferencias.versionRechazada() != n.version) return
    if (preferencias.versionAvisada() == marca) return
    when (n) {
      is Novedad.Lista -> avisos.versionLista(n.version, instalar(n.archivo))
      is Novedad.Nueva -> avisos.versionNueva(n.version, n.enlace)
    }
    preferencias.marcarVersionAvisada(marca)
  }

  /** El instalador de Android con la APK revisada. Lo abre el toque de la persona. */
  fun instalar(archivo: File): Intent {
    val uri = FileProvider.getUriForFile(contexto, "${contexto.packageName}.archivos", archivo)
    @Suppress("DEPRECATION") // Con este, Android mismo lleva a «Instalar apps desconocidas» si hace falta.
    return Intent(Intent.ACTION_INSTALL_PACKAGE)
      .setDataAndType(uri, TIPO_APK)
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
  }

  /** Si la APK sigue ahí (la caché la puede borrar Android si falta espacio). */
  fun sigue(n: Novedad.Lista) = n.archivo.isFile

  private suspend fun revisar(): Novedad? =
    candado.withLock {
      withContext(Dispatchers.IO) {
        val nueva = versiones.consultar(BuildConfig.VERSION_NAME)
        limpiar(nueva?.version)
        if (nueva == null) return@withContext null
        lista(nueva.version)?.let { return@withContext Novedad.Lista(nueva.version, it) }
        val soloEnlace = Novedad.Nueva(nueva.version, nueva.enlace)
        if (!esEnlaceDeApk(nueva.enlace) || preferencias.versionRechazada() == nueva.version) return@withContext soloEnlace
        if (!conWifi()) {
          RevisorDiario.conWifi(contexto)
          return@withContext soloEnlace
        }
        bajar(nueva) ?: soloEnlace
      }
    }

  /** La APK de esa versión, si ya se bajó y sigue sirviendo. */
  private fun lista(version: String): File? {
    val f = File(carpeta, nombreDeApk(version))
    if (!f.isFile) return null
    if (sirve(f)) return f
    f.delete()
    return null
  }

  private suspend fun bajar(nueva: VersionNueva): Novedad? {
    carpeta.mkdirs()
    val parte = File(carpeta, nombreDeApk(nueva.version) + SUFIJO_A_MEDIAS)
    val final = File(carpeta, nombreDeApk(nueva.version))
    try {
      if (!descargar(nueva.enlace, parte)) return null
    } catch (e: IOException) {
      // Se cortó el Wi-Fi, GitHub no respondió o HiOS congeló la app: lo bajado se queda y la
      // próxima vuelta (en media hora con Wi-Fi, o al abrir) sigue desde ahí.
      Log.i(TAG, "No se pudo bajar la versión nueva (${e.javaClass.simpleName}: ${e.message})")
      RevisorDiario.conWifi(contexto, esperaMs = TimeUnit.MINUTES.toMillis(30))
      return null
    }
    if (!sirve(parte)) {
      // No es esta Tonada (o es «Tonada (prueba)»): no se vuelve a bajar esa versión.
      Log.w(TAG, "La APK de ${nueva.version} no es una actualización de esta app")
      parte.delete()
      preferencias.rechazarVersion(nueva.version)
      return null
    }
    if (!parte.renameTo(final)) {
      parte.delete()
      return null
    }
    return Novedad.Lista(nueva.version, final)
  }

  /**
   * Baja [enlace] en [destino]. Si ya hay un pedazo, le pide a GitHub solo lo que falta (Range):
   * en el TECNO HiOS congela las apps en segundo plano a los pocos segundos, y así cada vuelta
   * avanza un poco. true si quedó entera; IOException si se cortó (lo bajado se queda).
   */
  private fun descargar(enlace: String, destino: File): Boolean {
    val ya = if (destino.isFile) destino.length() else 0L
    val conexion = URL(enlace).openConnection() as HttpURLConnection
    try {
      conexion.connectTimeout = 15_000
      conexion.readTimeout = 30_000
      conexion.instanceFollowRedirects = true
      conexion.setRequestProperty("User-Agent", "Tonada")
      if (ya > 0) conexion.setRequestProperty("Range", "bytes=$ya-")
      val codigo = conexion.responseCode
      if (codigo == RANGO_NO_SIRVE) {
        // Lo que había no corresponde (ya estaba entera, o es de otra APK): desde cero la próxima.
        destino.delete()
        throw IOException("GitHub no tiene lo que faltaba desde el byte $ya")
      }
      // GitHub con problemas: como un corte, se intenta otra vez en un rato.
      if (codigo >= HttpURLConnection.HTTP_INTERNAL_ERROR) throw IOException("GitHub respondió $codigo")
      val sigue = ya > 0 && codigo == HttpURLConnection.HTTP_PARTIAL
      if (codigo != HttpURLConnection.HTTP_OK && !sigue) return false
      val desde = if (sigue) ya else 0L
      val largo = conexion.contentLengthLong
      val total = if (largo >= 0) desde + largo else -1L
      if (total > MAXIMO_BYTES) return false
      var hechos = desde
      conexion.inputStream.use { entrada ->
        FileOutputStream(destino, sigue).use { salida ->
          val pedazo = ByteArray(64 * 1024)
          while (true) {
            val n = entrada.read(pedazo)
            if (n < 0) break
            hechos += n
            if (hechos > MAXIMO_BYTES) {
              destino.delete()
              return false
            }
            salida.write(pedazo, 0, n)
          }
        }
      }
      // Si el internet se cae sin error, llega menos de lo que dijo GitHub: es un corte más.
      if (total >= 0 && hechos < total) throw IOException("Llegaron $hechos de $total bytes")
      return true
    } finally {
      conexion.disconnect()
    }
  }

  /** Si la APK es una actualización de esta app: mismo paquete, más nueva y misma firma. */
  private fun sirve(apk: File): Boolean {
    val pm = contexto.packageManager
    val banderas = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else firmasViejas()
    val deLaApk = pm.getPackageArchiveInfo(apk.path, banderas) ?: return false
    val instalada = pm.getPackageInfo(contexto.packageName, banderas)
    return esActualizacion(datos(deLaApk), datos(instalada))
  }

  @Suppress("DEPRECATION") // Antes de Android 9 no había GET_SIGNING_CERTIFICATES.
  private fun firmasViejas() = PackageManager.GET_SIGNATURES

  private fun datos(p: PackageInfo): DatosDeApk {
    val firmas =
      if (Build.VERSION.SDK_INT >= 28) {
        p.signingInfo?.apkContentsSigners
      } else {
        @Suppress("DEPRECATION")
        p.signatures
      }
    val huellas = firmas.orEmpty().map { f -> MessageDigest.getInstance("SHA-256").digest(f.toByteArray()).joinToString("") { "%02x".format(it) } }
    return DatosDeApk(p.packageName, PackageInfoCompat.getLongVersionCode(p), huellas.toSet())
  }

  /**
   * Las de versiones ya instaladas (o más viejas) y, si se sabe cuál es la nueva, las de otras
   * versiones. Lo que va bajando de la nueva se queda, para seguir desde ahí.
   */
  private fun limpiar(vigente: String?) {
    val suyas = vigente?.let { setOf(nombreDeApk(it), nombreDeApk(it) + SUFIJO_A_MEDIAS) }
    carpeta.listFiles()?.forEach { f ->
      if (sobra(f.name, BuildConfig.VERSION_NAME) || (suyas != null && f.name !in suyas)) f.delete()
    }
  }

  /** Wi-Fi (o cualquier red que no se cobre por lo que se baja). */
  private fun conWifi(): Boolean {
    val red = contexto.getSystemService(ConnectivityManager::class.java) ?: return false
    return red.activeNetwork != null && !red.isActiveNetworkMetered
  }

  private companion object {
    const val TAG = "TonadaVersiones"
    const val CARPETA = "versiones"
    const val TIPO_APK = "application/vnd.android.package-archive"
    /** 416: lo que se pidió desde la mitad no existe. */
    const val RANGO_NO_SIRVE = 416
    /** La APK pesa unos 4 MB; más de 64 sería algo raro. */
    const val MAXIMO_BYTES = 64L shl 20
  }
}
