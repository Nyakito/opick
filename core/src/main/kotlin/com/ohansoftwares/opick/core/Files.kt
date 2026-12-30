package com.ohansoftwares.opick.core

import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What a file is, for its badge and for matching what an app asked for. */
enum class Kind { FOLDER, IMAGE, VIDEO, AUDIO, PDF, DOC, SHEET, SLIDES, TEXT, CONTACT, ARCHIVE, APP, CODE, BOOK, OTHER }

/** One file or folder, as the screen and the tests see it. */
data class Entry(val name: String, val path: String, val folder: Boolean, val size: Long, val modified: Long, val children: Int = 0) {
    val ext get() = if (folder) "" else name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val kind get() = if (folder) Kind.FOLDER else Types.kind(ext)
    val mime get() = if (folder) Types.FOLDER else Types.mime(ext)
    val hidden get() = name.startsWith(".")
}

object Types {
    const val FOLDER = "vnd.android.document/directory"

    private val mimes = mapOf(
        "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png", "gif" to "image/gif", "webp" to "image/webp",
        "heic" to "image/heic", "heif" to "image/heif", "bmp" to "image/bmp", "svg" to "image/svg+xml", "avif" to "image/avif", "dng" to "image/x-adobe-dng",
        "mp4" to "video/mp4", "mkv" to "video/x-matroska", "webm" to "video/webm", "mov" to "video/quicktime", "3gp" to "video/3gpp", "avi" to "video/x-msvideo",
        "mp3" to "audio/mpeg", "m4a" to "audio/mp4", "aac" to "audio/aac", "wav" to "audio/wav", "ogg" to "audio/ogg", "opus" to "audio/opus",
        "flac" to "audio/flac", "amr" to "audio/amr", "mid" to "audio/midi",
        "pdf" to "application/pdf",
        "doc" to "application/msword", "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "odt" to "application/vnd.oasis.opendocument.text", "rtf" to "application/rtf",
        "xls" to "application/vnd.ms-excel", "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ods" to "application/vnd.oasis.opendocument.spreadsheet", "csv" to "text/csv",
        "ppt" to "application/vnd.ms-powerpoint", "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "odp" to "application/vnd.oasis.opendocument.presentation",
        "txt" to "text/plain", "md" to "text/markdown", "log" to "text/plain", "json" to "application/json", "xml" to "text/xml",
        "html" to "text/html", "htm" to "text/html", "kt" to "text/plain", "java" to "text/plain", "py" to "text/x-python", "js" to "text/javascript",
        "vcf" to "text/x-vcard", "ics" to "text/calendar",
        "zip" to "application/zip", "rar" to "application/vnd.rar", "7z" to "application/x-7z-compressed", "tar" to "application/x-tar", "gz" to "application/gzip",
        "apk" to "application/vnd.android.package-archive", "epub" to "application/epub+zip",
    )

    /** Other names apps use for the same thing, so a .vcf matches "text/vcard" as well as "text/x-vcard". */
    private val also = mapOf(
        "text/x-vcard" to setOf("text/vcard", "text/directory"),
        "audio/wav" to setOf("audio/x-wav", "audio/wave"),
        "audio/mp4" to setOf("audio/m4a", "audio/x-m4a", "audio/aac-adts"),
        "audio/mpeg" to setOf("audio/mp3"),
        "text/csv" to setOf("text/comma-separated-values", "application/csv"),
        "application/zip" to setOf("application/x-zip-compressed"),
    )

    fun mime(ext: String): String = mimes[ext.lowercase(Locale.ROOT)] ?: "application/octet-stream"

    fun kind(ext: String): Kind {
        val m = mime(ext)
        return when {
            m.startsWith("image/") -> Kind.IMAGE
            m.startsWith("video/") -> Kind.VIDEO
            m.startsWith("audio/") -> Kind.AUDIO
            ext == "pdf" -> Kind.PDF
            ext in setOf("doc", "docx", "odt", "rtf") -> Kind.DOC
            ext in setOf("xls", "xlsx", "ods", "csv") -> Kind.SHEET
            ext in setOf("ppt", "pptx", "odp") -> Kind.SLIDES
            ext in setOf("vcf") -> Kind.CONTACT
            ext in setOf("zip", "rar", "7z", "tar", "gz") -> Kind.ARCHIVE
            ext == "apk" -> Kind.APP
            ext == "epub" -> Kind.BOOK
            ext in setOf("kt", "java", "py", "js", "json", "xml", "html", "htm") -> Kind.CODE
            m.startsWith("text/") -> Kind.TEXT
            else -> Kind.OTHER
        }
    }

    /** The few letters on a file's badge: "PDF", "VCF", "MP3". */
    fun badge(e: Entry): String = e.ext.uppercase(Locale.ROOT).take(4).ifEmpty { "FILE" }

    /**
     * Whether a file of type [mime] is one of [wanted] ("image/ *", "text/x-vcard", "* / *").
     * Folders always match, so you can walk to the file.
     */
    fun matches(mime: String, wanted: List<String>): Boolean {
        if (mime == FOLDER || wanted.isEmpty()) return true
        val names = setOf(mime) + (also[mime] ?: emptySet())
        return wanted.any { w ->
            val p = w.trim().lowercase(Locale.ROOT)
            when {
                p == "*/*" || p == "*" || p.isEmpty() -> true
                p.endsWith("/*") -> names.any { it.startsWith(p.dropLast(1)) }
                // Alone, "application/octet-stream" is how apps say "any file at all";
                // next to real types it means files of no known type.
                p == "application/octet-stream" -> wanted.size == 1 || mime == p
                else -> p in names
            }
        }
    }

    /** "Photos", "Contacts", or null when an app takes anything. */
    fun words(wanted: List<String>): String? {
        if (wanted.isEmpty() || wanted.any { it == "*/*" } || wanted == listOf("application/octet-stream")) return null
        val kinds = wanted.filter { it != "application/octet-stream" }.map { w ->
            when {
                w.startsWith("image/") -> "photos"
                w.startsWith("video/") -> "videos"
                w.startsWith("audio/") -> "audio"
                w == "application/pdf" -> "PDFs"
                w in setOf("text/x-vcard", "text/vcard", "text/directory") -> "contacts"
                w.startsWith("text/") -> "text files"
                else -> "files"
            }
        }.distinct()
        if (kinds == listOf("files")) return null
        return kinds.filter { it != "files" }.joinToString(", ").replaceFirstChar { it.uppercase() }
    }
}

enum class Sort(val label: String) { NAME("Name"), DATE("Newest"), SIZE("Largest") }

object Sorting {
    /** "Photo 2" before "Photo 10", ignoring case and accents. */
    fun natural(a: String, b: String): Int {
        val x = Search.fold(a); val y = Search.fold(b)
        var i = 0; var j = 0
        while (i < x.length && j < y.length) {
            if (x[i].isDigit() && y[j].isDigit()) {
                var ei = i; while (ei < x.length && x[ei].isDigit()) ei++
                var ej = j; while (ej < y.length && y[ej].isDigit()) ej++
                val na = x.substring(i, ei).trimStart('0'); val nb = y.substring(j, ej).trimStart('0')
                if (na.length != nb.length) return na.length - nb.length
                val c = na.compareTo(nb); if (c != 0) return c
                i = ei; j = ej
            } else {
                if (x[i] != y[j]) return x[i] - y[j]
                i++; j++
            }
        }
        return (x.length - i) - (y.length - j)
    }

    /** Folders first, then by [s]. */
    fun sort(list: List<Entry>, s: Sort): List<Entry> = list.sortedWith(
        compareBy<Entry> { !it.folder }.then(
            when (s) {
                Sort.NAME -> Comparator { a, b -> natural(a.name, b.name) }
                Sort.DATE -> compareByDescending<Entry> { it.modified }.thenComparator { a, b -> natural(a.name, b.name) }
                Sort.SIZE -> compareByDescending<Entry> { if (it.folder) it.children.toLong() else it.size }.thenComparator { a, b -> natural(a.name, b.name) }
            },
        ),
    )
}

object Search {
    fun fold(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)

    /** Every word of the query appears somewhere in the name: "trip pdf" finds "Trip to Mombasa.pdf". */
    fun matches(name: String, query: String): Boolean {
        val n = fold(name)
        return fold(query).split(Regex("\\s+")).filter { it.isNotEmpty() }.all { it in n }
    }
}

/** A folder's path as tappable pieces, starting from the phone's own storage. */
data class Crumb(val name: String, val path: String)

object Paths {
    fun crumbs(root: String, path: String, rootName: String = "Phone"): List<Crumb> {
        val r = root.trimEnd('/')
        if (!path.startsWith(r)) return listOf(Crumb(path.substringAfterLast('/'), path))
        val out = mutableListOf(Crumb(rootName, r))
        var at = r
        path.removePrefix(r).split('/').filter { it.isNotEmpty() }.forEach { at = "$at/$it"; out += Crumb(it, at) }
        return out
    }

    fun parent(root: String, path: String): String? = if (path.trimEnd('/') == root.trimEnd('/')) null else path.substringBeforeLast('/').ifEmpty { null }

    /** True when [path] is [dir] or inside it. */
    fun inside(dir: String, path: String) = path == dir || path.startsWith(dir.trimEnd('/') + "/")
}

object Names {
    /** "Contacts.vcf", then "Contacts (2).vcf". */
    fun unique(name: String, taken: Set<String>): String {
        if (name !in taken) return name
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        val base = name.substring(0, dot); val ext = name.substring(dot)
        var k = 2
        while ("$base ($k)$ext" in taken) k++
        return "$base ($k)$ext"
    }

    /** What someone typed, safe as a file name, or null when nothing usable is left. */
    fun clean(typed: String): String? =
        typed.replace(Regex("[\\\\/:*?\"<>|\\x00-\\x1F]"), " ").replace(Regex("\\s+"), " ").trim().take(120).trim().ifEmpty { null }

    /** Adds the extension the saving app expects, when the name typed lacks one. */
    fun withExt(name: String, mime: String): String {
        if (name.contains('.') && name.substringAfterLast('.').length in 1..5) return name
        val ext = Types.extFor(mime) ?: return name
        return "$name.$ext"
    }
}

fun Types.extFor(mime: String): String? = when (mime) {
    "text/vcard", "text/directory" -> "vcf"
    "audio/x-wav" -> "wav"
    else -> listOf("jpg", "png", "gif", "webp", "mp4", "mp3", "m4a", "wav", "pdf", "docx", "xlsx", "pptx", "txt", "csv", "json", "vcf", "zip", "html", "md", "ics")
        .firstOrNull { mime(it) == mime }
}

object Sizes {
    fun text(bytes: Long): String = when {
        bytes < 1000 -> "$bytes B"
        bytes < 1_000_000 -> "${(bytes / 1000.0).toInt()} KB"
        bytes < 1_000_000_000 -> "%.1f MB".format(Locale.ROOT, bytes / 1_000_000.0)
        else -> "%.1f GB".format(Locale.ROOT, bytes / 1_000_000_000.0)
    }
}

object Dates {
    private val short = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val year = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val clock = DateTimeFormatter.ofPattern("HH:mm")

    /** "14:05" today, "Yesterday", "3 Dec", "3 Dec 2024". */
    fun text(ms: Long, today: LocalDate, zone: ZoneId): String {
        val t = Instant.ofEpochMilli(ms).atZone(zone)
        val d = t.toLocalDate()
        return when {
            d == today -> t.format(clock)
            d == today.minusDays(1) -> "Yesterday"
            d.year == today.year -> d.format(short)
            else -> d.format(year)
        }
    }
}

/** "1 item", "14 items". */
fun items(n: Int) = if (n == 1) "1 item" else "$n items"
