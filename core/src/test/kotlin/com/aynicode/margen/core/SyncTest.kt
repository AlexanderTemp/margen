package com.aynicode.margen.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SyncTest {
    @get:Rule val folder = TemporaryFolder()

    private inner class FakeShelf(override val device: String, var notes: Notes = Notes()) : Shelf {
        override val inbox: File = folder.newFolder()
        val files = mutableMapOf<String, ByteArray>()
        var broken = false

        override fun notes() = notes

        override fun books() = files.map { (name, bytes) ->
            val file = folder.newFile().apply { writeBytes(bytes) }
            Offer(Epub(file).use { it.info.id }, name)
        }

        override fun open(book: Offer) =
            if (broken) throw IOException("gone") else files.getValue(book.name).inputStream()

        override fun merge(notes: Notes) {
            this.notes = this.notes.merge(notes)
        }

        override fun keep(name: String, file: File) {
            files[name] = file.readBytes()
        }
    }

    private fun epub(title: String, padding: Int = 0): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
            }
            put("META-INF/container.xml", """<c><rootfile full-path="b.opf"/></c>""".toByteArray())
            put("b.opf", "<package><title>$title</title></package>".toByteArray())
            put("noise", ByteArray(padding).also(java.util.Random(1)::nextBytes))
        }
        return out.toByteArray()
    }

    /** Both ends over a real socket. */
    private fun talk(
        a: Shelf,
        b: Shelf,
        keyA: ByteArray,
        keyB: ByteArray,
    ): List<Result<Exchanged>> {
        val threads = Executors.newFixedThreadPool(2)
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
            val port = server.localPort
            val ends =
                listOf(
                    Callable {
                        runCatching { server.accept().use { exchange(it, keyA, false, a) } }
                    },
                    Callable {
                        runCatching {
                            Socket(InetAddress.getLoopbackAddress(), port).use {
                                exchange(it, keyB, true, b)
                            }
                        }
                    },
                )
            return threads.invokeAll(ends, 30, TimeUnit.SECONDS).map { it.get() }
        }
    }

    private val key = ByteArray(32) { 7 }

    @Test
    fun `both ends finish with the same notes and books`() {
        val mark = Mark("1", "b", 0, 0, 0, 4, "Hola", note = "viejo", updatedAt = 1)
        val phone = FakeShelf("Teléfono", Notes().with(mark))
        val tablet = FakeShelf("Tableta", Notes().with(mark.copy(note = "nuevo", updatedAt = 2)))
        val both = epub("Común")
        phone.files += mapOf("común.epub" to both, "largo.epub" to epub("Largo", 3_000_000))
        tablet.files += mapOf("otro nombre.epub" to both, "corto.epub" to epub("Corto"))
        val (server, client) = talk(phone, tablet, key, key).map { it.getOrThrow() }
        assertEquals(Exchanged("Tableta", 1, 1), server)
        assertEquals(Exchanged("Teléfono", 1, 1), client)
        assertEquals("nuevo", phone.notes.marks.getValue("1").note)
        assertEquals(phone.notes, tablet.notes)
        assertTrue(phone.files.getValue("largo.epub").contentEquals(tablet.files["largo.epub"]))
        assertEquals(3, phone.files.size)
        assertEquals(3, tablet.files.size)
        val again = talk(phone, tablet, key, key).map { it.getOrThrow() }
        assertEquals(listOf(0, 0), again.map { it.sent + it.received })
    }

    @Test
    fun `another code reveals and changes nothing`() {
        val phone = FakeShelf("Teléfono").apply { files["a.epub"] = epub("A") }
        val stranger = FakeShelf("Extraño").apply { files["b.epub"] = epub("B") }
        val results = talk(phone, stranger, key, ByteArray(32))
        assertTrue(results.all { it.isFailure })
        assertTrue(results[0].exceptionOrNull() is WrongCode)
        assertEquals(1, phone.files.size)
        assertEquals(1, stranger.files.size)
    }

    @Test
    fun `a book that cannot be read does not stop the others`() {
        val phone = FakeShelf("Teléfono").apply { files["a.epub"] = epub("A") }
        val tablet = FakeShelf("Tableta").apply { files["b.epub"] = epub("B") }
        phone.broken = true
        val (server, client) = talk(phone, tablet, key, key).map { it.getOrThrow() }
        assertEquals(Exchanged("Tableta", 0, 1), server)
        assertEquals(Exchanged("Teléfono", 1, 0), client)
        assertTrue(tablet.inbox.list()!!.isEmpty())
    }

    @Test
    fun `codes forgive how they are typed`() {
        val code = newCode()
        assertNotEquals(code, newCode())
        assertEquals(code, readCode(code.lowercase().replace("-", " ")))
        assertEquals("0011-2222-3333", readCode("ooil22223333"))
        assertNull(readCode("ABCD"))
        assertNull(readCode("ABCD-EFGH-JKM!"))
        assertFalse(keyOf("0011-2222-3333").contentEquals(keyOf("0011-2222-3334")))
    }

    @Test
    fun `names and addresses from outside are not trusted`() {
        assertEquals("passwd.epub", safeName("../../etc/passwd"))
        assertEquals("oculto.epub", safeName("..\\.oculto.EPUB"))
        assertEquals("Libro.epub", safeName("..."))
        val local = listOf("192.168.1.5", "10.0.2.16", "127.0.0.1", "fe80::1", "fd00::1")
        assertTrue(local.all { isLocal(InetAddress.getByName(it)) })
        assertFalse(isLocal(InetAddress.getByName("8.8.8.8")))
        assertFalse(isLocal(InetAddress.getByName("2001:4860::1")))
    }
}
