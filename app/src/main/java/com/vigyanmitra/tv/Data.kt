package com.vigyanmitra.tv

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

enum class Slides(val title: String, val millis: Long) {
    Off("Off", 1L), Half("30 minutes", 1_800_000L), Hour("Hourly", 3_600_000L), Day("Daily", 86_400_000L)
}

/** Everything the user can choose. Each value is saved as soon as it changes. */
class Settings(private val p: SharedPreferences) {
    private var wallpaperValue by mutableIntStateOf(p.getInt("wallpaper", 0))
    private var slidesValue by mutableStateOf(Slides.entries[p.getInt("slides", 0).coerceIn(0, Slides.entries.size - 1)])
    private var calmValue by mutableStateOf(p.getBoolean("calm", false))
    private var contrastValue by mutableStateOf(p.getBoolean("contrast", false))
    private var h24Value by mutableStateOf(p.getBoolean("h24", false))
    private var pinsValue by mutableStateOf(p.getString("pins", null)?.split("|"))

    var wallpaper: Int
        get() = wallpaperValue
        set(v) { wallpaperValue = v; p.edit().putInt("wallpaper", v).apply() }
    var slides: Slides
        get() = slidesValue
        set(v) { slidesValue = v; p.edit().putInt("slides", v.ordinal).apply() }
    var calm: Boolean
        get() = calmValue
        set(v) { calmValue = v; p.edit().putBoolean("calm", v).apply() }
    var contrast: Boolean
        get() = contrastValue
        set(v) { contrastValue = v; p.edit().putBoolean("contrast", v).apply() }
    var h24: Boolean
        get() = h24Value
        set(v) { h24Value = v; p.edit().putBoolean("h24", v).apply() }
    /** Apps of the top row in their order, or null for the first start. */
    var pins: List<String>?
        get() = pinsValue
        set(v) { pinsValue = v; p.edit().putString("pins", v?.joinToString("|")).apply() }
}

/** One card on the home screen. */
class Tile(
    val id: String,
    val name: String,
    val color: Color,
    val icon: Int? = null,
    val banner: ImageBitmap? = null,
    val picture: ImageBitmap? = null,
    val open: Intent? = null,
)

object Apps {
    const val YOUTUBE = "youtube"
    const val PRIME = "prime"
    const val FILES = "files"
    const val STORE = "store"
    const val WEB = "web"
    const val CLOCK = "clock"
    val firstPins = listOf(YOUTUBE, FILES, PRIME, STORE, WEB)

    // The same app has another package name on Fire TV, Google TV and phones.
    private val youtube = listOf("com.amazon.firetv.youtube", "com.google.android.youtube.tv", "com.google.android.youtube")
    private val prime = listOf(
        "com.amazon.firebat", "com.amazon.avod", "com.amazon.amazonvideo.livingroom", "com.amazon.avod.thirdpartyclient",
    )

    /** Reads all names and pictures, so call it off the main thread. */
    fun load(c: Context): List<Tile> {
        val pm = c.packageManager
        val used = HashSet<String>()
        used += c.packageName
        used += "com.android.vending"
        used += youtube
        used += prime
        val out = ArrayList<Tile>()
        out += known(pm, YOUTUBE, "YouTube", youtube, Color(0xFFD9303C), R.drawable.ic_tube)
        out += Tile(FILES, "Files", Color(0xFF1FA7BD), R.drawable.ic_folder)
        out += known(pm, PRIME, "Prime Video", prime, Color(0xFF1C7FD6), R.drawable.ic_movie)
        out += Tile(STORE, "App Store", Color(0xFF2FA96B), R.drawable.ic_bag)
        out += Tile(WEB, "Google", Color(0xFF4C7CE0), R.drawable.ic_search)
        out += Tile(CLOCK, "Clock", Color(0xFF5C5F6E), R.drawable.ic_recent)
        val rest = ArrayList<Tile>()
        for (kind in listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)) {
            for (r in pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(kind), 0)) {
                val a = r.activityInfo.applicationInfo
                val system = a.flags and ApplicationInfo.FLAG_SYSTEM != 0
                if (system && kind == Intent.CATEGORY_LAUNCHER) continue // service screens of the TV, not real apps
                if (a.packageName in used) continue
                val open = launch(pm, a.packageName) ?: continue
                used += a.packageName
                rest += art(pm, a.packageName, a.packageName, a.loadLabel(pm).toString(), open, Color(0xFF3A4152), R.drawable.ic_apps)
            }
        }
        out += rest.sortedBy { it.name.lowercase() }
        return out
    }

    private fun known(pm: PackageManager, id: String, name: String, packages: List<String>, color: Color, icon: Int): Tile {
        for (p in packages) {
            val open = launch(pm, p) ?: continue
            return art(pm, id, p, name, open, color, icon)
        }
        return Tile(id, name, color, icon)
    }

    private fun launch(pm: PackageManager, pkg: String): Intent? =
        pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)

    private fun art(pm: PackageManager, id: String, pkg: String, name: String, open: Intent, color: Color, icon: Int): Tile = try {
        val banner = pm.getActivityBanner(open) ?: pm.getApplicationBanner(pkg)
        Tile(
            id, name, color, icon,
            banner = banner?.picture(480, 270),
            picture = if (banner == null) pm.getApplicationIcon(pkg).picture(160, 160) else null,
            open = open,
        )
    } catch (e: Exception) {
        Tile(id, name, color, icon, open = open)
    }

    private fun Drawable.picture(w: Int, h: Int) = toBitmap(w, h).asImageBitmap()

    /** Opens the app, or its page in the TV's app store if it is not installed. */
    fun open(c: Context, t: Tile) {
        val go = t.open
        when {
            go != null -> start(c, go) || say(c, "${t.name} could not be opened")
            t.id == STORE -> store(c)
            t.id == WEB -> view(c, "https://www.google.com/") || say(c, "Install a web browser first")
            else -> find(c, t.name)
        }
    }

    fun info(c: Context, t: Tile) {
        val pkg = t.open?.component?.packageName ?: t.open?.`package` ?: return
        start(c, Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))) ||
            say(c, "This TV does not show app info")
    }

    fun settings(c: Context, page: String) {
        start(c, Intent(page)) || start(c, Intent(android.provider.Settings.ACTION_SETTINGS)) ||
            say(c, "Open this page from the TV's settings")
    }

    /** Plays in the YouTube app, with everything as YouTube made it. */
    fun watch(c: Context, id: String) {
        view(c, "https://www.youtube.com/watch?v=$id") || say(c, "Install the YouTube app first")
    }

    private fun store(c: Context) {
        for (p in listOf("com.android.vending", "com.amazon.venezia")) {
            val i = launch(c.packageManager, p) ?: continue
            if (start(c, i)) return
        }
        find(c, "TV apps")
    }

    private fun find(c: Context, name: String) {
        val q = Uri.encode(name)
        view(c, "amzn://apps/android?s=$q") || view(c, "market://search?q=$q") ||
            say(c, "Install $name from the TV's app store")
    }

    private fun view(c: Context, url: String) = start(c, Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    private fun start(c: Context, i: Intent): Boolean = try {
        c.startActivity(Intent(i).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: RuntimeException) {
        false
    }

    private fun say(c: Context, text: String): Boolean {
        Toast.makeText(c, text, Toast.LENGTH_LONG).show()
        return true
    }
}

class Video(val id: String, val title: String, val date: String, val short: Boolean) {
    val thumb get() = "https://i.ytimg.com/vi/$id/hqdefault.jpg"
    val wide get() = "https://i.ytimg.com/vi/$id/maxresdefault.jpg"
}

/** Latest uploads of the Vigyan Mitra channel, from YouTube's public feed. */
object ChannelFeed {
    private const val URL = "https://www.youtube.com/feeds/videos.xml?channel_id=UCFJW46vi9NiBePRa92C4oNQ"
    private val goodId = Regex("[A-Za-z0-9_-]{11}")

    fun load(): List<Video> = parse(Pictures.download(URL, 2 shl 20))

    fun parse(xml: ByteArray): List<Video> {
        val entries = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(xml))
            .getElementsByTagName("entry")
        val out = ArrayList<Video>()
        for (i in 0 until entries.length) {
            val e = entries.item(i) as Element
            val id = e.text("yt:videoId")
            if (!goodId.matches(id)) continue
            val link = (e.getElementsByTagName("link").item(0) as? Element)?.getAttribute("href").orEmpty()
            out += Video(id, e.text("title"), e.text("published").take(10), "/shorts/" in link)
        }
        return out.sortedBy { it.short } // full videos first, each group stays newest first
    }

    private fun Element.text(tag: String) = getElementsByTagName(tag).item(0)?.textContent?.trim().orEmpty()
}

enum class Shelf(val title: String, val icon: Int) {
    Movies("Movies", R.drawable.ic_movie), Videos("Videos", R.drawable.ic_play), Songs("Songs", R.drawable.ic_song)
}

class MediaFile(val id: Long, val uri: Uri, val title: String, val seconds: Long, val bytes: Long, val folder: String, val shelf: Shelf) {
    val length: String
        get() {
            val h = seconds / 3600
            val m = seconds / 60 % 60
            val s = (seconds % 60).toString().padStart(2, '0')
            return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$s" else "$m:$s"
        }
    val size: String get() = if (bytes >= 1_000_000_000) "%.1f GB".format(bytes / 1e9) else "${bytes / 1_000_000} MB"
}

object Library {
    /** Videos and songs on the TV and on USB drives, as found by the system's media scanner. */
    fun load(c: Context): List<MediaFile> = read(c, true) + read(c, false)

    private fun read(c: Context, video: Boolean): List<MediaFile> {
        val root = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        @Suppress("DEPRECATION")
        val columns = arrayOf(
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE,
            MediaStore.Video.VideoColumns.DURATION, MediaStore.MediaColumns.DATA,
        )
        val out = ArrayList<MediaFile>()
        try {
            val only = if (video) null else "is_music != 0"
            c.contentResolver.query(root, columns, only, null, "date_added DESC")?.use { q ->
                while (q.moveToNext()) {
                    val id = q.getLong(0)
                    val seconds = q.getLong(3) / 1000
                    val path = q.getString(4).orEmpty()
                    val folder = path.substringBeforeLast('/', "").substringAfterLast('/')
                    val name = q.getString(1) ?: path.substringAfterLast('/')
                    val long = seconds >= 40 * 60 || folder.contains("movie", ignoreCase = true)
                    val shelf = if (!video) Shelf.Songs else if (long) Shelf.Movies else Shelf.Videos
                    val title = name.substringBeforeLast('.').replace('_', ' ')
                    out += MediaFile(id, ContentUris.withAppendedId(root, id), title, seconds, q.getLong(2), folder, shelf)
                }
            }
        } catch (e: RuntimeException) {
            // No permission yet, or the storage is not ready.
        }
        return out
    }
}
