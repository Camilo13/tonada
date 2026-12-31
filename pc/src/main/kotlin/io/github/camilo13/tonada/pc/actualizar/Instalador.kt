package io.github.camilo13.tonada.pc.actualizar

import io.github.camilo13.tonada.pc.Lugares
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteRecursively
import kotlin.io.path.isExecutable
import kotlin.io.path.isRegularFile

/** Cómo se pone una versión nueva en cada sistema. Una app no puede cambiarse mientras corre: lo hace otro programa cuando se cierra. */
interface Instalador {
  /** Cómo termina el nombre del archivo que se baja. */
  val tipo: String

  /** Deja lista en [en] la que se bajó. NoSirve si no es para este computador. */
  fun preparar(bajada: Path, en: Path)

  /** Espera a que [proceso] termine, instala y, si [abrir], abre la nueva. */
  fun instalarAlCerrarse(bajada: Path, en: Path, abrir: Boolean, proceso: Long = ProcessHandle.current().pid())

  companion object {
    /** Los archivos que publica .github/workflows/apk.yml para el computador. */
    val ARCHIVO = if (Lugares.enWindows) "Tonada-Windows.msi" else "Tonada-Linux.tar.gz"

    /** null si esta Tonada no es la que dejó el instalador (una carpeta suelta, o el código). */
    fun deAqui(): Instalador? {
      val esta = System.getProperty("jpackage.app-path")?.let(Path::of) ?: return null
      return if (Lugares.enWindows) EnWindows(esta).takeIf { esta.parent == Lugares.programaEnWindows } else EnLinux(Lugares.casa).takeIf { it.programa == esta }
    }
  }
}

/** Lo que le pone a su entorno el programa que arranca Tonada: a otra Tonada la confunde. */
private fun ProcessBuilder.sinLoDeEsta() = apply { environment().keys.removeAll { it.startsWith("_JPACKAGE") || it == "LD_LIBRARY_PATH" } }

private fun ProcessBuilder.enSilencio() = redirectInput(ProcessBuilder.Redirect.from(NADA)).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD)

private val NADA = java.io.File(if (Lugares.enWindows) "NUL" else "/dev/null")

/** Con pc/instalar.sh, el mismo que se corre a mano y que viene con cada versión. [casa]: la carpeta de la persona. */
class EnLinux(private val casa: Path, private val entorno: Map<String, String> = emptyMap()) : Instalador {
  override val tipo = "tar.gz"

  /** Donde la deja instalar.sh. */
  val programa: Path = casa.resolve(".local/opt/tonada/bin/Tonada")

  @OptIn(ExperimentalPathApi::class)
  override fun preparar(bajada: Path, en: Path) {
    en.deleteRecursively()
    en.createDirectories()
    if (correr(120, "tar", "-xzf", "$bajada", "-C", "$en") != 0) throw NoSirve("no se pudo descomprimir")
    val nueva = en.resolve("tonada/Tonada/bin/Tonada")
    if (!nueva.isExecutable() || !en.resolve(GUION).isRegularFile()) throw NoSirve("no trae lo que debería")
    // Mejor saber ahora que no arranca, y no cuando ya reemplazó a la que servía.
    if (correr(90, "$nueva", "--comprobar") != 0) throw NoSirve("no arranca en este computador")
  }

  private fun correr(segundos: Long, vararg que: String): Int {
    val p = proceso(*que).start()
    try {
      if (!p.waitFor(segundos, TimeUnit.SECONDS)) return -1
      return p.exitValue()
    } finally {
      p.destroyForcibly()
    }
  }

  private fun proceso(vararg que: String) = ProcessBuilder(*que).sinLoDeEsta().enSilencio().also { it.environment()["HOME"] = "$casa"; it.environment().putAll(entorno) }

  override fun instalarAlCerrarse(bajada: Path, en: Path, abrir: Boolean, proceso: Long) {
    proceso("sh", "-c", RELEVO, "tonada", "$proceso", "${en.resolve(GUION)}", "$en", "$bajada", if (abrir) "$programa" else "").directory(casa.toFile()).start()
  }

  private companion object {
    const val GUION = "tonada/instalar.sh"

    /** Si en medio minuto no se ha cerrado, no toca nada. Si no se pudo instalar, abre la de siempre. */
    val RELEVO =
      """
      trap '' HUP
      n=0
      while kill -0 "$1" 2>/dev/null; do
        n=$((n + 1))
        [ "${'$'}n" -gt 150 ] && exit 1
        sleep 0.2
      done
      sh "$2" && rm -rf "$3" "$4"
      [ -z "$5" ] || exec "$5"
      """
        .trimIndent()
  }
}

/** Con el instalador de Windows, que reemplaza la de antes. [programa]: Tonada.exe. */
class EnWindows(private val programa: Path) : Instalador {
  override val tipo = "msi"

  /** Windows no deja probarla sin instalarla. Si algo sale mal, su instalador deja la que estaba. */
  override fun preparar(bajada: Path, en: Path) = Unit

  override fun instalarAlCerrarse(bajada: Path, en: Path, abrir: Boolean, proceso: Long) {
    val p = ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command", RELEVO).sinLoDeEsta().enSilencio()
    p.environment() += mapOf("TONADA_PROCESO" to "$proceso", "TONADA_MSI" to "$bajada", "TONADA_ABRIR" to if (abrir) "$programa" else "")
    // Si se queda parado en la carpeta de Tonada, Windows no la deja cambiar.
    p.directory(bajada.parent.toFile()).start()
  }

  private companion object {
    /** Los nombres van por el entorno: así ningún espacio ni comilla de una carpeta daña la orden. */
    val RELEVO =
      listOf(
          "Wait-Process -Id \$env:TONADA_PROCESO -Timeout 30 -ErrorAction SilentlyContinue",
          "if (Get-Process -Id \$env:TONADA_PROCESO -ErrorAction SilentlyContinue) { exit 1 }",
          // El Tonada.exe que arrancó a Java termina un instante después.
          "Start-Sleep -Seconds 1",
          "\$msi = [char]34 + \$env:TONADA_MSI + [char]34",
          "\$i = Start-Process msiexec.exe -ArgumentList '/i', \$msi, '/passive', '/norestart' -Wait -PassThru",
          "if (\$i.ExitCode -eq 0) { Remove-Item -LiteralPath \$env:TONADA_MSI }",
          "if (\$env:TONADA_ABRIR) { Start-Process -FilePath \$env:TONADA_ABRIR }",
        )
        .joinToString("; ")
  }
}
