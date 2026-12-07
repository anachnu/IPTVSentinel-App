package tv.iptvsentinel.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Free-text search over the cached live catalog. */
class SearchActivity : BaseActivity() {
    private var catalog: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_channels)
        wireRail(R.id.railSearch)
        val playlist = Playlist.load(this) ?: return
        supportActionBar?.title = getString(R.string.search)

        CoroutineScope(Dispatchers.Main).launch {
            catalog = withContext(Dispatchers.IO) {
                Xc.cache(this@SearchActivity) ?: runCatching {
                    Xc.get(playlist.api("get_live_streams")).also { Xc.saveCache(this@SearchActivity, it) }
                }.getOrNull()
            }
            findViewById<ProgressBar>(R.id.progress2).visibility = View.GONE
        }

        findViewById<EditText>(R.id.etSearch).setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) { doSearch(); true } else false
        }
    }

    private fun doSearch() {
        val q = findViewById<EditText>(R.id.etSearch).text.toString()
        val json = catalog
        val list = findViewById<LinearLayout>(R.id.channelList2)
        list.removeAllViews()
        if (json == null || q.isBlank()) return

        val hits = Xc.search(json, q)
        if (hits.isEmpty()) {
            list.addView(TextView(this).apply { text = getString(R.string.no_results); setPadding(32, 32, 32, 32) })
            return
        }
        var firstRow: View? = null
        for (ch in hits) {
            val v = layoutInflater.inflate(R.layout.item_channel, list, false)
            v.findViewById<TextView>(R.id.txtTitle).text = ch.title
            v.setOnClickListener {
                startActivity(Intent(this, PlayerActivity::class.java)
                    .putExtra("id", ch.id).putExtra("title", ch.title))
            }
            leftIsBack(v) { finish() }
            list.addView(v)
            if (firstRow == null) firstRow = v
        }
        addBackRow(list)
        list.post { (firstRow?.findViewById<View>(R.id.row) ?: firstRow)?.requestFocus() }
    }
}
