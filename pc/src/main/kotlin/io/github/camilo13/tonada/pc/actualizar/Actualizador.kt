package io.github.camilo13.tonada.pc.actualizar

import io.github.camilo13.tonada.pc.RESERVA_EN_DISCO
import io.github.camilo13.tonada.reglas.ArchivoPublicado
import io.github.camilo13.tonada.reglas.SUFIJO_A_MEDIAS
import io.github.camilo13.tonada.reglas.VersionNueva
import io.github.camilo13.tonada.reglas.esMasNueva
import io.github.camilo13.tonada.reglas.numerosDe
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.fileSize
import kotlin.io.path.inputStream
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.moveTo
import kotlin.io.path.name
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible

/** En qué va la versión nueva. */
sealed interface Novedad {
  val version: String

  /** Se baja en el navegador: Tonada no está donde la deja el instalador, o la que llegó no sirvió. */
  data class EnLaPagina(override val version: String, val enlace: String) : Novedad

  /** Con un toque se baja y se instala. */
  data class Hay(override val version: String) : Novedad

  /** [parte], de 0 a 1. */
  data class Bajando(override val version: String, val parte: Float) : Novedad

  /** Ya llegó: se revisa que esté bien y que arranque en este computador. */
  data class Revisando(override val version: String) : Novedad

  /** Se instala apenas se cierre Tonada. */
  data class Lista(override val version: String) : Novedad
}

/**
 * La versión nueva, con un toque: se baja mientras la música sigue, se comprueba que sea la que se
 * publicó y se instala cuando Tonada se cierra. Sin ese toque no se baja nada: pesa unos 100 MB.
 * [instalador]: null si Tonada no se puede cambiar sola, y entonces queda el enlace a la página.
 */
class Actualizador(
  private val carpeta: Path,
  private val instalada: String,
  private val instalador: Instalador?,
  private val alcance: CoroutineScope,
  private val esperaMs: Long = 2_000,
  private val avisar: (String) -> Unit,
) {
  private val _novedad = MutableStateFlow<Novedad?>(null)
  val novedad: StateFlow<Novedad?> = _novedad.asStateFlow()

  /** Que la ventana se cierre, para instalar y volver a abrir. */
  val cerrar = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

  @Volatile private var nueva: VersionNueva? = null
  @Volatile private var abrirDespues = false

  /** Al abrir y una vez al día. [consultar]: null si no hay o si no se pudo saber. */
  fun mirar(consultar: suspend () -> VersionNueva?) {
    alcance.launch(Dispatchers.IO) {
      limpiar()
      while (true) {
        consultar()?.let(::alSaber)
        delay(UN_DIA_MS)
      }
    }
  }

  private fun alSaber(v: VersionNueva) {
    // Ya se está trayendo una: se termina con esa.
    if (_novedad.value.let { it is Novedad.Bajando || it is Novedad.Revisando || it is Novedad.Lista }) return
    nueva = v
    _novedad.value = if (instalador != null && v.instalador != null) Novedad.Hay(v.version) else Novedad.EnLaPagina(v.version, v.enlace)
  }

  /** El toque. Queda [Novedad.Lista], o se dice por qué no y se puede intentar otra vez. */
  fun actualizar() {
    val v = nueva ?: return
    val archivo = v.instalador ?: return
    val i = instalador ?: return
    if (!_novedad.compareAndSet(Novedad.Hay(v.version), Novedad.Bajando(v.version, 0f))) return
    alcance.launch(Dispatchers.IO) {
      try {
        val entero = traer(v.version, archivo)
        _novedad.value = Novedad.Revisando(v.version)
        if (huellaDe(entero) != archivo.huella) {
          entero.deleteIfExists()
          throw Danada()
        }
        runInterruptible { i.preparar(entero, preparada()) }
        _novedad.value = Novedad.Lista(v.version)
      } catch (e: NoSirve) {
        System.err.println("Tonada: la ${v.version} no se pudo preparar: ${e.message}")
        _novedad.value = Novedad.EnLaPagina(v.version, v.enlace)
        avisar("Tonada ${v.version} no se pudo instalar sola. Bájala desde su página.")
      } catch (_: Danada) {
        _novedad.value = Novedad.Hay(v.version)
        avisar("Tonada ${v.version} llegó dañada y no se instaló. Toca otra vez para bajarla de nuevo.")
      } catch (_: SinEspacio) {
        _novedad.value = Novedad.Hay(v.version)
        avisar("No hay espacio en el disco para actualizar Tonada.")
      } catch (e: IOException) {
        System.err.println("Tonada: no se pudo bajar la ${v.version}: ${e.message}")
        _novedad.value = Novedad.Hay(v.version)
        avisar("No se pudo bajar Tonada ${v.version}. Revisa el internet y toca otra vez: sigue donde iba.")
      }
    }
  }

  /** Con la versión [Novedad.Lista]: Tonada se cierra, se instala y se abre otra vez. */
  fun abrirLaNueva() {
    if (_novedad.value !is Novedad.Lista) return
    abrirDespues = true
    cerrar.tryEmit(Unit)
  }

  /** Lo último antes de salir. Si ya estaba lista se instala, aunque la hayan cerrado sin tocar el botón. */
  fun alSalir() {
    val v = _novedad.value as? Novedad.Lista ?: return
    try {
      instalador?.instalarAlCerrarse(bajada(v.version), preparada(), abrirDespues)
    } catch (e: IOException) {
      System.err.println("Tonada: no se pudo instalar la ${v.version}: ${e.message}")
    }
  }

  private fun bajada(version: String): Path = carpeta.resolve("Tonada-$version.${instalador?.tipo}")

  private fun preparada(): Path = carpeta.resolve("preparada")

  /** Si el internet se cae, espera un poco y sigue donde iba. Se rinde si no avanza nada en varios intentos. */
  private suspend fun traer(version: String, a: ArchivoPublicado): Path {
    carpeta.createDirectories()
    val entero = bajada(version)
    if (entero.exists()) return entero
    val parte = carpeta.resolve(entero.name + SUFIJO_A_MEDIAS)
    // El instalador, la app ya abierta y la copia que queda instalada.
    if (Files.getFileStore(carpeta).usableSpace < a.bytes * VECES_EN_DISCO + RESERVA_EN_DISCO) throw SinEspacio()
    var enVano = 0
    while (true) {
      val antes = if (parte.exists()) parte.fileSize() else 0
      try {
        runInterruptible { bajar(a, parte) { _novedad.value = Novedad.Bajando(version, it) } }
        return parte.moveTo(entero, overwrite = true)
      } catch (e: IOException) {
        enVano = if (parte.exists() && parte.fileSize() > antes) 0 else enVano + 1
        if (enVano >= INTENTOS) throw e
        delay(esperaMs * (enVano + 1))
      }
    }
  }

  /** Lo que ya no sirve: las versiones instaladas o más viejas, y lo que quedó a medio preparar. */
  @OptIn(ExperimentalPathApi::class)
  private fun limpiar() {
    if (!carpeta.isDirectory()) return
    val actual = numerosDe(instalada) ?: return
    for (f in carpeta.listDirectoryEntries()) {
      val suya = NUESTRA.matchEntire(f.name)?.groupValues?.get(1)?.let(::numerosDe)
      if (suya == null || !esMasNueva(suya, actual)) runCatching { f.deleteRecursively() }
    }
  }

  private companion object {
    const val UN_DIA_MS = 24 * 60 * 60_000L
    const val INTENTOS = 6
    const val VECES_EN_DISCO = 5
    val NUESTRA = Regex("Tonada-(\\d+(?:\\.\\d+)*)\\.(?:tar\\.gz|msi)(?:\\.parte)?")
  }
}

/** La versión llegó, pero no se puede usar aquí. */
class NoSirve(motivo: String) : Exception(motivo)

/** Lo que llegó no es lo que se publicó. */
private class Danada : Exception()

private class SinEspacio : Exception()

internal fun huellaDe(archivo: Path): String {
  val suma = MessageDigest.getInstance("SHA-256")
  archivo.inputStream().use { e ->
    val pedazo = ByteArray(1 shl 16)
    while (true) {
      val n = e.read(pedazo)
      if (n < 0) break
      suma.update(pedazo, 0, n)
    }
  }
  return suma.digest().joinToString("") { "%02x".format(it) }
}
