package app.dailymovement

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.util.logging.Level
import java.util.logging.Logger

internal class CatalogStore(private val cache: File, private val snapshot: () -> String) {
    fun load(): Catalog {
        if (cache.exists()) {
            try {
                return Catalog.parse(cache.readText())
            } catch (error: IOException) {
                logger.log(Level.WARNING, "Catalog cache unreadable, using snapshot", error)
            } catch (error: IllegalArgumentException) {
                logger.log(Level.WARNING, "Catalog cache invalid, using snapshot", error)
            }
        }
        return Catalog.parse(snapshot())
    }

    fun refresh(fetch: () -> String): Catalog {
        val source = fetch()
        val valid = Catalog.parse(source)
        val pending = Files.createTempFile(cache.parentFile!!.toPath(), "catalog-", ".tmp")
        try {
            pending.toFile().writeText(source)
            Files.move(pending, cache.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(pending)
        }
        return valid
    }

    companion object {
        private val logger = Logger.getLogger(CatalogStore::class.java.name)
        private const val CATALOG_URL = "https://zewelor.github.io/daily-movement/catalog.json"

        fun download(): String {
            val connection = URL(CATALOG_URL).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 5_000
                connection.readTimeout = 5_000
                val status = connection.responseCode
                if (status != HttpURLConnection.HTTP_OK) throw IOException("Catalog HTTP $status")
                return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }
    }
}
