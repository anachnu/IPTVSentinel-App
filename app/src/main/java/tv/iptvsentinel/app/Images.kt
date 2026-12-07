package tv.iptvsentinel.app

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.widget.ImageView
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Channel logos / movie posters / series covers: memory LRU + disk cache, 4 workers. */
object Images {
    private val mem = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val pool = Executors.newFixedThreadPool(4)

    fun load(ctx: Context, url: String?, iv: ImageView) {
        if (url.isNullOrBlank()) {
            iv.tag = null
            iv.setImageDrawable(null)
            return
        }
        iv.tag = url
        mem.get(url)?.let {
            iv.setImageBitmap(it)
            return
        }
        val disk = File(ctx.cacheDir, "img_" + Integer.toHexString(url.hashCode()))
        if (disk.exists()) {
            val cached = BitmapFactory.decodeFile(disk.path)
            if (cached != null) {
                mem.put(url, cached)
                iv.setImageBitmap(cached)
                return
            }
        }
        iv.setImageDrawable(null)
        pool.execute {
            val bmp = runCatching {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 12000
                c.setRequestProperty("User-Agent", "IPTVSentinel/1.0 (Linux;Android)")
                c.inputStream.use { BitmapFactory.decodeStream(it) }
            }.getOrNull() ?: return@execute
            mem.put(url, bmp)
            runCatching { disk.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) } }
            (ctx as? Activity)?.runOnUiThread { if (iv.tag == url) iv.setImageBitmap(bmp) }
        }
    }
}
