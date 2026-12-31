package com.ohansoftwares.opick.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RequestTest {
    @Test
    fun readsWhatAnAppAsksFor() {
        val r = Request.of(Request.GET_CONTENT, "text/*", null, multiple = false, title = null)
        assertEquals(Mode.OPEN, r.mode)
        assertTrue(r.accepts("text/x-vcard"))
        assertFalse(r.accepts("image/jpeg"))
        assertTrue(r.accepts(Types.FOLDER))

        // The real list lives in the extra when the type is */*.
        val p = Request.of(Request.OPEN_DOCUMENT, "*/*", listOf("image/*", "video/*"), multiple = true, title = null)
        assertEquals(listOf("image/*", "video/*"), p.mimes)
        assertTrue(p.multiple && p.pictures)
        assertFalse(p.accepts("application/pdf"))
    }

    @Test
    fun onlyAnOpenedDocumentMayBeChanged() {
        assertTrue(Request.of(Request.OPEN_DOCUMENT, "*/*", null, multiple = false, title = null).write)
        assertFalse(Request.of(Request.GET_CONTENT, "*/*", null, multiple = false, title = null).write)
        assertFalse(Request.of(Request.OPEN_DOCUMENT_TREE, null, null, multiple = false, title = null).write)
    }

    @Test
    fun octetStreamNextToRealTypesMeansUnknownFiles() {
        val contacts = listOf("text/x-vcard", "text/vcard", "text/plain", "application/octet-stream")
        assertTrue(Types.matches("text/x-vcard", contacts))
        assertTrue(Types.matches("application/octet-stream", contacts))
        assertFalse(Types.matches("image/jpeg", contacts))
        assertTrue(Types.matches("image/jpeg", listOf("application/octet-stream")))
        assertEquals("Contacts, text files", Types.words(contacts))
    }

    @Test
    fun savingSuggestsAName() {
        val s = Request.of(Request.CREATE_DOCUMENT, "text/x-vcard", null, multiple = true, title = "Contacts")
        assertEquals(Mode.SAVE, s.mode)
        assertFalse(s.multiple)
        assertEquals("Contacts.vcf", s.suggested())
        assertTrue(s.accepts("image/png"))
        assertEquals("Untitled", Request.of(Request.CREATE_DOCUMENT, "*/*", null, false, "  ").suggested())
        assertEquals("notes.txt", Request.of(Request.CREATE_DOCUMENT, "text/plain", null, false, "notes.txt").suggested())
    }

    @Test
    fun askingForAFolderShowsFilesButGivesOnlyFolders() {
        val f = Request.of(Request.OPEN_DOCUMENT_TREE, null, null, true, "x")
        assertEquals(Mode.FOLDER, f.mode)
        assertTrue(f.accepts(Types.FOLDER))
        assertFalse(f.accepts("image/png"))
        assertFalse(f.multiple)
        assertNull(f.name)
    }

    @Test
    fun launchedFromTheHomeScreenIsBrowsing() {
        val b = Request.of("android.intent.action.MAIN", null, null, false, "x")
        assertEquals(Mode.BROWSE, b.mode)
        assertNull(b.name)
        assertTrue(b.accepts("anything/at-all"))
    }
}
