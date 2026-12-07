package tv.iptvsentinel.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

/** Saved channels / movies / series. OK plays, long-press removes. */
class FavoritesActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_channels)
        findViewById<android.view.View>(R.id.progress2).visibility = View.GONE
        supportActionBar?.title = getString(R.string.favorites)
    }

    override fun onResume() {
        super.onResume()
        val list = findViewById<LinearLayout>(R.id.channelList2)
        list.removeAllViews()
        val favs = Favs.list(this)
        if (favs.isEmpty()) {
            list.addView(TextView(this).apply {
                text = getString(R.string.no_favorites)
                setPadding(32, 32, 32, 32)
            })
            return
        }
        var first: View? = null
        for (f in favs) {
            val v = layoutInflater.inflate(R.layout.item_media, list, false)
            v.findViewById<TextView>(R.id.txtTitle).text = f.title
            Images.load(this, f.art, v.findViewById(R.id.imgThumb))
            v.setOnClickListener {
                val i = Intent(this, PlayerActivity::class.java)
                    .putExtra("id", f.id).putExtra("title", f.title)
                when (f.kind) {
                    "movie" -> i.putExtra("kind", "movie").putExtra("ext", f.ext)
                    "series" -> {
                        startActivity(Intent(this, SeriesDetailActivity::class.java)
                            .putExtra("series_id", f.id).putExtra("title", f.title))
                        return@setOnClickListener
                    }
                }
                startActivity(i)
            }
            v.setOnLongClickListener {
                AlertDialog.Builder(this)
                    .setMessage(getString(R.string.remove_favorite, f.title))
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        Favs.remove(this, f); onResume()
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
                true
            }
            list.addView(v)
            if (first == null) first = v
        }
        list.post { (first?.findViewById<View>(R.id.row) ?: first)?.requestFocus() }
    }
}
