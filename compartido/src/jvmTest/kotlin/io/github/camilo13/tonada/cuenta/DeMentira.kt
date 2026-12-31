package io.github.camilo13.tonada.cuenta

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.camilo13.tonada.datos.Archivo
import io.github.camilo13.tonada.datos.ArchivoDeCancion
import io.github.camilo13.tonada.datos.BaseTonada
import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.EnCuenta
import io.github.camilo13.tonada.datos.EstadoEnCuenta
import io.github.camilo13.tonada.datos.MusicaDelAparato
import io.github.camilo13.tonada.datos.abrir
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import okio.Buffer
import okio.BufferedSink
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import okio.buffer
import okio.fakefilesystem.FakeFileSystem
import okio.use

/** Un reloj que avanza solo: ningún cambio pasa a la misma hora que otro. */
class Reloj {
  private var hora = 1_000L

  fun ahora() = ++hora
}

/** El almacén de la cuenta, en la memoria, para varios aparatos a la vez. */
class AlmacenDeMentira : Almacen {
  class Archivo(var g: Guardado, var contenido: ByteString)

  val archivos = LinkedHashMap<String, Archivo>()
  private var numero = 0

  /** Cuántas veces se ha escrito o borrado algo. */
  var cambios = 0

  /** Cuántas llamadas faltan para que se vaya el internet. */
  var cortarEn = Int.MAX_VALUE

  /** Se va a la mitad de un archivo, después de haber pasado una parte. */
  var cortarALaMitad = false

  private fun internet() {
    if (cortarEn-- <= 0) throw FallaDeCuenta(Motivo.SIN_INTERNET, "Sin internet")
  }

  val canciones
    get() = archivos.values.filter { it.g.clase == Clase.CANCION && !it.g.enPapelera }

  override suspend fun listar(): List<Guardado> {
    internet()
    return archivos.values.map { it.g }.reversed()
  }

  private fun poner(clase: Clase, id: String, nombre: String, contenido: ByteString, ref: String = "r${++numero}"): Guardado {
    cambios++
    return Guardado(ref, clase, id, nombre, contenido.size.toLong(), contenido.sha256().hex()).also { archivos[ref] = Archivo(it, contenido) }
  }

  override suspend fun subir(cancion: PorSubir, avance: (Long) -> Unit): Guardado {
    internet()
    if (cortarALaMitad) throw FallaDeCuenta(Motivo.SIN_INTERNET, "Se cortó")
    return poner(Clase.CANCION, cancion.id, cancion.nombre, cancion.abrir().buffer().use { it.readByteString() })
  }

  override suspend fun bajar(g: Guardado, desde: Long, a: BufferedSink, avance: (Long) -> Unit) {
    internet()
    val todo = archivos.getValue(g.ref).contenido.substring(desde.toInt())
    if (cortarALaMitad) {
      a.write(todo.substring(0, todo.size / 2))
      throw FallaDeCuenta(Motivo.SIN_INTERNET, "Se cortó")
    }
    a.write(todo)
  }

  override suspend fun quitar(g: Guardado) {
    internet()
    cambios++
    archivos[g.ref]?.let { it.g = it.g.copy(enPapelera = true) }
  }

  override suspend fun recuperar(g: Guardado) {
    internet()
    cambios++
    archivos[g.ref]?.let { it.g = it.g.copy(enPapelera = false) }
  }

  override suspend fun leerCuaderno(g: Guardado): String {
    internet()
    return archivos.getValue(g.ref).contenido.utf8()
  }

  override suspend fun escribirCuaderno(aparato: Aparato, anterior: Guardado?, texto: String): Guardado {
    internet()
    return poner(Clase.CUADERNO, aparato.id, "${aparato.id}.json", texto.encodeUtf8(), anterior?.ref ?: "r${++numero}")
  }
}

/** Un celular o un computador entero: su música en un disco de mentira y su base en la memoria. */
class AparatoDeMentira(val nombre: String, private val nube: Almacen, private val reloj: Reloj) : MusicaDelAparato, ArchivosDelAparato {
  val disco = FakeFileSystem()
  private val alcance = CoroutineScope(Dispatchers.Default)
  private val base = Room.inMemoryDatabaseBuilder<BaseTonada>().abrir(BundledSQLiteDriver())
  val dao = base.cuenta()
  val biblioteca = Biblioteca(this, base, alcance, reloj::ahora)
  private val sincronizador = Sincronizador(Aparato(nombre, nombre), biblioteca, dao, this, disco, "/cache".toPath(), reloj::ahora)
  var reglas = ReglasDeCuenta()
  var libres = Long.MAX_VALUE

  suspend fun poner(nombre: String, contenido: String = nombre, carpeta: String = "/musica/Tonada") {
    disco.createDirectories(carpeta.toPath())
    disco.write(carpeta.toPath() / nombre) { writeUtf8(contenido) }
    biblioteca.sincronizar()
  }

  suspend fun borrar(nombre: String) {
    disco.listRecursively("/musica".toPath()).first { it.name == nombre }.let { disco.delete(it) }
    biblioteca.sincronizar()
  }

  suspend fun sincronizar(): Balance = sincronizador.sincronizar(nube, reglas) {}

  /** Hasta que el internet aguante. Devuelve cuántas veces lo intentó. */
  suspend fun insistir(almacen: AlmacenDeMentira, cortarEn: () -> Int): Int {
    var intentos = 0
    while (true) {
      almacen.cortarEn = cortarEn()
      intentos++
      try {
        sincronizar()
        almacen.cortarEn = Int.MAX_VALUE
        return intentos
      } catch (e: FallaDeCuenta) {
        check(e.motivo == Motivo.SIN_INTERNET && intentos < 200) { "no avanza: $e" }
      }
    }
  }

  suspend fun cancion(titulo: String): Cancion = biblioteca.cancionesAhora().single { it.titulo == titulo }

  suspend fun canciones(): Set<String> = biblioteca.cancionesAhora().filter { it.disponible }.map { it.titulo }.toSet()

  suspend fun quitarDeLaCuenta(titulo: String) = marcar(titulo, EstadoEnCuenta.QUITADA)

  suspend fun volverASubir(titulo: String) = marcar(titulo, EstadoEnCuenta.POR_SUBIR)

  private suspend fun marcar(titulo: String, estado: EstadoEnCuenta) {
    val id = cancion(titulo).id
    val antes = dao.enCuenta().firstOrNull { it.cancionId == id }
    dao.ponerEnCuenta(listOf(EnCuenta(id, antes?.huella.orEmpty(), estado, reloj.ahora())))
  }

  /** Espera a que nadie esté leyendo la base: cerrarla en la mitad tumba todas las pruebas. */
  fun cerrar() {
    runBlocking { alcance.coroutineContext.job.cancelAndJoin() }
    base.close()
  }

  // La música, leída del disco. El título es el nombre del archivo.
  override suspend fun leer(): List<Archivo>? =
    if (!disco.exists("/musica".toPath())) emptyList()
    else
      disco.listRecursively("/musica".toPath()).filter { disco.metadata(it).isRegularFile }.toList().map {
        Archivo(null, "${it.parent}/", it.name, disco.metadata(it).size!!, it.name, "X", null, 0, null, 200_000, 500)
      }

  override fun cambios(): Flow<Unit> = emptyFlow()

  override suspend fun esDeTonada(c: Cancion) = c.carpeta == "/musica/Tonada"

  override fun abrir(c: Cancion): Source? = (c.rutaRelativa + c.nombreArchivo).toPath().let { if (disco.exists(it)) disco.source(it) else null }

  override suspend fun comprobarQueCaben(bytes: Long) {
    if (bytes > libres) throw FallaDeCuenta(Motivo.APARATO_LLENO, "No cabe")
  }

  override suspend fun guardar(cancionId: String, nombre: String, bajado: Path): ArchivoDeCancion {
    disco.createDirectories("/musica/Tonada".toPath())
    val libre = generateSequence(0) { it + 1 }.map { if (it == 0) nombre else "$nombre ($it)" }.first { !disco.exists("/musica/Tonada".toPath() / it) }
    disco.copy(bajado, "/musica/Tonada".toPath() / libre)
    return ArchivoDeCancion(cancionId, null, "/musica/Tonada/", libre, disco.metadata(bajado).size!!, 0, true)
  }
}
