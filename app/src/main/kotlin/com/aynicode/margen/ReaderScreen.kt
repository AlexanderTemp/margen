package com.aynicode.margen

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.aynicode.margen.core.ImageBlock
import com.aynicode.margen.core.Mark
import com.aynicode.margen.core.Place
import com.aynicode.margen.core.Style
import com.aynicode.margen.core.TextBlock
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Selected(val line: Int, val range: TextRange)

private enum class Panel {
    Contents,
    Notes,
    Look,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaderScreen(book: OpenBook, state: MargenState, model: MargenModel) {
    val marks = remember(state.notes) { state.notes.marksOf(book.info.id) }
    var hidden by rememberSaveable { mutableStateOf(false) }
    val byLine =
        remember(marks, hidden) {
            if (hidden) emptyMap() else marks.groupBy { it.chapter to it.block }
        }
    val start = remember {
        state.notes.places[book.info.id]?.let { book.lineOf(it.chapter, it.block) } ?: 0
    }
    val list = rememberLazyListState(start)
    val scope = rememberCoroutineScope()
    var bars by remember { mutableStateOf(true) }
    var panel by remember { mutableStateOf<Panel?>(null) }
    var selected by remember { mutableStateOf<Selected?>(null) }
    var touched by remember { mutableStateOf<String?>(null) }
    var writing by remember { mutableStateOf<Mark?>(null) }
    val current = marks.firstOrNull { it.id == touched }
    val progress by remember {
        derivedStateOf {
            if (!list.canScrollForward) 1f
            else list.firstVisibleItemIndex.toFloat() / book.lines.size.coerceAtLeast(1)
        }
    }
    val jump = { line: Int ->
        panel = null
        scope.launch { list.scrollToItem(line) }
        Unit
    }

    LaunchedEffect(book) {
        snapshotFlow { list.firstVisibleItemIndex to list.canScrollForward }
            .drop(1)
            .collectLatest { (index, _) ->
                delay(800)
                val line = book.lines.getOrNull(index) ?: return@collectLatest
                model.save(Place(book.info.id, line.chapter, line.index, progress, 0))
            }
    }
    // The field keeps the focus, and with it the system's menu, after its selection is gone.
    val focus = LocalFocusManager.current
    LaunchedEffect(selected == null) { if (selected == null) focus.clearFocus() }
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) bars = false }
    Zen(!bars)
    LaunchedEffect(bars) { if (!bars) model.explainZen() }
    BackHandler {
        when {
            selected != null -> selected = null
            touched != null -> touched = null
            else -> model.close()
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        // The space of the top bar stays when it hides: the text must not jump.
        val insets =
            WindowInsets.statusBarsIgnoringVisibility
                .union(WindowInsets.safeDrawing)
                .asPaddingValues()
        LazyColumn(
            Modifier.fillMaxSize(),
            list,
            PaddingValues(
                top = insets.calculateTopPadding() + 72.dp,
                bottom = insets.calculateBottomPadding() + 96.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            itemsIndexed(book.lines) { index, line ->
                val first = line.index == 0 && line.chapter > 0
                Box(
                    Modifier.widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(top = if (first) 56.dp else 0.dp, bottom = 14.dp),
                ) {
                    when (val block = line.block) {
                        is ImageBlock -> Picture(book, block)
                        is TextBlock ->
                            Paragraph(
                                block,
                                byLine[line.chapter to line.index].orEmpty(),
                                state.look.textSize,
                                selected?.takeIf { it.line == index }?.range ?: TextRange.Zero,
                                onSelect = {
                                    touched = null
                                    selected = Selected(index, it)
                                },
                                onTap = { mark ->
                                    val busy = selected != null || touched != null
                                    selected = null
                                    touched = mark?.id
                                    if (mark == null && !busy) bars = !bars
                                },
                            )
                    }
                }
            }
        }

        AnimatedVisibility(
            bars,
            Modifier.align(Alignment.TopCenter),
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
        ) {
            val chapter by remember {
                derivedStateOf {
                    book.contents.lastOrNull { it.second <= list.firstVisibleItemIndex }?.first
                }
            }
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(Space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundIconButton(
                        Phosphor.ArrowLeft,
                        stringResource(R.string.back_to_library),
                        onClick = model::close,
                    )
                    Column(Modifier.weight(1f).padding(horizontal = Space.xs)) {
                        Text(
                            book.info.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            chapter?.let { book.shown(it) }.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        val bottom = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
        AnimatedVisibility(
            bars && selected == null && current == null,
            bottom,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            Tools(
                stringResource(R.string.percent, (progress * 100).roundToInt()),
                hidden.takeIf { marks.isNotEmpty() },
                onHidden = { hidden = it },
                onPanel = { panel = it },
            )
        }
        AnimatedVisibility(
            selected != null || current != null,
            bottom,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            val draft = { color: Int ->
                selected?.let { book.mark(it, color) } ?: current?.copy(color = color)
            }
            val keep = { mark: Mark ->
                hidden = false
                model.save(mark)
                selected = null
                touched = mark.id
            }
            MarkBar(
                current,
                onColor = { color -> draft(color)?.let(keep) },
                onNote = {
                    draft(current?.color ?: 0)?.let {
                        keep(it)
                        writing = it
                    }
                },
                onDelete = {
                    current?.let { model.save(it.copy(deleted = true)) }
                    touched = null
                },
            )
        }
    }

    writing?.let { mark ->
        NoteDialog(mark, { writing = null }) {
            model.save(mark.copy(note = it))
            writing = null
        }
    }
    if (panel != null)
        ModalBottomSheet(
            { panel = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            when (panel) {
                Panel.Contents -> Contents(book, jump)
                Panel.Notes ->
                    NoteList(marks) {
                        hidden = false
                        jump(book.lineOf(it.chapter, it.block))
                    }
                Panel.Look -> Appearance(state.look, model::look)
                null -> Unit
            }
        }
}

/** Hides the clock, the battery and the notices of the phone; leaving the book brings them back. */
@Composable
private fun Zen(active: Boolean) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    val phone = remember(window, view) { WindowCompat.getInsetsController(window, view) }
    val bar = WindowInsetsCompat.Type.statusBars()
    LaunchedEffect(active) {
        phone.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (active) phone.hide(bar) else phone.show(bar)
    }
    DisposableEffect(phone) { onDispose { phone.show(bar) } }
}

/** The tools of the reader within reach of the thumb; [hidden] is null when nothing is marked. */
@Composable
private fun Tools(
    progress: String,
    hidden: Boolean?,
    onHidden: (Boolean) -> Unit,
    onPanel: (Panel) -> Unit,
) =
    Surface(
        Modifier.padding(Space.md),
        MaterialTheme.shapes.extraExtraLarge,
        MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
    ) {
        Row(
            Modifier.padding(horizontal = Space.sm, vertical = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                progress,
                Modifier.padding(horizontal = 12.dp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            IconButton({ onPanel(Panel.Contents) }) {
                Icon(Phosphor.ListBullets, stringResource(R.string.contents))
            }
            IconButton({ onPanel(Panel.Notes) }) {
                Icon(Phosphor.PencilSimple, stringResource(R.string.notes))
            }
            IconButton({ onPanel(Panel.Look) }) {
                Icon(Phosphor.TextAa, stringResource(R.string.look))
            }
            if (hidden != null)
                IconButton({ onHidden(!hidden) }) {
                    Icon(
                        if (hidden) Phosphor.EyeSlash else Phosphor.Eye,
                        stringResource(if (hidden) R.string.show_marks else R.string.hide_marks),
                    )
                }
        }
    }

private fun OpenBook.mark(selected: Selected, color: Int): Mark? {
    val line = lines.getOrNull(selected.line) ?: return null
    val text = (line.block as? TextBlock)?.text ?: return null
    val (start, end) = selected.range.min to selected.range.max.coerceAtMost(text.length)
    val id = UUID.randomUUID().toString()
    val quote = text.substring(start, end)
    return Mark(id, info.id, line.chapter, line.index, start, end, quote, color, updatedAt = 0)
}

/**
 * One paragraph. A read-only field, because it gives the system's own selection handles and tells
 * which letters are selected. shortcut: a highlight stays inside one paragraph; joining several
 * needs a selection of our own.
 */
@Composable
private fun Paragraph(
    block: TextBlock,
    marks: List<Mark>,
    size: Int,
    selection: TextRange,
    onSelect: (TextRange) -> Unit,
    onTap: (Mark?) -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val styled = remember(block, marks) { styled(block, marks) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val tap by rememberUpdatedState(onTap)
    val shown by rememberUpdatedState(marks)
    val heading = block.level > 0
    val scale = if (heading) (1.7f - 0.15f * block.level).coerceAtLeast(1.05f) else 1f
    BasicTextField(
        TextFieldValue(block.text, selection),
        { if (!it.selection.collapsed) onSelect(it.selection) },
        Modifier.fillMaxWidth().padding(start = if (block.quote) 20.dp else 0.dp).pointerInput(
            Unit,
        ) {
            awaitEachGesture {
                val down = awaitFirstDown(false, PointerEventPass.Initial)
                val up =
                    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        waitForUpOrCancellation(PointerEventPass.Initial)
                    } ?: return@awaitEachGesture
                val moved = (up.position - down.position).getDistance()
                if (moved > viewConfiguration.touchSlop) return@awaitEachGesture
                // Kept from the field: with the focus it would scroll the page on every tap.
                up.consume()
                val at = layout?.getOffsetForPosition(up.position)
                tap(shown.lastOrNull { at != null && at >= it.start && at < it.end })
            }
        },
        readOnly = true,
        textStyle =
            TextStyle(
                color = ink,
                fontFamily = FontFamily.Serif,
                fontSize = (size * scale).sp,
                lineHeight = (size * scale * if (heading) 1.25f else 1.55f).sp,
                fontWeight = if (heading) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = if (heading) TextAlign.Center else TextAlign.Start,
                hyphens = if (heading) Hyphens.None else Hyphens.Auto,
                lineBreak = if (heading) LineBreak.Heading else LineBreak.Paragraph,
            ),
        visualTransformation = { TransformedText(styled, OffsetMapping.Identity) },
        onTextLayout = { layout = it },
        cursorBrush = SolidColor(Color.Transparent),
    )
}

private fun styled(block: TextBlock, marks: List<Mark>): AnnotatedString = buildAnnotatedString {
    append(block.text)
    block.styles.forEach {
        val style =
            when (it.kind) {
                Style.Kind.Bold -> SpanStyle(fontWeight = FontWeight.Bold)
                Style.Kind.Italic -> SpanStyle(fontStyle = FontStyle.Italic)
                Style.Kind.Raised ->
                    SpanStyle(fontSize = 12.sp, baselineShift = BaselineShift.Superscript)
            }
        addStyle(style, it.start, it.end)
    }
    // The other device may hold a different edition: never past the end of this text.
    marks.forEach {
        val end = it.end.coerceAtMost(block.text.length)
        if (it.start in 0..<end)
            addStyle(
                SpanStyle(
                    background = highlighter(it.color).copy(alpha = 0.38f),
                    textDecoration = if (it.note.isBlank()) null else TextDecoration.Underline,
                ),
                it.start,
                end,
            )
    }
}

private fun highlighter(color: Int) = Highlighters[color.mod(Highlighters.size)].second

@Composable
private fun Picture(book: OpenBook, block: ImageBlock) {
    val picture by
        produceState<ImageBitmap?>(null, block) {
            value = withContext(Dispatchers.IO) { book.picture(block.path)?.asImageBitmap() }
        }
    picture?.let { Image(it, block.description.ifBlank { null }, Modifier.fillMaxWidth()) }
}

/** Four colors, a note and, on an existing highlight, the bin. */
@Composable
private fun MarkBar(
    mark: Mark?,
    onColor: (Int) -> Unit,
    onNote: () -> Unit,
    onDelete: () -> Unit,
) =
    Surface(
        Modifier.padding(16.dp),
        MaterialTheme.shapes.large,
        MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.widthIn(max = 420.dp).padding(8.dp)) {
            if (!mark?.note.isNullOrBlank())
                Text(
                    mark.note,
                    Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Highlighters.forEachIndexed { index, (name, color) ->
                    val chosen = mark?.color == index
                    val action =
                        stringResource(R.string.highlight, stringResource(name).lowercase())
                    Box(
                        Modifier.size(48.dp)
                            .clip(CircleShape)
                            .clickable { onColor(index) }
                            .semantics { contentDescription = action }
                            .padding(9.dp)
                            .background(color, CircleShape)
                            .border(
                                if (chosen) 3.dp else 0.dp,
                                if (chosen) MaterialTheme.colorScheme.onSurface
                                else Color.Transparent,
                                CircleShape,
                            ),
                    )
                }
                IconButton(onNote) {
                    Icon(Phosphor.PencilSimple, stringResource(R.string.write_note))
                }
                if (mark != null)
                    IconButton(onDelete) {
                        Icon(Phosphor.Trash, stringResource(R.string.delete_mark))
                    }
            }
        }
    }

@Composable
private fun NoteDialog(mark: Mark, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(mark.note) }
    AlertDialog(
        onDismiss,
        title = { Text(stringResource(R.string.note)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "“${mark.quote}”",
                    fontStyle = FontStyle.Italic,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 3)
            }
        },
        confirmButton = {
            TextButton({ onSave(text.trim()) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Some tools label the index in English whatever the language of the book. */
@Composable
private fun OpenBook.shown(title: String) =
    if (title.equals("Table of Contents", true) && !info.language.startsWith("en", true))
        stringResource(R.string.contents)
    else title

@Composable
private fun Contents(book: OpenBook, onLine: (Int) -> Unit) =
    LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
        items(book.contents) { (title, line) ->
            Text(
                book.shown(title),
                Modifier.fillMaxWidth()
                    .clickable { onLine(line) }
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

@Composable
private fun NoteList(marks: List<Mark>, onMark: (Mark) -> Unit) {
    if (marks.isEmpty())
        Text(
            stringResource(R.string.no_notes),
            Modifier.padding(24.dp).padding(bottom = 32.dp),
        )
    LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
        itemsIndexed(marks) { _, mark ->
            Row(
                Modifier.fillMaxWidth()
                    .clickable { onMark(mark) }
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    Modifier.padding(top = 4.dp)
                        .size(14.dp)
                        .background(highlighter(mark.color), CircleShape),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        mark.quote,
                        fontFamily = FontFamily.Serif,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (mark.note.isNotBlank())
                        Text(mark.note, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
