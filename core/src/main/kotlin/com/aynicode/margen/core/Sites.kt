package com.aynicode.margen.core

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import java.net.URL

/** The only places the browser may open: free books, offered by whoever publishes the page. */
enum class Site(val label: String, val home: String, private val domain: String) {
    Elejandria("Elejandría", "https://www.elejandria.com/", "elejandria.com"),
    Gutenberg("Gutenberg", "https://www.gutenberg.org/", "gutenberg.org"),
    Standard("Standard", "https://standardebooks.org/ebooks", "standardebooks.org");

    private fun owns(host: String) = host == domain || host.endsWith(".$domain")

    companion object {
        /** The site [url] belongs to, or null when it must not be opened. */
        fun of(url: String): Site? {
            val address =
                try {
                    URI(url)
                } catch (_: URISyntaxException) {
                    return null
                }
            val host = address.host?.lowercase() ?: return null
            if (!address.scheme.equals("https", true) || address.port !in setOf(-1, 443))
                return null
            return entries.firstOrNull { it.owns(host) }
        }
    }
}

class NotABook : IOException("Not an EPUB")

/**
 * Saves in [target] the book at [url] and describes it. Every redirect is checked, so a page of an
 * allowed site cannot send the download elsewhere.
 */
fun download(url: String, target: File, headers: (url: String) -> Map<String, String>): BookInfo {
    var address = url
    repeat(MAX_HOPS) {
        val site = Site.of(address) ?: throw IOException("Outside the allowed sites")
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            headers(address).forEach(connection::setRequestProperty)
            val status = connection.responseCode
            if (status in 300..399) {
                val next = connection.getHeaderField("Location") ?: throw IOException("Lost")
                address = URL(URL(address), next).toString()
                if (Site.of(address) != site) throw IOException("The download leaves the site")
                return@repeat
            }
            if (status != HttpURLConnection.HTTP_OK) throw IOException("Status $status")
            connection.inputStream.use { copy(it, target) }
            return describe(target)
        } finally {
            connection.disconnect()
        }
    }
    throw IOException("Too many redirects")
}

private const val MAX_HOPS = 6

private fun copy(source: InputStream, target: File) =
    target.outputStream().use { output ->
        val piece = ByteArray(32 * 1024)
        var total = 0L
        while (true) {
            val count = source.read(piece)
            if (count < 0) break
            total += count
            if (total > MAX_BOOK) throw IOException("Too large")
            output.write(piece, 0, count)
        }
    }

private fun describe(file: File): BookInfo =
    try {
        Epub(file).use { it.info }
    } catch (_: IOException) {
        throw NotABook()
    }

/** "El jugador - Fiódor Dostoyevski.epub", whatever the site called it. */
fun BookInfo.fileName(): String =
    safeName(listOf(title, author).filter(String::isNotBlank).joinToString(" - ").replace('/', '-'))
