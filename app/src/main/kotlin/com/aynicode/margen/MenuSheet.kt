package com.aynicode.margen

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** What the header of the library opens, one at a time. */
enum class LibraryPanel {
    Menu,
    Sync,
    Look,
    About,
    Licenses,
}

/** Everything that is not a book, behind a single button. */
@Composable
fun MenuSheet(onPanel: (LibraryPanel) -> Unit, onFolder: () -> Unit) =
    Column(
        Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.md)
            .padding(bottom = Space.lg),
    ) {
        MenuRow(
            Phosphor.ArrowsClockwise,
            stringResource(R.string.sync),
            stringResource(R.string.sync_detail),
        ) {
            onPanel(LibraryPanel.Sync)
        }
        MenuRow(
            Phosphor.Palette,
            stringResource(R.string.look_title),
            stringResource(R.string.look_detail),
        ) {
            onPanel(LibraryPanel.Look)
        }
        MenuRow(
            Phosphor.Folder,
            stringResource(R.string.folder),
            stringResource(R.string.folder_detail),
            onFolder,
        )
        MenuRow(
            Phosphor.Info,
            stringResource(R.string.about),
            stringResource(R.string.version_detail, BuildConfig.VERSION_NAME),
        ) {
            onPanel(LibraryPanel.About)
        }
    }

@Composable
private fun MenuRow(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 68.dp)
            .padding(horizontal = Space.sm, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).background(colors.primaryContainer, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(20.dp), tint = colors.primary)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
        Icon(Phosphor.CaretRight, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
    }
}

@Composable
fun About(onLicenses: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Space.lg)
            .padding(bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(Space.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Logo(88)
        Text(
            "Margen",
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
        )
        Text(
            stringResource(R.string.beta),
            Modifier.background(colors.primaryContainer, MaterialTheme.shapes.extraExtraLarge)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            color = colors.primary,
        )
        Text(
            stringResource(R.string.about_text),
            textAlign = TextAlign.Center,
            color = colors.onSurfaceVariant,
        )
        Column(
            Modifier.fillMaxWidth()
                .background(colors.surfaceContainerHighest, MaterialTheme.shapes.large)
                .padding(horizontal = Space.md, vertical = Space.sm),
        ) {
            Fact(
                stringResource(R.string.version),
                "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            )
            Fact(stringResource(R.string.developer), "AttemptZ")
            Fact(stringResource(R.string.country), "Bolivia")
        }
        Text(
            stringResource(R.string.about_privacy),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = colors.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.about_credits),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = colors.onSurfaceVariant,
        )
        TextButton(onLicenses) { Text(stringResource(R.string.licenses)) }
    }
}

/** The licenses ask for their full text to travel with the app. */
@Composable
fun Licenses() {
    val resources = LocalResources.current
    val paragraphs = remember {
        resources
            .openRawResource(R.raw.licenses)
            .bufferedReader()
            .use { it.readText() }
            .split("\n\n")
    }
    LazyColumn(
        contentPadding = PaddingValues(start = Space.lg, end = Space.lg, bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(paragraphs) { Text(it.trimIndent(), style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun Fact(label: String, value: String) =
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }

@Composable
fun Logo(size: Int) =
    Image(
        painterResource(R.drawable.ic_foreground),
        null,
        Modifier.size(size.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.primaryFixed),
    )
