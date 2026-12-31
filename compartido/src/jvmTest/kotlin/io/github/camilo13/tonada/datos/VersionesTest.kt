package io.github.camilo13.tonada.datos

import io.github.camilo13.tonada.reglas.ArchivoPublicado
import io.github.camilo13.tonada.reglas.Publicacion
import kotlin.test.Test
import kotlin.test.assertEquals

class VersionesTest {
  @Test
  fun `se lee lo que responde GitHub`() {
    val json =
      """[{"tag_name":"v3.0","draft":false,"html_url":"https://github.com/Camilo13/tonada/releases/tag/v3.0","id":7,
        "assets":[{"name":"Tonada.apk","size":1,"browser_download_url":"https://github.com/Camilo13/tonada/releases/download/v3.0/Tonada.apk"},
        {"name":"b","size":3000000000,"browser_download_url":"c","digest":"sha256:${"0A".repeat(32)}"},{"name":"d","digest":null},{"digest":"md5:1"}]},
        {"tag_name":"v3.1"}, "raro"]"""
    val base = "https://github.com/Camilo13/tonada/releases"
    assertEquals(
      listOf(
        Publicacion(
          "v3.0",
          false,
          "$base/tag/v3.0",
          listOf(
            ArchivoPublicado("Tonada.apk", "$base/download/v3.0/Tonada.apk", bytes = 1),
            ArchivoPublicado("b", "c", "0a".repeat(32), 3_000_000_000),
            ArchivoPublicado("d", ""),
            ArchivoPublicado("", ""),
          ),
        ),
        Publicacion("v3.1", borrador = true, pagina = ""),
      ),
      publicacionesDe(json),
    )
  }
}
