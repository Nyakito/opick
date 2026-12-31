package com.ohansoftwares.opick.core

/** Why Opick was opened: to pick files for an app, to save one for it, to give it a folder, or just to look around. */
enum class Mode { OPEN, SAVE, FOLDER, BROWSE }

/**
 * What the asking app wants, read from its intent. [write]: it opened a document
 * (`OPEN_DOCUMENT`), so it may change or delete what's picked, as with Android's own picker.
 * `GET_CONTENT` asks for a copy to read, so it only reads.
 */
data class Request(val mode: Mode, val mimes: List<String>, val multiple: Boolean, val name: String?, val write: Boolean = false) {
    fun accepts(mime: String) = when (mode) {
        Mode.OPEN -> Types.matches(mime, mimes)
        // Only folders are given, so files are there to see but not to pick.
        Mode.FOLDER -> mime == Types.FOLDER
        else -> true
    }

    /** Only photos and videos were asked for, so a grid of pictures suits better than a list. */
    val pictures get() = mode == Mode.OPEN && mimes.isNotEmpty() && mimes.all { it.startsWith("image/") || it.startsWith("video/") }

    /** The type of the file being saved, when it is a real one. */
    val saving get() = mimes.firstOrNull()?.takeIf { mode == Mode.SAVE && it != "*/*" && it != "application/octet-stream" }

    /** The name a saved file gets when nothing else is typed. */
    fun suggested(): String {
        val typed = name?.let(Names::clean) ?: "Untitled"
        return saving?.let { Names.withExt(typed, it) } ?: typed
    }

    companion object {
        const val GET_CONTENT = "android.intent.action.GET_CONTENT"
        const val OPEN_DOCUMENT = "android.intent.action.OPEN_DOCUMENT"
        const val CREATE_DOCUMENT = "android.intent.action.CREATE_DOCUMENT"
        const val OPEN_DOCUMENT_TREE = "android.intent.action.OPEN_DOCUMENT_TREE"

        fun of(action: String?, type: String?, extraMimes: List<String>?, multiple: Boolean, title: String?): Request {
            val mode = when (action) {
                GET_CONTENT, OPEN_DOCUMENT -> Mode.OPEN
                CREATE_DOCUMENT -> Mode.SAVE
                OPEN_DOCUMENT_TREE -> Mode.FOLDER
                else -> Mode.BROWSE
            }
            val fromType = type?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            val extra = extraMimes?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            // Apps put "*/*" in the type and the real list in the extra.
            val mimes = when {
                mode == Mode.BROWSE || mode == Mode.FOLDER -> emptyList()
                extra.isNotEmpty() && mode == Mode.OPEN -> extra
                else -> fromType
            }.map { it.lowercase() }.distinct()
            return Request(mode, mimes, multiple && mode == Mode.OPEN, title?.takeIf { mode == Mode.SAVE }, write = action == OPEN_DOCUMENT)
        }
    }
}
