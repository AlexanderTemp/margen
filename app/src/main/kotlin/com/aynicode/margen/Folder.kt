package com.aynicode.margen

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.aynicode.margen.core.Notes
import java.io.File
import java.io.IOException
import java.io.InputStream

private const val NOTES_FOLDER = "margen"
private const val JSON = "application/json"

/**
 * The shared folder: EPUBs anywhere inside it and `margen/<device>.json` with the notes of each
 * device. Whatever syncs the folder (Syncthing, for example) syncs everything.
 */
class Folder(private val resolver: ContentResolver, private val tree: Uri) {
    data class Item(
        val id: String,
        val name: String,
        val isFolder: Boolean,
        val size: Long,
        val modified: Long,
    )

    private val root = DocumentsContract.getTreeDocumentId(tree)

    fun books(): List<Item> {
        val found = mutableListOf<Item>()
        val pending = ArrayDeque(listOf(root))
        while (pending.isNotEmpty()) {
            children(pending.removeFirst()).forEach {
                when {
                    it.name.startsWith(".") -> Unit
                    it.isFolder -> pending += it.id
                    it.name.endsWith(".epub", ignoreCase = true) -> found += it
                }
            }
        }
        return found
    }

    fun open(id: String): InputStream =
        resolver.openInputStream(uri(id)) ?: throw IOException("Cannot open the book")

    /** Notes of every other device, already merged. A half copied file is skipped until later. */
    fun readOthers(device: String): Notes {
        val folder = children(root).firstOrNull { it.isFolder && it.name == NOTES_FOLDER }
        val files = folder?.let { children(it.id) }.orEmpty()
        return files
            .filter { it.name.endsWith(".json") && it.name != "$device.json" }
            .mapNotNull { file -> Notes.decode(open(file.id).use { it.reader().readText() }) }
            .fold(Notes(), Notes::merge)
    }

    /** A book cut short is removed: it would look damaged on every device. */
    fun add(name: String, file: File) {
        val document = create(root, "application/epub+zip", name)
        try {
            val stream = resolver.openOutputStream(uri(document), "wt")
            (stream ?: throw IOException("Cannot write")).use { file.inputStream().copyTo(it) }
        } catch (e: IOException) {
            DocumentsContract.deleteDocument(resolver, uri(document))
            throw e
        }
    }

    fun write(device: String, notes: Notes) {
        val folder =
            children(root).firstOrNull { it.isFolder && it.name == NOTES_FOLDER }?.id
                ?: create(root, Document.MIME_TYPE_DIR, NOTES_FOLDER)
        val name = "$device.json"
        val file =
            children(folder).firstOrNull { it.name == name }?.id ?: create(folder, JSON, name)
        val stream = resolver.openOutputStream(uri(file), "wt") ?: throw IOException("Cannot write")
        stream.use { it.write(notes.encode().toByteArray()) }
    }

    private fun create(parent: String, type: String, name: String): String =
        DocumentsContract.createDocument(resolver, uri(parent), type, name)
            ?.let(DocumentsContract::getDocumentId) ?: throw IOException("Cannot create $name")

    private fun uri(id: String) = DocumentsContract.buildDocumentUriUsingTree(tree, id)

    private fun children(id: String): List<Item> {
        val columns =
            arrayOf(
                Document.COLUMN_DOCUMENT_ID,
                Document.COLUMN_DISPLAY_NAME,
                Document.COLUMN_MIME_TYPE,
                Document.COLUMN_SIZE,
                Document.COLUMN_LAST_MODIFIED,
            )
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
        val cursor =
            resolver.query(uri, columns, null, null, null) ?: throw IOException("No folder")
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val folder = it.getString(2) == Document.MIME_TYPE_DIR
                    add(
                        Item(
                            it.getString(0),
                            it.getString(1),
                            folder,
                            it.getLong(3),
                            it.getLong(4),
                        ),
                    )
                }
            }
        }
    }
}
