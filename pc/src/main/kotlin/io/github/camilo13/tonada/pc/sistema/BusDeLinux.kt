package io.github.camilo13.tonada.pc.sistema

import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Un valor que lleva adentro de qué tipo es, con la letra de D-Bus: `Variante("s", "hola")`. */
data class Variante(val firma: String, val valor: Any)

/** Un mensaje de D-Bus. [cuerpo] trae un valor por cada tipo de [firma]. */
class Mensaje(
  val tipo: Int,
  val serie: Int = 0,
  val ruta: String? = null,
  val interfaz: String? = null,
  val miembro: String? = null,
  val error: String? = null,
  val respondeA: Int? = null,
  val destino: String? = null,
  val remitente: String? = null,
  val firma: String = "",
  val cuerpo: List<Any> = emptyList(),
  val sinRespuesta: Boolean = false,
) {
  companion object {
    const val LLAMADA = 1
    const val RESPUESTA = 2
    const val ERROR = 3
    const val SENAL = 4
  }
}

/**
 * Lo justo de D-Bus, que es como se hablan los programas en Linux: con esto el escritorio ve lo que
 * suena y manda las teclas de música, aunque la ventana esté atrás. Va hecho aquí porque es poco, y
 * así la app no carga otra biblioteca. El protocolo: https://dbus.freedesktop.org/doc/dbus-specification.html
 *
 * [atender]: lo que se responde a cada llamada, o null si no se conoce.
 */
class BusDeLinux(direccion: Path, private val atender: (Mensaje) -> Mensaje?) : Closeable {
  private val canal = SocketChannel.open(StandardProtocolFamily.UNIX)
  private val series = AtomicInteger()
  private val esperando = ConcurrentHashMap<Int, CompletableFuture<Mensaje>>()

  init {
    try {
      canal.connect(UnixDomainSocketAddress.of(direccion))
      presentarse()
    } catch (e: Exception) {
      canal.close()
      throw e as? IOException ?: IOException(e)
    }
    thread(name = "Tonada: D-Bus", isDaemon = true, block = ::escuchar)
    llamar(BUS, "/org/freedesktop/DBus", BUS, "Hello")
  }

  /** Desde aquí los demás programas la encuentran por [nombre]. */
  fun llamarse(nombre: String) {
    val r = llamar(BUS, "/org/freedesktop/DBus", BUS, "RequestName", "su", listOf(nombre, SIN_FILA)).cuerpo.first()
    if (r != NOMBRE_NUESTRO) throw IOException("Otro programa ya se llama $nombre")
  }

  /** Le pide algo a otro programa y espera lo que diga. No se puede desde [atender]. */
  fun llamar(destino: String, ruta: String, interfaz: String, miembro: String, firma: String = "", cuerpo: List<Any> = emptyList()): Mensaje {
    val serie = series.incrementAndGet()
    val espera = CompletableFuture<Mensaje>()
    esperando[serie] = espera
    try {
      mandar(Mensaje(Mensaje.LLAMADA, serie, ruta, interfaz, miembro, destino = destino, firma = firma, cuerpo = cuerpo))
      val r = espera.get(ESPERA_S, TimeUnit.SECONDS)
      if (r.tipo == Mensaje.ERROR) throw IOException("$miembro: ${r.error} ${r.cuerpo.firstOrNull() ?: ""}")
      return r
    } catch (e: TimeoutException) {
      throw IOException("$miembro no respondió", e)
    } catch (e: ExecutionException) {
      throw IOException(e.cause)
    } finally {
      esperando.remove(serie)
    }
  }

  fun senal(ruta: String, interfaz: String, miembro: String, firma: String, cuerpo: List<Any>) =
    mandar(Mensaje(Mensaje.SENAL, series.incrementAndGet(), ruta, interfaz, miembro, firma = firma, cuerpo = cuerpo))

  private fun mandar(m: Mensaje) {
    val b = ByteBuffer.wrap(aBytes(m))
    synchronized(series) { while (b.hasRemaining()) canal.write(b) }
  }

  override fun close() = canal.close()

  /** El sistema ya sabe de quién es la conexión: solo hay que decir el número de la persona. */
  private fun presentarse() {
    val persona = Files.getAttribute(Path.of("/proc/self"), "unix:uid").toString()
    escribirLinea("\u0000AUTH EXTERNAL ${persona.encodeToByteArray().toHexString()}\r\n")
    val linea = StringBuilder()
    while (!linea.endsWith("\r\n")) linea.append(leer(1).get().toInt().toChar())
    if (!linea.startsWith("OK ")) throw IOException("D-Bus no dejó entrar: ${linea.trim()}")
    escribirLinea("BEGIN\r\n")
  }

  private fun escribirLinea(texto: String) {
    val b = ByteBuffer.wrap(texto.encodeToByteArray())
    while (b.hasRemaining()) canal.write(b)
  }

  private fun leer(cuantos: Int): ByteBuffer {
    val b = ByteBuffer.allocate(cuantos)
    while (b.hasRemaining()) if (canal.read(b) < 0) throw EOFException("Se cerró D-Bus")
    return b.flip()
  }

  private fun escuchar() {
    try {
      while (true) recibir(leerMensaje(::leer))
    } catch (e: Exception) {
      // Se cerró Tonada o la sesión, o llegó algo que no se entiende: sin teclas, pero la app sigue.
      canal.close()
      esperando.values.forEach { it.completeExceptionally(e) }
    }
  }

  private fun recibir(m: Mensaje) {
    when (m.tipo) {
      Mensaje.RESPUESTA,
      Mensaje.ERROR -> esperando.remove(m.respondeA)?.complete(m)
      Mensaje.LLAMADA -> {
        val r = atender(m) ?: Mensaje(Mensaje.ERROR, error = "org.freedesktop.DBus.Error.UnknownMethod")
        if (!m.sinRespuesta) mandar(Mensaje(r.tipo, series.incrementAndGet(), error = r.error, respondeA = m.serie, destino = m.remitente, firma = r.firma, cuerpo = r.cuerpo))
      }
    }
  }

  companion object {
    private const val BUS = "org.freedesktop.DBus"
    private const val ESPERA_S = 5L
    private const val SIN_FILA = 4
    private const val NOMBRE_NUESTRO = 1

    /** Dónde está el de la sesión: lo dice DBUS_SESSION_BUS_ADDRESS y, si no, su sitio de siempre. */
    fun direccion(variable: String? = System.getenv("DBUS_SESSION_BUS_ADDRESS"), deLaSesion: String? = System.getenv("XDG_RUNTIME_DIR")): Path? =
      variable?.split(';')?.firstNotNullOfOrNull { Regex("unix:(?:.*,)?path=([^,]+).*").matchEntire(it)?.groupValues?.get(1) }?.let { Path.of(sinPorcentajes(it)) }
        ?: deLaSesion?.let { Path.of(it, "bus") }?.takeIf(Files::exists)

    private fun sinPorcentajes(texto: String) = Regex("%([0-9a-fA-F]{2})").replace(texto) { it.groupValues[1].toInt(16).toChar().toString() }
  }
}

// ---------- Cómo se escribe y se lee un mensaje ----------

private const val VERSION_DEL_PROTOCOLO: Byte = 1
private const val NO_ESPERA_RESPUESTA = 1
private const val MAXIMO = 1 shl 20

internal fun aBytes(m: Mensaje): ByteArray {
  val cuerpo = Escritor()
  tipos(m.firma).forEachIndexed { i, tipo -> cuerpo.poner(tipo, m.cuerpo[i]) }
  val campos =
    listOfNotNull(
      m.ruta?.let { listOf<Any>(1.toByte(), Variante("o", it)) },
      m.interfaz?.let { listOf<Any>(2.toByte(), Variante("s", it)) },
      m.miembro?.let { listOf<Any>(3.toByte(), Variante("s", it)) },
      m.error?.let { listOf<Any>(4.toByte(), Variante("s", it)) },
      m.respondeA?.let { listOf<Any>(5.toByte(), Variante("u", it)) },
      m.destino?.let { listOf<Any>(6.toByte(), Variante("s", it)) },
      m.firma.takeIf { it.isNotEmpty() }?.let { listOf<Any>(8.toByte(), Variante("g", it)) },
    )
  val e = Escritor()
  for (b in listOf('l'.code.toByte(), m.tipo.toByte(), 0.toByte(), VERSION_DEL_PROTOCOLO)) e.poner("y", b)
  e.poner("u", cuerpo.bytes().size)
  e.poner("u", m.serie)
  e.poner("a(yv)", campos)
  e.alinear(8)
  return e.bytes() + cuerpo.bytes()
}

/** [leer] trae los bytes que se le pidan. */
internal fun leerMensaje(leer: (Int) -> ByteBuffer): Mensaje {
  val inicio = leer(16)
  val orden = if (inicio.get(0) == 'l'.code.toByte()) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN
  inicio.order(orden)
  val cuerpo = inicio.getInt(4)
  val campos = inicio.getInt(12)
  // Los campos terminan en un múltiplo de 8, y el cuerpo empieza ahí.
  val hastaElCuerpo = (campos + 7) / 8 * 8
  if (cuerpo !in 0..MAXIMO || campos !in 0..MAXIMO) throw IOException("Un mensaje demasiado grande")
  val resto = leer(hastaElCuerpo + cuerpo).order(orden)
  val cabeza = Lector(resto.slice(0, campos).order(orden))
  val dicho = HashMap<Int, Any>()
  while (cabeza.quedan()) {
    val (cual, valor) = cabeza.leer("(yv)") as List<*>
    dicho[(cual as Byte).toInt()] = (valor as Variante).valor
  }
  val firma = dicho[8] as String? ?: ""
  val lector = Lector(resto.slice(hastaElCuerpo, cuerpo).order(orden))
  return Mensaje(
    tipo = inicio.get(1).toInt(),
    serie = inicio.getInt(8),
    ruta = dicho[1] as String?,
    interfaz = dicho[2] as String?,
    miembro = dicho[3] as String?,
    error = dicho[4] as String?,
    respondeA = dicho[5] as Int?,
    destino = dicho[6] as String?,
    remitente = dicho[7] as String?,
    firma = firma,
    cuerpo = tipos(firma).map(lector::leer),
    sinRespuesta = inicio.get(2).toInt() and NO_ESPERA_RESPUESTA != 0,
  )
}

/** Los tipos completos de una firma: «sa{sv}as» son «s», «a{sv}» y «as». */
internal fun tipos(firma: String): List<String> = buildList {
  var i = 0
  while (i < firma.length) {
    val fin = finDelTipo(firma, i)
    add(firma.substring(i, fin))
    i = fin
  }
}

private fun finDelTipo(firma: String, desde: Int): Int =
  when (firma[desde]) {
    'a' -> finDelTipo(firma, desde + 1)
    '(',
    '{' -> {
      var i = desde + 1
      while (firma[i] != ')' && firma[i] != '}') i = finDelTipo(firma, i)
      i + 1
    }
    else -> desde + 1
  }

/** Cada tipo empieza en un múltiplo de su tamaño. */
private fun alineacion(tipo: Char) =
  when (tipo) {
    'y',
    'g',
    'v' -> 1
    'n',
    'q' -> 2
    'x',
    't',
    'd',
    '(',
    '{' -> 8
    else -> 4
  }

private class Escritor {
  private var b = ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN)

  fun bytes(): ByteArray = b.array().copyOf(b.position())

  private fun que(quepan: Int) {
    if (b.remaining() < quepan) b = ByteBuffer.allocate((b.position() + quepan) * 2).order(ByteOrder.LITTLE_ENDIAN).put(b.flip())
  }

  fun alinear(a: Int) {
    que(quepan = a)
    while (b.position() % a != 0) b.put(0)
  }

  fun poner(tipo: String, v: Any) {
    alinear(alineacion(tipo[0]))
    que(quepan = 8)
    when (tipo[0]) {
      'y' -> b.put(v as Byte)
      'b' -> b.putInt(if (v as Boolean) 1 else 0)
      'i',
      'u' -> b.putInt(v as Int)
      'x',
      't' -> b.putLong(v as Long)
      'd' -> b.putDouble(v as Double)
      's',
      'o' -> (v as String).encodeToByteArray().let {
        b.putInt(it.size)
        texto(it)
      }
      'g' -> (v as String).encodeToByteArray().let {
        b.put(it.size.toByte())
        texto(it)
      }
      'v' -> (v as Variante).let {
        poner("g", it.firma)
        poner(it.firma, it.valor)
      }
      'a' -> {
        val donde = b.position()
        b.putInt(0)
        alinear(alineacion(tipo[1]))
        val empieza = b.position()
        val de = tipo.substring(1)
        if (v is Map<*, *>) for ((llave, valor) in v) poner(de, listOf(llave, valor)) else for (uno in v as Iterable<*>) poner(de, uno!!)
        b.putInt(donde, b.position() - empieza)
      }
      '(',
      '{' -> tipos(tipo.substring(1, tipo.length - 1)).forEachIndexed { i, de -> poner(de, (v as List<*>)[i]!!) }
      else -> throw IOException("No sé escribir «$tipo»")
    }
  }

  private fun texto(t: ByteArray) {
    que(quepan = t.size + 1)
    b.put(t).put(0)
  }
}

private class Lector(private val b: ByteBuffer) {
  fun quedan() = b.hasRemaining()

  private fun alinear(a: Int) {
    b.position(minOf((b.position() + a - 1) / a * a, b.limit()))
  }

  fun leer(tipo: String): Any {
    alinear(alineacion(tipo[0]))
    return when (tipo[0]) {
      'y' -> b.get()
      'n',
      'q' -> b.getShort()
      'b' -> b.getInt() != 0
      'i',
      'u',
      'h' -> b.getInt()
      'x',
      't' -> b.getLong()
      'd' -> b.getDouble()
      's',
      'o' -> texto(b.getInt())
      'g' -> texto(b.get().toInt() and 0xFF)
      'v' -> (leer("g") as String).let { Variante(it, leer(it)) }
      'a' -> {
        val largo = b.getInt()
        alinear(alineacion(tipo[1]))
        val fin = b.position() + largo
        val de = tipo.substring(1)
        val todos = buildList { while (b.position() < fin) add(leer(de)) }
        if (de[0] == '{') todos.associate { (it as List<*>)[0]!! to it[1]!! } else todos
      }
      '(',
      '{' -> tipos(tipo.substring(1, tipo.length - 1)).map(::leer)
      else -> throw IOException("No sé leer «$tipo»")
    }
  }

  private fun texto(largo: Int): String {
    if (largo !in 0..b.remaining()) throw IOException("Un texto que no cabe")
    val t = ByteArray(largo)
    b.get(t).get()
    return t.decodeToString()
  }
}
