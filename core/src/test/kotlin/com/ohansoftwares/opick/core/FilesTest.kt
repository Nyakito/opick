package com.ohansoftwares.opick.core

import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FilesTest {
    private fun f(name: String, size: Long = 0, modified: Long = 0) = Entry(name, "/s/$name", false, size, modified)
    private fun d(name: String, n: Int = 0) = Entry(name, "/s/$name", true, 0, 0, n)

    @Test fun kindsAndMimes() {
        assertEquals(Kind.IMAGE, f("IMG_1.JPG").kind)
        assertEquals("image/jpeg", f("IMG_1.JPG").mime)
        assertEquals(Kind.CONTACT, f("Contacts.vcf").kind)
        assertEquals(Kind.SHEET, f("budget.xlsx").kind)
        assertEquals(Kind.OTHER, f("README").kind)
        assertEquals("application/octet-stream", f("README").mime)
        assertEquals(Kind.FOLDER, d("DCIM").kind)
        assertEquals("PDF", Types.badge(f("a.pdf")))
        assertEquals("FILE", Types.badge(f("Makefile")))
    }

    @Test fun matchingWhatAnAppAsked() {
        assertTrue(Types.matches("image/png", listOf("image/*")))
        assertFalse(Types.matches("video/mp4", listOf("image/*")))
        assertTrue(Types.matches("text/x-vcard", listOf("text/vcard"))) // the same type under another name
        assertTrue(Types.matches("audio/wav", listOf("audio/x-wav")))
        assertTrue(Types.matches("application/pdf", listOf("*/*")))
        assertTrue(Types.matches("application/pdf", listOf("application/octet-stream")))
        assertTrue(Types.matches(Types.FOLDER, listOf("image/*"))) // folders lead to files
        assertTrue(Types.matches("application/pdf", emptyList()))
        assertEquals("Photos", Types.words(listOf("image/*")))
        assertEquals("Contacts", Types.words(listOf("text/x-vcard", "text/vcard")))
        assertNull(Types.words(listOf("*/*")))
        assertEquals("Contacts", Types.words(listOf("text/x-vcard", "application/octet-stream")))
    }

    @Test fun naturalSort() {
        val names = listOf("Photo 10.jpg", "photo 2.jpg", "Photo 1.jpg", "Ähre.txt", "apple.txt")
        assertEquals(listOf("Ähre.txt", "apple.txt", "Photo 1.jpg", "photo 2.jpg", "Photo 10.jpg"), names.sortedWith(Sorting::natural))
        val list = listOf(f("b", 10, 5), d("Zeta", 3), f("a", 99, 1), d("Alpha", 9))
        assertEquals(listOf("Alpha", "Zeta", "a", "b"), Sorting.sort(list, Sort.NAME).map { it.name })
        assertEquals(listOf("Alpha", "Zeta", "b", "a"), Sorting.sort(list, Sort.DATE).map { it.name })
        assertEquals(listOf("Alpha", "Zeta", "a", "b"), Sorting.sort(list, Sort.SIZE).map { it.name })
    }

    @Test fun searchAndPaths() {
        assertTrue(Search.matches("Trip to Mombasa.pdf", "trip pdf"))
        assertTrue(Search.matches("Café menu.png", "cafe"))
        assertFalse(Search.matches("Trip.pdf", "trip doc"))
        val c = Paths.crumbs("/storage/emulated/0", "/storage/emulated/0/Download/Work")
        assertEquals(listOf("Phone", "Download", "Work"), c.map { it.name })
        assertEquals("/storage/emulated/0/Download", c[1].path)
        assertNull(Paths.parent("/storage/emulated/0", "/storage/emulated/0/"))
        assertEquals("/storage/emulated/0", Paths.parent("/storage/emulated/0", "/storage/emulated/0/Download"))
        assertTrue(Paths.inside("/a/b", "/a/b/c.txt")); assertFalse(Paths.inside("/a/b", "/a/bc/d"))
    }

    @Test fun savingNames() {
        assertEquals("Contacts.vcf", Names.unique("Contacts.vcf", setOf("Other.vcf")))
        assertEquals("Contacts (3).vcf", Names.unique("Contacts.vcf", setOf("Contacts.vcf", "Contacts (2).vcf")))
        assertEquals("notes (2)", Names.unique("notes", setOf("notes")))
        assertEquals("a b", Names.clean(" a/b "))
        assertNull(Names.clean("  "))
        assertEquals("Family.vcf", Names.withExt("Family", "text/x-vcard"))
        assertEquals("Family.vcf", Names.withExt("Family", "text/vcard"))
        assertEquals("Report.pdf", Names.withExt("Report.pdf", "application/pdf"))
        assertEquals("song", Names.withExt("song", "application/x-unknown"))
    }

    @Test fun sizesAndDates() {
        assertEquals("820 KB", Sizes.text(820_400)); assertEquals("4.2 MB", Sizes.text(4_200_000))
        val today = LocalDate.of(2026, 12, 30)
        fun at(y: Int, m: Int, d: Int, h: Int = 9) = java.time.LocalDateTime.of(y, m, d, h, 5).toInstant(ZoneOffset.UTC).toEpochMilli()
        assertEquals("09:05", Dates.text(at(2026, 12, 30), today, ZoneOffset.UTC))
        assertEquals("Yesterday", Dates.text(at(2026, 12, 29), today, ZoneOffset.UTC))
        assertEquals("3 Dec", Dates.text(at(2026, 12, 3), today, ZoneOffset.UTC))
        assertEquals("3 Dec 2024", Dates.text(at(2024, 12, 3), today, ZoneOffset.UTC))
        assertEquals("1 item", items(1)); assertEquals("14 items", items(14))
    }
}
