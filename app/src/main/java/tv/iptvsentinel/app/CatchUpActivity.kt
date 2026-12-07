package tv.iptvsentinel.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Channels that carry a TV archive; pick how many days back, play the timeshift stream. */
class CatchUpActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_channels)
        val playlist = Playlist.load(this) ?: return
        supportActionBar?.title = getString(R.string.catchup)

        CoroutineScope(Dispatchers.Main).launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = Xc.cache(this@CatchUpActivity) ?: Xc.get(playlist.api("get_live_streams"))
                    Xc.archiveChannels(json)
                }
            }
            findViewById<ProgressBar>(R.id.progress2).visibility = View.GONE
            val list = findViewById<LinearLayout>(R.id.channelList2)
            list.removeAllViews()
            val chans = result.getOrElse {
                list.addView(TextView(this@CatchUpActivity).apply {
                    text = getString(R.string.movies_failed, it.message); setPadding(32, 32, 32, 32)
                })
                emptyList()
            }
            if (chans.isEmpty()) {
                list.addView(TextView(this@CatchUpActivity).apply {
                    text = getString(R.string.no_archive); setPadding(32, 32, 32, 32)
                })
            }
            var firstRow: View? = null
            for (ch in chans) {
                val v = layoutInflater.inflate(R.layout.item_channel, list, false)
                v.findViewById<TextView>(R.id.txtTitle).text = "${ch.name}   (${ch.days}d)"
                v.setOnClickListener { pickDay(ch) }
                list.addView(v)
                if (firstRow == null) firstRow = v
            }
            list.post { (firstRow?.findViewById<View>(R.id.row) ?: firstRow)?.requestFocus() }
        }
    }

    private fun pickDay(ch: ArchiveChannel) {
        val days = (1..ch.days).map { it }
        val labels = days.map { if (it == 1) "Yesterday" else "$it days ago" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(ch.name)
            .setItems(labels) { _, which -> play(ch, days[which]) }
            .show()
    }

    private fun play(ch: ArchiveChannel, daysBack: Int) {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -daysBack) }
        val start = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US).format(cal.time)
        startActivity(Intent(this, PlayerActivity::class.java)
            .putExtra("kind", "catchup")
            .putExtra("id", ch.id)
            .putExtra("minutes", 60)
            .putExtra("start", start)
            .putExtra("title", "${ch.name}  ·  $start"))
    }
}
