package com.aynicode.margen.core

import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/** What the reader draws, one under another. Highlights point at them by position. */
sealed interface Block

data class TextBlock(
    val text: String,
    val styles: List<Style> = emptyList(),
    /** 1 to 6 for a heading, 0 for the rest. */
    val level: Int = 0,
    val quote: Boolean = false,
) : Block

data class ImageBlock(val path: String, val description: String) : Block

data class Style(val start: Int, val end: Int, val kind: Kind) {
    enum class Kind {
        Bold,
        Italic,
        Raised,
    }
}

private val Inline =
    setOf("a", "abbr", "b", "bdi", "bdo", "big", "cite", "code", "del", "dfn", "em", "font", "i") +
        setOf("ins", "kbd", "label", "mark", "q", "s", "samp", "small", "span", "strong", "sub") +
        setOf("sup", "time", "tt", "u", "var", "ruby", "rb")
private val Skipped =
    setOf("script", "style", "head", "title", "template", "rt", "rp", "audio", "video")

/** The blocks, and the position of the block where each #anchor of the page falls. */
internal fun blocksOf(
    body: Element,
    path: (String) -> String,
): Pair<List<Block>, Map<String, Int>> {
    val reader = BlockReader(path).apply { visit(body, 0, false) }
    return reader.finish() to reader.anchors
}

private class BlockReader(private val path: (String) -> String) {
    val anchors = HashMap<String, Int>()
    private val blocks = mutableListOf<Block>()
    private val text = StringBuilder()
    private val styles = mutableListOf<Style>()
    private var level = 0
    private var quote = false

    fun finish(): List<Block> {
        flush()
        return blocks
    }

    fun visit(node: Node, level: Int, quote: Boolean) {
        if (node is TextNode) return append(node.wholeText, level, quote)
        if (node !is Element) return
        anchor(node)
        val name = node.tagName().lowercase()
        when {
            name in Skipped -> Unit
            name == "br" -> if (text.isNotEmpty()) breakLine()
            name == "img" || name == "image" -> image(node)
            name in Inline -> inline(node, name, level, quote)
            else -> {
                flush()
                anchor(node)
                val heading =
                    if (name.length == 2 && name[0] == 'h') name[1].digitToIntOrNull() else null
                if (name == "li") append("• ", level, quote)
                node.childNodes().forEach {
                    visit(it, heading ?: level, quote || name == "blockquote")
                }
                flush()
            }
        }
    }

    private fun anchor(node: Element) {
        val id = node.id().ifEmpty { if (node.normalName() == "a") node.attr("name") else "" }
        if (id.isNotEmpty()) anchors[id] = blocks.size
    }

    private fun inline(node: Element, name: String, level: Int, quote: Boolean) {
        val start = text.length
        val before = blocks.size
        node.childNodes().forEach { visit(it, level, quote) }
        val kind =
            when (name) {
                "b",
                "strong" -> Style.Kind.Bold
                "i",
                "em",
                "cite" -> Style.Kind.Italic
                "sup" -> Style.Kind.Raised
                else -> return
            }
        if (blocks.size == before && text.length > start) styles += Style(start, text.length, kind)
    }

    private fun image(node: Element) {
        val source =
            node.attr("src").ifEmpty { node.attr("xlink:href") }.ifEmpty { node.attr("href") }
        if (source.isEmpty() || source.startsWith("data:") || "://" in source) return
        flush()
        blocks += ImageBlock(path(source), node.attr("alt"))
    }

    private fun breakLine() {
        while (text.lastOrNull() == ' ') text.setLength(text.length - 1)
        text.append('\n')
    }

    /** Runs of white space count as one, as in a browser. */
    private fun append(raw: String, level: Int, quote: Boolean) {
        for (char in raw) {
            val blank = char == ' ' || char == '\n' || char == '\t' || char == '\r'
            if (!blank) text.append(char)
            else if (text.isNotEmpty() && text.last() != ' ' && text.last() != '\n')
                text.append(' ')
        }
        if (text.isNotEmpty()) {
            this.level = level
            this.quote = quote
        }
    }

    private fun flush() {
        val clean = text.trimEnd().toString()
        if (clean.isNotBlank() && clean != "•") {
            val kept = styles.map { it.copy(end = minOf(it.end, clean.length)) }
            blocks += TextBlock(clean, kept.filter { it.start < it.end }, level, quote)
        }
        text.setLength(0)
        styles.clear()
    }
}
