package com.aynicode.margen.core

import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SitesTest {
    @Test
    fun `only the chosen sites open, and only over https`() {
        assertEquals(Site.Gutenberg, Site.of("https://www.gutenberg.org/ebooks/1342.epub3.images"))
        assertEquals(Site.Elejandria, Site.of("https://ELEJANDRIA.com/libro/x?a=1"))
        listOf(
                "http://www.gutenberg.org/",
                "https://gutenberg.org.evil.com/",
                "https://evilgutenberg.org/",
                "https://www.gutenberg.org@evil.com/",
                "https://www.gutenberg.org:8443/",
                "https://evil.com/?u=https://www.gutenberg.org/",
                "https://evil.com\\@www.gutenberg.org/",
                "file:///sdcard/a.epub",
                "javascript:alert(1)",
                "intent://www.gutenberg.org/#Intent;scheme=https;end",
                "",
            )
            .forEach { assertNull(it, Site.of(it)) }
    }

    @Test
    fun `every home belongs to its own site`() {
        Site.entries.forEach { assertEquals(it, Site.of(it.home)) }
    }

    @Test
    fun `a download from elsewhere never starts`() {
        assertThrows(IOException::class.java) {
            download("https://example.com/a.epub", File("unused")) { error("it asked for headers") }
        }
    }

    @Test
    fun `files are named after the book`() {
        assertEquals("A-B - C.epub", BookInfo("1", "A/B", "C").fileName())
        assertEquals("Solo.epub", BookInfo("1", "Solo").fileName())
    }
}
