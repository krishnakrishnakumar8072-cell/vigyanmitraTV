package com.vigyanmitra.tv

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class Wallpaper(val name: String, val file: String)

object Wallpapers {
    val all = listOf(
        Wallpaper("Desert", "desert"), Wallpaper("Golden dunes", "golden"), Wallpaper("Night desert", "night"),
        Wallpaper("Rose dunes", "rose"), Wallpaper("Snow peaks", "snow"), Wallpaper("Dawn peaks", "dawn"),
        Wallpaper("Aurora", "aurora"), Wallpaper("Canyon", "canyon"), Wallpaper("Green valley", "valley"),
        Wallpaper("Lavender hills", "lavender"), Wallpaper("Sunset sea", "ocean"), Wallpaper("Moonlit sea", "moonsea"),
        Wallpaper("Misty fjord", "fjord"), Wallpaper("Mountain lake", "lake"), Wallpaper("Starlit summit", "starlit"),
    )

    /** @param choice 0 = by the time of day, otherwise the wallpaper number from 1. */
    fun pick(choice: Int, slideshow: Slides): Wallpaper {
        val now = System.currentTimeMillis()
        if (slideshow != Slides.Off) {
            val turn = (now + TimeZone.getDefault().getOffset(now)) / slideshow.millis
            return all[(turn % all.size).toInt()]
        }
        if (choice in 1..all.size) return all[choice - 1]
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val file = if (hour < 5) "starlit" else if (hour < 9) "dawn" else if (hour < 16) "lake" else if (hour < 19) "golden" else "night"
        return all.first { it.file == file }
    }
}

object Pictures {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }

    suspend fun load(c: Context, key: String): Bitmap? = withContext(Dispatchers.IO) {
        cache.get(key) ?: try {
            val made = when {
                key.startsWith("https://") -> download(key, 4 shl 20).let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                key.startsWith("asset:") -> c.assets.open(key.removePrefix("asset:")).use { BitmapFactory.decodeStream(it) }
                else -> video(c, key.toLong())
            }
            if (made != null && made.byteCount < 4 shl 20) cache.put(key, made)
            made
        } catch (e: Exception) {
            null // The card keeps its icon.
        }
    }

    suspend fun scene(c: Context, key: String): Scene? {
        val b = load(c, key) ?: return null
        return withContext(Dispatchers.Default) { Scene(b.asImageBitmap(), blur(b).asImageBitmap()) }
    }

    private fun video(c: Context, id: Long): Bitmap? {
        val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
        if (Build.VERSION.SDK_INT >= 29) return c.contentResolver.loadThumbnail(uri, Size(480, 270), null)
        @Suppress("DEPRECATION")
        return MediaStore.Video.Thumbnails.getThumbnail(c.contentResolver, id, MediaStore.Video.Thumbnails.MINI_KIND, null)
    }

    fun download(url: String, max: Int): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 12_000
        c.readTimeout = 15_000
        try {
            if (c.responseCode != 200) throw IOException("status ${c.responseCode}")
            val out = ByteArrayOutputStream()
            c.inputStream.use { input ->
                val part = ByteArray(16_384)
                while (true) {
                    val n = input.read(part)
                    if (n < 0) break
                    out.write(part, 0, n)
                    if (out.size() > max) throw IOException("too large")
                }
            }
            return out.toByteArray()
        } finally {
            c.disconnect()
        }
    }

    /** Shrinks the picture and softens it three times, which looks the same as a wide gaussian blur. */
    private fun blur(source: Bitmap): Bitmap {
        val w = 160
        val h = maxOf(1, source.height * w / source.width)
        val small = Bitmap.createScaledBitmap(source, w, h, true).copy(Bitmap.Config.ARGB_8888, true)
        val a = IntArray(w * h)
        small.getPixels(a, 0, w, 0, 0, w, h)
        val b = IntArray(w * h)
        repeat(3) {
            soften(a, b, w, h, 1, w)
            soften(b, a, h, w, w, 1)
        }
        small.setPixels(a, 0, w, 0, 0, w, h)
        return small
    }

    private fun soften(from: IntArray, to: IntArray, length: Int, lines: Int, step: Int, nextLine: Int) {
        val r = 3
        for (line in 0 until lines) {
            val start = line * nextLine
            for (i in 0 until length) {
                var red = 0
                var green = 0
                var blue = 0
                for (k in -r..r) {
                    val p = from[start + (i + k).coerceIn(0, length - 1) * step]
                    red += p shr 16 and 255
                    green += p shr 8 and 255
                    blue += p and 255
                }
                val n = 2 * r + 1
                to[start + i * step] = (255 shl 24) or (red / n shl 16) or (green / n shl 8) or (blue / n)
            }
        }
    }
}

/** The picture for a card, or null while it loads. */
@Composable
fun rememberPicture(key: String?): ImageBitmap? {
    val c = LocalContext.current.applicationContext
    val picture by produceState<ImageBitmap?>(null, key) {
        value = null
        if (key != null) value = Pictures.load(c, key)?.asImageBitmap()
    }
    return picture
}
