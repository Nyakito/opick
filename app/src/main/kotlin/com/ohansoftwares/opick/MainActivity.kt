package com.ohansoftwares.opick

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.ohansoftwares.opick.core.Entry
import com.ohansoftwares.opick.core.Mode
import com.ohansoftwares.opick.core.Request
import com.ohansoftwares.opick.core.Types
import com.ohansoftwares.opick.ui.Gate
import com.ohansoftwares.opick.ui.PickScreen
import java.io.File

class MainActivity : ComponentActivity(), Outside {
    private var allowed by mutableStateOf(false)
    private var demo = false
    private lateinit var picker: Picker
    private var write = false

    // The demo's few made-up files are written at once, in debug builds only.
    @SuppressLint("WrongThread", "ThreadConstraint")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        val i = intent
        demo = BuildConfig.DEBUG && i.getBooleanExtra("demo", false)
        if (demo) Demo.make(this)
        val request = Request.of(
            i.action, i.type, i.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.toList(),
            i.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false), i.getStringExtra(Intent.EXTRA_TITLE),
        )
        write = request.write
        val pkg = callingPackage?.takeIf { it != packageName }
        val caller = if (demo) i.getStringExtra("caller") else pkg?.let { p ->
            runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(p, 0)).toString() }.getOrNull()
        }
        val storage = Storage(this, demo)
        // An app can ask to start in a folder it was given before.
        val start = FilesProvider.path(initialUri(i))
            ?.let { File(it) }?.let { if (it.isDirectory) it.path else it.parent }
        picker = Picker(this, storage, request, caller, pkg ?: (if (demo) caller else null), lifecycleScope, this, start)
        allowed = demo || hasAccess()
        setContent {
            if (allowed) PickScreen(picker)
            else Gate(caller, ::askForAccess, if (request.mode == Mode.BROWSE) null else ::cancel)
        }
    }

    override fun onResume() {
        super.onResume()
        allowed = demo || hasAccess()
        // Files may have changed while you were away.
        if (allowed) picker.load()
    }

    /** Android 11 and newer: All files access. Android 10: the older storage permission. */
    private fun hasAccess() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager()
        else checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    @Suppress("DEPRECATION")
    private fun initialUri(i: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) i.getParcelableExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri::class.java)
        else i.getParcelableExtra(DocumentsContract.EXTRA_INITIAL_URI)

    private fun askForAccess() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE), 1)
            return
        }
        val own = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts("package", packageName, null))
        try { startActivity(own) } catch (_: ActivityNotFoundException) {
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        }
    }

    override fun pick(files: List<Entry>) {
        if (files.isEmpty()) return
        val uris = files.map { FilesProvider.uri(it.path) }
        val data = Intent().setData(uris.first())
        val clip = ClipData(null, files.map { it.mime }.distinct().toTypedArray(), ClipData.Item(uris.first()))
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        data.clipData = clip
        // An app that opened a document may also change or delete it (an import it cleans up after).
        data.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or (if (write) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0))
        setResult(RESULT_OK, data)
        finish()
    }

    /**
     * A whole folder for the asking app, kept after a restart. The link reaches the folder and
     * everything in it, and nowhere above it.
     */
    override fun folder(dir: File) {
        val data = Intent().setData(FilesProvider.tree(dir.path)).addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
        )
        setResult(RESULT_OK, data)
        finish()
    }

    override fun saved(file: File) {
        val data = Intent().setData(FilesProvider.uri(file.path)).addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
        )
        setResult(RESULT_OK, data)
        finish()
    }

    override fun open(e: Entry) {
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(FilesProvider.uri(e.path), e.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { startActivity(view) } catch (_: ActivityNotFoundException) {
            picker.note = "No app here opens ${Types.badge(e)} files"
        } catch (_: SecurityException) {
            picker.note = "That app can't open it"
        }
    }

    override fun share(e: Entry) {
        val uri = FilesProvider.uri(e.path)
        val send = Intent(Intent.ACTION_SEND).setType(e.mime).putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(e.name, uri)
        runCatching { startActivity(Intent.createChooser(send, e.name)) }
    }

    override fun cancel() {
        setResult(RESULT_CANCELED)
        finish()
    }
}
