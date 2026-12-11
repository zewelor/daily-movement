package app.dailymovement

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalTime
import java.util.concurrent.Executors
import java.util.concurrent.Future

class MainActivity : Activity() {
    private enum class Failure(val message: Int) {
        CATALOG(R.string.catalog_unavailable),
        EMPTY_MODE(R.string.empty_mode),
        PLAYER(R.string.player_unavailable),
    }

    private lateinit var store: CatalogStore
    private var catalog: Catalog? = null
    private var selected: MovementSession? = null
    private var played = false
    private var mode = Mode.MORNING
    private var failure: Failure? = null
    private var thumbnailRequest: Future<*>? = null

    private lateinit var thumbnail: ImageView
    private lateinit var title: TextView
    private lateinit var details: TextView
    private lateinit var status: TextView
    private lateinit var playButton: Button
    private lateinit var nextButton: Button
    private lateinit var exit: Button
    private lateinit var modeButtons: RadioGroup
    private lateinit var morning: RadioButton
    private lateinit var daytime: RadioButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = CatalogStore(File(filesDir, "catalog.json")) {
            assets.open("catalog.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
        loadCatalog()
        createScreen()
        if (savedInstanceState == null) {
            if (!enter(intent)) {
                finish()
                return
            }
        } else {
            mode = Mode.fromLink(savedInstanceState.getString("mode")) ?: Mode.at(LocalTime.now())
            @Suppress("DEPRECATION")
            selected = savedInstanceState.getSerializable("session") as? MovementSession
                ?: (savedInstanceState.getSerializable("video") as? Video)?.let { MovementSession(it) }
            played = savedInstanceState.getBoolean("played")
            failure = savedInstanceState.getString("failure")?.let(Failure::valueOf)
            render()
        }
        refreshCatalog()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (enter(intent)) {
            setIntent(intent)
            refreshCatalog()
        }
    }

    override fun onResume() {
        super.onResume()
        focusAction()
    }

    override fun onDestroy() {
        thumbnailRequest?.cancel(false)
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("mode", mode.link)
        outState.putSerializable("session", selected)
        outState.putBoolean("played", played)
        outState.putString("failure", failure?.name)
    }

    @Deprecated("Handles the TV remote BACK key on Android 8 and later")
    override fun onBackPressed() {
        finish()
    }

    private fun enter(entry: Intent): Boolean {
        val link = entry.data
        val autoplay: Boolean
        val requestedMode: Mode?
        when (entry.action) {
            Intent.ACTION_MAIN -> {
                autoplay = true
                requestedMode = null
            }
            Intent.ACTION_VIEW -> {
                if (link == null || link.encodedPath.orEmpty() !in listOf("", "/play")) return false
                requestedMode = Mode.fromLink(link.host)
                if (requestedMode == null && link.host != "auto") return false
                autoplay = link.encodedPath == "/play"
            }
            else -> return false
        }
        mode = requestedMode ?: Mode.at(LocalTime.now())
        draw(autoplay)
        return true
    }

    private fun draw(autoplay: Boolean, exclude: String? = null) {
        selected = catalog?.pickSession(mode, exclude)?.let { session ->
            if (session.second != null && sessionPlayer() == null) MovementSession(session.first) else session
        }
        played = false
        failure = when {
            catalog == null -> Failure.CATALOG
            selected == null -> Failure.EMPTY_MODE
            else -> null
        }
        render()
        focusAction()
        if (autoplay && selected != null) play()
    }

    private fun switchMode(nextMode: Mode) {
        if (mode == nextMode) return
        mode = nextMode
        val exclude = selected?.first?.id?.takeIf { catalog?.hasCandidate(mode, it) == true }
        draw(autoplay = false, exclude = exclude)
    }

    private fun play() {
        val session = checkNotNull(selected)
        val video = session.first
        val second = session.second
        if (second == null) {
            val url = Uri.Builder().scheme("youtube").authority("www.youtube.com").path("watch")
                .appendQueryParameter("v", video.id).appendQueryParameter("t", "${video.playbackStartSeconds}s").build()
            for (target in STOCK_PLAYERS + SESSION_COMPANION) {
                val handoff = Intent(Intent.ACTION_VIEW, url).setPackage(target).putExtra("finish_on_ended", true)
                if (openPlayer(handoff)) return
            }
        } else {
            val player = sessionPlayer()
            if (player != null) {
                val handoff = Intent(PLAY_SESSION).setPackage(player)
                    .putExtra("video_ids", arrayOf(video.id, second.id))
                    .putExtra("start_seconds", intArrayOf(video.playbackStartSeconds, second.playbackStartSeconds))
                if (openPlayer(handoff)) return
            }
        }
        failure = Failure.PLAYER
        render()
        focusAction()
    }

    private fun sessionPlayer() = (listOf(SESSION_COMPANION) + STOCK_PLAYERS).firstOrNull {
        Intent(PLAY_SESSION).setPackage(it).resolveActivity(packageManager) != null
    }

    private fun openPlayer(handoff: Intent): Boolean {
        try {
            startActivity(handoff)
        } catch (_: ActivityNotFoundException) {
            return false
        } catch (error: SecurityException) {
            Log.w(TAG, "Could not open ${handoff.`package`}", error)
            return false
        }
        played = true
        failure = null
        render()
        return true
    }

    private fun loadCatalog() {
        try {
            catalog = store.load()
        } catch (error: IOException) {
            Log.e(TAG, "Could not read the bundled catalog", error)
        } catch (error: IllegalArgumentException) {
            Log.e(TAG, "Bundled catalog is invalid", error)
        }
    }

    private fun refreshCatalog() {
        refreshes.execute {
            try {
                val updated = store.refresh { CatalogStore.download() }
                runOnUiThread {
                    if (!isDestroyed) {
                        catalog = updated
                        render()
                    }
                }
            } catch (error: IOException) {
                Log.w(TAG, "Catalog refresh failed", error)
            } catch (error: IllegalArgumentException) {
                Log.w(TAG, "Catalog refresh returned invalid data", error)
            }
        }
    }

    private fun createScreen() {
        thumbnail = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                setColor(getColor(R.color.tv_surface))
                cornerRadius = dp(12).toFloat()
            }
            clipToOutline = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            visibility = View.GONE
        }
        title = TextView(this).apply {
            textSize = 32f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(getColor(R.color.tv_text))
        }
        details = TextView(this).apply {
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.tv_muted))
        }
        status = TextView(this).apply {
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.tv_muted))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        nextButton = Button(this).apply {
            setOnClickListener {
                when (failure) {
                    Failure.PLAYER -> play()
                    Failure.CATALOG -> {
                        loadCatalog()
                        if (catalog == null) refreshCatalog()
                        draw(autoplay = false)
                    }
                    Failure.EMPTY_MODE -> draw(autoplay = false)
                    null -> draw(autoplay = true, exclude = selected?.first?.id)
                }
            }
        }
        playButton = Button(this).apply {
            setOnClickListener { play() }
        }
        exit = Button(this).apply {
            setText(R.string.exit)
            setOnClickListener { finish() }
        }
        val actions = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(16), 0, dp(14))
            for (button in listOf(playButton, nextButton, exit)) {
                button.isAllCaps = false
                button.textSize = 20f
                button.setTextColor(getColorStateList(R.color.action_label))
                button.setBackgroundResource(R.drawable.action_button)
                button.stateListAnimator = null
                button.minimumHeight = dp(48)
                button.setPadding(0, dp(8), 0, dp(8))
                val width = if (button === nextButton) 184 else 144
                addView(button, LayoutParams(dp(width), LayoutParams.WRAP_CONTENT).apply {
                    leftMargin = dp(6)
                    rightMargin = dp(6)
                })
            }
        }
        morning = modeButton(R.string.morning, Mode.MORNING)
        daytime = modeButton(R.string.daytime, Mode.DAY)
        modeButtons = RadioGroup(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(morning)
            addView(daytime)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(56), dp(28), dp(56), dp(28))
            addView(thumbnail, LayoutParams(dp(352), dp(198)).apply {
                bottomMargin = dp(14)
            })
            addView(title)
            addView(details)
            addView(status)
            addView(actions, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
            addView(modeButtons, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            isFocusable = false
            setBackgroundColor(getColor(R.color.tv_background))
            addView(content)
        })
    }

    private fun modeButton(label: Int, mode: Mode) = RadioButton(this).apply {
        id = View.generateViewId()
        setText(label)
        textSize = 18f
        setTextColor(getColor(R.color.tv_text))
        buttonTintList = getColorStateList(R.color.mode_marker)
        setBackgroundResource(R.drawable.mode_focus)
        minimumHeight = dp(48)
        setPadding(dp(10), 0, dp(14), 0)
        setOnClickListener { switchMode(mode) }
    }

    private fun render() {
        val session = selected
        val video = session?.first
        showThumbnail(video?.id)
        title.text = video?.title ?: getString(R.string.app_name)
        details.visibility = if (video == null) View.GONE else View.VISIBLE
        if (video != null) {
            val seconds = video.durationSeconds.toLong()
            val second = session.second
            details.text = if (second == null) {
                getString(R.string.video_details, video.creator, seconds / 60, seconds % 60)
            } else {
                val total = session.playbackSeconds.toLong()
                getString(R.string.session_details, second.title, total / 60, total % 60)
            }
        }
        val problem = failure
        status.visibility = if (problem == null) View.GONE else View.VISIBLE
        if (problem != null) status.setText(problem.message)
        nextButton.setText(if (problem == null) R.string.next_routine else R.string.retry)
        nextButton.isEnabled = problem != null || catalog?.hasCandidate(mode, video?.id) == true
        playButton.setText(if (played) R.string.repeat else R.string.play)
        playButton.visibility = if (problem == null && video != null) View.VISIBLE else View.GONE
        exit.visibility = if (problem == null) View.GONE else View.VISIBLE
        modeButtons.visibility = if (problem == null || problem == Failure.EMPTY_MODE) View.VISIBLE else View.GONE
        modeButtons.check(if (mode == Mode.MORNING) morning.id else daytime.id)
    }

    private fun showThumbnail(videoId: String?) {
        if (thumbnail.tag == videoId) return
        thumbnailRequest?.cancel(false)
        thumbnail.tag = videoId
        thumbnail.setImageDrawable(null)
        thumbnail.visibility = View.GONE
        if (videoId == null) return

        thumbnailRequest = thumbnails.submit {
            try {
                val url = URL("https://i.ytimg.com/vi/$videoId/mqdefault.jpg")
                val connection = url.openConnection() as HttpURLConnection
                val bitmap = try {
                    connection.connectTimeout = 4_000
                    connection.readTimeout = 4_000
                    connection.inputStream.use(BitmapFactory::decodeStream)
                } finally {
                    connection.disconnect()
                }
                if (bitmap != null) {
                    runOnUiThread {
                        if (!isDestroyed && thumbnail.tag == videoId) {
                            thumbnail.setImageBitmap(bitmap)
                            thumbnail.visibility = View.VISIBLE
                        }
                    }
                }
            } catch (error: IOException) {
                Log.d(TAG, "Thumbnail unavailable for $videoId", error)
            }
        }
    }

    private fun focusAction() {
        if (nextButton.isEnabled && (failure != null || played)) nextButton.requestFocus()
        else playButton.requestFocus()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private companion object {
        const val TAG = "DailyMovement"
        const val PLAY_SESSION = "org.smarttube.PLAY_SESSION"
        const val SESSION_COMPANION = "org.smarttube.dailymovement"
        val STOCK_PLAYERS = listOf("org.smarttube.stable", "org.smarttube.beta")
        val refreshes = Executors.newSingleThreadExecutor()
        val thumbnails = Executors.newSingleThreadExecutor()
    }
}
