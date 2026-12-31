package io.github.camilo13.tonada.reglas

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class ActualizacionTest {
  private val base = "https://github.com/Camilo13/tonada/releases"

  private fun publicacion(etiqueta: String, borrador: Boolean = false, conApk: Boolean = true) =
    Publicacion(
      etiqueta = etiqueta,
      borrador = borrador,
      pagina = "$base/tag/$etiqueta",
      archivos = if (conApk) listOf(ArchivoPublicado(NOMBRE_APK, "$base/download/$etiqueta/$NOMBRE_APK")) else emptyList(),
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
  fun alComputadorSoloLeSirvenLasQueTraenSuInstalador() {
    val suyo = ArchivoPublicado("Tonada-Linux.tar.gz", "$base/download/v3.0/Tonada-Linux.tar.gz", "ab".repeat(32), 100)
    fun conInstalador(a: ArchivoPublicado) = listOf(publicacion("v3.1"), publicacion("v3.0").let { it.copy(archivos = it.archivos + a) })
    assertEquals(VersionNueva("3.0", "$base/tag/v3.0", suyo), versionParaPc("0.0-prueba4", "Tonada-Linux.tar.gz", conInstalador(suyo)))
    assertNull(versionParaPc("0.0-prueba4", "Tonada-Windows.msi", conInstalador(suyo)))
    assertNull(versionParaPc("3.0", "Tonada-Linux.tar.gz", conInstalador(suyo)))
    // Lo que no se puede comprobar, o viene de otra parte, no se instala solo: queda la página.
    for (raro in listOf(suyo.copy(huella = null), suyo.copy(bytes = 0), suyo.copy(enlace = "https://otro.com/Tonada-Linux.tar.gz"))) {
      assertEquals(VersionNueva("3.0", "$base/tag/v3.0"), versionParaPc("2.9", "Tonada-Linux.tar.gz", conInstalador(raro)))
    }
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
    val rara = Publicacion("v2.1", false, "https://otro.com/x", listOf(ArchivoPublicado(NOMBRE_APK, "https://otro.com/Tonada.apk")))
    assertNull(versionNueva("2.0", listOf(rara)))
  }

  @Test
  fun siLaInstaladaNoTieneNumeroNoAvisa() {
    assertNull(versionNueva("", listOf(publicacion("v2.1"))))
  }

  @Test
  fun `sobran las apk viejas no la nueva ni lo que va bajando de ella`() {
    assertTrue(sobra("Tonada-2.2.apk", "2.3"))
    assertTrue(sobra("Tonada-2.3.apk", "2.3"))
    assertTrue(sobra("Tonada-2.3.apk.parte", "2.3"))
    assertFalse(sobra("Tonada-2.4.apk.parte", "2.3"))
    assertTrue(sobra("Tonada-2.4.apk.tmp", "2.3"))
    assertTrue(sobra("otra.apk", "2.3"))
    assertFalse(sobra("Tonada-2.4.apk", "2.3"))
    assertFalse(sobra("Tonada-2.10.apk", "2.9-prueba"))
    assertEquals("Tonada-2.4.apk", nombreDeApk("2.4"))
  }

  @Test
  fun `solo se baja sola la apk de una publicacion no la pagina`() {
    assertTrue(esEnlaceDeApk("$base/download/v2.3/Tonada.apk"))
    assertFalse(esEnlaceDeApk("$base/tag/v2.3"))
    assertFalse(esEnlaceDeApk("https://otro.com/Camilo13/tonada/releases/download/v2.3/Tonada.apk"))
  }

  @Test
  fun `se ofrece solo si es la misma app mas nueva y con la misma firma`() {
    val instalada = DatosDeApk("io.github.camilo13.tonada", 10_009, setOf("f680332c"))
    assertTrue(esActualizacion(instalada.copy(codigo = 10_012), instalada))
    assertFalse(esActualizacion(instalada.copy(codigo = 10_009), instalada))
    assertFalse(esActualizacion(instalada.copy(codigo = 10_012, paquete = "com.otra"), instalada))
    assertFalse(esActualizacion(instalada.copy(codigo = 10_012, firmas = setOf("otra")), instalada))
    assertFalse(esActualizacion(instalada.copy(codigo = 10_012, firmas = emptySet()), instalada.copy(firmas = emptySet())))
  }
}
