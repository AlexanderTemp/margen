package com.aynicode.margen.core

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.serialization.Serializable
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser

/** [id] comes from the book's own description: the same on every device, whatever the file name. */
@Serializable
data class BookInfo(
    val id: String,
    val title: String,
    val author: String = "",
    /** "Cervantes, Miguel de": how the library sorts the author. */
    val authorSort: String = "",
    val language: String = "",
)

/** One file of the book, which may hold several [sections]. Highlights count these files. */
data class Chapter(val blocks: List<Block>, val sections: List<Section>)

/** An entry of the table of contents, and the position in its file of the block where it starts. */
data class Section(val title: String, val block: Int)

private class Entry(val title: String, val path: String, val anchor: String)

/** An EPUB file. Its content is untrusted: sizes are capped and nothing is run or downloaded. */
class Epub(file: File) : Closeable {
    private val zip = ZipFile(file)
    private val root: String
    private val opf: Document
    private val manifest: List<Element>
    val info: BookInfo

    init {
        try {
            val container = xml(read("META-INF/container.xml"))
            root = container.named("rootfile").firstOrNull()?.attr("full-path").orEmpty()
            val bytes = read(root)
            opf = xml(bytes)
            manifest = opf.named("item")
            info = describe(bytes, file.nameWithoutExtension)
        } catch (e: Exception) {
            zip.close()
            throw if (e is IOException) e else IOException("Not a readable EPUB", e)
        }
    }

    private fun describe(bytes: ByteArray, fileName: String): BookInfo {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val creator = opf.named("creator").firstOrNull()
        val author = creator?.text().orEmpty()
        val refined =
            opf.named("meta").firstOrNull {
                it.attr("property") == "file-as" && it.attr("refines") == "#${creator?.id()}"
            }
        val sort = creator?.attr("opf:file-as").orEmpty().ifBlank { refined?.text().orEmpty() }
        return BookInfo(
            id = digest.take(16).joinToString("") { "%02x".format(it) },
            title = opf.named("title").firstOrNull()?.text().orEmpty().ifBlank { fileName },
            author = author,
            authorSort = sort.ifBlank { surnameFirst(author) },
            language = opf.named("language").firstOrNull()?.text().orEmpty(),
        )
    }

    fun cover(): ByteArray? {
        val named = opf.named("meta").firstOrNull { it.attr("name") == "cover" }?.attr("content")
        val images = manifest.filter { it.attr("media-type").startsWith("image/") }
        val item =
            images.firstOrNull { "cover-image" in it.attr("properties").split(' ') }
                ?: images.firstOrNull { it.id() == named }
                ?: images.firstOrNull { !named.isNullOrBlank() && it.attr("href").endsWith(named) }
                ?: images.firstOrNull { "cover" in it.attr("href").lowercase() }
        return item?.let { image(resolve(root, it.attr("href"))) }
    }

    /** The bytes of an image inside the book, or null when it is missing. */
    fun image(path: String): ByteArray? =
        try {
            read(path)
        } catch (_: IOException) {
            null
        }

    /** The whole book in reading order. A broken chapter stays empty, so the others keep place. */
    fun chapters(): List<Chapter> {
        val items = manifest.associateBy { it.id() }
        val entries = contents().groupBy { it.path }
        return opf.named("itemref").map { ref ->
            val path = items[ref.attr("idref")]?.let { resolve(root, it.attr("href")) }.orEmpty()
            val (blocks, anchors) =
                try {
                    // The HTML parser forgives what a strict XML one would refuse.
                    blocksOf(Jsoup.parse(read(path).inputStream(), "UTF-8", "").body()) {
                        resolve(path, it)
                    }
                } catch (_: IOException) {
                    return@map Chapter(emptyList(), emptyList())
                }
            val sections =
                entries[path]?.map { Section(it.title, anchors[it.anchor] ?: 0) }
                    ?: listOfNotNull(headingOf(blocks))
            Chapter(blocks, sections.filter { it.block < blocks.size }.sortedBy { it.block })
        }
    }

    private fun headingOf(blocks: List<Block>): Section? {
        val heading = blocks.firstOrNull { it is TextBlock && it.level > 0 } as? TextBlock
        return heading?.let { Section(it.text.replace('\n', ' '), 0) }
    }

    private fun contents(): List<Entry> {
        val item =
            manifest.firstOrNull { "nav" in it.attr("properties").split(' ') }
                ?: manifest.firstOrNull { it.attr("media-type") == "application/x-dtbncx+xml" }
                ?: return emptyList()
        val path = resolve(root, item.attr("href"))
        val document = image(path)?.let(::xml) ?: return emptyList()
        // The same file may also list the pages of the printed edition.
        val index =
            document.named("nav").firstOrNull { "toc" in it.attr("epub:type").split(' ') }
                ?: document
        val points =
            index.named("navPoint").map {
                val source = it.named("content").firstOrNull()?.attr("src").orEmpty()
                it.named("text").firstOrNull()?.text().orEmpty() to source
            }
        val links = index.named("a").map { it.text() to it.attr("href") }
        return (points + links)
            .filter { (title) -> title.isNotBlank() }
            .map { (title, href) ->
                Entry(title, resolve(path, href), decoded(href.substringAfter('#', "")))
            }
    }

    private fun read(path: String): ByteArray {
        // Some books write "Images/a.png" for a file kept in "images/a.png".
        val entry =
            zip.getEntry(path)
                ?: zip.entries().asSequence().firstOrNull { it.name.equals(path, true) }
                ?: throw IOException("Missing $path")
        val bytes = zip.getInputStream(entry).use { it.readNBytesCompat(MAX_ENTRY + 1) }
        if (bytes.size > MAX_ENTRY) throw IOException("$path is too large")
        return bytes
    }

    override fun close() = zip.close()

    private companion object {
        /** Stops a small file that unpacks into gigabytes. */
        const val MAX_ENTRY = 32 * 1024 * 1024
    }
}

/** InputStream.readNBytes needs Android 13. */
private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (out.size() < limit) {
        val count = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (count < 0) break
        out.write(buffer, 0, count)
    }
    return out.toByteArray()
}

private fun xml(bytes: ByteArray) =
    Jsoup.parse(bytes.inputStream(), "UTF-8", "", Parser.xmlParser())

/** Elements by name, whatever prefix the book gives them: "dc:title" and "title". */
private fun Element.named(name: String): List<Element> = allElements.filter {
    it.tagName().substringAfter(':').equals(name, ignoreCase = true)
}

/** Path inside the zip of [href], written relative to [from]; without its #anchor. */
internal fun resolve(from: String, href: String): String {
    val clean = href.substringBefore('#')
    if (clean.isEmpty()) return from
    val parts = ArrayDeque<String>()
    (from.substringBeforeLast('/', "") + "/" + decoded(clean)).split('/').forEach {
        when (it) {
            "",
            "." -> Unit
            ".." -> parts.removeLastOrNull()
            else -> parts.addLast(it)
        }
    }
    return parts.joinToString("/")
}

private fun decoded(text: String): String =
    try {
        URLDecoder.decode(text.replace("+", "%2B"), "UTF-8")
    } catch (_: IllegalArgumentException) {
        text
    }

private fun surnameFirst(author: String): String {
    val name = author.trim()
    if (',' in name || ' ' !in name) return name
    return "${name.substringAfterLast(' ')}, ${name.substringBeforeLast(' ')}"
}
