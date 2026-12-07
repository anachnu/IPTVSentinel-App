package tv.iptvsentinel.app

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Playlist info, panel check, cache control, playlist reset. */
class SettingsActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        wireRail(R.id.railSettings)
        supportActionBar?.title = getString(R.string.settings)
        val p = Playlist.load(this)

        findViewById<TextView>(R.id.txtPlaylist).text = p?.let { "Playlist: ${it.name}\n${it.base}\nUser: ${it.user}" }
            ?: getString(R.string.add_playlist)
        findViewById<TextView>(R.id.txtVersion2).text = getString(R.string.app_name) + " v" + BuildConfig.VERSION_NAME

        findViewById<Button>(R.id.btnCheck).setOnClickListener { checkPanel(p) }
        findViewById<Button>(R.id.btnClear).setOnClickListener {
            listOf("streams_json", "vod_json", "series_json").forEach { deleteFile(it) }
            Toast.makeText(this, R.string.clear_cache, Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnReload).setOnClickListener {
            listOf("streams_json", "vod_json", "series_json").forEach { deleteFile(it) }
            finish()
        }
        findViewById<Button>(R.id.btnChange).setOnClickListener {
            AlertDialog.Builder(this)
                .setMessage(R.string.change_playlist)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    getSharedPreferences("playlist", MODE_PRIVATE).edit().clear().apply()
                    listOf("streams_json", "vod_json", "series_json").forEach { deleteFile(it) }
                    finishAffinity()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    /** player_api.php without an action returns the account block (status, expiry, connections). */
    private fun checkPanel(p: Playlist?) {
        if (p == null) return
        CoroutineScope(Dispatchers.Main).launch {
            val info = withContext(Dispatchers.IO) {
                runCatching {
                    val o = org.json.JSONObject(Xc.get("${p.base}/player_api.php?username=${p.user}&password=${p.pass}"))
                    val u = o.optJSONObject("user_info") ?: o
                    "status=${u.optString("status")}  exp=${u.optString("exp_date")}  " +
                        "max_conn=${u.optString("max_connections")}  active=${u.optString("active_cons")}"
                }.getOrElse { "check failed: ${it.message}" }
            }
            findViewById<TextView>(R.id.txtAccount).text = info
        }
    }
}
