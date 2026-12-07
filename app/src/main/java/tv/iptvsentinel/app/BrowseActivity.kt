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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_browse)
        section = intent.getStringExtra("section") ?: "live"
        wireNav()
        supportActionBar?.hide()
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
        findViewById<View>(R.id.navOptions).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<View>(R.id.navBack).setOnClickListener { finish() }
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
        section = target
        catalog = null
        findViewById<LinearLayout>(R.id.listItems).removeAllViews()
        findViewById<TextView>(R.id.txtPreview).text = ""
        findViewById<TextView>(R.id.txtPreviewHint).text = ""
        findViewById<ImageView>(R.id.imgPreview).setImageDrawable(null)
        loadCategories()
    }

    private fun highlight(tab: Int) {
        for (id in listOf(R.id.navLive, R.id.navMovies, R.id.navSeries)) {
            val v = findViewById<View>(id) ?: continue
            if (id == tab) {
                v.alpha = 1f
                v.setBackgroundColor(0xFF3A2B52.toInt())
            } else {
                v.alpha = 0.6f
                v.setBackgroundColor(0xFF221C2E.toInt())
            }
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
                if (first == null) {
                    v.nextFocusLeftId = R.id.navLive
                    first = v
                }
                list.addView(v)
            }
            list.post { (first?.findViewById<View>(R.id.row) ?: first)?.requestFocus() }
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
                list.addView(v)
                if (first == null) first = v
            }
            if (items.isNotEmpty()) preview(items.first())
            list.post { (first?.findViewById<View>(R.id.row) ?: first)?.requestFocus() }
        }
    }

    private fun preview(item: Item) {
        findViewById<TextView>(R.id.txtPreview).text = item.title
        findViewById<TextView>(R.id.txtPreviewHint).text =
            if (item.isSeries) getString(R.string.preview_series) else getString(R.string.preview_play)
        Images.load(this, item.art, findViewById(R.id.imgPreview))
    }

    private fun open(item: Item) {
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
