package io.github.camilo13.tonada.iphone

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.camilo13.tonada.cuenta.Caja
import io.github.camilo13.tonada.cuenta.Internet
import io.github.camilo13.tonada.cuenta.Pedido
import io.github.camilo13.tonada.cuenta.Puerta
import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.cuenta.Respuesta
import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.cuenta.google.PermisoDeGoogle
import io.github.camilo13.tonada.datos.BaseTonada
import io.github.camilo13.tonada.datos.Cancion
import io.github.camilo13.tonada.datos.abrir
import io.github.camilo13.tonada.iphone.audio.Etiquetas
import io.github.camilo13.tonada.iphone.audio.sonido
import io.github.camilo13.tonada.pc.audio.leerCaratula
import io.github.camilo13.tonada.pc.audio.leerEtiquetas
import io.github.camilo13.tonada.reproductor.Aviso
import io.github.camilo13.tonada.reproductor.Sonido
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toOkioPath
import okio.Path.Companion.toPath

/** Un sonido que no suena: cuenta lo que le piden. */
class SonidoDeMentira(private val avisar: (Aviso) -> Unit) : Sonido {
  private var numero = 0
  val abiertas = CopyOnWriteArrayList<String>()
  var sonando = false
    private set

  override var posicionMs = 0L
  override val cargando = false
  override var volumen = 1f

  override fun abrir(c: Cancion, desdeMs: Long, sonar: Boolean): Int {
    abiertas += c.titulo
    posicionMs = desdeMs
    sonando = sonar
    return ++numero
  }

  val preparadas = CopyOnWriteArrayList<String>()

  override fun abrirDeInternet(video: String, desdeMs: Long): Int {
    abiertas += video
    posicionMs = desdeMs
    sonando = true
    return ++numero
  }

  override fun prepararDeInternet(video: String) {
    preparadas += video
  }

  override fun seguir() {
    sonando = true
  }

  override fun pausar() {
    sonando = false
  }

  override fun irA(ms: Long) {
    posicionMs = ms
  }

  override fun parar() {
    sonando = false
  }

  fun terminar() = avisar(Aviso.Termino(numero))

  fun fallar() = avisar(Aviso.NoSuena(numero))

  override fun close() = parar()
}

/** Todo lo de Tonada en el iPhone menos lo que es de Apple, en una carpeta aparte de este computador. */
class IphoneDeMentira(val raiz: File = createTempDirectory("tonada-iphone").toFile(), clave: ClaveDeGoogle = ClaveDeGoogle("", ""), libre: Long = Long.MAX_VALUE / 2, internet: Internet? = null) {
  val musica = raiz.resolve("Documents")
  val datos = raiz.resolve("Datos")
  private val trabajo = SupervisorJob()
  private val alcance = CoroutineScope(trabajo + Dispatchers.Default)
  lateinit var sonido: SonidoDeMentira
  var eligioAudios = 0
  @Volatile var red = if (internet == null) Red.NINGUNA else Red.LIBRE

  private val base =
    Room.databaseBuilder<BaseTonada>(datos.also { it.mkdirs() }.resolve("tonada.db").path).setQueryCoroutineContext(Dispatchers.IO).abrir(BundledSQLiteDriver())

  val t =
    TonadaIphone(
      DeApple(
        disco = FileSystem.SYSTEM,
        lugares = Lugares(musica.path.toPath(), datos.path.toPath(), raiz.resolve("Caches").path.toPath()),
        base = base,
        ajustes = PreferenceDataStoreFactory.createWithPath(scope = CoroutineScope(trabajo + Dispatchers.IO)) { datos.resolve("ajustes.preferences_pb").path.toPath() },
        clave = clave,
        caja = CajaDeMentira(),
        puerta = PuertaCerrada,
        internet = internet ?: SinInternet,
        red = { red },
        libre = { libre },
        etiquetas = ::deFfmpeg,
        sonido = { _, _, avisar -> SonidoDeMentira(avisar).also { sonido = it } },
        version = "de prueba",
        respiroMs = 0,
        elegirAudios = { eligioAudios++ },
      ),
      alcance,
    )

  fun canciones() = t.biblioteca.vista.value?.porTitulo.orEmpty()

  /** Un tono de 2 segundos con ese nombre. */
  fun poner(formato: String, nombre: String, carpeta: String = "."): File =
    sonido(formato).toFile().copyTo(musica.resolve(carpeta).also { it.mkdirs() }.resolve("$nombre.$formato"), overwrite = true)

  fun abrirCon(vararg nombres: String) {
    for (n in nombres) poner("wav", n)
    t.empezar()
    esperar("leer la carpeta") { canciones().size == nombres.size }
  }

  fun cerrar(borrar: Boolean = true) {
    runBlocking { trabajo.cancelAndJoin() }
    base.close()
    if (borrar) raiz.deleteRecursively()
  }

  private class CajaDeMentira : Caja {
    private var secreto: String? = null

    override suspend fun leer() = secreto

    override suspend fun guardar(secreto: String) {
      this.secreto = secreto
    }

    override suspend fun vaciar() {
      secreto = null
    }
  }

  private object PuertaCerrada : Puerta {
    override suspend fun entrar(permiso: PermisoDeGoogle): String = throw IOException("Cerrada")
  }

  private object SinInternet : Internet {
    override suspend fun <T> pedir(pedido: Pedido, leer: suspend (Respuesta) -> T): T = throw IOException("Sin internet")
  }
}

/** Lo que en el iPhone lee Apple, aquí lo lee FFmpeg. */
private fun deFfmpeg(ruta: Path): Etiquetas? =
  leerEtiquetas(ruta.toNioPath())?.let { Etiquetas(it.titulo, it.artista, it.album, it.pista, it.duracionMs, leerCaratula(ruta.toNioPath())) }

/** Espera a que algo pase, hasta 10 segundos. */
fun esperar(que: String, condicion: () -> Boolean) = runBlocking { withTimeoutOrNull(10_000) { while (!condicion()) delay(10) } ?: throw AssertionError("No pasó: $que") }

fun File.okio(): Path = toPath().toOkioPath()
