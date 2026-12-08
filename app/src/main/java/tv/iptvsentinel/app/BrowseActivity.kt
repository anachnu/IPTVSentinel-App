package tv.iptvsentinel.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Three-pane browse screen (Shamel style): section buttons | categories | preview + items.
 * One activity for Live TV, Movies and Series — the section comes from the "section" extra.
 */
class BrowseActivity : AppCompatActivity() {
    private data class Item(
        val id: String,
        val title: String,
        val art: String?,
        val ext: String = "",
        val isSeries: Boolean = false
    )

    private var section = "live"
    private var catalog: String? = null
    private var firstCategoryRow: View? = null
    private var firstItemRow: View? = null
    private var previewPlayer: androidx.media3.exoplayer.ExoPlayer? = null
    private var previewToken = 0
    private val previewDelay = android.os.Handler(android.os.Looper.getMainLooper())
    private var pendingPreview: Runnable? = null
    private var previewRetried = false
    private var previewItem: Item? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_browse)
        section = intent.getStringExtra("section") ?: "live"
        wireNav()
        supportActionBar?.hide()
        // front page info: version + active playlist
        val pl = Playlist.load(this)
        findViewById<TextView>(R.id.txtAppInfo).text = buildString {
            append("v").append(BuildConfig.VERSION_NAME)
            pl?.let { append("  ·  ").append(it.name.ifBlank { "playlist" }) }
        }
        loadCategories()
    }

    // ---------- left rail ----------
    private fun wireNav() {
        highlight(
            when (section) {
                "movies" -> R.id.navMovies
                "series" -> R.id.navSeries
                else -> R.id.navLive
            }
        )
        findViewById<View>(R.id.navLive).setOnClickListener { go("live", R.id.navLive) }
        findViewById<View>(R.id.navMovies).setOnClickListener { go("movies", R.id.navMovies) }
        findViewById<View>(R.id.navSeries).setOnClickListener { go("series", R.id.navSeries) }
        findViewById<View>(R.id.navSearch).setOnClickListener {
            startActivity(Intent(this, SearchActivity::class.java))
        }
        findViewById<View>(R.id.navFavorites).setOnClickListener {
            startActivity(Intent(this, FavoritesActivity::class.java))
        }
        findViewById<View>(R.id.navDownloads).setOnClickListener {
            startActivity(Intent(this, DownloadsActivity::class.java))
        }
        findViewById<View>(R.id.navOptions).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<View>(R.id.navReload).setOnClickListener {
            listOf("streams_json", "vod_json", "series_json").forEach { deleteFile(it) }
            Toast.makeText(this, R.string.refreshing, Toast.LENGTH_SHORT).show()
            catalog = null
            loadCategories()
        }
    }

    private fun go(target: String, tab: Int) {
        if (target == section) return
        highlight(tab)
        releasePreview()
        section = target
        catalog = null
        findViewById<LinearLayout>(R.id.listItems).removeAllViews()
        findViewById<TextView>(R.id.txtPreview).text = ""
        findViewById<TextView>(R.id.txtPreviewHint).text = ""
        findViewById<ImageView>(R.id.imgPreview).setImageDrawable(null)
        loadCategories()
    }

    private fun highlight(tab: Int) {
        // the active section keeps a lit pill; the rest stay plain, focus adds the bright ring
        for (id in listOf(R.id.navLive, R.id.navMovies, R.id.navSeries)) {
            val v = findViewById<View>(id) ?: continue
            v.isSelected = id == tab
            v.alpha = if (id == tab) 1f else 0.85f
        }
        for (id in listOf(R.id.navSearch, R.id.navFavorites, R.id.navDownloads, R.id.navOptions)) {
            findViewById<View>(id)?.alpha = 1f
        }
    }

    // ---------- middle column: categories ----------
    private fun loadCategories() {
        val playlist = Playlist.load(this) ?: return
        findViewById<ProgressBar>(R.id.progressCats).visibility = View.VISIBLE
        findViewById<TextView>(R.id.txtCats).text = when (section) {
            "movies" -> getString(R.string.movies)
            "series" -> getString(R.string.series)
            else -> getString(R.string.live_tv)
        }

        CoroutineScope(Dispatchers.Main).launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    when (section) {
                        "movies" -> {
                            val json = Xc.vodCache(this@BrowseActivity)
                                ?: Xc.get(playlist.api("get_vod_streams"))
                                    .also { Xc.saveVodCache(this@BrowseActivity, it) }
                            catalog = json
                            val counts = Xc.vodCounts(json)
                            Xc.categories(Xc.get(playlist.api("get_vod_categories")))
                                .map { (id, name) -> Category(id, name, counts[id] ?: 0) }
                                .filter { it.count > 0 }
                        }
                        "series" -> {
                            val json = Xc.seriesCache(this@BrowseActivity)
                                ?: Xc.get(playlist.api("get_series"))
                                    .also { Xc.saveSeriesCache(this@BrowseActivity, it) }
                            catalog = json
                            val counts = Xc.seriesCounts(json)
                            Xc.categories(Xc.get(playlist.api("get_series_categories")))
                                .map { (id, name) -> Category(id, name, counts[id] ?: 0) }
                                .filter { it.count > 0 }
                        }
                        else -> {
                            val json = Xc.cache(this@BrowseActivity)
                                ?: Xc.get(playlist.api("get_live_streams"))
                                    .also { Xc.saveCache(this@BrowseActivity, it) }
                            catalog = json
                            val counts = Xc.counts(json)
                            Xc.categories(Xc.get(playlist.api("get_live_categories")))
                                .map { (id, name) -> Category(id, name, counts[id] ?: 0) }
                                .filter { it.count > 0 }
                        }
                    }
                }
            }
            findViewById<ProgressBar>(R.id.progressCats).visibility = View.GONE
            val list = findViewById<LinearLayout>(R.id.listCats)
            list.removeAllViews()

            val cats = result.getOrElse {
                list.addView(TextView(this@BrowseActivity).apply {
                    text = getString(R.string.movies_failed, it.message); setPadding(16, 16, 16, 16)
                })
                emptyList()
            }

            var first: View? = null
            for (cat in cats) {
                val v = layoutInflater.inflate(R.layout.item_channel, list, false)
                v.findViewById<TextView>(R.id.txtTitle).text = "${cat.name}   (${cat.count})"
                v.setOnClickListener { loadItems(cat.id, cat.name) }
                v.setOnKeyListener { _, keyCode, event ->
                    if (event.action == android.view.KeyEvent.ACTION_DOWN &&
                        keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT && firstItemRow != null
                    ) {
                        firstItemRow?.requestFocus(); true
                    } else false
                }
                if (first == null) {
                    v.nextFocusLeftId = R.id.navLive
                    first = v
                }
                list.addView(v)
            }
            // RIGHT from the rail lands on the first category (focus search picks empty panes otherwise)
            firstCategoryRow = first
            for (id in listOf(
                R.id.navLive, R.id.navMovies, R.id.navSeries, R.id.navSearch,
                R.id.navFavorites, R.id.navDownloads, R.id.navOptions
            )) findViewById<View>(id)?.setOnKeyListener { _, keyCode, event ->
                if (event.action == android.view.KeyEvent.ACTION_DOWN &&
                    keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT
                ) {
                    firstCategoryRow?.requestFocus()
                    true
                } else false
            }
            // open with focus on the rail; RIGHT walks rail -> categories -> items deterministically
            list.post { findViewById<View>(R.id.navLive)?.requestFocus() }
        }
    }

    // ---------- right column: items + preview ----------
    private fun loadItems(category: String, categoryName: String) {
        val json = catalog ?: return
        findViewById<ProgressBar>(R.id.progressCats).visibility = View.VISIBLE
        CoroutineScope(Dispatchers.Main).launch {
            val items = withContext(Dispatchers.IO) {
                runCatching {
                    when (section) {
                        "movies" -> Xc.vodOf(json, category)
                            .take(150).map { Item(it.id, it.title, it.logo, it.ext) }
                        "series" -> Xc.seriesOf(json, category)
                            .take(150).map { Item(it.id, it.name, it.cover, isSeries = true) }
                        else -> Xc.channelsOf(json, category)
                            .take(150).map { Item(it.id, it.title, it.logo) }
                    }
                }.getOrDefault(emptyList())
            }
            findViewById<ProgressBar>(R.id.progressCats).visibility = View.GONE
            findViewById<TextView>(R.id.txtCats).text = "$categoryName  ·  ${items.size}"

            val list = findViewById<LinearLayout>(R.id.listItems)
            list.removeAllViews()
            var first: View? = null
            for (item in items) {
                val v = layoutInflater.inflate(R.layout.item_media, list, false)
                v.findViewById<TextView>(R.id.txtTitle).text = item.title
                Images.load(this@BrowseActivity, item.art, v.findViewById(R.id.imgThumb))

                // preview pane: art + title of whatever is focused / selected
                v.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) preview(item) }
                v.setOnClickListener { preview(item); open(item) }
                v.setOnLongClickListener { itemMenu(item); true }
                list.addView(v)
                if (first == null) first = v
            }
            if (items.isNotEmpty()) preview(items.first())
            firstItemRow = first
            list.post { (first?.findViewById<View>(R.id.row) ?: first)?.requestFocus() }
        }
    }

    private fun preview(item: Item) {
        findViewById<TextView>(R.id.txtPreview).text = item.title
        findViewById<TextView>(R.id.txtPreviewHint).text =
            if (item.isSeries) getString(R.string.preview_series) else getString(R.string.preview_play)
        Images.load(this, item.art, findViewById(R.id.imgPreview))
        scheduleLivePreview(item)
    }

    /** Start an audible live preview ~0.6 s after the focus settles (avoids churn while scrolling). */
    private fun scheduleLivePreview(item: Item) {
        pendingPreview?.let { previewDelay.removeCallbacks(it) }
        if (item.isSeries) { stopPreview(); return }
        if (previewItem?.id != item.id) previewRetried = false
        previewItem = item
        val r = Runnable { startLivePreview(item) }
        pendingPreview = r
        previewDelay.postDelayed(r, 600)
    }

    private fun startLivePreview(item: Item) {
        val playlist = Playlist.load(this) ?: return
        val url = if (section == "movies") playlist.vodUrl(item.id, item.ext)
        else playlist.streamUrl(item.id)
        val token = ++previewToken
        Thread {
            val resolved = Xc.resolve(url)
            if (token != previewToken) return@Thread
            runOnUiThread {
                if (token != previewToken || isFinishing) return@runOnUiThread
                val p = previewPlayer ?: run {
                    val built = androidx.media3.exoplayer.ExoPlayer.Builder(this)
                        .setAudioAttributes(
                            androidx.media3.common.AudioAttributes.Builder()
                                .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                                .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
                                .build(),
                            /* handleAudioFocus = */ true
                        )
                        .build()
                    previewPlayer = built
                    findViewById<androidx.media3.ui.PlayerView>(R.id.previewPlayer).player = built
                    built.addListener(object : androidx.media3.common.Player.Listener {
                        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                            // panel allows one connection: the resolve probe can leave the
                            // slot busy for a moment -> retry once with a fresh token
                            if (!previewRetried) {
                                previewRetried = true
                                val again = previewItem ?: return
                                previewDelay.postDelayed({ startLivePreview(again) }, 1500)
                            }
                        }
                    })
                    built
                }
                runCatching {
                    // audible preview
                    p.volume = 1f
                    p.setMediaItem(androidx.media3.common.MediaItem.fromUri(resolved))
                    p.prepare()
                    p.playWhenReady = true
                }
            }
        }.start()
    }

    private fun stopPreview() {
        previewToken++
        previewPlayer?.stop()
    }

    /** Frees the panel connection before full-screen playback (panels allow one). */
    private fun releasePreview() {
        previewToken++
        pendingPreview?.let { previewDelay.removeCallbacks(it) }
        previewPlayer?.release()
        previewPlayer = null
        findViewById<androidx.media3.ui.PlayerView>(R.id.previewPlayer).player = null
    }

    override fun onStop() {
        super.onStop()
        releasePreview()
    }

    /** Hold OK on an item: favourite it, or download a movie to the device. */
    private fun itemMenu(item: Item) {
        val kind = when {
            item.isSeries -> "series"
            section == "movies" -> "movie"
            else -> "live"
        }
        val actions = mutableListOf(getString(R.string.add_favorite))
        if (kind == "movie") actions.add(getString(R.string.download))
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(item.title)
            .setItems(actions.toTypedArray()) { _, which ->
                if (which == 0) {
                    val added = Favs.toggle(this, Fav(item.id, item.title, item.art, kind, item.ext))
                    Toast.makeText(
                        this,
                        if (added) R.string.added_fav else R.string.removed_fav,
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    download(item)
                }
            }
            .show()
    }

    private fun download(item: Item) {
        val playlist = Playlist.load(this) ?: return
        val url = playlist.vodUrl(item.id, item.ext)
        Toast.makeText(this, R.string.downloading, Toast.LENGTH_SHORT).show()
        Thread {
            val ok = runCatching {
                val dir = java.io.File(filesDir, "dl").apply { mkdirs() }
                val name = item.title.replace(Regex("[^A-Za-z0-9._ -]"), "_") + "." + item.ext.ifBlank { "mp4" }
                val tmp = java.io.File(dir, name + ".part")
                val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 15000
                c.readTimeout = 30000
                c.instanceFollowRedirects = true
                c.setRequestProperty("User-Agent", "IPTVSentinel/1.0 (Linux;Android)")
                c.inputStream.use { input -> tmp.outputStream().use { out -> input.copyTo(out) } }
                tmp.renameTo(java.io.File(dir, name))
            }.isSuccess
            runOnUiThread {
                Toast.makeText(
                    this,
                    if (ok) R.string.download_done else R.string.download_failed,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }.start()
    }

    private fun open(item: Item) {
        releasePreview()
        val i = Intent(this, PlayerActivity::class.java)
            .putExtra("id", item.id)
            .putExtra("title", item.title)
        when {
            item.isSeries -> {
                startActivity(Intent(this, SeriesDetailActivity::class.java)
                    .putExtra("series_id", item.id).putExtra("title", item.title))
                return
            }
            section == "movies" -> i.putExtra("kind", "movie").putExtra("ext", item.ext)
        }
        startActivity(i)
    }
}
