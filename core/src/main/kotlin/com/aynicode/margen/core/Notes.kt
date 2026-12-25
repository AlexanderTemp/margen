package com.aynicode.margen.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A highlighted piece of a block, with an optional [note]. Times are epoch milliseconds. */
@Serializable
data class Mark(
    val id: String,
    val book: String,
    val chapter: Int,
    val block: Int,
    val start: Int,
    val end: Int,
    val quote: String,
    val color: Int = 0,
    val note: String = "",
    val updatedAt: Long,
    /** Kept so that the other devices learn about it. */
    val deleted: Boolean = false,
)

/** Where the reading of a book stopped; [progress] goes from 0 to 1. */
@Serializable
data class Place(
    val book: String,
    val chapter: Int,
    val block: Int,
    val progress: Float,
    val updatedAt: Long,
)

/**
 * Marks and places as ONE device knows them. Each device writes only its own file in the shared
 * folder and reads the rest, so two devices never write the same file.
 */
@Serializable
data class Notes(
    val marks: Map<String, Mark> = emptyMap(),
    val places: Map<String, Place> = emptyMap(),
) {
    /** The most recent copy of everything; the order of the devices does not matter. */
    fun merge(other: Notes) =
        Notes(
            newest(marks, other.marks) { it.updatedAt },
            newest(places, other.places) { it.updatedAt },
        )

    fun with(mark: Mark) = copy(marks = marks + (mark.id to mark))

    fun with(place: Place) = copy(places = places + (place.book to place))

    fun marksOf(book: String): List<Mark> =
        marks.values
            .filter { it.book == book && !it.deleted }
            .sortedWith(compareBy({ it.chapter }, { it.block }, { it.start }))

    fun encode(): String = Format.encodeToString(this)

    companion object {
        /** A newer version of the app may write fields this one does not know. */
        private val Format = Json { ignoreUnknownKeys = true }

        /** Null when the file is damaged or half copied: it is read again next time. */
        fun decode(text: String): Notes? =
            try {
                Format.decodeFromString<Notes>(text)
            } catch (_: IllegalArgumentException) {
                null
            }
    }
}

private fun <T : Any> newest(
    a: Map<String, T>,
    b: Map<String, T>,
    time: (T) -> Long,
): Map<String, T> {
    val all = a.toMutableMap()
    b.forEach { (key, theirs) ->
        val ours = all[key]
        val order = if (ours == null) 1 else compareValuesBy(theirs, ours, time, { it.toString() })
        if (order > 0) all[key] = theirs
    }
    return all
}
