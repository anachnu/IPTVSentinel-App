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

/** Live TV: no "cat" -> categories with counts, with "cat" -> that category's channels. */
class LiveActivity : BaseActivity() {
    private data class Row(val id: String, val label: String, val logo: String? = null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_channels)
        wireRail(R.id.railLive)
        val playlist = Playlist.load(this) ?: return
        val cat = intent.getStringExtra("cat")

        CoroutineScope(Dispatchers.Main).launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = Xc.cache(this@LiveActivity)
                        ?: Xc.get(playlist.api("get_live_streams")).also { Xc.saveCache(this@LiveActivity, it) }
                    if (cat == null) {
                        val counts = Xc.counts(json)
                        Xc.categories(Xc.get(playlist.api("get_live_categories")))
                            .map { (id, name) -> Category(id, name, counts[id] ?: 0) }
                            .filter { it.count > 0 }
                            .map { Row(it.id, "${it.name}   (${it.count})") }
                    } else {
                        Xc.channelsOf(json, cat)
                            .take(400)
                            .map { Row(it.id, it.title, it.logo) }
                    }
                }
            }
            findViewById<ProgressBar>(R.id.progress2).visibility = View.GONE
            supportActionBar?.title = if (cat == null) getString(R.string.live_tv)
                else intent.getStringExtra("cname") ?: getString(R.string.live_tv)

            val list = findViewById<LinearLayout>(R.id.channelList2)
            list.removeAllViews()
            val rows = result.getOrElse {
                list.addView(TextView(this@LiveActivity).apply {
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
                if (cat != null) Images.load(this@LiveActivity, row.logo, v.findViewById(R.id.imgThumb))
                v.setOnClickListener {
                    if (cat == null) {
                        startActivity(Intent(this@LiveActivity, LiveActivity::class.java)
                            .putExtra("cat", row.id).putExtra("cname", row.label.substringBefore("   (")))
                    } else {
                        startActivity(Intent(this@LiveActivity, PlayerActivity::class.java)
                            .putExtra("id", row.id).putExtra("title", row.label))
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
