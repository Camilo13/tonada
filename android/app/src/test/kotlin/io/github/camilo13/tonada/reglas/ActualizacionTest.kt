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
    assertTrue(enlaceSeguro("$base/download/v2.1/Tonada.apk"))
    assertTrue(enlaceSeguro("$base/tag/v2.1"))
    assertTrue(enlaceSeguro("https://GitHub.com/Camilo13/tonada/releases/tag/v2.1"))
    assertFalse(enlaceSeguro("http://github.com/Camilo13/tonada/releases/tag/v2.1"))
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
    val nueva = versionNueva("2.0", listOf(publicacion("v2.1"), publicacion("v2.10"), publicacion("v1.4")))
    assertEquals(VersionNueva("2.10", "$base/download/v2.10/$NOMBRE_APK"), nueva)
  }

  @Test
  fun laDePruebaSeComparaSinElSufijo() {
    assertNull(versionNueva("2.0-prueba", listOf(publicacion("v2.0"))))
    assertEquals("2.1", versionNueva("2.0-prueba", listOf(publicacion("v2.1")))?.version)
  }

  @Test
  fun noAvisaSiYaEstaAlDiaOSiSoloHayDeLaVieja() {
    assertNull(versionNueva("2.1", listOf(publicacion("v2.1"), publicacion("v2.0"))))
    // Las v1.x son la Tonada vieja: no se ofrecen ni a una app con un número menor.
    assertNull(versionNueva("0.1", listOf(publicacion("v1.4"), publicacion("v1.3"))))
    assertEquals("2.0", versionNueva("0.1", listOf(publicacion("v1.4"), publicacion("v2.0")))?.version)
    assertNull(versionNueva("2.0", emptyList()))
  }

  @Test
  fun noCuentanLosBorradoresNiLasEtiquetasRaras() {
    assertNull(versionNueva("2.0", listOf(publicacion("v2.5", borrador = true), publicacion("vprueba"), publicacion("nativa-v3.0"))))
  }

  @Test
  fun sinApkAbreLaPaginaYConEnlacesRarosNoAvisa() {
    assertEquals("$base/tag/v2.1", versionNueva("2.0", listOf(publicacion("v2.1", conApk = false)))?.enlace)
    val rara = Publicacion("v2.1", false, "https://otro.com/x", listOf(NOMBRE_APK to "https://otro.com/Tonada.apk"))
    assertNull(versionNueva("2.0", listOf(rara)))
  }

  @Test
  fun siLaInstaladaNoTieneNumeroNoAvisa() {
    assertNull(versionNueva("", listOf(publicacion("v2.1"))))
  }
}
