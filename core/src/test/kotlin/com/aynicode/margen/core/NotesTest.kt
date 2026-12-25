package com.aynicode.margen.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesTest {
    private fun mark(id: String, time: Long, note: String = "", deleted: Boolean = false) =
        Mark(id, "b", 0, 0, 0, 4, "Hola", note = note, updatedAt = time, deleted = deleted)

    @Test
    fun `devices agree on the newest copy in any order`() {
        val phone =
            Notes().with(mark("1", 10, "viejo")).with(mark("2", 5)).with(Place("b", 1, 0, .1f, 1))
        val tablet = Notes().with(mark("1", 20, "nuevo")).with(Place("b", 3, 0, .3f, 9))
        assertEquals(phone.merge(tablet), tablet.merge(phone))
        val merged = phone.merge(tablet)
        assertEquals("nuevo", merged.marks.getValue("1").note)
        assertEquals(3, merged.places.getValue("b").chapter)
        assertEquals(2, merged.marksOf("b").size)
    }

    @Test
    fun `edits at the same instant also end up equal`() {
        val a = Notes().with(mark("1", 10, "a"))
        val b = Notes().with(mark("1", 10, "b"))
        assertEquals(a.merge(b), b.merge(a))
    }

    @Test
    fun `a deletion reaches the other device`() {
        val merged = Notes().with(mark("1", 10)).merge(Notes().with(mark("1", 11, deleted = true)))
        assertTrue(merged.marksOf("b").isEmpty())
    }

    @Test
    fun `it survives the file and refuses a damaged one`() {
        val notes = Notes().with(mark("1", 10, "¿Ñandú?"))
        assertEquals(notes, Notes.decode(notes.encode()))
        assertNull(Notes.decode(notes.encode().dropLast(5)))
    }

    @Test
    fun `the library sorts by author, title or last read`() {
        val quijote = BookInfo("1", "Don Quijote", "Cervantes", "Cervantes")
        val abeja = BookInfo("2", "La abeja reina", "Hermanos Grimm", "Grimm, Hermanos")
        val alone = BookInfo("3", "Anónimo")
        val books = listOf(alone, abeja, quijote)
        val notes = Notes().with(Place("2", 0, 0, 0f, 7))
        fun ids(sort: Sort, query: String = "") = arrange(books, notes, sort, query).map { it.id }
        assertEquals(listOf("1", "2", "3"), ids(Sort.Author))
        assertEquals(listOf("3", "1", "2"), ids(Sort.Title))
        assertEquals("2", ids(Sort.Recent).first())
        assertEquals(listOf("3"), ids(Sort.Title, "anonimo"))
    }
}
