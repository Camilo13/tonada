package io.github.camilo13.tonada.pc

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.github.camilo13.tonada.cuenta.Cuenta
import io.github.camilo13.tonada.cuenta.DelAparato
import io.github.camilo13.tonada.cuenta.InternetDeJava
import io.github.camilo13.tonada.cuenta.PuertaDelNavegador
import io.github.camilo13.tonada.cuenta.Red
import io.github.camilo13.tonada.cuenta.google.ClaveDeGoogle
import io.github.camilo13.tonada.datos.BaseTonada
import io.github.camilo13.tonada.datos.Biblioteca
import io.github.camilo13.tonada.datos.Preferencias
import io.github.camilo13.tonada.datos.abrir
import io.github.camilo13.tonada.pc.audio.Parlantes
import io.github.camilo13.tonada.pc.audio.Salida
import java.nio.file.Path
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okio.FileSystem
import okio.Path.Companion.toOkioPath

/** El contenedor de dependencias de la app de PC, hecho a mano: una sola base, una biblioteca y un reproductor. */
class TonadaPc(
  datos: Path = Lugares.datos,
  musicaDelSistema: Path = Lugares.musica(),
  clave: ClaveDeGoogle = claveDeGoogle(),
  abrirSalida: () -> Salida = ::Parlantes,
) {
  private val trabajo = SupervisorJob()
  private val alcance = CoroutineScope(trabajo + Dispatchers.Default)

  private val base =
    Room.databaseBuilder<BaseTonada>(datos.resolve("tonada.db").toString()).setQueryCoroutineContext(Dispatchers.IO).abrir(BundledSQLiteDriver())

  val preferencias =
    Preferencias(PreferenceDataStoreFactory.create(scope = CoroutineScope(trabajo + Dispatchers.IO)) { datos.resolve("ajustes.preferences_pb").toFile() })

  /** De dónde sale la música: la que se eligió en Ajustes o, si no, la del sistema. */
  val carpeta = preferencias.carpeta.map { it?.let(Path::of) ?: musicaDelSistema }

  val biblioteca = Biblioteca(CarpetaDeMusica(carpeta, LoYaLeido(datos.resolve("ya-leido"))), base, alcance)

  val cuenta =
    Cuenta(
      clave,
      DelAparato(
        nombre = if (Lugares.enWindows) "PC con Windows" else "PC con Linux",
        archivos = ArchivosDePc(carpeta, musicaDelSistema),
        caja = CajaEnArchivo(datos.resolve("cuenta")),
        puerta = PuertaDelNavegador(::abrirEnElNavegador),
        internet = InternetDeJava(),
        red = { Red.LIBRE },
        disco = FileSystem.SYSTEM,
        carpeta = datos.resolve("de-la-cuenta").toOkioPath(),
        cadaMs = 10 * 60_000L,
      ),
      biblioteca,
      base.cuenta(),
      preferencias,
      alcance,
    )

  val reproductor = Reproductor(biblioteca, preferencias, alcance, abrirSalida)

  /** Lee la carpeta ahora y cada vez que cambie, y deja lista la canción donde iba. */
  @OptIn(FlowPreview::class)
  fun empezar() {
    reproductor.recuperar()
    cuenta.empezar()
    alcance.launch { biblioteca.cambios().debounce(ESPERAR_MS).collect { biblioteca.sincronizar() } }
  }

  suspend fun terminar() {
    reproductor.terminar()
    // Suelta los archivos de los ajustes y de la base antes de salir.
    trabajo.cancelAndJoin()
    base.close()
  }

  private companion object {
    const val ESPERAR_MS = 300L
  }
}
