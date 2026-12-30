package io.github.camilo13.tonada.datos

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * De la 2 a la 3: lo del archivo (dónde está, cuánto pesa, su número) sale de «canciones» a su
 * propia tabla. Los ♥, los conteos, los nombres cambiados y las listas quedan igual.
 *
 * SQLite de Android 8 no sabe quitar columnas: se copia a una tabla nueva y se cambia por la vieja.
 */
private val SEPARAR_ARCHIVOS =
  object : Migration(2, 3) {
    override suspend fun migrate(connection: SQLiteConnection) {
      connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `canciones_nueva` (`id` TEXT NOT NULL, `titulo` TEXT NOT NULL, `artista` TEXT NOT NULL, `album` TEXT, `pista` INTEGER, `duracionMs` INTEGER NOT NULL, `agregada` INTEGER NOT NULL, `origen` TEXT NOT NULL, `editada` INTEGER NOT NULL, `favorita` INTEGER NOT NULL, `favoritaEn` INTEGER NOT NULL, `reproducciones` INTEGER NOT NULL, `ultimaVez` INTEGER NOT NULL, PRIMARY KEY(`id`))"
      )
      connection.execSQL(
        "INSERT INTO canciones_nueva (id, titulo, artista, album, pista, duracionMs, agregada, origen, editada, favorita, favoritaEn, reproducciones, ultimaVez) SELECT id, titulo, artista, album, pista, duracionMs, agregada, origen, editada, favorita, favoritaEn, reproducciones, ultimaVez FROM canciones"
      )
      connection.execSQL(
        "CREATE TEMP TABLE archivos_de_antes AS SELECT id, mediaStoreId, rutaRelativa, nombreArchivo, tamano, albumId, disponible FROM canciones"
      )
      connection.execSQL("DROP TABLE canciones")
      connection.execSQL("ALTER TABLE canciones_nueva RENAME TO canciones")
      connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `archivos` (`cancionId` TEXT NOT NULL, `numero` INTEGER, `rutaRelativa` TEXT NOT NULL, `nombreArchivo` TEXT NOT NULL, `tamano` INTEGER NOT NULL, `albumId` INTEGER NOT NULL, `disponible` INTEGER NOT NULL, PRIMARY KEY(`cancionId`), FOREIGN KEY(`cancionId`) REFERENCES `canciones`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
      )
      connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_archivos_numero` ON `archivos` (`numero`)")
      connection.execSQL(
        "INSERT INTO archivos (cancionId, numero, rutaRelativa, nombreArchivo, tamano, albumId, disponible) SELECT id, mediaStoreId, rutaRelativa, nombreArchivo, tamano, albumId, disponible AND mediaStoreId IS NOT NULL FROM archivos_de_antes"
      )
      connection.execSQL("DROP TABLE archivos_de_antes")
    }
  }

/** Todas las que se escriben a mano, en orden. */
internal val MIGRACIONES: Array<Migration> = arrayOf(SEPARAR_ARCHIVOS)
