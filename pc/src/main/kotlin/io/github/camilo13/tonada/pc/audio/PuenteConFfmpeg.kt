package io.github.camilo13.tonada.pc.audio

import java.io.Closeable
import org.bytedeco.ffmpeg.avformat.AVIOContext
import org.bytedeco.ffmpeg.avformat.Read_packet_Pointer_BytePointer_int
import org.bytedeco.ffmpeg.avformat.Seek_Pointer_long_int
import org.bytedeco.ffmpeg.global.avformat.AVSEEK_FORCE
import org.bytedeco.ffmpeg.global.avformat.AVSEEK_SIZE
import org.bytedeco.ffmpeg.global.avformat.avio_alloc_context
import org.bytedeco.ffmpeg.global.avformat.avio_context_free
import org.bytedeco.ffmpeg.global.avutil.AVERROR_EOF
import org.bytedeco.ffmpeg.global.avutil.av_free
import org.bytedeco.ffmpeg.global.avutil.av_malloc
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.Pointer

private const val PEDAZO = 32 * 1024

/** «No se pudo leer» (EIO), como lo entiende FFmpeg. */
private const val NO_SE_LEYO = -5

/** Le da a FFmpeg los bytes de una [Fuente], como si fuera un archivo. */
internal class PuenteConFfmpeg(private val fuente: Fuente) : Closeable {
  private var donde = 0L
  private val paso = ByteArray(PEDAZO)

  // Los llama FFmpeg desde C: ninguna falla de Java puede salir de aquí.
  private val alLeer =
    object : Read_packet_Pointer_BytePointer_int() {
      override fun call(nada: Pointer?, destino: BytePointer, cuantos: Int): Int =
        try {
          val n = fuente.leer(donde, paso, minOf(cuantos, paso.size))
          if (n < 0) AVERROR_EOF()
          else {
            destino.put(paso, 0, n)
            donde += n
            n
          }
        } catch (_: Throwable) {
          NO_SE_LEYO
        }
    }

  private val alMover =
    object : Seek_Pointer_long_int() {
      override fun call(nada: Pointer?, a: Long, desde: Int): Long =
        try {
          when (desde and AVSEEK_FORCE.inv()) {
            AVSEEK_SIZE -> fuente.total()
            0 -> a.also { donde = it }
            1 -> (donde + a).also { donde = it }
            2 -> (fuente.total() + a).also { donde = it }
            else -> -1
          }
        } catch (_: Throwable) {
          NO_SE_LEYO.toLong()
        }
    }

  val contexto: AVIOContext = avio_alloc_context(BytePointer(av_malloc(PEDAZO.toLong())), PEDAZO, 0, null, alLeer, null, alMover)

  override fun close() {
    // FFmpeg puede haber cambiado su bloque por otro: se suelta el de ahora.
    av_free(contexto.buffer())
    avio_context_free(contexto)
    alLeer.close()
    alMover.close()
  }
}
