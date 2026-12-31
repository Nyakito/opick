package com.ohansoftwares.opick

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ohansoftwares.opick.core.Entry
import com.ohansoftwares.opick.core.Mode
import com.ohansoftwares.opick.core.Names
import com.ohansoftwares.opick.core.Paths
import com.ohansoftwares.opick.core.Request
import com.ohansoftwares.opick.core.Sort
import com.ohansoftwares.opick.core.Sorting
import com.ohansoftwares.opick.core.Types
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile

/** Where the list is: the phone's recent files, or a folder. */
sealed interface Where {
    data object Recent : Where
    data class Folder(val path: String) : Where
}

/** What the screen asks the activity to do. */
interface Outside {
    fun pick(files: List<Entry>)
    fun saved(file: File)
    fun folder(dir: File)
    fun open(e: Entry)
    fun share(e: Entry)
    fun cancel()
}

class Picker(
    context: Context,
    val storage: Storage,
    val request: Request,
    /** The asking app's name, such as "OhanContacts", or null when Opick was opened by itself. */
    val caller: String?,
    private val callerKey: String?,
    private val scope: CoroutineScope,
    private val outside: Outside,
    start: String? = null,
) {
    private val prefs = context.getSharedPreferences("opick", Context.MODE_PRIVATE)

    var sort by mutableStateOf(runCatching { Sort.valueOf(prefs.getString("sort", null)!!) }.getOrDefault(Sort.NAME))
        private set
    var grid by mutableStateOf(prefs.getBoolean(if (request.pictures) "grid:pictures" else "grid", request.pictures))
        private set
    var hidden by mutableStateOf(prefs.getBoolean("hidden", false))
        private set

    /** Places you can jump to; saving into "Recent", or giving it as a folder, makes no sense, so it is left out then. */
    val places = storage.places.filter { !((request.mode == Mode.SAVE || request.mode == Mode.FOLDER) && it.recent) }

    var stack by mutableStateOf(listOf(first(start)))
        private set
    val where get() = stack.last()

    var entries by mutableStateOf<List<Entry>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set

    var searching by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
        private set
    var results by mutableStateOf<List<Entry>?>(null)
        private set

    val chosen = mutableStateListOf<Entry>()
    var name by mutableStateOf(request.suggested())
    var note by mutableStateOf<String?>(null)
    var info by mutableStateOf<Entry?>(null)
    var replacing by mutableStateOf<File?>(null)
    var options by mutableStateOf(false)

    private var job: Job? = null
    private var find: Job? = null

    private fun first(start: String?): Where {
        if (start != null && File(start).isDirectory && storage.inside(start)) return Where.Folder(start)
        if (request.mode == Mode.SAVE || request.mode == Mode.FOLDER) {
            val last = callerKey?.let { prefs.getString("last:$it", null) }
            if (last != null && File(last).isDirectory) return Where.Folder(last)
            return Where.Folder(places.firstOrNull { it.name == "Downloads" }?.path ?: storage.root)
        }
        return Where.Recent
    }

    val title get() = when (val w = where) {
        Where.Recent -> "Recent"
        is Where.Folder -> places.firstOrNull { it.path == w.path }?.name ?: if (w.path == storage.root) "Phone" else File(w.path).name
    }

    /** Which place pill is lit: the deepest one the list is in. */
    val place get() = when (val w = where) {
        Where.Recent -> places.firstOrNull { it.recent }
        is Where.Folder -> places.filter { it.path != null && Paths.inside(it.path, w.path) }.maxByOrNull { it.path!!.length }
    }

    val crumbs get() = (where as? Where.Folder)?.let { Paths.crumbs(storage.root, it.path) }.orEmpty()

    fun load() {
        job?.cancel()
        job = scope.launch {
            loading = true
            val w = where
            entries = withContext(Dispatchers.IO) {
                when (w) {
                    Where.Recent -> storage.recent().filter { request.accepts(it.mime) }
                    is Where.Folder -> Sorting.sort(storage.list(w.path, hidden), sort)
                }
            }
            loading = false
        }
    }

    fun go(to: Where) {
        closeSearch()
        stack = stack + to
        load()
    }

    fun jump(p: Place) {
        closeSearch()
        stack = listOf(if (p.path == null) Where.Recent else Where.Folder(p.path))
        load()
    }

    /** Straight to a folder, from the path above the list. */
    fun at(path: String) {
        closeSearch()
        stack = listOf(Where.Folder(path))
        load()
    }

    /** Goes up a level (or back to where you were); false when there is nowhere left to go. */
    fun back(): Boolean {
        if (info != null) { info = null; return true }
        if (searching) { closeSearch(); return true }
        if (stack.size > 1) { stack = stack.dropLast(1); load(); return true }
        val w = where
        if (w is Where.Folder) {
            val up = Paths.parent(storage.root, w.path)
            if (up != null && storage.inside(up)) { stack = listOf(Where.Folder(up)); load(); return true }
        }
        return false
    }

    fun tap(e: Entry) {
        if (e.folder) { go(Where.Folder(e.path)); return }
        when (request.mode) {
            Mode.OPEN -> when {
                !request.accepts(e.mime) -> note = "${caller ?: "This app"} takes ${Types.words(request.mimes)?.lowercase() ?: "other files"}"
                request.multiple -> toggle(e)
                else -> outside.pick(listOf(e))
            }
            Mode.SAVE -> name = e.name
            Mode.FOLDER -> note = "${caller ?: "This app"} asked for a folder. Go into one and tap Use this folder"
            Mode.BROWSE -> outside.open(e)
        }
    }

    fun toggle(e: Entry) {
        if (!request.accepts(e.mime) || e.folder) return
        val at = chosen.indexOfFirst { it.path == e.path }
        if (at >= 0) chosen.removeAt(at) else chosen.add(e)
    }

    fun isChosen(e: Entry) = chosen.any { it.path == e.path }

    fun use() { if (chosen.isNotEmpty()) outside.pick(chosen.toList()) }

    /** Saves into the folder on screen, or asks first when a file of that name is already there. */
    fun save(force: Boolean = false) {
        val dir = (where as? Where.Folder)?.path ?: return
        val typed = Names.clean(name) ?: run { note = "Type a name for the file"; return }
        val full = request.saving?.let { Names.withExt(typed, it) } ?: typed
        val f = File(dir, full)
        if (f.isDirectory) { note = "A folder already has that name"; return }
        if (f.exists() && !force) { replacing = f; return }
        replacing = null
        val ok = runCatching {
            if (f.exists()) { RandomAccessFile(f, "rw").use { it.setLength(0) }; true } else f.createNewFile()
        }.getOrDefault(false)
        if (!ok) { note = "Couldn't save in this folder"; return }
        callerKey?.let { prefs.edit().putString("last:$it", dir).apply() }
        outside.saved(f)
    }

    /** Gives the folder on screen to the asking app. Never the whole phone: a folder inside it. */
    fun useFolder() {
        val dir = (where as? Where.Folder)?.path ?: return
        if (dir == storage.root) { note = "Pick a folder inside, not the whole phone"; return }
        callerKey?.let { prefs.edit().putString("last:$it", dir).apply() }
        outside.folder(File(dir))
    }

    fun openSearch() { searching = true; query = ""; results = null }

    fun closeSearch() { find?.cancel(); searching = false; query = ""; results = null }

    fun search(q: String) {
        query = q
        find?.cancel()
        if (q.isBlank()) { results = null; return }
        val base = (where as? Where.Folder)?.path ?: storage.root
        find = scope.launch {
            delay(220)
            val found = withContext(Dispatchers.IO) { storage.search(base, q) }
            results = Sorting.sort(found.filter { it.folder || request.accepts(it.mime) }, sort)
        }
    }

    /** "In Downloads and below", for the search line. */
    val scopeWords get() = when (val w = where) {
        Where.Recent -> "Across the phone"
        is Where.Folder -> if (w.path == storage.root) "Across the phone" else "In $title and below"
    }

    fun sortBy(s: Sort) { sort = s; prefs.edit().putString("sort", s.name).apply(); load(); if (query.isNotBlank()) search(query) }
    fun showGrid(g: Boolean) { grid = g; prefs.edit().putBoolean(if (request.pictures) "grid:pictures" else "grid", g).apply() }
    fun showHidden(h: Boolean) { hidden = h; prefs.edit().putBoolean("hidden", h).apply(); load() }

    fun open(e: Entry) = outside.open(e)
    fun share(e: Entry) = outside.share(e)
    fun cancel() = outside.cancel()

}
