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

/** Episodes of one show (one panel call: get_series_info). */
class SeriesDetailActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_channels)
        val playlist = Playlist.load(this) ?: return
        val id = intent.getStringExtra("series_id") ?: return
        supportActionBar?.title = intent.getStringExtra("title") ?: getString(R.string.series)

        CoroutineScope(Dispatchers.Main).launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { Xc.episodes(Xc.get(playlist.api("get_series_info") + "&series_id=" + id)) }
            }
            findViewById<ProgressBar>(R.id.progress2).visibility = View.GONE
            val list = findViewById<LinearLayout>(R.id.channelList2)
            list.removeAllViews()
            val eps = result.getOrElse {
                list.addView(TextView(this@SeriesDetailActivity).apply {
                    text = getString(R.string.movies_failed, it.message); setPadding(32, 32, 32, 32)
                })
                emptyList()
            }
            var firstRow: View? = null
            for (ep in eps) {
                val v = layoutInflater.inflate(R.layout.item_channel, list, false)
                v.findViewById<TextView>(R.id.txtTitle).text = ep.title
                v.setOnClickListener {
                    startActivity(Intent(this@SeriesDetailActivity, PlayerActivity::class.java)
                        .putExtra("kind", "series")
                        .putExtra("id", ep.id)
                        .putExtra("ext", ep.ext)
                        .putExtra("title", ep.title))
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
