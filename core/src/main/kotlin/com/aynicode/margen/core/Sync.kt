package com.aynicode.margen.core

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.Inet6Address
import java.net.InetAddress
import java.net.Socket
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable data class Offer(val id: String, val name: String)

/** What a device puts in common: its notes and its books. */
interface Shelf {
    val device: String
    /** An empty folder for books on their way in. */
    val inbox: File

    fun notes(): Notes

    fun books(): List<Offer>

    fun open(book: Offer): InputStream

    fun merge(notes: Notes)

    /** [file] is a whole, readable book; it is deleted afterwards. */
    fun keep(name: String, file: File)
}

data class Exchanged(val device: String, val sent: Int, val received: Int)

@Serializable private data class Hello(val device: String, val notes: Notes, val books: List<Offer>)

private const val MAX_HELLO = 32 * 1024 * 1024
internal const val MAX_BOOK = 512L * 1024 * 1024
private val Format = Json { ignoreUnknownKeys = true }

/** Only the local network may connect: a phone can also have a public address. */
fun isLocal(address: InetAddress): Boolean =
    address.isSiteLocalAddress ||
        address.isLinkLocalAddress ||
        address.isLoopbackAddress ||
        address is Inet6Address && address.address[0].toInt() and 0xFE == 0xFC

/**
 * Leaves both ends with the same notes and the same books. One end connected and is the [client];
 * the order of the turns depends on it, so that they never wait for each other.
 */
fun exchange(
    socket: Socket,
    key: ByteArray,
    client: Boolean,
    shelf: Shelf,
    onBook: (name: String) -> Unit = {},
): Exchanged {
    socket.soTimeout = 10_000
    val channel = SecureChannel(socket, key, client)
    val books = shelf.books().distinctBy { it.id }
    val mine = Hello(shelf.device, shelf.notes(), books)
    if (client) channel.output.send(mine)
    val theirs = channel.input.receiveHello()
    if (!client) channel.output.send(mine)
    socket.soTimeout = 60_000
    shelf.merge(theirs.notes)

    val wanted = theirs.books.distinctBy { it.id }.filter { it.id !in books.map(Offer::id) }
    val offered = books.filter { it.id !in theirs.books.map(Offer::id) }
    var received = 0
    var sent = 0
    val take = { received = wanted.count { channel.input.receiveBook(it, shelf, onBook) } }
    val give = { sent = offered.count { channel.output.sendBook(it, shelf, onBook) } }
    if (client) {
        give()
        channel.output.flush()
        take()
        channel.output.writeByte(DONE)
        channel.output.flush()
    } else {
        take()
        give()
        channel.output.flush()
        channel.input.readByte()
    }
    return Exchanged(theirs.device.take(60), sent, received)
}

private const val DONE = 1
private const val UNREADABLE = -1

private fun DataOutputStream.send(hello: Hello) {
    val bytes = Format.encodeToString(hello).toByteArray()
    writeInt(bytes.size)
    write(bytes)
    flush()
}

private fun DataInputStream.receiveHello(): Hello {
    val size = readInt()
    if (size !in 1..MAX_HELLO) throw IOException("Bad greeting")
    return try {
        Format.decodeFromString<Hello>(String(ByteArray(size).also(::readFully)))
    } catch (e: IllegalArgumentException) {
        throw IOException("Bad greeting", e)
    }
}

/** Pieces with their size, ending in an empty one. A book that cannot be read is skipped. */
private fun DataOutputStream.sendBook(
    book: Offer,
    shelf: Shelf,
    onBook: (String) -> Unit,
): Boolean {
    onBook(book.name)
    val piece = ByteArray(32 * 1024)
    try {
        shelf.open(book).use { source ->
            while (true) {
                val count = source.read(piece)
                if (count < 0) break
                if (count > 0) sendPiece(piece, count)
            }
        }
    } catch (e: Unsent) {
        throw e
    } catch (_: IOException) {
        writeInt(UNREADABLE)
        return false
    }
    writeInt(0)
    return true
}

/** Tells a broken connection from a book that cannot be read. */
private class Unsent(cause: IOException) : IOException(cause)

private fun DataOutputStream.sendPiece(piece: ByteArray, count: Int) =
    try {
        writeInt(count)
        write(piece, 0, count)
    } catch (e: IOException) {
        throw Unsent(e)
    }

private fun DataInputStream.receiveBook(
    book: Offer,
    shelf: Shelf,
    onBook: (String) -> Unit,
): Boolean {
    onBook(book.name)
    val file = File.createTempFile("book", ".epub", shelf.inbox)
    try {
        var total = 0L
        var size = readInt()
        file.outputStream().use { target ->
            val piece = ByteArray(32 * 1024)
            while (size > 0) {
                total += size
                if (size > piece.size || total > MAX_BOOK) throw IOException("Too large")
                readFully(piece, 0, size)
                target.write(piece, 0, size)
                size = readInt()
            }
        }
        if (size == UNREADABLE || !isBook(file, book.id)) return false
        shelf.keep(safeName(book.name), file)
        return true
    } finally {
        file.delete()
    }
}

private fun isBook(file: File, id: String): Boolean =
    try {
        Epub(file).use { it.info.id == id }
    } catch (_: IOException) {
        false
    }

/** A name from another device never leaves the folder nor hides in it. */
internal fun safeName(name: String): String {
    val last = name.substringAfterLast('/').substringAfterLast('\\')
    val clean = last.filterNot { it.isISOControl() || it in "<>:\"|?*" }.trimStart('.', ' ')
    val stem = clean.dropLast(if (clean.endsWith(".epub", true)) 5 else 0).trim().take(120)
    return stem.ifBlank { "Libro" } + ".epub"
}
