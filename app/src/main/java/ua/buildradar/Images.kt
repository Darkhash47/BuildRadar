package ua.buildradar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Tiny image loader: memory cache, disk cache, three worker threads. */
object Images {
    private val mem = object : LruCache<String, Bitmap>(((Runtime.getRuntime().maxMemory() / 1024) / 10).toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    private val pool = Executors.newFixedThreadPool(3)
    private val main = Handler(Looper.getMainLooper())

    private fun diskFile(ctx: Context, url: String): File {
        val dir = File(ctx.cacheDir, "img")
        dir.mkdirs()
        return File(dir, Integer.toHexString(url.hashCode()) + ".img")
    }

    private fun decode(bytes: ByteArray, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxSide && bounds.outHeight / (sample * 2) >= maxSide) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun fetch(ctx: Context, url: String): Bitmap? {
        val f = diskFile(ctx, url)
        val bytes: ByteArray = if (f.exists()) {
            f.readBytes()
        } else {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 10000
            conn.readTimeout = 15000
            conn.setRequestProperty("User-Agent", "HackathonRadar/1.0")
            try {
                if (conn.responseCode != 200) return null
                val b = conn.inputStream.use { it.readBytes() }
                try {
                    f.writeBytes(b)
                } catch (ignored: Exception) {
                }
                b
            } finally {
                conn.disconnect()
            }
        }
        return decode(bytes, 480)
    }

    /** Loads [url] into [view]. While loading, or if it fails, the view stays empty so the placeholder behind it shows. */
    fun load(ctx: Context, url: String, view: ImageView) {
        view.tag = url
        if (url.isBlank()) {
            view.setImageDrawable(null)
            return
        }
        val cached = mem.get(url)
        if (cached != null) {
            view.setImageBitmap(cached)
            return
        }
        view.setImageDrawable(null)
        val app = ctx.applicationContext
        pool.execute {
            val bmp = try {
                fetch(app, url)
            } catch (e: Exception) {
                null
            }
            if (bmp != null) {
                mem.put(url, bmp)
                main.post { if (view.tag == url) view.setImageBitmap(bmp) }
            }
        }
    }

    /** Synchronous version for widgets (called off the main thread or with a cached file). */
    fun loadNow(ctx: Context, url: String): Bitmap? {
        if (url.isBlank()) return null
        mem.get(url)?.let { return it }
        return try {
            fetch(ctx, url)?.also { mem.put(url, it) }
        } catch (e: Exception) {
            null
        }
    }
}
