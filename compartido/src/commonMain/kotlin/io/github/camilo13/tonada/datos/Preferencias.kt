package io.github.camilo13.tonada.datos

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.camilo13.tonada.cuenta.ReglasDeCuenta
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
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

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
class Preferencias(private val almacen: DataStore<Preferences>) {
  val apariencia: Flow<Apariencia> =
    almacen.data
      .map { Apariencia(Tema.leer(it[TEMA]), Acento.leer(it[ACENTO]), TamanoLetra.leer(it[LETRA])) }
      .distinctUntilChanged()

  val ajustesEnLinea: Flow<AjustesEnLinea> =
    almacen.data.map { AjustesEnLinea(it[EN_LINEA_CON_DATOS] ?: true, it[AVISO_DE_DATOS] == true, it[INICIO_CON_INTERNET] ?: true) }.distinctUntilChanged()

  /** Elegirlo (en Ajustes o en el aviso) cuenta como avisado: ahí mismo dice cuánto gasta. */
  suspend fun ponerEnLineaConDatos(si: Boolean) {
    almacen.edit {
      it[EN_LINEA_CON_DATOS] = si
      it[AVISO_DE_DATOS] = true
    }
  }

  suspend fun ponerInicioConInternet(si: Boolean) = poner(INICIO_CON_INTERNET, si)

  suspend fun marcarAvisoDeDatos() = poner(AVISO_DE_DATOS, true)

  suspend fun ponerTema(t: Tema) = poner(TEMA, t.clave)

  suspend fun ponerAcento(a: Acento) = poner(ACENTO, a.clave)

  suspend fun ponerLetra(l: TamanoLetra) = poner(LETRA, l.clave)

  /** Si ya se pidió el permiso de avisos al abrir (se pide una sola vez; después, en Ajustes). */
  suspend fun pidioAvisos(): Boolean = almacen.data.first()[PIDIO_AVISOS] == true

  suspend fun marcarPidioAvisos() = poner(PIDIO_AVISOS, true)

  /** La última notificación de versión que se mostró («2.3:lista»): no se repite. */
  suspend fun versionAvisada(): String? = almacen.data.first()[VERSION_AVISADA]

  suspend fun marcarVersionAvisada(marca: String) = poner(VERSION_AVISADA, marca)

  /** Una versión cuya APK no era una actualización de esta app: no se vuelve a bajar. */
  suspend fun versionRechazada(): String? = almacen.data.first()[VERSION_RECHAZADA]

  suspend fun rechazarVersion(version: String) = poner(VERSION_RECHAZADA, version)

  /** Lo que espera para bajar desde Buscar: si HiOS cierra Tonada a la mitad, sigue al abrir. */
  suspend fun guardarFila(fila: List<EnFila>) {
    almacen.edit { if (fila.isEmpty()) it.remove(FILA) else it[FILA] = filaComoTexto(fila) }
  }

  suspend fun leerFila(): List<EnFila> = filaDeTexto(almacen.data.first()[FILA])

  /** La pausa que pidió YouTube, como la escribe Guardia: sigue aunque se cierre Tonada. */
  suspend fun guardarGuardia(texto: String) = poner(GUARDIA, texto)

  suspend fun leerGuardia(): String? = almacen.data.first()[GUARDIA]

  /** El volumen de Tonada en el computador, de 0 a 100. En el celular es el del celular. */
  suspend fun guardarVolumen(volumen: Int) = poner(VOLUMEN, volumen.coerceIn(0, 100))

  suspend fun leerVolumen(): Int = (almacen.data.first()[VOLUMEN] ?: 100).coerceIn(0, 100)

  /** La carpeta de la música en el computador, o null si es la del sistema. */
  val carpeta: Flow<String?> = almacen.data.map { it[CARPETA] }.distinctUntilChanged()

  suspend fun ponerCarpeta(ruta: String) = poner(CARPETA, ruta)

  /** Lo elegido para la cuenta en este aparato. */
  val reglasDeCuenta: Flow<ReglasDeCuenta> =
    almacen.data.map { ReglasDeCuenta(it[CUENTA_BAJA_SOLA] ?: true, it[CUENTA_SUBE_TODO] ?: false, it[CUENTA_CON_DATOS] ?: false) }.distinctUntilChanged()

  suspend fun ponerReglasDeCuenta(r: ReglasDeCuenta) {
    almacen.edit {
      it[CUENTA_BAJA_SOLA] = r.bajarSola
      it[CUENTA_SUBE_TODO] = r.subirTodo
      it[CUENTA_CON_DATOS] = r.conDatos
    }
  }

  /** Lo último que se supo de la cuenta, para mostrarlo al abrir sin esperar al internet. Sin nada secreto. */
  suspend fun leerResumenDeCuenta(): String? = almacen.data.first()[CUENTA_RESUMEN]

  suspend fun guardarResumenDeCuenta(texto: String?) {
    almacen.edit { if (texto == null) it.remove(CUENTA_RESUMEN) else it[CUENTA_RESUMEN] = texto }
  }

  /** Con qué firma este aparato su cuaderno en la cuenta. Se inventa una vez y no cambia. */
  suspend fun idDeAparato(): String = almacen.edit { if (it[APARATO] == null) it[APARATO] = Uuid.random().toString() }[APARATO]!!

  private suspend fun <T> poner(llave: Preferences.Key<T>, valor: T) {
    almacen.edit { it[llave] = valor }
  }

  suspend fun guardarDondeIba(d: DondeIba) {
    almacen.edit { p ->
      p[COLA] = d.cola.joinToString(",")
      p[INDICE] = d.indice
      p[POSICION] = d.posicionMs
      p[MODO] = d.modo.name
      if (d.enLinea.isEmpty()) p.remove(EN_LINEA) else p[EN_LINEA] = enLineaComoTexto(d.enLinea)
    }
  }

  suspend fun leerDondeIba(): DondeIba? {
    val p = almacen.data.first()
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
    val VOLUMEN = intPreferencesKey("volumen")
    val CARPETA = stringPreferencesKey("carpeta_de_musica")
    val CUENTA_BAJA_SOLA = booleanPreferencesKey("cuenta_baja_sola")
    val CUENTA_SUBE_TODO = booleanPreferencesKey("cuenta_sube_todo")
    val CUENTA_CON_DATOS = booleanPreferencesKey("cuenta_con_datos")
    val CUENTA_RESUMEN = stringPreferencesKey("cuenta_resumen")
    val APARATO = stringPreferencesKey("aparato")
  }
}
