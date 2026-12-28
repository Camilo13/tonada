package io.github.camilo13.tonada.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import io.github.camilo13.tonada.datos.Apariencia
import io.github.camilo13.tonada.reglas.Acento

/** Los colores de cada modo de la web (web/css/app.css: [data-tema='oscuro'] y [data-tema='sol']). */
private class Colores(
  val fondo: Color,
  val superficie: Color,
  val superficie2: Color,
  val texto: Color,
  val texto2: Color,
  val peligro: Color,
  val sobrePeligro: Color,
  val avisoFondo: Color,
  val avisoTexto: Color,
)

private val OSCURO =
  Colores(
    fondo = Color(0xFF0F1115),
    superficie = Color(0xFF181A20),
    superficie2 = Color(0xFF22252C),
    texto = Color(0xFFF2F4F8),
    texto2 = Color(0xFFB6BCC8),
    peligro = Color(0xFFFF7A6B),
    sobrePeligro = Color(0xFF1D0603),
    avisoFondo = Color(0xFFF2F4F8),
    avisoTexto = Color(0xFF101217),
  )

/** «Modo sol»: claro y de alto contraste, para leer al aire libre. */
private val SOL =
  Colores(
    fondo = Color(0xFFF4F5F7),
    superficie = Color(0xFFFFFFFF),
    superficie2 = Color(0xFFE6E8ED),
    texto = Color(0xFF0C0E13),
    texto2 = Color(0xFF3D4350),
    peligro = Color(0xFFB42318),
    sobrePeligro = Color(0xFFFFFFFF),
    avisoFondo = Color(0xFF1B1E25),
    avisoTexto = Color(0xFFF2F4F8),
  )

/**
 * Los colores de la app. El acento va en primary (botones, el ♥, lo prendido) y su versión
 * para texto en secondary (la canción que suena). Los chips elegidos llevan el acento, como en la web.
 */
private fun esquema(claro: Boolean, a: Acento): ColorScheme {
  val c = if (claro) SOL else OSCURO
  val acento = Color(if (claro) a.claro else a.oscuro)
  val acentoTexto = Color(if (claro) a.claroTexto else a.oscuroTexto)
  val sobreAcento = Color(if (claro) a.claroSobre else a.oscuroSobre)
  val base = if (claro) lightColorScheme() else darkColorScheme()
  return base.copy(
    primary = acento,
    onPrimary = sobreAcento,
    primaryContainer = lerp(c.fondo, acento, if (claro) 0.14f else 0.16f),
    onPrimaryContainer = c.texto,
    secondary = acentoTexto,
    onSecondary = sobreAcento,
    secondaryContainer = acento,
    onSecondaryContainer = sobreAcento,
    tertiary = acentoTexto,
    background = c.fondo,
    onBackground = c.texto,
    surface = c.fondo,
    onSurface = c.texto,
    surfaceVariant = c.superficie2,
    onSurfaceVariant = c.texto2,
    surfaceContainerLowest = c.fondo,
    surfaceContainerLow = c.superficie,
    surfaceContainer = c.superficie,
    surfaceContainerHigh = c.superficie2,
    surfaceContainerHighest = c.superficie2,
    outline = c.texto2,
    outlineVariant = c.superficie2,
    error = c.peligro,
    onError = c.sobrePeligro,
    inverseSurface = c.avisoFondo,
    inverseOnSurface = c.avisoTexto,
    inversePrimary = Color(if (claro) a.oscuroTexto else a.claroTexto),
  )
}

/**
 * La letra del celular, sin el tamaño que se eligió en Tonada: para el selector de tamaño, que
 * muestra cómo queda cada opción y no debe crecer ni achicarse al tocarlas.
 */
val LocalDensidadDelCelular = staticCompositionLocalOf<Density?> { null }

/** Si la pantalla se ve clara: algunas cosas (los degradados, las carátulas vacías) cambian. */
val LocalTemaClaro = staticCompositionLocalOf { false }

/**
 * El modo, el color y el tamaño de la letra que eligió la persona en Ajustes. «Automático» sigue
 * al celular. La letra cambia en toda la app porque todos los textos van en sp; lo demás (íconos,
 * botones, márgenes) va en dp y se queda igual.
 */
@Composable
fun TemaTonada(apariencia: Apariencia, contenido: @Composable () -> Unit) {
  val claro = apariencia.tema.claro(celularClaro = !isSystemInDarkTheme())
  val colores = remember(claro, apariencia.acento) { esquema(claro, apariencia.acento) }
  val celular = LocalDensity.current
  val densidad =
    remember(celular, apariencia.letra) { Density(celular.density, apariencia.letra.escalaCon(celular.fontScale)) }
  CompositionLocalProvider(
    LocalTemaClaro provides claro,
    LocalDensidadDelCelular provides celular,
    LocalDensity provides densidad,
  ) {
    MaterialTheme(colorScheme = colores, content = contenido)
  }
}

/** El color de acento para texto: la canción que suena, lo prendido. */
val colorAcentoTexto: Color
  @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondary
