package app.dailymovement

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.io.Serializable
import java.time.LocalTime
import kotlin.random.Random

internal enum class Mode(val link: String) {
    MORNING("morning"),
    DAY("day");

    companion object {
        fun fromLink(link: String?) = entries.firstOrNull { it.link == link }
        fun at(time: LocalTime) = if (time.hour < 11) MORNING else DAY
    }
}

internal data class Video(
    val id: String,
    val title: String,
    val creator: String,
    val creatorKey: String,
    val durationSeconds: Double,
    val modes: Set<Mode>,
    val startSeconds: Int? = null,
) : Serializable {
    // SmartTube treats a zero timestamp as a request to resume at its saved position.
    val playbackStartSeconds get() = startSeconds ?: 1
    val playbackSeconds get() = (durationSeconds - playbackStartSeconds).coerceAtLeast(0.0)
}

internal data class MovementSession(val first: Video, val second: Video? = null) : Serializable {
    val playbackSeconds get() = first.playbackSeconds + (second?.playbackSeconds ?: 0.0)
}

internal data class Catalog(val videos: List<Video>) {
    fun hasCandidate(mode: Mode, excludedId: String?) = videos.any { mode in it.modes && it.id != excludedId }

    fun pick(mode: Mode, excludedId: String?, random: () -> Double = Random.Default::nextDouble): Video? =
        pick(videos.filter { mode in it.modes && it.id != excludedId }, random)

    fun pickSession(mode: Mode, excludedId: String?, random: () -> Double = Random.Default::nextDouble): MovementSession? {
        val first = pick(mode, excludedId, random) ?: return null
        if (first.playbackSeconds >= 300) return MovementSession(first)
        val partners = videos.filter {
            mode in it.modes && it.id != first.id && first.playbackSeconds + it.playbackSeconds in 360.0..600.0
        }
        return MovementSession(first, pick(partners, random))
    }

    private fun pick(candidates: List<Video>, random: () -> Double): Video? {
        val pools = candidates.groupBy { it.creatorKey }.values.toList()
        if (pools.isEmpty()) return null
        val pool = pools[(random() * pools.size).toInt()]
        return pool[(random() * pool.size).toInt()]
    }

    companion object {
        private val videoId = Regex("[A-Za-z0-9_-]{11}")

        fun parse(source: String): Catalog {
            try {
                val tokens = JSONTokener(source)
                val root = tokens.nextValue() as? JSONObject
                require(root != null && tokens.nextClean() == '\u0000') { "Expected one catalog object" }
                val channelKeys = root.getJSONArray("channels").objects().map { channel ->
                    channel.text("name")
                    channel.text("url")
                    channel.text("key")
                }
                require(channelKeys.toSet().size == channelKeys.size) { "Duplicate channel keys" }
                val videos = root.getJSONArray("videos").objects().map { row ->
                    val id = row.text("id")
                    val creatorKey = row.text("creatorKey")
                    val duration = (row.get("durationSeconds") as? Number)?.toDouble()
                    val modeList = row.getJSONArray("modes")
                    val modes = List(modeList.length()) { index ->
                        requireNotNull(Mode.fromLink(modeList.get(index) as? String)) { "Invalid mode for $id" }
                    }.toSet()
                    require(videoId.matches(id) && creatorKey in channelKeys) { "Invalid video or channel: $id" }
                    require(duration != null && duration.isFinite() && duration > 0) { "Invalid duration for $id" }
                    require(modes.isNotEmpty() && modes.size == modeList.length()) { "Invalid modes for $id" }
                    val startSeconds = row.opt("startSeconds") as? Int
                    require(!row.has("startSeconds") || (startSeconds != null && startSeconds > 0 && startSeconds < duration)) {
                        "Invalid startSeconds for $id"
                    }
                    Video(id, row.text("title"), row.text("creator"), creatorKey, duration, modes, startSeconds)
                }
                require(videos.isNotEmpty() && videos.map { it.id }.toSet().size == videos.size) {
                    "The catalog must contain unique videos"
                }
                return Catalog(videos)
            } catch (error: JSONException) {
                throw IllegalArgumentException("Invalid video catalog", error)
            }
        }

        private fun JSONArray.objects() = List(length(), ::getJSONObject)

        private fun JSONObject.text(key: String) = requireNotNull((get(key) as? String)?.takeIf(String::isNotBlank)) {
            "Invalid catalog field: $key"
        }
    }
}
