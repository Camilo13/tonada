package io.github.camilo13.tonada.pc.sistema

import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Las teclas de música en Windows, aunque la ventana esté atrás. Se le piden a Windows una por una:
 * si otro programa ya tiene alguna, esa se le deja. [alTocar] se llama desde otro hilo.
 */
class TeclasDeWindows(private val alTocar: (Accion) -> Unit) : Closeable {
  enum class Accion(internal val tecla: Int) {
    SIGUIENTE(0xB0),
    ANTERIOR(0xB1),
    PARAR(0xB2),
    PLAY_PAUSA(0xB3),
  }

  @Suppress("FunctionName")
  private interface Usuario : StdCallLibrary {
    fun RegisterHotKey(ventana: Pointer?, id: Int, con: Int, tecla: Int): Boolean

    fun UnregisterHotKey(ventana: Pointer?, id: Int): Boolean

    fun PeekMessageW(mensaje: Pointer, ventana: Pointer?, desde: Int, hasta: Int, quitar: Int): Boolean

    fun GetMessageW(mensaje: Pointer, ventana: Pointer?, desde: Int, hasta: Int): Int

    fun PostThreadMessageW(hilo: Int, mensaje: Int, w: Pointer?, l: Pointer?): Boolean
  }

  @Suppress("FunctionName")
  private interface Nucleo : StdCallLibrary {
    fun GetCurrentThreadId(): Int
  }

  private val usuario = abrir("user32", Usuario::class.java)
  private val nucleo = abrir("kernel32", Nucleo::class.java)
  private val listo = CountDownLatch(1)

  @Volatile private var hilo = 0

  /** Cuántas dejó Windows. */
  @Volatile
  var cuantas = 0
    private set

  // Las teclas le llegan al hilo que las pidió.
  private val oye = thread(name = "Tonada: teclas", isDaemon = true, block = ::oir)

  init {
    if (!listo.await(5, TimeUnit.SECONDS)) throw IOException("Windows no respondió")
  }

  private fun oir() {
    // Un MSG de 64 bits: la ventana (8 bytes), el mensaje (4, más 4 de relleno), wParam (8), lParam (8) y lo demás.
    val mensaje = Memory(64)
    // Con esto Windows le abre la fila de mensajes a este hilo.
    usuario.PeekMessageW(mensaje, null, 0, 0, 0)
    hilo = nucleo.GetCurrentThreadId()
    val mias = Accion.entries.filter { usuario.RegisterHotKey(null, it.ordinal + 1, SIN_REPETIR, it.tecla) }
    cuantas = mias.size
    listo.countDown()
    while (usuario.GetMessageW(mensaje, null, 0, 0) > 0) {
      if (mensaje.getInt(8) == TECLA) Accion.entries.getOrNull(mensaje.getLong(16).toInt() - 1)?.let(alTocar)
    }
    mias.forEach { usuario.UnregisterHotKey(null, it.ordinal + 1) }
  }

  /** Como si se tocara la tecla: para las pruebas. */
  internal fun tocar(a: Accion) = usuario.PostThreadMessageW(hilo, TECLA, Pointer.createConstant(a.ordinal + 1L), null)

  override fun close() {
    usuario.PostThreadMessageW(hilo, SALIR, null, null)
    oye.join(1_000)
  }

  private companion object {
    const val TECLA = 0x0312
    const val SALIR = 0x0012
    const val SIN_REPETIR = 0x4000

    fun <T : Library> abrir(cual: String, forma: Class<T>): T =
      try {
        Native.load(cual, forma, W32APIOptions.DEFAULT_OPTIONS)
      } catch (e: LinkageError) {
        throw IOException(e)
      }
  }
}
