package io.github.camilo13.tonada.reglas

/**
 * El aviso de versión nueva: al abrir la app, Tonada le pregunta a GitHub qué versiones hay y,
 * si hay una más nueva que la instalada, lo dice con un botón para bajarla. Aquí solo están
 * las cuentas (qué versión es más nueva, qué enlace se puede abrir), sin internet ni Android.
 */

/** Las etiquetas de las versiones en GitHub: v2.0, v2.1… */
const val PREFIJO_ETIQUETA = "v"

/**
 * De la 2.0 en adelante es esta app. Las v1.x son la Tonada vieja (la página abierta en Chrome):
 * nunca se ofrecen, aunque esta app tenga un número menor.
 */
val PRIMERA_VERSION = listOf(2, 0)

/** El archivo que publica .github/workflows/apk.yml en cada versión. */
const val NOMBRE_APK = "Tonada.apk"

/** Solo se abren enlaces de las publicaciones de este repositorio. */
private const val CAMINO_PUBLICACIONES = "/Camilo13/tonada/releases/"

/** Una publicación de GitHub, con lo que hace falta de ella. */
data class Publicacion(
  val etiqueta: String,
  val borrador: Boolean,
  /** La página de la publicación (html_url). */
  val pagina: String,
  val archivos: List<ArchivoPublicado> = emptyList(),
)

/** Un archivo de una publicación. [huella]: su SHA-256, para saber que llegó entero y es el que se publicó. */
data class ArchivoPublicado(val nombre: String, val enlace: String, val huella: String? = null, val bytes: Long = 0)

/** La versión que conviene instalar y por dónde se baja. [instalador]: el del computador, si se puede instalar sola. */
data class VersionNueva(val version: String, val enlace: String, val instalador: ArchivoPublicado? = null)

/**
 * Los números de una versión: «0.2» → [0, 2], «1.10-prueba» → [1, 10]. Lo que va después del
 * guion no cuenta. null si no es una versión (vacía, letras, «1..2»).
 */
fun numerosDe(version: String): List<Int>? =
  version.trim().substringBefore('-').split('.').map { parte -> parte.toIntOrNull()?.takeIf { it >= 0 } ?: return null }

/** Si [a] es más nueva que [b], número por número; lo que falta cuenta como 0 (1.2 = 1.2.0). */
fun esMasNueva(a: List<Int>, b: List<Int>): Boolean {
  for (i in 0 until maxOf(a.size, b.size)) {
    val x = a.getOrElse(i) { 0 }
    val y = b.getOrElse(i) { 0 }
    if (x != y) return x > y
  }
  return false
}

/**
 * Si el enlace es de las publicaciones de Tonada en GitHub, por https: así un dato raro que
 * llegue de internet nunca abre otra página.
 */
fun enlaceSeguro(enlace: String): Boolean {
  val e = enlaceHttps(enlace) ?: return false
  // Ni «..» ni nada escrito con %: un camino que se devuelve podría terminar en otro repositorio.
  return e.servidor == "github.com" && e.camino.startsWith(CAMINO_PUBLICACIONES) && ".." !in e.camino && '%' !in e.camino
}

/**
 * De las publicaciones, la versión más nueva (2.0 o más) si es más nueva que [instalada]; si no,
 * null. Se baja la APK si está; si no, se abre la página de la publicación.
 */
fun versionNueva(instalada: String, publicaciones: List<Publicacion>): VersionNueva? {
  val (publicacion, numeros) = laMasNueva(instalada, publicaciones) ?: return null
  val apk = publicacion.archivos.firstOrNull { it.nombre == NOMBRE_APK && enlaceSeguro(it.enlace) }?.enlace
  val enlace = apk ?: publicacion.pagina.takeIf { enlaceSeguro(it) } ?: return null
  return VersionNueva(numeros.joinToString("."), enlace)
}

/**
 * Para el computador: solo las versiones que ya traen su instalador ([archivo]). El enlace es la página
 * de la versión, que dice cómo se instala. El instalador solo va si se puede comprobar lo que llegue.
 */
fun versionParaPc(instalada: String, archivo: String, publicaciones: List<Publicacion>): VersionNueva? {
  val (publicacion, numeros) = laMasNueva(instalada, publicaciones.filter { p -> p.archivos.any { it.nombre == archivo } }) ?: return null
  if (!enlaceSeguro(publicacion.pagina)) return null
  val instalador = publicacion.archivos.first { it.nombre == archivo }.takeIf { enlaceSeguro(it.enlace) && it.huella != null && it.bytes > 0 }
  return VersionNueva(numeros.joinToString("."), publicacion.pagina, instalador)
}

private fun laMasNueva(instalada: String, publicaciones: List<Publicacion>): Pair<Publicacion, List<Int>>? {
  val actual = numerosDe(instalada) ?: return null
  return publicaciones
    .asSequence()
    .filter { !it.borrador && it.etiqueta.startsWith(PREFIJO_ETIQUETA) }
    .mapNotNull { p -> numerosDe(p.etiqueta.removePrefix(PREFIJO_ETIQUETA))?.let { p to it } }
    .filter { (_, n) -> !esMasNueva(PRIMERA_VERSION, n) && esMasNueva(n, actual) }
    .maxWithOrNull { (_, a), (_, b) -> if (esMasNueva(a, b)) 1 else if (esMasNueva(b, a)) -1 else 0 }
}

/** El texto del aviso. */
fun textoVersionNueva(version: String) = "Hay una versión nueva de Tonada ($version)."

/** El título de la notificación cuando la versión nueva ya se bajó sola con Wi-Fi. */
fun textoVersionLista(version: String) = "Tonada $version está lista"

/** Lo de abajo: instalarla cierra Tonada un momento, y con ella la música. */
const val DETALLE_VERSION_LISTA = "Toca para instalarla. La música se para un momento mientras se actualiza."

/** Cómo queda guardada en el celular la APK de cada versión: Tonada-2.3.apk. */
fun nombreDeApk(version: String) = "Tonada-$version.apk"

/** Lo que va bajando: si se corta, la próxima vez sigue desde ahí. */
const val SUFIJO_A_MEDIAS = ".parte"

private val APK_BAJADA = Regex("Tonada-(\\d+(?:\\.\\d+)*)\\.apk(?:\\.parte)?")

/**
 * Si un archivo de la carpeta de versiones ya sobra: lo que no es de Tonada y las APK (enteras o
 * a medias) de la versión instalada o de una más vieja. Las de una más nueva se quedan: para
 * instalarla, o para seguir bajándola donde quedó.
 */
fun sobra(nombre: String, instalada: String): Boolean {
  val version = APK_BAJADA.matchEntire(nombre)?.groupValues?.get(1)?.let(::numerosDe) ?: return true
  val actual = numerosDe(instalada) ?: return false
  return !esMasNueva(version, actual)
}

/** Si el enlace es el de la APK de una publicación (y no su página): esa se puede bajar sola. */
fun esEnlaceDeApk(enlace: String) = enlaceSeguro(enlace) && enlace.substringAfterLast('/') == NOMBRE_APK

/** Lo que importa de una APK para saber si actualiza esta Tonada. [firmas]: SHA-256 de cada una. */
data class DatosDeApk(val paquete: String, val codigo: Long, val firmas: Set<String>)

/**
 * Si se puede ofrecer para instalar: la misma app (el mismo paquete), más nueva (versionCode
 * mayor) y firmada con la misma llave. Android también lo revisa al instalar; esto es para no
 * ofrecer algo que va a fallar, ni instalar como otra app algo que llegó raro.
 */
fun esActualizacion(apk: DatosDeApk, instalada: DatosDeApk): Boolean =
  apk.paquete == instalada.paquete && apk.codigo > instalada.codigo && apk.firmas.isNotEmpty() && apk.firmas == instalada.firmas
