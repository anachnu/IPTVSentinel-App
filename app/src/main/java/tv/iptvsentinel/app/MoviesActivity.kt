package tv.iptvsentinel.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Movies (VOD). No "cat" extra -> VOD categories; with "cat" -> that category's movies.
 * Same activity used twice, so BACK walks movies -> categories -> menu.
 */
class MoviesActivity : BaseActivity() {
    private data class Row(val id: String, val label: String, val ext: String = "", val logo: String? = null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_channels)
        wireRail(R.id.railMovies)
        val playlist = Playlist.load(this) ?: return
        val cat = intent.getStringExtra("cat")

        CoroutineScope(Dispatchers.Main).launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = Xc.vodCache(this@MoviesActivity)
                        ?: Xc.get(playlist.api("get_vod_streams")).also {
                            Xc.saveVodCache(this@MoviesActivity, it)
                        }
                    if (cat == null) {
                        val counts = Xc.vodCounts(json)
                        Xc.categories(Xc.get(playlist.api("get_vod_categories")))
                            .map { (id, name) -> Category(id, name, counts[id] ?: 0) }
                            .filter { it.count > 0 }
                            .map { Row(it.id, "${it.name}   (${it.count})") }
                    } else {
                        Xc.vodOf(json, cat).take(400).map { Row(it.id, it.title, it.ext, it.logo) }
                    }
                }
            }
            findViewById<ProgressBar>(R.id.progress2).visibility = View.GONE
            supportActionBar?.title = if (cat == null) getString(R.string.movies)
                else intent.getStringExtra("cname") ?: getString(R.string.movies)

            val list = findViewById<LinearLayout>(R.id.channelList2)
            list.removeAllViews()
            val rows = result.getOrElse {
                list.addView(TextView(this@MoviesActivity).apply {
                    text = getString(R.string.movies_failed, it.message)
                    setPadding(32, 32, 32, 32)
                })
                emptyList()
            }

            var firstRow: View? = null
            for (row in rows) {
                val v = layoutInflater.inflate(
                    if (cat == null) R.layout.item_channel else R.layout.item_media, list, false
                )
                v.findViewById<TextView>(R.id.txtTitle).text = row.label
                if (cat != null) Images.load(this@MoviesActivity, row.logo, v.findViewById(R.id.imgThumb))
                v.setOnClickListener {
                    if (cat == null) {
                        startActivity(Intent(this@MoviesActivity, MoviesActivity::class.java)
                            .putExtra("cat", row.id).putExtra("cname", row.label.substringBefore("   (")))
                    } else {
                        startActivity(Intent(this@MoviesActivity, PlayerActivity::class.java)
                            .putExtra("kind", "movie")
                            .putExtra("id", row.id)
                            .putExtra("ext", row.ext)
                            .putExtra("title", row.label))
                    }
                }
                leftIsBack(v) { finish() }
                list.addView(v)
                if (firstRow == null) firstRow = v
            }
            addBackRow(list)
            list.post { (firstRow?.findViewById<View>(R.id.row) ?: firstRow)?.requestFocus() }
        }
    }
}
