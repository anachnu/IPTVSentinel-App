package tv.iptvsentinel.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** One saved entry: a live channel, a movie or a series. */
data class Fav(val id: String, val title: String, val art: String?, val kind: String, val ext: String = "")

/** Favourites, stored as a JSON array in SharedPreferences (small, no DB needed). */
object Favs {
    private const val PREFS = "favs"
    private const val KEY = "items"

    fun list(c: Context): List<Fav> = runCatching {
        val raw = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Fav(o.optString("id"), o.optString("title"), o.optString("art"), o.optString("kind"), o.optString("ext"))
        }
    }.getOrDefault(emptyList())

    /** Returns true when the entry is a favourite after the toggle. */
    fun toggle(c: Context, f: Fav): Boolean {
        val current = list(c).toMutableList()
        val existing = current.indexOfFirst { it.id == f.id && it.kind == f.kind }
        val added = existing < 0
        if (added) current.add(f) else current.removeAt(existing)
        val arr = JSONArray()
        for (item in current) {
            arr.put(JSONObject()
                .put("id", item.id).put("title", item.title).put("art", item.art)
                .put("kind", item.kind).put("ext", item.ext))
        }
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
        return added
    }

    fun remove(c: Context, f: Fav) {
        if (list(c).any { it.id == f.id && it.kind == f.kind }) toggle(c, f)
    }

    fun isFav(c: Context, id: String, kind: String): Boolean =
        list(c).any { it.id == id && it.kind == kind }
}
