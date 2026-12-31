package com.ohansoftwares.opick

import android.database.Cursor
import android.database.MatrixCursor
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.CancellationSignal
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import com.ohansoftwares.opick.core.Names
import com.ohansoftwares.opick.core.Paths
import com.ohansoftwares.opick.core.Search
import com.ohansoftwares.opick.core.Types
import java.io.File
import java.io.FileNotFoundException

/**
 * Hands picked files to other apps. A document's id is its path, and only files in the phone's
 * shared storage are served. Other apps reach it only through the grants Opick gives them.
 */
class FilesProvider : DocumentsProvider() {
    companion object {
        const val AUTHORITY = "com.ohansoftwares.opick.files"
        private const val ROOT = "phone"

        fun uri(path: String): Uri = DocumentsContract.buildDocumentUri(AUTHORITY, path)

        /** A whole folder, for an app that asked for one: it reaches what's inside and nothing else. */
        fun tree(path: String): Uri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, path)

        /** The path inside one of Opick's own links (a file's or a folder's), or null for anyone else's. */
        fun path(uri: Uri?): String? = runCatching {
            when {
                uri?.authority != AUTHORITY -> null
                DocumentsContract.isDocumentUri(null, uri) -> DocumentsContract.getDocumentId(uri)
                else -> DocumentsContract.getTreeDocumentId(uri)
            }
        }.getOrNull()

        private val rootColumns = arrayOf(
            Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_TITLE, Root.COLUMN_FLAGS,
            Root.COLUMN_ICON, Root.COLUMN_AVAILABLE_BYTES, Root.COLUMN_MIME_TYPES,
        )
        private val docColumns = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED, Document.COLUMN_FLAGS,
        )
    }

    private val top: File get() = Environment.getExternalStorageDirectory().canonicalFile

    override fun onCreate() = true

    private fun file(id: String): File {
        val f = File(id).canonicalFile
        if (!Paths.inside(top.path, f.path)) throw FileNotFoundException("Not in shared storage")
        return f
    }

    private fun MatrixCursor.add(f: File) {
        val folder = f.isDirectory
        var flags = 0
        if (f.canWrite()) {
            flags = flags or Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME
            flags = flags or if (folder) Document.FLAG_DIR_SUPPORTS_CREATE else Document.FLAG_SUPPORTS_WRITE
        }
        val mime = if (folder) Types.FOLDER else Types.mime(f.name.substringAfterLast('.', ""))
        newRow().add(Document.COLUMN_DOCUMENT_ID, f.path).add(Document.COLUMN_DISPLAY_NAME, f.name)
            .add(Document.COLUMN_MIME_TYPE, mime).add(Document.COLUMN_SIZE, if (folder) null else f.length())
            .add(Document.COLUMN_LAST_MODIFIED, f.lastModified()).add(Document.COLUMN_FLAGS, flags)
    }

    override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(projection ?: rootColumns).apply {
        newRow().add(Root.COLUMN_ROOT_ID, ROOT).add(Root.COLUMN_DOCUMENT_ID, top.path).add(Root.COLUMN_TITLE, "Phone")
            .add(Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_CREATE or Root.FLAG_SUPPORTS_IS_CHILD or Root.FLAG_SUPPORTS_SEARCH or Root.FLAG_LOCAL_ONLY)
            .add(Root.COLUMN_ICON, R.mipmap.icon).add(Root.COLUMN_AVAILABLE_BYTES, top.usableSpace).add(Root.COLUMN_MIME_TYPES, "*/*")
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor =
        MatrixCursor(projection ?: docColumns).apply {
            val f = file(documentId)
            if (!f.exists()) throw FileNotFoundException(documentId)
            add(f)
        }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor =
        MatrixCursor(projection ?: docColumns).apply {
            file(parentDocumentId).listFiles().orEmpty().filter { !it.name.startsWith(".") }.forEach { add(it) }
        }

    override fun querySearchDocuments(rootId: String, query: String, projection: Array<out String>?): Cursor =
        MatrixCursor(projection ?: docColumns).apply {
            top.walkTopDown().onEnter { it == top || !it.name.startsWith(".") }
                .filter { it != top && Search.matches(it.name, query) }.take(200).forEach { add(it) }
        }

    override fun isChildDocument(parentDocumentId: String, documentId: String) =
        runCatching { Paths.inside(file(parentDocumentId).path, file(documentId).path) }.getOrDefault(false)

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        val f = file(documentId)
        val m = ParcelFileDescriptor.parseMode(mode)
        if (m and ParcelFileDescriptor.MODE_READ_ONLY == m) return ParcelFileDescriptor.open(f, m)
        // When the app has finished writing, let the phone's media index know, so the file shows in Recent.
        return ParcelFileDescriptor.open(f, m, Handler(Looper.getMainLooper())) { scan(f) }
    }

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        val dir = file(parentDocumentId)
        val clean = Names.clean(displayName) ?: "Untitled"
        val name = Names.unique(clean, dir.list().orEmpty().toSet())
        val f = File(dir, name)
        val made = if (mimeType == Types.FOLDER) f.mkdir() else f.createNewFile()
        if (!made) throw FileNotFoundException("Couldn't make $name")
        return f.path
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        val f = file(documentId)
        val clean = Names.clean(displayName) ?: throw FileNotFoundException("No name")
        val to = File(f.parentFile, clean)
        if (to.exists() || !f.renameTo(to)) throw FileNotFoundException("Couldn't rename")
        scan(f); scan(to)
        return to.path
    }

    override fun deleteDocument(documentId: String) {
        val f = file(documentId)
        if (f == top || !f.deleteRecursively()) throw FileNotFoundException("Couldn't delete")
        scan(f)
    }

    override fun getDocumentType(documentId: String): String {
        val f = file(documentId)
        return if (f.isDirectory) Types.FOLDER else Types.mime(f.name.substringAfterLast('.', ""))
    }

    private fun scan(f: File) {
        context?.let { MediaScannerConnection.scanFile(it, arrayOf(f.path), null, null) }
    }
}
