package app.dailymovement

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.LocalTime

class CatalogTest {
    @get:Rule val folder = TemporaryFolder()

    private val fixture = JSONObject(checkNotNull(javaClass.getResource("/catalog-selection.json")).readText())
    private val snapshot = fixture.getJSONObject("catalog").toString()

    @Test fun `selection uses the same channel and video draws as web`() {
        val catalog = Catalog.parse(snapshot)
        val draws = fixture.getJSONArray("draws")
        repeat(draws.length()) { index ->
            val row = draws.getJSONObject(index)
            val mode = Mode.fromLink(row.getString("mode"))!!
            val random = row.getJSONArray("random")
            var draw = 0
            val next = catalog.pick(mode, row.optString("exclude")) { random.getDouble(draw++) }
            assertEquals(row.getString("expected"), next?.id)
        }
        val dayOnly = Catalog(listOf(catalog.videos.single { it.id == "bbbbbbbbbb1" }))
        assertFalse(dayOnly.hasCandidate(Mode.DAY, "bbbbbbbbbb1"))
        assertNull(dayOnly.pick(Mode.DAY, "bbbbbbbbbb1"))
    }

    @Test fun `local time switches mode at 11, 20 and midnight`() {
        assertEquals(Mode.MORNING, Mode.at(LocalTime.of(10, 59, 59)))
        assertEquals(Mode.DAY, Mode.at(LocalTime.of(11, 0)))
        assertEquals(Mode.DAY, Mode.at(LocalTime.of(19, 59, 59)))
        assertEquals(Mode.NIGHT, Mode.at(LocalTime.of(20, 0)))
        assertEquals(Mode.NIGHT, Mode.at(LocalTime.MAX))
        assertEquals(Mode.MORNING, Mode.at(LocalTime.MIDNIGHT))
        assertEquals(Mode.NIGHT, Mode.fromLink("night"))
        assertNull(Mode.fromLink("evening"))
    }

    @Test fun `a pre-upgrade cache or download cannot displace night routines`() {
        val legacy = snapshot.replace("\"night\"", "\"day\"")
        val cache = File(folder.root, "catalog.json")
        cache.writeText(legacy)
        val store = CatalogStore(cache) { snapshot }
        assertEquals("nnnnnnnnnnn", store.load().pick(Mode.NIGHT, null)?.id)
        store.refresh { snapshot }
        assertThrows(IllegalArgumentException::class.java) { store.refresh { legacy } }
        assertEquals(snapshot, cache.readText())
    }

    @Test fun `reads optional start time and rejects a start at the end`() {
        val videos = Catalog.parse(snapshot).videos
        assertEquals(16, videos.first().startSeconds)
        assertNull(videos.last().startSeconds)
        val invalid = JSONObject(snapshot)
        invalid.getJSONArray("videos").getJSONObject(0).put("startSeconds", 300)
        assertThrows(IllegalArgumentException::class.java) { Catalog.parse(invalid.toString()) }
    }

    @Test fun `startup falls back and only a valid refresh replaces its last good cache`() {
        val cache = File(folder.root, "catalog.json")
        val store = CatalogStore(cache) { snapshot }
        assertEquals("Work break", store.load().videos.last().title)
        assertEquals("Work break", CatalogStore(folder.root) { snapshot }.load().videos.last().title)
        cache.writeText("{truncated")
        assertEquals("Work break", store.load().videos.last().title)
        assertThrows(IllegalArgumentException::class.java) { store.refresh { "{}" } }
        val updated = snapshot.replace("Work break", "New work break")
        assertEquals("New work break", store.refresh { updated }.videos.last().title)
        val lastGood = cache.readText()
        assertThrows(IOException::class.java) { store.refresh { throw IOException("offline") } }
        val wrongCreator = updated.replace("\"creatorKey\":\"@first\"", "\"creatorKey\":\"@missing\"")
        assertThrows(IllegalArgumentException::class.java) { store.refresh { wrongCreator } }
        assertEquals(lastGood, cache.readText())
        assertEquals("New work break", store.load().videos.last().title)
    }
}
