package com.ohansoftwares.opick.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ohansoftwares.opick.Picker
import com.ohansoftwares.opick.Storage
import com.ohansoftwares.opick.Where
import com.ohansoftwares.opick.core.Dates
import com.ohansoftwares.opick.core.Entry
import com.ohansoftwares.opick.core.Kind
import com.ohansoftwares.opick.core.Mode
import com.ohansoftwares.opick.core.Names
import com.ohansoftwares.opick.core.Paths
import com.ohansoftwares.opick.core.Sizes
import com.ohansoftwares.opick.core.Sort
import com.ohansoftwares.opick.core.Types
import com.ohansoftwares.opick.core.items
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val THUMB = 320

@Composable
fun PickScreen(m: Picker) {
    val r = m.request
    val canBack = m.stack.size > 1 || (m.where as? Where.Folder)?.let { w ->
        Paths.parent(m.storage.root, w.path)?.let(m.storage::inside)
    } == true
    BackHandler(enabled = r.mode != Mode.BROWSE || canBack || m.searching) { if (!m.back()) m.cancel() }

    Box(Modifier.fillMaxSize().background(Black)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Asking(m)
            Header(m.title, onBack = if (canBack) ({ m.back() }) else null) {
                RoundButton(Icons.SEARCH, "Search", size = 44.dp, on = m.searching) { if (m.searching) m.closeSearch() else m.openSearch() }
                RoundButton(Icons.SETTINGS, "View", size = 44.dp) { m.options = true }
                if (r.mode != Mode.BROWSE) RoundButton(Icons.CLOSE, "Cancel", size = 44.dp) { m.cancel() }
            }
            Places(m)
            if (m.searching) {
                Field(m.query, m::search, "Search", Modifier.padding(horizontal = 16.dp), lead = Icons.SEARCH, autoFocus = true)
                Caption(m.scopeWords, Modifier.padding(start = 22.dp, top = 10.dp, bottom = 4.dp))
            } else Crumbs(m)
            Box(Modifier.weight(1f).fillMaxWidth()) { Listing(m) }
            Bottom(m)
        }
        Note(m)
        Info(m)
        Options(m)
        Replace(m)
    }
}

/** "PICK FOR OHANCONTACTS · CONTACTS" above the title, so you know who's asking and for what. */
@Composable
private fun Asking(m: Picker) {
    val r = m.request
    val who = m.caller?.let { " for $it" } ?: ""
    val line = when (r.mode) {
        Mode.OPEN -> (if (r.multiple) "Pick files$who" else "Pick a file$who") + (Types.words(r.mimes)?.let { " · $it" } ?: "")
        Mode.SAVE -> "Save a file$who"
        Mode.FOLDER -> "Choose a folder$who"
        Mode.BROWSE -> return
    }
    Caption(line, Modifier.padding(start = 22.dp, top = 14.dp))
}

@Composable
private fun Places(m: Picker) {
    val lit = m.place
    LazyRow(
        Modifier.fillMaxWidth().padding(bottom = 10.dp),
        contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(m.places, key = { it.name }) { p ->
            val on = p == lit && !m.searching
            Box(
                Modifier.press(p.name, sink = 0.92f) { m.jump(p) }.background(if (on) White else Raised, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) { Say(p.name, size = 14.sp, color = if (on) Black else White, weight = 500, lines = 1) }
        }
    }
}

/** The folder's path, each piece tappable; it scrolls to show the end. */
@Composable
private fun Crumbs(m: Picker) {
    val crumbs = m.crumbs
    if (crumbs.size < 2) return
    val state = rememberLazyListState()
    LaunchedEffect(crumbs.size, crumbs.lastOrNull()) { state.scrollToItem(crumbs.lastIndex) }
    LazyRow(
        Modifier.fillMaxWidth().height(36.dp), state = state, contentPadding = PaddingValues(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(crumbs) { i, c ->
            val last = i == crumbs.lastIndex
            if (i > 0) Say("/", Modifier.padding(horizontal = 7.dp), size = 14.sp, color = Faint)
            Say(c.name, Modifier.press(sink = 0.9f, enabled = !last) { m.at(c.path) }, size = 14.sp, color = if (last) White else Grey, weight = 500, lines = 1)
        }
    }
}

@Composable
private fun Listing(m: Picker) {
    val list = m.results ?: m.entries
    val flat = m.results != null || m.where == Where.Recent
    if (list.isEmpty()) {
        if (m.searching && m.query.isBlank()) return Empty("SEARCH", "Type part of a name. Every word you type must be in it.")
        if (m.loading && m.results == null) return
        val (w, l) = when {
            m.results != null -> "NONE" to "Nothing called “${m.query.trim()}”"
            m.where == Where.Recent -> "QUIET" to "No recent ${Types.words(m.request.mimes)?.lowercase() ?: "files"}"
            else -> "EMPTY" to "Nothing in this folder"
        }
        return Empty(w, l, Modifier.padding(top = 40.dp))
    }
    val today = remember { LocalDate.now() }
    val zone = remember { ZoneId.systemDefault() }
    fun detail(e: Entry): String {
        val what = if (e.folder) items(e.children) else Sizes.text(e.size) + " · " + Dates.text(e.modified, today, zone)
        if (!flat) return what
        val parent = File(e.path).parent ?: return what
        val inName = if (parent == m.storage.root) "Phone" else File(parent).name
        return "$inName · $what"
    }
    if (m.grid) {
        LazyVerticalGrid(
            GridCells.Fixed(3), Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 24.dp),
        ) { items(list, key = { it.path }) { e -> Cell(m, e) } }
    } else {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)) {
            items(list, key = { it.path }) { e -> Line(m, e, detail(e)) }
        }
    }
}

private fun Picker.dim(e: Entry) = !e.folder && !request.accepts(e.mime)

@Composable
private fun Line(m: Picker, e: Entry, detail: String) {
    val on = m.isChosen(e)
    Row(
        Modifier.fillMaxWidth().press(sink = 0.98f, onLongClick = { m.info = e }) { m.tap(e) }
            .alpha(if (m.dim(e)) 0.32f else 1f).padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tile(m.storage, e, on, 50.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Say(e.name, size = 16.sp, lines = 1)
            Say(detail, size = 13.sp, color = Grey, lines = 1)
        }
        if (m.request.multiple && !e.folder && !m.dim(e)) {
            Spacer(Modifier.width(12.dp))
            Tick(on)
        }
    }
}

@Composable
private fun Cell(m: Picker, e: Entry) {
    val on = m.isChosen(e)
    Column(
        Modifier.padding(4.dp).press(sink = 0.95f, onLongClick = { m.info = e }) { m.tap(e) }.alpha(if (m.dim(e)) 0.32f else 1f),
    ) {
        Box {
            Tile(m.storage, e, false, null, Modifier.fillMaxWidth().aspectRatio(1f), radius = 18.dp)
            if (on) Box(Modifier.matchParentSize().border(3.dp, White, RoundedCornerShape(18.dp)))
            if (m.request.multiple && !e.folder && !m.dim(e)) Tick(on, Modifier.align(Alignment.TopEnd).padding(8.dp))
        }
        Spacer(Modifier.height(6.dp))
        Say(e.name, Modifier.padding(horizontal = 4.dp), size = 12.sp, color = Grey, lines = 1)
    }
}

/** A round check: hollow until chosen, then solid white. */
@Composable
private fun Tick(on: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier.size(26.dp).clip(CircleShape).background(if (on) White else Black.copy(alpha = 0.35f))
            .then(if (on) Modifier else Modifier.border(1.5.dp, Grey, CircleShape)),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(Icons.CHECK, size = 16.dp, color = Black, stroke = 2.2f) }
}

/** A file's face: its picture when it has one, otherwise a dot-matrix badge like "PDF". */
@Composable
private fun Tile(storage: Storage, e: Entry, on: Boolean, size: Dp?, modifier: Modifier = Modifier, radius: Dp = 14.dp) {
    val pictured = e.kind == Kind.IMAGE || e.kind == Kind.VIDEO || e.kind == Kind.AUDIO
    val thumb by produceState(storage.cached(e), e.path, e.modified) {
        if (value == null && pictured) value = withContext(Dispatchers.IO) { storage.thumbnail(e, THUMB) }
    }
    Box(
        (if (size != null) modifier.size(size) else modifier).clip(RoundedCornerShape(radius)).background(if (on) White else Raised),
        contentAlignment = Alignment.Center,
    ) {
        val t = thumb
        when {
            on -> Icon(Icons.CHECK, color = Black, stroke = 2.2f)
            t != null -> Image(t.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            e.folder -> Icon(Icons.FOLDER, size = if (size == null) 34.dp else 22.dp, color = Grey)
            else -> DotText(Types.badge(e), size = if (size == null) 18.sp else 12.sp, color = if (e.kind == Kind.OTHER) Faint else Grey)
        }
        if (t != null && e.kind == Kind.VIDEO && !on) {
            Box(Modifier.align(Alignment.BottomStart).padding(6.dp).size(20.dp).clip(CircleShape).background(Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                Icon(Icons.PLAY, size = 12.dp, stroke = 2f)
            }
        }
    }
}

@Composable
private fun Bottom(m: Picker) {
    val r = m.request
    when {
        r.mode == Mode.OPEN && r.multiple && m.chosen.isNotEmpty() -> Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(10.dp).card(30.dp).padding(start = 22.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Say(if (m.chosen.size == 1) "1 file" else "${m.chosen.size} files", size = 16.sp, weight = 500)
                Say(Sizes.text(m.chosen.sumOf { it.size }), size = 13.sp, color = Grey)
            }
            Pill("Clear", dark = true) { m.chosen.clear() }
            Spacer(Modifier.width(8.dp))
            Pill("Use") { m.use() }
        }
        r.mode == Mode.SAVE -> Column(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(10.dp).card(30.dp).padding(14.dp),
        ) {
            Field(m.name, { m.name = it }, "File name", onDone = { m.save() })
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Say("Into ${m.title}", Modifier.weight(1f).padding(start = 8.dp), size = 14.sp, color = Grey, lines = 1)
                Pill("Save here") { m.save() }
            }
        }
        r.mode == Mode.FOLDER -> Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(10.dp).card(30.dp).padding(start = 22.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Say(m.title, size = 16.sp, weight = 500, lines = 1)
                Say("${m.caller ?: "The app"} can see and change what's in it", size = 13.sp, color = Grey, lines = 2)
            }
            Spacer(Modifier.width(8.dp))
            Pill("Use this folder") { m.useFolder() }
        }
        else -> Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Note(m: Picker) {
    val n = m.note
    LaunchedEffect(n) { if (n != null) { delay(2600); m.note = null } }
    AnimatedVisibility(n != null, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 120.dp), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.padding(horizontal = 24.dp).clip(CircleShape).background(Raised).padding(horizontal = 20.dp, vertical = 13.dp)) {
            Say(n ?: "", size = 14.sp, align = TextAlign.Center)
        }
    }
}

private val whenFull = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH)

/** Long-press a file: what it is, and what you can do with it. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.Info(m: Picker) {
    val last = remember { arrayOfNulls<Entry>(1) }
    m.info?.let { last[0] = it }
    val e = last[0]
    Panel(m.info != null, { m.info = null }) {
        if (e == null) return@Panel
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tile(m.storage, e, false, 64.dp, radius = 18.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Say(e.name, size = 18.sp, weight = 500, lines = 2)
                Say(if (e.folder) items(e.children) else "${Types.badge(e)} · ${Sizes.text(e.size)}", size = 14.sp, color = Grey)
            }
        }
        Spacer(Modifier.height(18.dp))
        Caption("Changed")
        Say(Instant.ofEpochMilli(e.modified).atZone(ZoneId.systemDefault()).format(whenFull), Modifier.padding(top = 4.dp, bottom = 14.dp), size = 15.sp)
        Caption("Where")
        val rel = File(e.path).parent?.removePrefix(m.storage.root)?.trim('/')?.ifEmpty { null }
        Say(rel?.let { "Phone / " + it.replace("/", " / ") } ?: "Phone", Modifier.padding(top = 4.dp, bottom = 20.dp), size = 15.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!e.folder) {
                Pill("Open", Modifier.weight(1f), dark = true) { m.info = null; m.open(e) }
                Pill("Share", Modifier.weight(1f), dark = true) { m.info = null; m.share(e) }
            }
            val r = m.request
            when {
                e.folder -> Pill("Go in", Modifier.weight(1f)) { m.info = null; m.tap(e) }
                r.mode == Mode.OPEN && r.accepts(e.mime) && r.multiple ->
                    Pill(if (m.isChosen(e)) "Unpick" else "Pick", Modifier.weight(1f)) { m.toggle(e); m.info = null }
                r.mode == Mode.OPEN && r.accepts(e.mime) -> Pill("Pick", Modifier.weight(1f)) { m.info = null; m.tap(e) }
                r.mode == Mode.SAVE -> Pill("Use name", Modifier.weight(1f)) { m.info = null; m.tap(e) }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Options(m: Picker) {
    Panel(m.options, { m.options = false }, "VIEW") {
        Caption("Sort folders by", Modifier.padding(start = 4.dp, bottom = 8.dp))
        Choice(Sort.entries, m.sort, { it.label }) { m.sortBy(it) }
        Spacer(Modifier.height(16.dp))
        Caption("Show as", Modifier.padding(start = 4.dp, bottom = 8.dp))
        Choice(listOf(false, true), m.grid, { if (it) "Grid" else "List" }) { m.showGrid(it) }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Say("Hidden files", size = 16.sp)
                Say("Names that start with a dot", size = 13.sp, color = Grey)
            }
            Toggle(m.hidden) { m.showHidden(it) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Replace(m: Picker) {
    val last = remember { arrayOfNulls<File>(1) }
    m.replacing?.let { last[0] = it }
    val f = last[0]
    Panel(m.replacing != null, { m.replacing = null }, "REPLACE?") {
        if (f == null) return@Panel
        Say("“${f.name}” is already in ${m.title}. Replacing it overwrites what's there.", color = Grey)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Keep both", Modifier.weight(1f), dark = true) {
                m.name = Names.unique(f.name, f.parentFile?.list().orEmpty().toSet())
                m.replacing = null
                m.save()
            }
            Pill("Replace", Modifier.weight(1f), danger = true) { m.save(force = true) }
        }
    }
}

/** Before Opick can show anything it needs All files access, which only Settings can give. */
@Composable
fun Gate(caller: String?, onAllow: () -> Unit, onCancel: (() -> Unit)?) {
    Box(Modifier.fillMaxSize().background(Black).statusBarsPadding().navigationBarsPadding().padding(28.dp)) {
        Column(Modifier.align(Alignment.Center)) {
            DotText("OPICK", size = 52.sp)
            Spacer(Modifier.height(20.dp))
            Say(
                (caller?.let { "$it wants a file. " } ?: "") +
                    "To show your files to the apps that ask for them, Opick needs access to all files on this phone.",
                size = 18.sp,
            )
            Spacer(Modifier.height(14.dp))
            Say("Your files stay on the phone. Opick can't use the internet.", color = Grey)
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            Pill("Allow access to files", Modifier.fillMaxWidth(), onClick = onAllow)
            if (onCancel != null) { Spacer(Modifier.height(8.dp)); Pill("Not now", Modifier.fillMaxWidth(), dark = true, onClick = onCancel) }
        }
    }
}
