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

/** Series: no "cat" -> categories, with "cat" -> shows of that category. */
class SeriesActivity : BaseActivity() {
    private data class Row(val id: String, val label: String, val cover: String? = null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_channels)
        wireRail(R.id.railSeries)
        val playlist = Playlist.load(this) ?: return
        val cat = intent.getStringExtra("cat")

        CoroutineScope(Dispatchers.Main).launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = Xc.seriesCache(this@SeriesActivity)
                        ?: Xc.get(playlist.api("get_series")).also { Xc.saveSeriesCache(this@SeriesActivity, it) }
                    if (cat == null) {
                        val counts = Xc.seriesCounts(json)
                        Xc.categories(Xc.get(playlist.api("get_series_categories")))
                            .map { (id, name) -> Category(id, name, counts[id] ?: 0) }
                            .filter { it.count > 0 }
                            .map { Row(it.id, "${it.name}   (${it.count})") }
                    } else {
                        Xc.seriesOf(json, cat).take(400).map { Row(it.id, it.name, it.cover) }
                    }
                }
            }
            findViewById<ProgressBar>(R.id.progress2).visibility = View.GONE
            supportActionBar?.title = if (cat == null) getString(R.string.series)
                else intent.getStringExtra("cname") ?: getString(R.string.series)

            val list = findViewById<LinearLayout>(R.id.channelList2)
            list.removeAllViews()
            val rows = result.getOrElse {
                list.addView(TextView(this@SeriesActivity).apply {
                    text = getString(R.string.movies_failed, it.message); setPadding(32, 32, 32, 32)
                })
                emptyList()
            }

            var firstRow: View? = null
            for (row in rows) {
                val v = layoutInflater.inflate(
                    if (cat == null) R.layout.item_channel else R.layout.item_media, list, false
                )
                v.findViewById<TextView>(R.id.txtTitle).text = row.label
                if (cat != null) Images.load(this@SeriesActivity, row.cover, v.findViewById(R.id.imgThumb))
                v.setOnClickListener {
                    if (cat == null) {
                        startActivity(Intent(this@SeriesActivity, SeriesActivity::class.java)
                            .putExtra("cat", row.id).putExtra("cname", row.label.substringBefore("   (")))
                    } else {
                        startActivity(Intent(this@SeriesActivity, SeriesDetailActivity::class.java)
                            .putExtra("series_id", row.id).putExtra("title", row.label))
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
