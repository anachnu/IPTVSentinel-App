package tv.iptvsentinel.app

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.EditText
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

/** Launcher activity: 3 s logo animation over dark bg, then playlist menu (or the add form). */
class MainActivity : AppCompatActivity() {
    private var streamsJson: String? = null
    private var splashDone = false
    private val splashFrames = intArrayOf(
        R.drawable.frame_00, R.drawable.frame_01, R.drawable.frame_02, R.drawable.frame_03,
        R.drawable.frame_04, R.drawable.frame_05, R.drawable.frame_06, R.drawable.frame_07,
        R.drawable.frame_08, R.drawable.frame_09, R.drawable.frame_10, R.drawable.frame_11
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)
        val name = getString(R.string.app_name)
        val version = "v" + BuildConfig.VERSION_NAME
        findViewById<TextView>(R.id.txtSplash).text =
            android.text.SpannableString("$name\n$version").apply {
                // version line: half size, accent colour (same TextView, so it always lays out)
                setSpan(
                    android.text.style.RelativeSizeSpan(0.45f),
                    name.length, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                setSpan(
                    android.text.style.ForegroundColorSpan(0xFFCCFF4FD8.toInt()),
                    name.length, length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        findViewById<ImageView>(R.id.imgSplash).setImageResource(splashFrames[0])
        val handler = Handler(Looper.getMainLooper())
        var i = 1
        val seq = object : Runnable {
            override fun run() {
                if (i < splashFrames.size) {
                    findViewById<ImageView>(R.id.imgSplash).setImageResource(splashFrames[i])
                    i++
                    handler.postDelayed(this, 250)
                } else proceed()
            }
        }
        findViewById<View>(R.id.splashRoot).setOnClickListener { proceed() }
        handler.postDelayed(seq, 250)
    }

    private fun proceed() {
        if (splashDone) return
        splashDone = true
        Handler(Looper.getMainLooper()).removeCallbacksAndMessages(null)
        setContentView(R.layout.activity_main)
        val playlist = Playlist.load(this)
        Log.i("IPTVSentinel", "proceed(): playlist loaded=" + (playlist != null))
        if (playlist != null) loadMenu(playlist) else showForm()
    }

    private fun showForm() {
        findViewById<LinearLayout>(R.id.form).visibility = View.VISIBLE
        findViewById<LinearLayout>(R.id.channelsPane).visibility = View.GONE
        // TV remotes need an explicit focus target once the form becomes visible
        findViewById<EditText>(R.id.etName).apply { isFocusable = true; isFocusableInTouchMode = true; requestFocus() }
        findViewById<Button>(R.id.btnAdd).setOnClickListener {
            val p = Playlist(
                findViewById<EditText>(R.id.etName).text.toString().trim(),
                findViewById<EditText>(R.id.etUrl).text.toString().trim(),
                findViewById<EditText>(R.id.etUser).text.toString().trim(),
                findViewById<EditText>(R.id.etPass).text.toString().trim()
            )
            if (p.url.isBlank() || p.user.isBlank() || p.pass.isBlank()) {
                Toast.makeText(this, R.string.url_port, Toast.LENGTH_SHORT).show(); return@setOnClickListener
            }
            Toast.makeText(this, R.string.add_playlist, Toast.LENGTH_SHORT).show()
            Playlist.save(this, p)
            showList(); loadMenu(p)
        }
    }

    private fun showList() {
        findViewById<LinearLayout>(R.id.form).visibility = View.GONE
        findViewById<LinearLayout>(R.id.channelsPane).visibility = View.VISIBLE
    }

    /** Loads the category menu via the XC player API (old-app style). */
    private fun loadMenu(p: Playlist) {
        showList()
        findViewById<ProgressBar>(R.id.progress).visibility = View.VISIBLE
        CoroutineScope(Dispatchers.Main).launch {
            var error: String? = null
            var menu: List<Category> = emptyList()
            withContext(Dispatchers.IO) {
                try {
                    streamsJson = Xc.cache(this@MainActivity) ?: Xc.get(p.api("get_live_streams")).also {
                        Xc.saveCache(this@MainActivity, it)
                    }
                    val counts = Xc.counts(streamsJson!!)
                    menu = Xc.categories(Xc.get(p.api("get_live_categories")))
                        .map { (id, name) -> Category(id, name, counts[id] ?: 0) }
                        .filter { it.count > 0 }
                } catch (e: Exception) {
                    error = e.message ?: e.javaClass.simpleName
                }
            }
            findViewById<ProgressBar>(R.id.progress).visibility = View.GONE

            findViewById<TextView>(R.id.menuHint).text =
                error?.let { "Fetch failed: $it  (retry at next app start)" }
                    ?: "Live TV · Series · Movies"

            val list = findViewById<LinearLayout>(R.id.channelList)
            var firstRow: View? = null
            list.removeAllViews()

            // section -> browse screen ("section" extra), or its own activity
            val sections = listOf(
                "📺 " + getString(R.string.live_tv) to "live",
                "🎬 " + getString(R.string.series) to "series",
                "🎞 " + getString(R.string.movies) to "movies"
            )
            for ((label, target) in sections) {
                val v = layoutInflater.inflate(R.layout.item_channel, list, false)
                v.findViewById<TextView>(R.id.txtTitle).text = label
                v.setOnClickListener {
                    startActivity(Intent(this@MainActivity, BrowseActivity::class.java)
                        .putExtra("section", target))
                }
                list.addView(v)
                if (firstRow == null) firstRow = v
            }
            for ((label, target) in listOf(
                "🔍 " + getString(R.string.search) to SearchActivity::class.java,
                "⚙ " + getString(R.string.settings) to SettingsActivity::class.java
            )) {
                val v = layoutInflater.inflate(R.layout.item_channel, list, false)
                v.findViewById<TextView>(R.id.txtTitle).text = label
                v.setOnClickListener { startActivity(Intent(this@MainActivity, target)) }
                list.addView(v)
                if (firstRow == null) firstRow = v
            }

            // Refresh: drop the cached catalogs, then re-fetch the menu
            val refresh = layoutInflater.inflate(R.layout.item_channel, list, false)
            refresh.findViewById<TextView>(R.id.txtTitle).text = "🔄 " + getString(R.string.refresh_lists)
            refresh.setOnClickListener {
                listOf("streams_json", "vod_json", "series_json").forEach { deleteFile(it) }
                Toast.makeText(this@MainActivity, R.string.refreshing, Toast.LENGTH_SHORT).show()
                loadMenu(p)
            }
            list.addView(refresh)
            // focus AFTER the rows are attached — the row must have focus before any dpad move
            list.post { (firstRow?.findViewById<View>(R.id.row) ?: firstRow)?.requestFocus() }
        }
    }
}
