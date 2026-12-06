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

/** Shows all channels of one category (the 2nd menu level, old-app style). */
class ChannelsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_channels)
        val playlist = Playlist.load(this) ?: return
        val cat = intent.getStringExtra("cat") ?: ""
        supportActionBar?.title = intent.getStringExtra("cname") ?: cat

        CoroutineScope(Dispatchers.Main).launch {
            val channels = withContext(Dispatchers.IO) {
                Xc.channelsOf(
                    Xc.cache(this@ChannelsActivity) ?: Xc.get(playlist.api("get_live_streams")),
                    cat
                )
            }
            findViewById<ProgressBar>(R.id.progress2).visibility = View.GONE
            val list = findViewById<LinearLayout>(R.id.channelList2)
            var firstRow: View? = null
            for (ch in channels) {
                val v = layoutInflater.inflate(R.layout.item_channel, list, false)
                v.findViewById<TextView>(R.id.txtTitle).text = ch.title
                v.setOnClickListener {
                    startActivity(Intent(this@ChannelsActivity, PlayerActivity::class.java)
                        .putExtra("id", ch.id).putExtra("title", ch.title))
                }
                list.addView(v)
                if (firstRow == null) firstRow = v
            }
            list.post { (firstRow?.findViewById<View>(R.id.row) ?: firstRow)?.requestFocus() }
        }
    }
}
