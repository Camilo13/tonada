package io.github.camilo13.tonada.cuenta.google

import io.github.camilo13.tonada.cuenta.Cuerpo
import io.github.camilo13.tonada.cuenta.FallaDeCuenta
import io.github.camilo13.tonada.cuenta.Internet
import io.github.camilo13.tonada.cuenta.Motivo
import io.github.camilo13.tonada.cuenta.Pedido
import io.github.camilo13.tonada.cuenta.parametros
import kotlin.uuid.Uuid
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.encodeUtf8
import okio.IOException

/**
 * Con qué se presenta Tonada ante Google: el cliente «de escritorio» del proyecto de la persona. No
 * está en el repositorio: se pone al armar la app. Google mismo dice que en una app instalada el
 * secreto no protege nada; lo que protege es el permiso de cada quien y [PedidoDePermiso.verificador].
 */
data class ClaveDeGoogle(val id: String, val secreto: String) {
  val hay: Boolean
    get() = id.isNotBlank()
}

/** Los servidores de Google. En las pruebas, uno de mentira. */
data class DireccionesDeGoogle(
  val entrar: String = "https://accounts.google.com/o/oauth2/v2/auth",
  val permiso: String = "https://oauth2.googleapis.com/token",
  val drive: String = "https://www.googleapis.com",
)

/** Un intento de entrar: la página que se abre y lo que comprueba que la respuesta es de este intento. */
class PedidoDePermiso(val url: String, val estado: String, internal val verificador: String, internal val regreso: String)

/**
 * El permiso de Google, con OAuth y PKCE. Solo se pide `drive.file`: Tonada ve lo que ella misma
 * guardó y nada más de Drive.
 *
 * [guardada] es la llave que dura (se guarda cifrada en el aparato); de ella salen las de una hora.
 */
class PermisoDeGoogle(
  private val internet: Internet,
  private val clave: ClaveDeGoogle,
  private val direcciones: DireccionesDeGoogle,
  private val ahora: () -> Long,
  private val guardada: suspend () -> String?,
) {
  private val turno = Mutex()
  private var corta: String? = null
  private var vence = 0L

  fun pedido(regreso: String): PedidoDePermiso {
    val estado = alAzar()
    val verificador = alAzar()
    val reto = verificador.encodeUtf8().sha256().base64Url().trimEnd('=')
    val url =
      "${direcciones.entrar}?" +
        parametros(
          "client_id" to clave.id,
          "redirect_uri" to regreso,
          "response_type" to "code",
          "scope" to ALCANCE,
          "code_challenge" to reto,
          "code_challenge_method" to "S256",
          "state" to estado,
        )
    return PedidoDePermiso(url, estado, verificador, regreso)
  }

  /** Cambia el código que trajo el navegador por la llave que dura. */
  suspend fun canjear(codigo: String, pedido: PedidoDePermiso): String =
    turno.withLock {
      val r = pedirLlaves("grant_type" to "authorization_code", "code" to codigo, "code_verifier" to pedido.verificador, "redirect_uri" to pedido.regreso)
      if (ALCANCE !in r.alcance.split(' ')) throw FallaDeCuenta(Motivo.SIN_PERMISO, "Faltó darle permiso a Tonada para guardar su música en Drive.")
      recordar(r)
      r.larga ?: throw FallaDeCuenta(Motivo.SIN_PERMISO, "Google no entregó el permiso. Prueba entrar otra vez.")
    }

  /** Una llave que sirve ahora. Con [otra], aunque la que hay parezca buena: el servidor no la aceptó. */
  suspend fun llave(otra: String? = null): String =
    turno.withLock {
      corta?.takeIf { it != otra && ahora() < vence }
        ?: pedirLlaves("grant_type" to "refresh_token", "refresh_token" to (guardada() ?: throw FallaDeCuenta(Motivo.SIN_PERMISO, "Hay que entrar.")))
          .also(::recordar)
          .corta
    }

  suspend fun olvidar() = turno.withLock { corta = null }

  private fun recordar(r: Llaves) {
    corta = r.corta
    vence = ahora() + (r.duraSegundos - 60) * 1000
  }

  private suspend fun pedirLlaves(vararg datos: Pair<String, String>): Llaves {
    val formulario = parametros("client_id" to clave.id, "client_secret" to clave.secreto, *datos).encodeUtf8()
    val cuerpo = Cuerpo("application/x-www-form-urlencoded", formulario.size.toLong()) { it.write(formulario) }
    val (codigo, texto) =
      try {
        internet.pedir(Pedido("POST", direcciones.permiso, cuerpo = cuerpo)) { it.codigo to it.cuerpo.readUtf8() }
      } catch (e: IOException) {
        throw FallaDeCuenta(Motivo.SIN_INTERNET, "Sin internet.", e)
      }
    if (codigo in 200..299) {
      try {
        return JSON.decodeFromString(texto)
      } catch (e: IllegalArgumentException) {
        throw FallaDeCuenta(Motivo.ESPERAR, "Google respondió algo que no se entiende.", e)
      }
    }
    val error = runCatching { JSON.decodeFromString<ErrorDePermiso>(texto).error }.getOrDefault("")
    // Tonada estrenó clave y la llave guardada es de la anterior. Google contesta 401, y de esos Java
    // no entrega el texto: sin motivo, al renovar, se toma por este.
    val deOtraClave = codigo == 401 && datos.any { it.first == "refresh_token" } && error in listOf("", "unauthorized_client")
    throw when {
      codigo >= 500 || codigo == 429 -> FallaDeCuenta(Motivo.ESPERAR, "Google no respondió bien ($codigo).")
      error == "invalid_grant" || deOtraClave -> FallaDeCuenta(Motivo.SIN_PERMISO, "El permiso de Google venció o cambió. Entra otra vez.")
      else -> FallaDeCuenta(Motivo.OTRO, "Google no aceptó la clave de Tonada (${error.ifEmpty { codigo }}).")
    }
  }

  @Serializable
  private class Llaves(
    @SerialName("access_token") val corta: String,
    @SerialName("expires_in") val duraSegundos: Long = 3600,
    @SerialName("refresh_token") val larga: String? = null,
    @SerialName("scope") val alcance: String = "",
  )

  @Serializable private class ErrorDePermiso(val error: String = "")

  private companion object {
    const val ALCANCE = "https://www.googleapis.com/auth/drive.file"
    val JSON = Json { ignoreUnknownKeys = true }

    /** 244 bits al azar del sistema, que nadie puede adivinar. */
    fun alAzar(): String = (Uuid.random().toHexString() + Uuid.random().toHexString())
  }
}
