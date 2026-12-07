package tv.iptvsentinel.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.io.File

/** Files downloaded by the app (VOD only), played straight from disk — no panel connection. */
class DownloadsActivity : BaseActivity() {
    private fun dir() = File(filesDir, "dl").apply { mkdirs() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_channels)
        findViewById<android.view.View>(R.id.progress2).visibility = View.GONE
        supportActionBar?.title = getString(R.string.downloads)
    }

    override fun onResume() {
        super.onResume()
        val list = findViewById<LinearLayout>(R.id.channelList2)
        list.removeAllViews()
        val files = dir().listFiles()?.filter { it.isFile && it.length() > 0 }?.sortedBy { it.name } ?: emptyList()
        if (files.isEmpty()) {
            list.addView(TextView(this).apply {
                text = getString(R.string.no_downloads)
                setPadding(32, 32, 32, 32)
            })
            return
        }
        var first: View? = null
        for (f in files) {
            val v = layoutInflater.inflate(R.layout.item_channel, list, false)
            v.findViewById<TextView>(R.id.txtTitle).text =
                "${f.name}   (${f.length() / (1024 * 1024)} MB)"
            v.setOnClickListener {
                val i = Intent(this, PlayerActivity::class.java)
                    .putExtra("kind", "file")
                    .putExtra("path", f.absolutePath)
                    .putExtra("title", f.name)
                startActivity(i)
            }
            v.setOnLongClickListener {
                AlertDialog.Builder(this)
                    .setMessage(getString(R.string.delete_download, f.name))
                    .setPositiveButton(android.R.string.ok) { _, _ -> f.delete(); onResume() }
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
