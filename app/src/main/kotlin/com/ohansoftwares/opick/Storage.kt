package com.ohansoftwares.opick

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.media.ThumbnailUtils
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import com.ohansoftwares.opick.core.Entry
import com.ohansoftwares.opick.core.Kind
import com.ohansoftwares.opick.core.Paths
import com.ohansoftwares.opick.core.Search
import java.io.File

/** A quick way into a well-known folder. */
data class Place(val name: String, val path: String?) {
    val recent get() = path == null
}

/**
 * The phone's shared storage: folders, recent files, search and thumbnails.
 * In demo mode (debug builds only) the "phone" is a made-up folder inside the app, for screenshots.
 */
class Storage(private val context: Context, val demo: Boolean) {
    val root: String = if (demo) Demo.root(context).path else Environment.getExternalStorageDirectory().path

    val places: List<Place> = listOf(
        Place("Recent", null),
        Place("Downloads", "$root/${Environment.DIRECTORY_DOWNLOADS}"),
        Place("Documents", "$root/${Environment.DIRECTORY_DOCUMENTS}"),
        Place("Pictures", "$root/${Environment.DIRECTORY_PICTURES}"),
        Place("Camera", "$root/${Environment.DIRECTORY_DCIM}/Camera".takeIf { File(it).isDirectory } ?: "$root/${Environment.DIRECTORY_DCIM}"),
        Place("Music", "$root/${Environment.DIRECTORY_MUSIC}"),
        Place("Movies", "$root/${Environment.DIRECTORY_MOVIES}"),
        Place("Recordings", "$root/${Environment.DIRECTORY_RECORDINGS}"),
        Place("Phone", root),
    ).filter { it.path == null || File(it.path).isDirectory }

    fun entry(f: File): Entry = Entry(
        f.name, f.path, f.isDirectory, if (f.isDirectory) 0 else f.length(), f.lastModified(),
        if (f.isDirectory) f.list()?.count { !it.startsWith(".") } ?: 0 else 0,
    )

    fun list(dir: String, hidden: Boolean = false): List<Entry> =
        File(dir).listFiles().orEmpty().filter { hidden || !it.name.startsWith(".") }.map(::entry)

    /** Files changed lately anywhere on the phone, newest first. */
    fun recent(limit: Int = 80): List<Entry> {
        if (demo) return walk(root).filter { !it.folder }.sortedByDescending { it.modified }.take(limit)
        return media(null, emptyList(), limit, "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC")
    }

    /** Everything under [base] whose name has every word of [q]. */
    fun search(base: String, q: String, limit: Int = 300): List<Entry> {
        if (q.isBlank()) return emptyList()
        if (demo) return walk(base).filter { Search.matches(it.name, q) }.take(limit)
        val words = q.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return media(base, words, limit * 2, "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC")
            .filter { Search.matches(it.name, q) }.take(limit)
    }

    /** Asks the phone's media index, which also lists documents and every other file. */
    private fun media(under: String?, words: List<String>, limit: Int, order: String): List<Entry> {
        val sel = StringBuilder("${MediaStore.Files.FileColumns.DATA} NOT LIKE ? AND ${MediaStore.Files.FileColumns.DATA} NOT LIKE ?")
        val args = mutableListOf("%/.%", "$root/Android/%")
        if (under != null) { sel.append(" AND ${MediaStore.Files.FileColumns.DATA} LIKE ?"); args += under.trimEnd('/') + "/%" }
        else sel.append(" AND ${MediaStore.Files.FileColumns.MIME_TYPE} IS NOT NULL")
        words.forEach { sel.append(" AND ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"); args += "%$it%" }
        val q = Bundle().apply {
            putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, sel.toString())
            putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args.toTypedArray())
            putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, order)
            putInt(android.content.ContentResolver.QUERY_ARG_LIMIT, limit)
        }
        val out = ArrayList<Entry>()
        runCatching {
            context.contentResolver.query(MediaStore.Files.getContentUri("external"), arrayOf(MediaStore.Files.FileColumns.DATA), q, null)?.use { cur ->
                while (cur.moveToNext()) {
                    val f = File(cur.getString(0) ?: continue)
                    if (f.exists()) out += entry(f)
                }
            }
        }
        return out
    }

    private fun walk(base: String): List<Entry> = File(base).walkTopDown().onEnter { !it.name.startsWith(".") || it.path == base }
        .filter { it.path != base && !it.name.startsWith(".") }.map(::entry).toList()

    fun exists(path: String) = File(path).exists()
    fun inside(path: String) = runCatching { Paths.inside(File(root).canonicalPath, File(path).canonicalPath) }.getOrDefault(false)

    private val thumbs = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun cached(e: Entry): Bitmap? = thumbs.get(e.path + e.modified)

    /** A small picture of a photo or video (or a song's cover), or null. Call off the main thread. */
    fun thumbnail(e: Entry, px: Int): Bitmap? {
        thumbs.get(e.path + e.modified)?.let { return it }
        val f = File(e.path)
        val size = Size(px, px)
        val b = runCatching {
            when (e.kind) {
                Kind.IMAGE -> ThumbnailUtils.createImageThumbnail(f, size, CancellationSignal())
                Kind.VIDEO -> ThumbnailUtils.createVideoThumbnail(f, size, CancellationSignal())
                Kind.AUDIO -> ThumbnailUtils.createAudioThumbnail(f, size, CancellationSignal())
                else -> null
            }
        }.getOrNull() ?: return null
        thumbs.put(e.path + e.modified, b)
        return b
    }

    fun mkdirs(path: String) = File(path).mkdirs()
}

/** A small made-up phone, for screenshots: no one's real files. */
object Demo {
    fun root(c: Context): File = File(c.getExternalFilesDir(null), "demo")

    fun make(c: Context) {
        val r = root(c)
        if (File(r, ".made").exists()) return
        r.deleteRecursively()
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        fun file(path: String, ageDays: Double, bytes: Int = 0, text: String? = null) {
            val f = File(r, path); f.parentFile?.mkdirs()
            if (text != null) f.writeText(text) else f.writeBytes(ByteArray(bytes))
            f.setLastModified(now - (ageDays * day).toLong())
        }
        fun picture(path: String, ageDays: Double, seed: Int) {
            val f = File(r, path); f.parentFile?.mkdirs()
            val b = Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888)
            val cv = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
            cv.drawColor(0xFF101012.toInt())
            // Calm dot pictures in greys, so screenshots keep red for what it means.
            val n = 14; val pitch = 480f / n
            val cx = 3f + (seed * 5) % 8; val cy = 3f + (seed * 3) % 8
            for (j in 0 until n) for (i in 0 until n) {
                val d = kotlin.math.hypot((i - cx).toDouble(), (j - cy).toDouble()).toFloat()
                val v = (1f - d / (6f + seed % 4)).coerceIn(0.08f, 1f)
                val g = (70 + 170 * v).toInt()
                p.color = android.graphics.Color.rgb(g, g, g + 4)
                cv.drawCircle((i + 0.5f) * pitch, (j + 0.5f) * pitch, pitch * (0.12f + 0.3f * v), p)
            }
            f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            f.setLastModified(now - (ageDays * day).toLong())
        }
        file("Download/Boarding pass NBO-LIS.pdf", 0.1, 182_000)
        file("Download/Contacts.vcf", 0.4, text = "BEGIN:VCARD\nVERSION:3.0\nFN:Amani Otieno\nTEL:+254712345678\nEND:VCARD\n")
        file("Download/Invoice 2026-118.pdf", 1.2, 96_000)
        file("Download/Budget 2027.xlsx", 2.5, 41_000)
        file("Download/Opick-0.1.0.apk", 3.0, 2_400_000)
        file("Download/Photos from the coast.zip", 6.0, 48_000_000)
        file("Documents/Lease agreement.pdf", 12.0, 640_000)
        file("Documents/Notes/Meeting notes.txt", 1.6, text = "Agenda\n")
        file("Documents/Notes/Ideas.md", 4.0, text = "# Ideas\n")
        file("Documents/CV Amani Otieno.docx", 30.0, 88_000)
        file("Documents/Pitch.pptx", 21.0, 3_100_000)
        for (k in 1..9) picture("DCIM/Camera/IMG_20261228_${1000 + k * 37}.jpg", 1.0 + k * 0.7, k)
        picture("Pictures/Screenshots/Screenshot_20261229.jpg", 0.8, 11)
        picture("Pictures/Wallpaper dots.jpg", 40.0, 4)
        file("Music/Night drive.mp3", 15.0, 6_400_000)
        file("Music/Morning set.flac", 9.0, 28_000_000)
        file("Movies/Coast timelapse.mp4", 7.0, 64_000_000)
        file("Recordings/Team standup.m4a", 0.3, 367_000)
        file("Recordings/Guitar idea.wav", 2.0, 443_000)
        File(r, "Alarms").mkdirs(); File(r, "Podcasts").mkdirs()
        File(r, ".made").writeText("")
    }
}
