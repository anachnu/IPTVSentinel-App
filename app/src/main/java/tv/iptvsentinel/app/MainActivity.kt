package tv.iptvsentinel.app

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * Launcher: 3 s logo animation, then straight into the browse screen.
 * Only when no playlist is saved does it show the add-playlist form.
 */
class MainActivity : AppCompatActivity() {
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
        if (Playlist.load(this) != null) {
            openBrowse()
        } else {
            setContentView(R.layout.activity_main)
            showForm()
        }
    }

    private fun openBrowse() {
        startActivity(Intent(this, BrowseActivity::class.java).putExtra("section", "live"))
        finish()
    }

    private fun showForm() {
        findViewById<LinearLayout>(R.id.form).visibility = View.VISIBLE
        findViewById<LinearLayout>(R.id.channelsPane).visibility = View.GONE
        // TV remotes need an explicit focus target once the form becomes visible
        findViewById<EditText>(R.id.etName).apply {
            isFocusable = true; isFocusableInTouchMode = true; requestFocus()
        }
        findViewById<Button>(R.id.btnAdd).setOnClickListener {
            val p = Playlist(
                findViewById<EditText>(R.id.etName).text.toString().trim(),
                findViewById<EditText>(R.id.etUrl).text.toString().trim(),
                findViewById<EditText>(R.id.etUser).text.toString().trim(),
                findViewById<EditText>(R.id.etPass).text.toString().trim()
            )
            if (p.url.isBlank() || p.user.isBlank() || p.pass.isBlank()) {
                Toast.makeText(this, R.string.url_port, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            Playlist.save(this, p)
            Toast.makeText(this, R.string.add_playlist, Toast.LENGTH_SHORT).show()
            openBrowse()
        }
        findViewById<Button>(R.id.btnCancel).setOnClickListener { finish() }
    }
}
