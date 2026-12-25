package com.aynicode.margen

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aynicode.margen.core.BookInfo
import com.aynicode.margen.core.Sort
import com.aynicode.margen.core.arrange
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LibraryScreen(state: MargenState, model: MargenModel) {
    val chooser = rememberLauncherForActivityResult(OpenDocumentTree()) { it?.let(model::choose) }
    if (state.folder == null) return Welcome { chooser.launch(null) }

    var browsing by rememberSaveable { mutableStateOf(false) }
    if (browsing) return BrowserScreen(state, model) { browsing = false }
    var query by rememberSaveable { mutableStateOf("") }
    var panel by rememberSaveable { mutableStateOf<LibraryPanel?>(null) }
    if (panel != null)
        ModalBottomSheet(
            { panel = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            when (panel) {
                LibraryPanel.Menu ->
                    MenuSheet({ panel = it }) {
                        panel = null
                        chooser.launch(state.folder)
                    }
                LibraryPanel.Sync -> SyncSheet(state, model)
                LibraryPanel.Look -> Appearance(state.look, model::look)
                LibraryPanel.About -> About { panel = LibraryPanel.Licenses }
                LibraryPanel.Licenses -> Licenses()
                null -> Unit
            }
        }
    val shelf = remember(state.books) { state.books.associateBy { it.info.id } }
    val books =
        remember(shelf, state.notes, state.sort, query) {
            arrange(shelf.values.map { it.info }, state.notes, state.sort, query)
        }
    val open = { book: BookInfo -> shelf[book.id]?.let(model::open) ?: Unit }
    val current =
        books
            .filter { state.progress(it) > 0f }
            .maxByOrNull { state.notes.places.getValue(it.id).updatedAt }
            .takeIf { query.isBlank() }
    val insets = WindowInsets.safeDrawing.asPaddingValues()

    val noAuthor = stringResource(R.string.no_author)

    Box {
        LazyVerticalGrid(
            GridCells.Adaptive(108.dp),
            Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    20.dp,
                    insets.calculateTopPadding() + 12.dp,
                    20.dp,
                    insets.calculateBottomPadding() + 96.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            wide("header") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.library),
                                Modifier.semantics { heading() },
                                style = MaterialTheme.typography.headlineLarge,
                            )
                            Text(
                                pluralStringResource(R.plurals.books, shelf.size, shelf.size),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        RoundIconButton(Phosphor.List, stringResource(R.string.menu)) {
                            panel = LibraryPanel.Menu
                        }
                    }
                    OutlinedTextField(
                        query,
                        { query = it },
                        Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.search_hint)) },
                        leadingIcon = {
                            Icon(Phosphor.MagnifyingGlass, null, Modifier.size(20.dp))
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        colors =
                            OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor =
                                    MaterialTheme.colorScheme.surfaceContainerLow,
                                focusedContainerColor =
                                    MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            ),
                    )
                    ChoiceGroup(Sort.entries, state.sort, model::sort, { stringResource(it.label) })
                    if (state.scanning || state.opening)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            if (current != null)
                wide("current") {
                    Current(current, state.progress(current), model.cover(current.id)) {
                        open(current)
                    }
                }
            if (books.isEmpty() && !state.scanning)
                wide("empty") {
                    Text(
                        if (query.isBlank()) stringResource(R.string.no_books)
                        else stringResource(R.string.no_match),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            if (state.sort == Sort.Author)
                books
                    .groupBy { it.author.ifBlank { noAuthor } }
                    .forEach { (author, theirs) ->
                        wide("author $author") {
                            Text(
                                author,
                                Modifier.padding(top = 4.dp).semantics { heading() },
                                style = MaterialTheme.typography.titleLarge,
                            )
                        }
                        covers(theirs, state, model, open)
                    }
            else covers(books, state, model, open)
        }
        ExtendedFloatingActionButton(
            { browsing = true },
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(Space.md),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Icon(Phosphor.MagnifyingGlass, null, Modifier.size(20.dp))
            Text(stringResource(R.string.find_books), Modifier.padding(start = Space.sm))
        }
    }
}

private fun MargenState.progress(book: BookInfo) = notes.places[book.id]?.progress ?: 0f

private fun LazyGridScope.wide(key: String, content: @Composable LazyGridItemScope.() -> Unit) =
    item(key, { GridItemSpan(maxLineSpan) }) { content() }

private fun LazyGridScope.covers(
    books: List<BookInfo>,
    state: MargenState,
    model: MargenModel,
    open: (BookInfo) -> Unit,
) =
    items(books, { it.id }) { book ->
        Column(
            Modifier.animateItem().clip(RoundedCornerShape(10.dp)).clickable { open(book) },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Cover(book, model.cover(book.id), Modifier.fillMaxWidth())
            val progress = state.progress(book)
            if (progress > 0f) ProgressBar(progress)
            Text(
                book.title,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

/** The book being read, one tap away. */
@Composable
private fun Current(book: BookInfo, progress: Float, cover: File, onOpen: () -> Unit) =
    HeroSurface(onClick = onOpen) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(book, cover, Modifier.width(84.dp))
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(R.string.keep_reading),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    book.title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(book.author, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                ProgressBar(progress, color = MaterialTheme.colorScheme.onPrimaryFixed)
                Text(
                    stringResource(R.string.percent, (progress * 100).roundToInt()),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }

/** The picture of the book, or its title on cloth when it brings none. */
@Composable
private fun Cover(book: BookInfo, file: File, modifier: Modifier) {
    val picture by
        produceState<ImageBitmap?>(null, file) {
            value =
                withContext(Dispatchers.IO) {
                    BitmapFactory.decodeFile(file.path)?.asImageBitmap()
                }
        }
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier
            .aspectRatio(2f / 3f)
            .shadow(6.dp, shape)
            .background(Cloths[book.id.hashCode().mod(Cloths.size)]),
        contentAlignment = Alignment.Center,
    ) {
        val image = picture
        if (image != null)
            Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else
            Text(
                book.title,
                Modifier.padding(10.dp),
                color = Color(0xFFFBF3E2),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
            )
    }
}

private val Cloths =
    listOf(Color(0xFF7A2E2E), Color(0xFF2F4858), Color(0xFF3F5B3A), Color(0xFF5B4376))

@Composable
private fun Welcome(onChoose: () -> Unit) =
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Logo(112)
        Text(stringResource(R.string.welcome), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.welcome_text),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onChoose, Modifier.heightIn(min = 52.dp)) {
            Text(stringResource(R.string.choose_folder))
        }
    }

private val Sort.label
    get() =
        when (this) {
            Sort.Author -> R.string.by_author
            Sort.Title -> R.string.by_title
            Sort.Recent -> R.string.by_recent
        }
