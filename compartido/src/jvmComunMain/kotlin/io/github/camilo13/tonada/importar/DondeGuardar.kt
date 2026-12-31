package io.github.camilo13.tonada.importar

import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.reglas.Formato
import java.io.File
import java.io.IOException
import java.io.OutputStream

/** El audio de un archivo que se bajó, paquete por paquete y sin tocarlo. */
interface PistaDeAudio {
  /** Lo que va antes del audio: la cabecera de Opus o la configuración de AAC. null si no trae. */
  val configuracion: ByteArray?
  val frecuencia: Int
  val canales: Int

  /**
   * Cada paquete, en orden. [tiempoUs] dice cuándo empieza, en millonésimas de segundo: solo si se
   * pregunta, porque en Android es ir por cada uno a otro proceso.
   */
  fun cadaPaquete(hacer: (paquete: ByteArray, tiempoUs: () -> Long) -> Unit)
}

/** Lo que cada aparato hace a su manera para guardar una canción de internet ([DesdeYouTube]). */
interface DondeGuardar {
  /** La carpeta de lo que está de paso. */
  val temporales: File

  fun hayRed(): Boolean

  /** Si caben [bytes] y todavía queda algo libre. */
  fun hayEspacioPara(bytes: Long): Boolean

  /** «5:32 p. m.», como la dice este aparato. */
  fun hora(ms: Long): String

  /**
   * Si el audio de [video] ya sonó en línea, lo deja en [destino] sin bajarlo otra vez. [avance], de
   * 0 a 1, si hay que esperar a que termine de llegar.
   */
  fun copiarLoQueSono(video: String, bytes: Long?, destino: File, avance: (Float) -> Unit, seguir: () -> Boolean): Boolean

  /** La imagen del video, cuadrada y en JPEG, o null si no se pudo abrir. */
  fun caratula(imagen: ByteArray): ImagenDeCaratula?

  /** Abre [archivo] y da su pista de [formato]. Lanza IllegalStateException si no la trae. */
  fun <T> conPista(archivo: File, formato: Formato, leer: (PistaDeAudio) -> T): T

  /**
   * Escribe una canción nueva en la carpeta «Tonada» de la música; mientras se escribe, la
   * biblioteca no la ve. Devuelve cómo reconocerla después en la biblioteca.
   */
  @Throws(IOException::class) suspend fun guardar(nombre: String, formato: Formato, llenar: (OutputStream) -> Unit): (Cancion) -> Boolean

  /** Para el registro del sistema: qué falló, sin nombres ni direcciones. */
  fun anotar(que: String)
}
