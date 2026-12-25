package com.aynicode.margen

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import androidx.annotation.StringRes
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aynicode.margen.core.Block
import com.aynicode.margen.core.BookInfo
import com.aynicode.margen.core.Chapter
import com.aynicode.margen.core.Epub
import com.aynicode.margen.core.Mark
import com.aynicode.margen.core.NotABook
import com.aynicode.margen.core.Notes
import com.aynicode.margen.core.Offer
import com.aynicode.margen.core.Place
import com.aynicode.margen.core.Shelf
import com.aynicode.margen.core.Sort
import com.aynicode.margen.core.download
import com.aynicode.margen.core.fileName
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A book found in the folder; [size] and [modified] tell whether it must be read again. */
@Serializable
data class Shelved(
    val document: String,
    val name: String,
    val size: Long,
    val modified: Long,
    val info: BookInfo,
)

data class Line(val chapter: Int, val index: Int, val block: Block)

class OpenBook(val info: BookInfo, private val epub: Epub, val chapters: List<Chapter>) {
    val lines = chapters.flatMapIndexed { chapter, it ->
        it.blocks.mapIndexed { index, block -> Line(chapter, index, block) }
    }

    /** The titles of the table of contents with the line where each one starts. */
    val contents = chapters.flatMapIndexed { chapter, it ->
        it.sections.map { section -> section.title to lineOf(chapter, section.block) }
    }

    fun lineOf(chapter: Int, index: Int): Int =
        lines
            .indexOfFirst { it.chapter > chapter || it.chapter == chapter && it.index >= index }
            .coerceAtLeast(0)

    fun picture(path: String): Bitmap? = epub.image(path)?.let { decode(it, 1200) }

    fun close() = epub.close()
}

data class MargenState(
    val folder: Uri? = null,
    val books: List<Shelved> = emptyList(),
    val notes: Notes = Notes(),
    val scanning: Boolean = false,
    val opening: Boolean = false,
    val open: OpenBook? = null,
    val message: String? = null,
    val sort: Sort = Sort.Author,
    val look: Look = Look(),
    val syncCode: String? = null,
    val syncing: SyncEvent? = null,
    val downloading: Boolean = false,
)

class MargenModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("margen", 0)
    private val device =
        prefs.getString("device", null)
            ?: UUID.randomUUID().toString().also { prefs.edit { putString("device", it) } }
    private val ownFile = File(app.filesDir, "notes.json")
    private val listFile = File(app.filesDir, "library.json")
    private val covers = File(app.filesDir, "covers").apply { mkdirs() }
    private val folderLock = Mutex()
    private var writing: Job? = null
    private var last: OpenBook? = null
    private var syncing: Job? = null

    /** Changed here or received by Wi-Fi; it is what this device writes in the folder. */
    @Volatile private var own = Notes()
    @Volatile private var others = Notes()

    private val _state =
        MutableStateFlow(
            MargenState(
                folder = prefs.getString("folder", null)?.toUri(),
                sort = Sort.entries.getOrElse(prefs.getInt("sort", 0)) { Sort.Author },
                look = savedLook(),
                syncCode = prefs.getString("syncCode", null),
            ),
        )
    val state = _state.asStateFlow()

    private val loading =
        viewModelScope.launch(Dispatchers.IO) {
            if (ownFile.exists()) own = Notes.decode(ownFile.readText()) ?: rescue()
            val books =
                try {
                    Json.decodeFromString<List<Shelved>>(listFile.readText())
                } catch (_: Exception) {
                    emptyList()
                }
            _state.update { it.copy(books = books, notes = own) }
        }

    /** The damaged copy is set aside, never overwritten. */
    private fun rescue(): Notes {
        ownFile.renameTo(File(ownFile.path + ".damaged"))
        return Notes()
    }

    fun choose(folder: Uri) {
        val access = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        getApplication<Application>().contentResolver.takePersistableUriPermission(folder, access)
        prefs.edit { putString("folder", folder.toString()) }
        _state.update { it.copy(folder = folder) }
        refresh()
    }

    /** Looks for new books and for what the other devices wrote. */
    fun refresh() {
        val folder = folder() ?: return
        if (_state.value.scanning) return
        _state.update { it.copy(scanning = true) }
        viewModelScope.launch(Dispatchers.IO) {
            loading.join()
            attempt(R.string.fail_folder) {
                folderLock.withLock {
                    others = others.merge(folder.readOthers(device))
                    show()
                    scan(folder)
                    if (own != Notes()) folder.write(device, own)
                }
            }
            _state.update { it.copy(scanning = false) }
        }
    }

    private fun scan(folder: Folder) {
        val known = _state.value.books.associateBy { it.document }
        var broken = 0
        val books =
            folder.books().mapNotNull { item ->
                known[item.id]?.takeIf { it.size == item.size && it.modified == item.modified }
                    ?: try {
                        Shelved(
                            item.id,
                            item.name,
                            item.size,
                            item.modified,
                            describe(folder, item.id),
                        )
                    } catch (_: java.io.IOException) {
                        broken++
                        null
                    }
            }
        listFile.writeText(Json.encodeToString(books))
        val unread = words().getQuantityString(R.plurals.unread, broken, broken)
        _state.update {
            it.copy(
                books = books,
                message = if (broken > 0) unread else it.message,
            )
        }
    }

    private fun describe(folder: Folder, document: String): BookInfo {
        val copy = File.createTempFile("scan", ".epub", getApplication<Application>().cacheDir)
        try {
            folder.open(document).use { input -> copy.outputStream().use(input::copyTo) }
            return Epub(copy).use { epub ->
                epub
                    .cover()
                    ?.let { decode(it, 480) }
                    ?.let { picture ->
                        cover(epub.info.id).outputStream().use {
                            picture.compress(Bitmap.CompressFormat.JPEG, 85, it)
                        }
                    }
                epub.info
            }
        } finally {
            copy.delete()
        }
    }

    fun cover(book: String) = File(covers, book)

    fun open(book: Shelved) {
        val folder = folder() ?: return
        if (_state.value.opening) return
        _state.update { it.copy(opening = true) }
        viewModelScope.launch(Dispatchers.IO) {
            attempt(R.string.fail_open) {
                val copy = File(getApplication<Application>().cacheDir, "open.epub")
                copy.delete()
                folder.open(book.document).use { input -> copy.outputStream().use(input::copyTo) }
                val epub = Epub(copy)
                last?.close()
                last = OpenBook(epub.info, epub, epub.chapters())
                _state.update { it.copy(open = last) }
            }
            _state.update { it.copy(opening = false) }
        }
    }

    fun close() {
        // The reader fades out with its pictures: the file closes with the next book or the app.
        _state.update { it.copy(open = null) }
        refresh()
    }

    fun save(mark: Mark) = change {
        // A clock behind another device's must not lose this change.
        val last = _state.value.notes.marks[mark.id]?.updatedAt ?: 0
        it.with(mark.copy(updatedAt = maxOf(System.currentTimeMillis(), last + 1)))
    }

    fun save(place: Place) = change {
        val last = _state.value.notes.places[place.book]?.updatedAt ?: 0
        it.with(place.copy(updatedAt = maxOf(System.currentTimeMillis(), last + 1)))
    }

    @Synchronized
    private fun change(edit: (Notes) -> Notes) {
        own = edit(own)
        show()
        writing?.cancel()
        writing =
            viewModelScope.launch(Dispatchers.IO) {
                attempt(R.string.fail_save) {
                    folderLock.withLock { keep() }
                    delay(2000)
                    folderLock.withLock { folder()?.write(device, own) }
                }
            }
    }

    /** Leaving the app: the other devices should not wait for the next change. */
    fun flush() {
        if (writing?.isActive != true) return
        viewModelScope.launch(Dispatchers.IO) {
            attempt(R.string.fail_copy) {
                folderLock.withLock { folder()?.write(device, own) }
            }
        }
    }

    override fun onCleared() {
        last?.close()
    }

    /** Written aside and renamed: closing the app halfway cannot damage the notes. */
    private suspend fun keep() =
        withContext(kotlinx.coroutines.NonCancellable) {
            val aside = File(ownFile.path + ".new")
            aside.writeText(own.encode())
            aside.renameTo(ownFile)
        }

    private fun show() = _state.update { it.copy(notes = own.merge(others)) }

    fun sort(value: Sort) {
        prefs.edit { putInt("sort", value.ordinal) }
        _state.update { it.copy(sort = value) }
    }

    fun look(value: Look) {
        prefs.edit { putString("look", Json.encodeToString(value)) }
        _state.update { it.copy(look = value) }
    }

    private fun savedLook(): Look =
        try {
            Json.decodeFromString(prefs.getString("look", null) ?: "{}")
        } catch (_: IllegalArgumentException) {
            Look()
        }

    fun pair(code: String) {
        prefs.edit { putString("syncCode", code) }
        _state.update { it.copy(syncCode = code) }
    }

    fun unpair() {
        stopSync()
        prefs.edit { remove("syncCode") }
        _state.update { it.copy(syncCode = null) }
    }

    fun startSync() {
        val folder = folder() ?: return
        val code = _state.value.syncCode ?: return
        val before = syncing
        _state.update { it.copy(syncing = null) }
        syncing =
            viewModelScope.launch(Dispatchers.IO) {
                before?.cancelAndJoin()
                loading.join()
                attempt(R.string.fail_wifi) {
                    // Waits for a scan in progress: the list of books must be complete.
                    folderLock.withLock {}
                    wifiSync(getApplication(), code, DeviceShelf(folder)) { event ->
                        _state.update { it.copy(syncing = event) }
                        if (event is SyncEvent.Done) refresh()
                    }
                }
            }
    }

    fun stopSync() {
        syncing?.cancel()
        _state.update { it.copy(syncing = null) }
    }

    /** What this device shares; it is called from the thread of the connection. */
    private inner class DeviceShelf(private val folder: Folder) : Shelf {
        override val device = "${Build.MANUFACTURER} ${Build.MODEL}"
        override val inbox: File = getApplication<Application>().cacheDir

        override fun notes() = _state.value.notes

        override fun books() = _state.value.books.map { Offer(it.info.id, it.name) }

        override fun open(book: Offer): InputStream {
            val shelved = _state.value.books.firstOrNull { it.info.id == book.id }
            return folder.open(shelved?.document ?: throw IOException("The book is gone"))
        }

        override fun merge(notes: Notes) = change { it.merge(notes) }

        override fun keep(name: String, file: File) = runBlocking {
            folderLock.withLock { folder.add(name, file) }
        }
    }

    /** Saves in the folder the book of an allowed site, with the cookies of the visit. */
    fun download(url: String, agent: String) {
        val folder = folder() ?: return
        if (_state.value.downloading) return say(R.string.wait_download)
        _state.update { it.copy(downloading = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val copy = File.createTempFile("web", ".epub", getApplication<Application>().cacheDir)
            try {
                attempt(R.string.fail_download) {
                    val info =
                        download(url, copy) { address ->
                            val cookies = CookieManager.getInstance().getCookie(address)
                            mapOf("User-Agent" to agent) +
                                listOfNotNull(cookies?.let { "Cookie" to it })
                        }
                    val known = _state.value.books.any { it.info.id == info.id }
                    if (!known) folderLock.withLock { folder.add(info.fileName(), copy) }
                    say(if (known) R.string.already else R.string.saved, info.title)
                }
            } catch (_: NotABook) {
                say(R.string.not_epub)
            } finally {
                copy.delete()
                _state.update { it.copy(downloading = false) }
            }
            refresh()
        }
    }

    /** Said once: afterwards the person already knows the way back. */
    fun explainZen() {
        if (prefs.getBoolean("zenExplained", false)) return
        prefs.edit { putBoolean("zenExplained", true) }
        say(R.string.zen)
    }

    fun say(@StringRes message: Int, vararg details: Any) = _state.update {
        it.copy(message = words().getString(message, *details))
    }

    private fun words() = getApplication<Application>().resources

    fun dismiss() = _state.update { it.copy(message = null) }

    private fun folder() =
        _state.value.folder?.let { Folder(getApplication<Application>().contentResolver, it) }

    /** The folder belongs to another app: it may vanish or refuse at any moment. */
    private suspend fun attempt(@StringRes failure: Int, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: NotABook) {
            throw e
        } catch (_: Exception) {
            say(failure)
        }
    }
}

/** Decodes at the smallest size that still covers [width]: a cover can be very large. */
private fun decode(bytes: ByteArray, width: Int): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    options.inSampleSize = Integer.highestOneBit((options.outWidth / width).coerceAtLeast(1))
    options.inJustDecodeBounds = false
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}
