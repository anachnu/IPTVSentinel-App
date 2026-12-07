package tv.iptvsentinel.app

import android.content.Context
import org.json.JSONObject

/** Holds the single active playlist (v0.1: one playlist). */
data class Playlist(val name: String, val url: String, val user: String, val pass: String) {
    val base: String = url.trim().trimEnd('/').let { if (it.startsWith("http")) it else "http://$it" }

    fun api(action: String): String = "$base/player_api.php?username=$user&password=$pass&action=$action"

    /** Stream URL for a live stream id (XC panel scheme). */
    fun streamUrl(id: String): String = "$base/$user/$pass/$id"

    /** VOD URL: the /movie/ path plus the item's container extension. */
    fun vodUrl(id: String, ext: String): String =
        "$base/movie/$user/$pass/$id.${ext.ifBlank { "mp4" }}"

    companion object {
        private const val PREFS = "playlist"
        fun save(c: Context, p: Playlist) {
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("json", JSONObject()
                    .put("name", p.name).put("url", p.url)
                    .put("user", p.user).put("pass", p.pass).toString()).apply()
        }
        fun load(c: Context): Playlist? = runCatching {
            val s = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("json", "")
            android.util.Log.i("IPTVSentinel", "load raw=" + (s ?: "null"))
            val o = JSONObject(s ?: return null)
            Playlist(o.optString("name"), o.optString("url"), o.optString("user"), o.optString("pass"))
        }.onFailure { android.util.Log.e("IPTVSentinel", "load failed", it) }.getOrNull()
    }
}

/** Menu entry: category id + name + live-channel count. */
data class Category(val id: String, val name: String, val count: Int)
data class Channel(val title: String, val id: String, val logo: String?)
/** VOD entry: needs container_extension for the /movie/ URL shape. */
data class Vod(val title: String, val id: String, val ext: String)

object Xc {
    private const val CACHE = "streams_json"
    private const val TIMEOUT_CONN = 10000
    private const val TIMEOUT_READ = 60000
    private const val UA = "IPTVSentinel/1.0 (Linux;Android)"

    /**
     * Panels answer the stream URL with a 302 to a tokenized edge host; ExoPlayer's
     * own redirect handling gets a 407 on that hop. Resolve it first and hand the
     * final URL to the player.
     */
    fun resolve(url: String): String = runCatching {
        var u = url
        repeat(4) {
            val c = java.net.URL(u).openConnection() as java.net.HttpURLConnection
            c.connectTimeout = TIMEOUT_CONN
            c.readTimeout = TIMEOUT_CONN
            c.setRequestProperty("User-Agent", UA)
            c.instanceFollowRedirects = false
            val code = c.responseCode
            val loc = c.getHeaderField("Location")
            android.util.Log.i("IPTVSentinel", "resolve $code -> ${loc ?: "-"}")
            c.disconnect()
            if (code !in 300..399 || loc.isNullOrBlank()) return u
            u = java.net.URI(u).resolve(loc).toString()
        }
        u
    }.onFailure {
        android.util.Log.w("IPTVSentinel", "resolve failed: ${it::class.java.simpleName}: ${it.message}")
    }.getOrDefault(url)

    fun get(url: String): String {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = TIMEOUT_CONN
        c.readTimeout = TIMEOUT_READ
        c.setRequestProperty("User-Agent", "IPTVSentinel/1.0 (Linux;Android)")
        val code = c.responseCode
        if (code != 200) throw IllegalStateException("HTTP $code")
        return c.inputStream.bufferedReader().readText()
    }

    /** get_live_categories -> ordered list of (id, name). */
    fun categories(json: String): List<Pair<String, String>> {
        val arr = org.json.JSONArray(json)
        val out = ArrayList<Pair<String, String>>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(o.optString("category_id") to o.optString("category_name"))
        }
        return out
    }

    /** Streams JSON -> map category_id -> channel count. */
    fun counts(json: String): Map<String, Int> {
        val arr = org.json.JSONArray(json)
        val out = HashMap<String, Int>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val ids = o.optJSONArray("category_ids")
            if (ids != null) {
                for (j in 0 until ids.length())
                    out[ids.getString(j)] = (out[ids.getString(j)] ?: 0) + 1
            } else o.optString("category_id").takeIf { it.isNotBlank() }?.let {
                out[it] = (out[it] ?: 0) + 1
            }
        }
        return out
    }

    /** Streams JSON -> all channels of one category id. */
    fun channelsOf(json: String, category: String): List<Channel> {
        val arr = org.json.JSONArray(json)
        val out = ArrayList<Channel>(arr.length() / 8 + 1)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val ids = o.optJSONArray("category_ids")
            var match = category == "*" || ids?.let {
                var ok = false
                for (j in 0 until it.length()) if (it.getString(j) == category) { ok = true; break }
                ok
            } ?: false
            if (!match) match = o.optString("category_id") == category
            if (match) {
                val id = o.optString("stream_id")
                out.add(Channel(o.optString("name"), id, o.optString("stream_icon")))
            }
        }
        return out
    }

    fun cache(context: Context): String? =
        if (context.fileList().contains(CACHE)) context.openFileInput(CACHE).bufferedReader().readText() else null

    fun saveCache(context: Context, json: String) =
        context.openFileOutput(CACHE, Context.MODE_PRIVATE).use { it.write(json.toByteArray()) }

    // ---- VOD (Movies) ----
    private const val VOD_CACHE = "vod_json"

    fun vodCache(context: Context): String? =
        if (context.fileList().contains(VOD_CACHE)) context.openFileInput(VOD_CACHE).bufferedReader().readText() else null

    fun saveVodCache(context: Context, json: String) =
        context.openFileOutput(VOD_CACHE, Context.MODE_PRIVATE).use { it.write(json.toByteArray()) }

    /** VOD streams JSON -> map category_id -> movie count. */
    fun vodCounts(json: String): Map<String, Int> {
        val arr = org.json.JSONArray(json)
        val out = HashMap<String, Int>()
        for (i in 0 until arr.length()) {
            val ids = arr.getJSONObject(i).optJSONArray("category_ids")
            if (ids != null) {
                for (j in 0 until ids.length())
                    out[ids.getString(j)] = (out[ids.getString(j)] ?: 0) + 1
            } else arr.getJSONObject(i).optString("category_id").takeIf { it.isNotBlank() }?.let {
                out[it] = (out[it] ?: 0) + 1
            }
        }
        return out
    }

    /** VOD streams JSON -> movies of one category id. */
    fun vodOf(json: String, category: String): List<Vod> {
        val arr = org.json.JSONArray(json)
        val out = ArrayList<Vod>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val ids = o.optJSONArray("category_ids")
            var match = ids?.let {
                var ok = false
                for (j in 0 until it.length()) if (it.getString(j) == category) { ok = true; break }
                ok
            } ?: false
            if (!match) match = o.optString("category_id") == category
            if (match) out.add(
                Vod(o.optString("name"), o.optString("stream_id"), o.optString("container_extension"))
            )
        }
        return out
    }
}
