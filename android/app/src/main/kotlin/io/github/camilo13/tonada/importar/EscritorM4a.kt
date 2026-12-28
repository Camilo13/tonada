package io.github.camilo13.tonada.importar

import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataOutputStream
import java.io.OutputStream

/**
 * Escribe un .m4a (AAC dentro de MP4) con las tramas tal cual llegan del M4A de YouTube, sin
 * volver a codificar, para los videos que no traen Opus. Adentro van el nombre, el artista y la
 * carátula (las etiquetas de iTunes), que Android, Tonada y cualquier reproductor leen.
 *
 * El de YouTube viene por fragmentos (para ir sonando mientras llega): se pasa a un MP4 de los
 * de siempre, con todo el índice adelante. Por eso hace falta saber antes cuánto mide cada trama
 * ([tamanos]) y cuánto dura ([duraciones], en muestras): se escriben las cabeceras al crear el
 * escritor y después las tramas, en orden, con [escribir].
 *
 * El MediaMuxer de Android también escribe MP4, pero sin etiquetas ni carátula: por eso se arma a
 * mano. No usa nada de Android, para probarlo en el computador.
 */
class EscritorM4a(
  private val salida: OutputStream,
  /** La configuración del AAC (AudioSpecificConfig, la «csd-0» de Android). */
  configuracion: ByteArray,
  frecuencia: Int,
  canales: Int,
  private val tamanos: IntArray,
  duraciones: IntArray,
  etiquetas: List<Pair<String, String>>,
  caratula: ImagenDeCaratula?,
  kbps: Int,
) : Closeable {
  private var escritas = 0

  init {
    require(tamanos.isNotEmpty() && tamanos.size == duraciones.size) { "Sin tramas" }
    require(configuracion.size in 2..64) { "No es una configuración de AAC" }
    require(frecuencia in 8_000..65_535 && canales in 1..8) { "Frecuencia o canales raros" }
    val tipo = armarCaja("ftyp") { texto("M4A "); entero(0x200); texto("M4A "); texto("mp42"); texto("isom") }
    val datos = tamanos.fold(0L) { s, t -> s + t }
    // El índice dice dónde empieza el audio: se arma una vez para medirlo y otra con el lugar justo.
    val medida = indice(configuracion, frecuencia, canales, duraciones, etiquetas, caratula, kbps, 0L)
    val inicio = tipo.size + medida.size + CABECERA_DE_MDAT
    val moov = indice(configuracion, frecuencia, canales, duraciones, etiquetas, caratula, kbps, inicio.toLong())
    check(moov.size == medida.size)
    salida.write(tipo)
    salida.write(moov)
    // «mdat» de 64 bits: así cabe cualquier tamaño y la cabecera mide siempre lo mismo.
    DataOutputStream(salida).run {
      writeInt(1)
      writeBytes("mdat")
      writeLong(datos + CABECERA_DE_MDAT)
    }
  }

  /** La siguiente trama de audio, del tamaño que se dijo. */
  fun escribir(trama: ByteArray) {
    check(escritas < tamanos.size) { "Sobran tramas" }
    check(trama.size == tamanos[escritas]) { "La trama ${escritas + 1} no mide lo que se dijo" }
    salida.write(trama)
    escritas++
  }

  override fun close() {
    check(escritas == tamanos.size) { "Faltan tramas: llegaron $escritas de ${tamanos.size}" }
    salida.flush()
  }

  private fun indice(
    configuracion: ByteArray,
    frecuencia: Int,
    canales: Int,
    duraciones: IntArray,
    etiquetas: List<Pair<String, String>>,
    caratula: ImagenDeCaratula?,
    kbps: Int,
    inicio: Long,
  ): ByteArray {
    val total = duraciones.fold(0L) { s, d -> s + d }
    val bps = kbps.coerceAtLeast(0) * 1000
    return armarCaja("moov") {
      caja("mvhd") {
        completa(0)
        entero(0)
        entero(0)
        entero(frecuencia)
        entero(total.toInt())
        entero(0x00010000)
        corto(0x0100)
        ceros(10)
        matriz()
        ceros(24)
        entero(2)
      }
      caja("trak") {
        caja("tkhd") {
          // Prendida y parte de la película.
          completa(0, 3)
          entero(0)
          entero(0)
          entero(1)
          entero(0)
          entero(total.toInt())
          ceros(8)
          corto(0)
          corto(0)
          corto(0x0100)
          corto(0)
          matriz()
          entero(0)
          entero(0)
        }
        caja("mdia") {
          caja("mdhd") {
            completa(0)
            entero(0)
            entero(0)
            entero(frecuencia)
            entero(total.toInt())
            // «und»: el idioma sin decir.
            corto(0x55C4)
            corto(0)
          }
          caja("hdlr") {
            completa(0)
            entero(0)
            texto("soun")
            ceros(12)
            texto("SoundHandler")
            byte(0)
          }
          caja("minf") {
            caja("smhd") {
              completa(0)
              corto(0)
              corto(0)
            }
            caja("dinf") { caja("dref") { completa(0); entero(1); caja("url ") { completa(0, 1) } } }
            caja("stbl") {
              caja("stsd") {
                completa(0)
                entero(1)
                caja("mp4a") {
                  ceros(6)
                  corto(1)
                  ceros(8)
                  corto(canales)
                  corto(16)
                  corto(0)
                  corto(0)
                  entero(frecuencia shl 16)
                  caja("esds") {
                    completa(0)
                    descriptor(0x03) {
                      corto(1)
                      byte(0)
                      descriptor(0x04) {
                        // AAC (MPEG-4 audio), flujo de audio.
                        byte(0x40)
                        byte(0x15)
                        byte(0)
                        corto(0x1800)
                        entero(bps)
                        entero(bps)
                        descriptor(0x05) { bytes(configuracion) }
                      }
                      descriptor(0x06) { byte(0x02) }
                    }
                  }
                }
              }
              caja("stts") {
                val tramos = tramos(duraciones)
                completa(0)
                entero(tramos.size)
                for ((cuantas, dura) in tramos) {
                  entero(cuantas)
                  entero(dura)
                }
              }
              // Todas las tramas en un solo pedazo, seguidas en el «mdat».
              caja("stsc") {
                completa(0)
                entero(1)
                entero(1)
                entero(tamanos.size)
                entero(1)
              }
              caja("stsz") {
                completa(0)
                entero(0)
                entero(tamanos.size)
                for (t in tamanos) entero(t)
              }
              caja("co64") {
                completa(0)
                entero(1)
                largo(inicio)
              }
            }
          }
        }
      }
      caja("udta") {
        caja("meta") {
          completa(0)
          caja("hdlr") {
            completa(0)
            entero(0)
            texto("mdir")
            texto("appl")
            ceros(8)
            byte(0)
          }
          caja("ilst") {
            for ((clave, valor) in etiquetas) {
              val atomo = ATOMOS[clave] ?: continue
              caja(atomo) { dato(TIPO_UTF8, valor.toByteArray(Charsets.UTF_8)) }
            }
            if (caratula != null) caja("covr") { dato(TIPO_JPEG, caratula.jpeg) }
          }
        }
      }
    }
  }

  /** Las duraciones seguidas que son iguales van juntas (casi todas son de 1024 muestras). */
  private fun tramos(duraciones: IntArray): List<Pair<Int, Int>> {
    val lista = mutableListOf<Pair<Int, Int>>()
    for (d in duraciones) {
      val ultimo = lista.lastOrNull()
      if (ultimo != null && ultimo.second == d) lista[lista.size - 1] = ultimo.first + 1 to d else lista += 1 to d
    }
    return lista
  }

  /** Lo que va dentro de una caja de MP4, que empieza por su tamaño y su nombre. */
  private class Cuerpo {
    val bytes = ByteArrayOutputStream()
    private val datos = DataOutputStream(bytes)

    fun entero(v: Int) = datos.writeInt(v)

    fun largo(v: Long) = datos.writeLong(v)

    fun corto(v: Int) = datos.writeShort(v)

    fun byte(v: Int) = datos.writeByte(v)

    fun bytes(b: ByteArray) = datos.write(b)

    fun texto(t: String) = datos.write(t.toByteArray(Charsets.ISO_8859_1))

    fun ceros(n: Int) = repeat(n) { datos.writeByte(0) }

    /** Versión y banderas de las cajas «completas». */
    fun completa(version: Int, banderas: Int = 0) = entero((version shl 24) or banderas)

    /** La matriz de siempre: sin girar ni estirar. */
    fun matriz() = intArrayOf(0x00010000, 0, 0, 0, 0x00010000, 0, 0, 0, 0x40000000).forEach(::entero)

    fun caja(nombre: String, llenar: Cuerpo.() -> Unit) = bytes(armarCaja(nombre, llenar))

    /** Los descriptores del «esds»: etiqueta, tamaño y contenido. */
    fun descriptor(etiqueta: Int, llenar: Cuerpo.() -> Unit) {
      val dentro = Cuerpo().apply(llenar).bytes.toByteArray()
      require(dentro.size < 0x200000)
      byte(etiqueta)
      // El tamaño en 4 bytes de 7 bits, como lo escriben ffmpeg y Android.
      byte(0x80 or ((dentro.size shr 21) and 0x7F))
      byte(0x80 or ((dentro.size shr 14) and 0x7F))
      byte(0x80 or ((dentro.size shr 7) and 0x7F))
      byte(dentro.size and 0x7F)
      bytes(dentro)
    }

    /** El valor de una etiqueta de iTunes: tipo, idioma (ninguno) y los bytes. */
    fun dato(tipo: Int, valor: ByteArray) =
      caja("data") {
        entero(tipo)
        entero(0)
        bytes(valor)
      }
  }

  private companion object {
    const val CABECERA_DE_MDAT = 16
    const val TIPO_UTF8 = 1
    const val TIPO_JPEG = 13

    /** Las mismas claves que en el .opus, con su nombre en MP4. */
    val ATOMOS = mapOf("TITLE" to "\u00A9nam", "ARTIST" to "\u00A9ART", "ALBUM" to "\u00A9alb", "COMMENT" to "\u00A9cmt")

    fun armarCaja(nombre: String, llenar: Cuerpo.() -> Unit): ByteArray {
      val dentro = Cuerpo().apply(llenar).bytes.toByteArray()
      val nombreEnBytes = nombre.toByteArray(Charsets.ISO_8859_1)
      require(nombreEnBytes.size == 4) { "Nombre de caja raro: $nombre" }
      return ByteArrayOutputStream(dentro.size + 8).also { b ->
        DataOutputStream(b).run {
          writeInt(dentro.size + 8)
          write(nombreEnBytes)
          write(dentro)
        }
      }.toByteArray()
    }
  }
}
