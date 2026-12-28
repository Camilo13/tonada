package io.github.camilo13.tonada.datos

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.camilo13.tonada.reglas.Acento
import io.github.camilo13.tonada.reglas.EnFila
import io.github.camilo13.tonada.reglas.Modo
import io.github.camilo13.tonada.reglas.TamanoLetra
import io.github.camilo13.tonada.reglas.Tema
import io.github.camilo13.tonada.reglas.enLineaComoTexto
import io.github.camilo13.tonada.reglas.enLineaDeTexto
import io.github.camilo13.tonada.reglas.filaComoTexto
import io.github.camilo13.tonada.reglas.filaDeTexto
import io.github.camilo13.tonada.youtube.EnInternet
import io.github.camilo13.tonada.youtube.EstadoDeGuardia
import io.github.camilo13.tonada.youtube.Guardia
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.almacen by preferencesDataStore(name = "tonada")

/**
 * Dónde iba la música: para seguir ahí al abrir de nuevo o al reanudar desde el panel. La cola
 * son ids de canción (las colas que guardó la Etapa 1 traen números de MediaStore). Las que
 * sonaban en línea van en la cola como «yt:…», con su nombre y su imagen en [enLinea].
 */
data class DondeIba(val cola: List<String>, val indice: Int, val posicionMs: Long, val modo: Modo, val enLinea: List<EnInternet> = emptyList())

/** Cómo se ve la app: el modo de la pantalla, el color y el tamaño de la letra (Ajustes). */
data class Apariencia(
  val tema: Tema = Tema.OSCURO,
  val acento: Acento = Acento.AZUL,
  val letra: TamanoLetra = TamanoLetra.MEDIANA,
)

/**
 * Escuchar en línea: si puede con datos móviles (prendido de entrada) y si ya se avisó cuánto
 * gasta. [inicio]: si el Inicio trae mezclas y Explorar de YouTube Music (prendido de entrada).
 */
data class AjustesEnLinea(val conDatos: Boolean = true, val avisado: Boolean = false, val inicio: Boolean = true)

/** Lo que no va en la base: dónde iba y cómo se ve. Las canciones, ♥, conteos y listas viven en Room. */
class Preferencias(private val contexto: Context) {
  val apariencia: Flow<Apariencia> =
    contexto.almacen.data
      .map { Apariencia(Tema.leer(it[TEMA]), Acento.leer(it[ACENTO]), TamanoLetra.leer(it[LETRA])) }
      .distinctUntilChanged()

  val ajustesEnLinea: Flow<AjustesEnLinea> =
    contexto.almacen.data.map { AjustesEnLinea(it[EN_LINEA_CON_DATOS] ?: true, it[AVISO_DE_DATOS] == true, it[INICIO_CON_INTERNET] ?: true) }.distinctUntilChanged()

  /** Elegirlo (en Ajustes o en el aviso) cuenta como avisado: ahí mismo dice cuánto gasta. */
  suspend fun ponerEnLineaConDatos(si: Boolean) {
    contexto.almacen.edit {
      it[EN_LINEA_CON_DATOS] = si
      it[AVISO_DE_DATOS] = true
    }
  }

  suspend fun ponerInicioConInternet(si: Boolean) {
    contexto.almacen.edit { it[INICIO_CON_INTERNET] = si }
  }

  suspend fun marcarAvisoDeDatos() {
    contexto.almacen.edit { it[AVISO_DE_DATOS] = true }
  }

  suspend fun ponerTema(t: Tema) {
    contexto.almacen.edit { it[TEMA] = t.clave }
  }

  suspend fun ponerAcento(a: Acento) {
    contexto.almacen.edit { it[ACENTO] = a.clave }
  }

  suspend fun ponerLetra(l: TamanoLetra) {
    contexto.almacen.edit { it[LETRA] = l.clave }
  }

  /** Los ♥ que guardó la Etapa 1, por número de MediaStore. Se pasan a la base una vez. */
  suspend fun favoritasViejas(): Set<Long> =
    contexto.almacen.data.first()[FAVORITAS].orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

  suspend fun olvidarFavoritasViejas() {
    contexto.almacen.edit { it.remove(FAVORITAS) }
  }

  /** Si ya se pidió el permiso de avisos al abrir (se pide una sola vez; después, en Ajustes). */
  suspend fun pidioAvisos(): Boolean = contexto.almacen.data.first()[PIDIO_AVISOS] == true

  suspend fun marcarPidioAvisos() {
    contexto.almacen.edit { it[PIDIO_AVISOS] = true }
  }

  /** La última notificación de versión que se mostró («2.3:lista»): no se repite. */
  suspend fun versionAvisada(): String? = contexto.almacen.data.first()[VERSION_AVISADA]

  suspend fun marcarVersionAvisada(marca: String) {
    contexto.almacen.edit { it[VERSION_AVISADA] = marca }
  }

  /** Una versión cuya APK no era una actualización de esta app: no se vuelve a bajar. */
  suspend fun versionRechazada(): String? = contexto.almacen.data.first()[VERSION_RECHAZADA]

  suspend fun rechazarVersion(version: String) {
    contexto.almacen.edit { it[VERSION_RECHAZADA] = version }
  }

  /** Lo que espera para bajar desde Buscar: si HiOS cierra Tonada a la mitad, sigue al abrir. */
  suspend fun guardarFila(fila: List<EnFila>) {
    contexto.almacen.edit { if (fila.isEmpty()) it.remove(FILA) else it[FILA] = filaComoTexto(fila) }
  }

  suspend fun leerFila(): List<EnFila> = filaDeTexto(contexto.almacen.data.first()[FILA])

  /** La pausa que pidió YouTube: sigue aunque Android cierre Tonada. */
  suspend fun guardarGuardia(e: EstadoDeGuardia) {
    contexto.almacen.edit { it[GUARDIA] = Guardia.comoTexto(e) }
  }

  suspend fun leerGuardia(): EstadoDeGuardia = Guardia.deTexto(contexto.almacen.data.first()[GUARDIA])

  suspend fun guardarDondeIba(d: DondeIba) {
    contexto.almacen.edit { p ->
      p[COLA] = d.cola.joinToString(",")
      p[INDICE] = d.indice
      p[POSICION] = d.posicionMs
      p[MODO] = d.modo.name
      if (d.enLinea.isEmpty()) p.remove(EN_LINEA) else p[EN_LINEA] = enLineaComoTexto(d.enLinea)
    }
  }

  suspend fun leerDondeIba(): DondeIba? {
    val p = contexto.almacen.data.first()
    val cola = p[COLA]?.split(',')?.filter { it.isNotBlank() }.orEmpty()
    if (cola.isEmpty()) return null
    return DondeIba(
      cola = cola,
      indice = (p[INDICE] ?: 0).coerceIn(0, cola.lastIndex),
      posicionMs = (p[POSICION] ?: 0L).coerceAtLeast(0L),
      modo = Modo.leer(p[MODO]),
      enLinea = enLineaDeTexto(p[EN_LINEA]),
    )
  }

  private companion object {
    val FAVORITAS = stringSetPreferencesKey("favoritas")
    val COLA = stringPreferencesKey("cola")
    val INDICE = intPreferencesKey("indice")
    val POSICION = longPreferencesKey("posicion")
    val MODO = stringPreferencesKey("modo")
    val TEMA = stringPreferencesKey("tema")
    val ACENTO = stringPreferencesKey("acento")
    val LETRA = stringPreferencesKey("letra")
    val PIDIO_AVISOS = booleanPreferencesKey("pidio_avisos")
    val VERSION_AVISADA = stringPreferencesKey("version_avisada")
    val VERSION_RECHAZADA = stringPreferencesKey("version_rechazada")
    val FILA = stringPreferencesKey("fila_de_bajadas")
    val EN_LINEA = stringPreferencesKey("cola_en_linea")
    val EN_LINEA_CON_DATOS = booleanPreferencesKey("en_linea_con_datos")
    val AVISO_DE_DATOS = booleanPreferencesKey("aviso_de_datos")
    val INICIO_CON_INTERNET = booleanPreferencesKey("inicio_con_internet")
    val GUARDIA = stringPreferencesKey("guardia_de_youtube")
  }
}
