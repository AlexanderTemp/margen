package com.aynicode.margen.core

import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EpubTest {
    @get:Rule val folder = TemporaryFolder()

    private fun book(vararg files: Pair<String, String>): File {
        val file = folder.newFile()
        ZipOutputStream(file.outputStream()).use { zip ->
            files.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
            }
        }
        return file
    }

    private val container =
        "META-INF/container.xml" to
            """<container><rootfiles><rootfile full-path="OPS/book.opf"/></rootfiles></container>"""

    private val opf =
        "OPS/book.opf" to
            """
            <package xmlns:dc="x"><metadata><dc:title>El jugador</dc:title>
            <dc:creator>Fiódor Dostoyevski</dc:creator><meta name="cover" content="my cover.png"/></metadata>
            <manifest><item id="a" href="text/one%201.xhtml" media-type="application/xhtml+xml"/>
            <item id="b" href="gone.xhtml" media-type="application/xhtml+xml"/>
            <item id="n" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
            <item id="c" href="my cover.png" media-type="image/png"/></manifest>
            <spine><itemref idref="a"/><itemref idref="b"/></spine></package>
            """

    @Test
    fun `it reads the description, the cover and the text`() {
        val file =
            book(
                container,
                opf,
                "OPS/My Cover.png" to "png",
                "OPS/toc.ncx" to
                    """<ncx><navPoint><navLabel><text>Uno</text></navLabel><content src="text/one%201.xhtml#x"/></navPoint></ncx>""",
                "OPS/text/one 1.xhtml" to
                    """<html><head><title>no</title></head><body><h1>Capítulo&nbsp;1</h1>
                    <p>Hola   <i>querido</i>
                    lector<br/>adiós</p><script>x()</script><blockquote><p>Cita</p></blockquote>
                    <ul><li>Punto</li></ul><img src="../my cover.png" alt="Tapa"/><img src="http://x/y.png"/></body></html>""",
            )
        Epub(file).use {
            assertEquals("El jugador", it.info.title)
            assertEquals("Dostoyevski, Fiódor", it.info.authorSort)
            assertArrayEquals("png".toByteArray(), it.cover())
            val (one, gone) = it.chapters()
            assertEquals(listOf(Section("Uno", 0)), one.sections)
            assertEquals(
                listOf(
                    TextBlock("Capítulo\u00a01", level = 1),
                    TextBlock(
                        "Hola querido lector\nadiós",
                        listOf(Style(5, 12, Style.Kind.Italic)),
                    ),
                    TextBlock("Cita", quote = true),
                    TextBlock("• Punto"),
                    ImageBlock("OPS/my cover.png", "Tapa"),
                ),
                one.blocks,
            )
            assertTrue(gone.blocks.isEmpty())
        }
    }

    @Test
    fun `the index lists every chapter of a file, and no printed pages`() {
        val file =
            book(
                container,
                "OPS/book.opf" to
                    """<package><manifest><item id="a" href="a.xhtml"/><item id="b" href="b.xhtml"/>
                    <item id="n" href="nav.xhtml" properties="nav"/></manifest>
                    <spine><itemref idref="a"/><itemref idref="b"/></spine></package>""",
                "OPS/nav.xhtml" to
                    """<html><nav epub:type="toc"><a href="a.xhtml">Inicio</a><a href="a.xhtml#dos">Dos</a>
                    <a href="a.xhtml#uno">Uno</a><a href="a.xhtml#cap%C3%ADtulo">Tres</a><a href="a.xhtml#fin">Fin</a></nav>
                    <nav epub:type="page-list"><a href="a.xhtml#uno">17</a></nav></html>""",
                "OPS/a.xhtml" to
                    """<body><p>Portada</p><h2 id="uno">1</h2><p>a</p><div id="dos"><h2>2</h2></div>
                    <p>b <a name="capítulo"></a>c</p><p id="fin"> </p></body>""",
                "OPS/b.xhtml" to "<body><p>x</p><h2>Sin índice</h2></body>",
            )
        Epub(file).use {
            val (a, b) = it.chapters()
            val expected =
                listOf(
                    Section("Inicio", 0),
                    Section("Uno", 1),
                    Section("Dos", 3),
                    Section("Tres", 4),
                )
            assertEquals(expected, a.sections)
            assertEquals(listOf(Section("Sin índice", 0)), b.sections)
        }
    }

    @Test
    fun `the same book under another name keeps its id`() {
        val (a, b) = List(2) { Epub(book(container, opf)).use { it.info.id } }
        assertEquals(a, b)
    }

    @Test
    fun `what is not a book is refused`() {
        assertThrows(IOException::class.java) { Epub(book("a" to "b")) }
        assertThrows(IOException::class.java) { Epub(folder.newFile().apply { writeText("x") }) }
    }

    @Test
    fun `paths stay inside the book`() {
        assertEquals("OPS/img/a+b.png", resolve("OPS/text/c.html", "../img/a+b.png"))
        assertEquals("etc/passwd", resolve("a.html", "../../../etc/passwd"))
    }

    @Test
    fun `real books open`() {
        val files =
            System.getProperty("books").orEmpty().ifEmpty {
                return
            }
        File(files)
            .walk()
            .filter { it.extension == "epub" }
            .forEach { file ->
                Epub(file).use { epub ->
                    val chapters = epub.chapters()
                    println(
                        "${epub.info} cover=${epub.cover()?.size} chapters=${chapters.size} " +
                            "blocks=${chapters.sumOf { it.blocks.size }} sections=${chapters.sumOf { it.sections.size }}",
                    )
                    assertTrue(chapters.sumOf { it.blocks.size } > 5)
                }
            }
    }
}
