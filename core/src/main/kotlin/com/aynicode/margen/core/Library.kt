package com.aynicode.margen.core

import java.text.Collator
import java.text.Normalizer

enum class Sort {
    Author,
    Title,
    Recent,
}

private val Accents = Regex("\\p{M}+")

private fun String.plain() =
    Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(Accents, "")

/** Books whose title or author contains [query], in [sort] order. Accents do not matter. */
fun arrange(books: List<BookInfo>, notes: Notes, sort: Sort, query: String = ""): List<BookInfo> {
    val words = query.plain().split(' ').filter(String::isNotEmpty)
    val found = books.filter { book ->
        val text = "${book.title} ${book.author}".plain()
        words.all { it in text }
    }
    val spanish = Collator.getInstance(java.util.Locale.forLanguageTag("es"))
    val byTitle = Comparator<BookInfo> { a, b -> spanish.compare(a.title, b.title) }
    return found.sortedWith(
        when (sort) {
            Sort.Title -> byTitle
            Sort.Author ->
                compareBy<BookInfo> { it.author.isBlank() }
                    .thenComparator { a, b -> spanish.compare(a.authorSort, b.authorSort) }
                    .then(byTitle)
            Sort.Recent ->
                compareByDescending<BookInfo> { notes.places[it.id]?.updatedAt ?: 0L }.then(byTitle)
        },
    )
}
