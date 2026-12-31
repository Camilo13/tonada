package io.github.camilo13.tonada.iphone.audio

import okio.Buffer
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.use

/**
 * Pasa un .opus a CAF, el envase de Apple, para que el iPhone lo pueda oír. Los paquetes van tal
 * cual: no se vuelve a codificar, así que suena igual y es rápido.
 *
 * Un CAF son bloques con nombre y tamaño: «desc» dice qué sonido es, «chan» los canales, «data» trae
 * los paquetes y «pakt» cuánto mide cada uno. El tamaño de «data» se sabe al final: se deja el hueco y
 * se vuelve a llenarlo.
 */
fun FileSystem.aCaf(opus: Path, caf: Path) {
  delete(caf)
  openReadWrite(caf, mustCreate = true).use { archivo ->
    source(opus).buffer().use { fuente ->
      val ogg = OpusEnOgg(fuente)
      val tabla = Buffer()
      var paquetes = 0L
      var muestras = 0L
      var porPaquete = 0
      var parejos = true
      val muestrasDeCada = ArrayList<Int>()
      val largos = ArrayList<Int>()
      var bytes = 0L

      archivo.sink(CABEZA).buffer().use { salida ->
        while (true) {
          val p = ogg.paquete() ?: break
          val n = muestrasDe(p)
          if (n == 0) continue
          if (paquetes == 0L) porPaquete = n else if (n != porPaquete) parejos = false
          salida.write(p)
          largos += p.size
          muestrasDeCada += n
          bytes += p.size
          muestras += n
          paquetes++
        }
      }
      if (paquetes == 0L) throw IOException("No trae sonido")

      val saltar = ogg.cabeza.saltar.toLong().coerceAtMost(muestras)
      // La última página dice dónde termina de verdad: lo que sobra del último paquete es relleno.
      val seOyen = (ogg.granulo - saltar).takeIf { it in 1..(muestras - saltar) } ?: (muestras - saltar)
      tabla.writeLong(paquetes)
      tabla.writeLong(seOyen)
      tabla.writeInt(saltar.toInt())
      tabla.writeInt((muestras - saltar - seOyen).toInt())
      for (i in largos.indices) {
        tabla.variable(largos[i])
        if (!parejos) tabla.variable(muestrasDeCada[i])
      }

      val cabeza = Buffer()
      cabeza.writeUtf8("caff").writeShort(1).writeShort(0)
      cabeza.writeUtf8("desc").writeLong(32)
      cabeza.writeLong(48_000.0.toRawBits()).writeUtf8("opus").writeInt(0)
      // 0 bytes por paquete: cada uno mide lo suyo, y lo dice la tabla.
      cabeza.writeInt(0).writeInt(if (parejos) porPaquete else 0).writeInt(ogg.cabeza.canales).writeInt(0)
      cabeza.writeUtf8("chan").writeLong(12)
      cabeza.writeInt(if (ogg.cabeza.canales == 1) MONO else ESTEREO).writeInt(0).writeInt(0)
      // Los 4 primeros de «data» son un contador de cambios que nadie usa.
      cabeza.writeUtf8("data").writeLong(bytes + 4).writeInt(0)
      check(cabeza.size == CABEZA) { "La cabeza mide ${cabeza.size}" }
      archivo.write(0, cabeza, cabeza.size)

      val fin = Buffer().writeUtf8("pakt").writeLong(tabla.size)
      fin.writeAll(tabla)
      archivo.write(CABEZA + bytes, fin, fin.size)
    }
  }
}

/** Un número en pedazos de 7 bits, del más grande al más chico; el bit de arriba dice si sigue otro. */
private fun Buffer.variable(n: Int) {
  var pedazos = 1
  while (pedazos < 5 && n ushr (7 * pedazos) != 0) pedazos++
  for (i in pedazos - 1 downTo 0) writeByte((n ushr (7 * i) and 0x7F) or if (i > 0) 0x80 else 0)
}

private const val CABEZA = 8L + 12 + 32 + 12 + 12 + 12 + 4

/** Los nombres que les pone Apple a uno y a dos canales. */
private const val MONO = (100 shl 16) or 1
private const val ESTEREO = (101 shl 16) or 2
