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

    @Test fun `local time switches mode at eleven`() {
        assertEquals(Mode.MORNING, Mode.at(LocalTime.of(10, 59, 59)))
        assertEquals(Mode.DAY, Mode.at(LocalTime.of(11, 0)))
    }

    @Test fun `reads optional start time and rejects a start at the end`() {
        val videos = Catalog.parse(snapshot).videos
        assertEquals(16, videos.first().startSeconds)
        assertNull(videos.last().startSeconds)
        val invalid = JSONObject(snapshot)
        invalid.getJSONArray("videos").getJSONObject(0).put("startSeconds", 300)
        assertThrows(IllegalArgumentException::class.java) { Catalog.parse(invalid.toString()) }
    }

    @Test fun `a short routine gets a different routine in the same mode within the session length`() {
        val template = Catalog.parse(snapshot).videos.first()
        val first = template.copy(durationSeconds = 310.0, startSeconds = 70, modes = setOf(Mode.DAY))
        val wrongMode = first.copy(id = "wrong-mode", modes = setOf(Mode.MORNING))
        val tooShort = first.copy(id = "too-short", durationSeconds = 110.0)
        val tooLong = first.copy(id = "too-long", durationSeconds = 431.0)
        val second = first.copy(id = "second", durationSeconds = 330.0, startSeconds = 30)
        val catalog = Catalog(listOf(first, wrongMode, tooShort, tooLong, second))

        assertEquals(MovementSession(first, second), catalog.pickSession(Mode.DAY, null) { 0.0 })
        assertEquals(MovementSession(first), Catalog(listOf(first, wrongMode, tooShort, tooLong))
            .pickSession(Mode.DAY, null) { 0.0 })
        assertEquals(MovementSession(second), catalog.pickSession(Mode.DAY, first.id) { 0.999 })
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
