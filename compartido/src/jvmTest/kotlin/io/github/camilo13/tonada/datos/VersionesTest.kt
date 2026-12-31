package io.github.camilo13.tonada.datos

import io.github.camilo13.tonada.reglas.Publicacion
import kotlin.test.Test
import kotlin.test.assertEquals

class VersionesTest {
  @Test
  fun `se lee lo que responde GitHub`() {
    val json =
      """[{"tag_name":"v3.0","draft":false,"html_url":"https://github.com/Camilo13/tonada/releases/tag/v3.0","id":7,
        "assets":[{"name":"Tonada.apk","size":1,"browser_download_url":"https://github.com/Camilo13/tonada/releases/download/v3.0/Tonada.apk"}]},
        {"tag_name":"v3.1"}, "raro"]"""
    val base = "https://github.com/Camilo13/tonada/releases"
    assertEquals(
      listOf(Publicacion("v3.0", false, "$base/tag/v3.0", listOf("Tonada.apk" to "$base/download/v3.0/Tonada.apk")), Publicacion("v3.1", borrador = true, pagina = "")),
      publicacionesDe(json),
    )
  }
}
