package io.github.camilo13.tonada.pc.audio

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.pc.internet.AudiosEnLinea
import io.github.camilo13.tonada.pc.rutaDe
import io.github.camilo13.tonada.reproductor.Aviso
import io.github.camilo13.tonada.reproductor.Sonido

/** El sonido en el computador: el [Motor], con los archivos de aquí y lo que llega de internet. */
class SonidoDePc(private val audios: AudiosEnLinea, abrirSalida: () -> Salida, avisar: (Aviso) -> Unit) : Sonido {
  private val motor = Motor(abrirSalida, avisar)

  override val posicionMs: Long
    get() = motor.posicionMs

  override val cargando: Boolean
    get() = motor.cargando

  override var volumen: Float by motor::volumen

  override fun abrir(c: Cancion, desdeMs: Long, sonar: Boolean): Int = motor.abrir(rutaDe(c.rutaRelativa, c.nombreArchivo), desdeMs, sonar)

  override fun abrirDeInternet(video: String, desdeMs: Long): Int = motor.abrir({ audios.abrir(video) }, desdeMs, sonar = true)

  override fun prepararDeInternet(video: String) = audios.preparar(video)

  override fun seguir() = motor.seguir()

  override fun pausar() = motor.pausar()

  override fun irA(ms: Long) = motor.irA(ms)

  override fun parar() = motor.parar()

  override fun close() = motor.close()
}
