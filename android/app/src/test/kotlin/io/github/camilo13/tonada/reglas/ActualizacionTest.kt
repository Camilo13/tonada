package io.github.camilo13.tonada.reglas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActualizacionTest {
  private val base = "https://github.com/Camilo13/tonada/releases"

  private fun publicacion(etiqueta: String, borrador: Boolean = false, conApk: Boolean = true) =
    Publicacion(
      etiqueta = etiqueta,
      borrador = borrador,
      pagina = "$base/tag/$etiqueta",
      archivos = if (conApk) listOf(NOMBRE_APK to "$base/download/$etiqueta/$NOMBRE_APK") else emptyList(),
    )

  @Test
  fun losNumerosDeUnaVersion() {
    assertEquals(listOf(0, 2), numerosDe("0.2"))
    assertEquals(listOf(1, 10), numerosDe("1.10-prueba"))
    assertEquals(listOf(3), numerosDe(" 3 "))
    assertNull(numerosDe(""))
    assertNull(numerosDe("v1.2"))
    assertNull(numerosDe("1..2"))
    assertNull(numerosDe("1.-2"))
  }

  @Test
  fun cualEsMasNueva() {
    assertTrue(esMasNueva(listOf(1, 10), listOf(1, 9)))
    assertTrue(esMasNueva(listOf(0, 2), listOf(0, 1, 9)))
    assertFalse(esMasNueva(listOf(1, 2), listOf(1, 2, 0)))
    assertFalse(esMasNueva(listOf(1, 2), listOf(1, 2)))
    assertFalse(esMasNueva(listOf(0, 9), listOf(1)))
  }

  @Test
  fun soloSeAbrenEnlacesDeLasPublicacionesDeTonada() {
    assertTrue(enlaceSeguro("$base/download/nativa-v0.2/TonadaNueva.apk"))
    assertTrue(enlaceSeguro("$base/tag/nativa-v0.2"))
    assertTrue(enlaceSeguro("https://GitHub.com/Camilo13/tonada/releases/tag/nativa-v0.2"))
    assertFalse(enlaceSeguro("http://github.com/Camilo13/tonada/releases/tag/nativa-v0.2"))
    assertFalse(enlaceSeguro("https://github.com.otro.com/Camilo13/tonada/releases/x"))
    assertFalse(enlaceSeguro("https://alguien@github.com/Camilo13/tonada/releases/x"))
    assertFalse(enlaceSeguro("https://github.com:8443/Camilo13/tonada/releases/x"))
    assertFalse(enlaceSeguro("https://github.com/Camilo13/tonada/releases/../../otro/repo"))
    assertFalse(enlaceSeguro("https://github.com/otro/tonada/releases/x"))
    assertFalse(enlaceSeguro("intent://algo"))
    assertFalse(enlaceSeguro("no es un enlace"))
  }

  @Test
  fun avisaDeLaMasNuevaYBajaLaApk() {
    val nueva = versionNueva("0.1", listOf(publicacion("nativa-v0.2"), publicacion("nativa-v0.10"), publicacion("v1.4")))
    assertEquals(VersionNueva("0.10", "$base/download/nativa-v0.10/$NOMBRE_APK"), nueva)
  }

  @Test
  fun laDePruebaSeComparaSinElSufijo() {
    assertNull(versionNueva("0.2-prueba", listOf(publicacion("nativa-v0.2"))))
    assertEquals("0.3", versionNueva("0.2-prueba", listOf(publicacion("nativa-v0.3")))?.version)
  }

  @Test
  fun noAvisaSiYaEstaAlDiaOSiSoloHayDeLaVieja() {
    assertNull(versionNueva("0.2", listOf(publicacion("nativa-v0.2"), publicacion("nativa-v0.1"))))
    assertNull(versionNueva("0.1", listOf(publicacion("v1.4"), publicacion("v1.3"))))
    assertNull(versionNueva("0.1", emptyList()))
  }

  @Test
  fun noCuentanLosBorradoresNiLasEtiquetasRaras() {
    assertNull(versionNueva("0.1", listOf(publicacion("nativa-v0.5", borrador = true), publicacion("nativa-vprueba"))))
  }

  @Test
  fun sinApkAbreLaPaginaYConEnlacesRarosNoAvisa() {
    assertEquals("$base/tag/nativa-v0.2", versionNueva("0.1", listOf(publicacion("nativa-v0.2", conApk = false)))?.enlace)
    val rara =
      Publicacion("nativa-v0.2", false, "https://otro.com/x", listOf(NOMBRE_APK to "https://otro.com/TonadaNueva.apk"))
    assertNull(versionNueva("0.1", listOf(rara)))
  }

  @Test
  fun siLaInstaladaNoTieneNumeroNoAvisa() {
    assertNull(versionNueva("", listOf(publicacion("nativa-v0.2"))))
  }
}
