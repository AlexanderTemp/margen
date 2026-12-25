package com.aynicode.margen

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** The sheet with every look; it opens from the library and from a book. */
@Composable
fun Appearance(look: Look, onChange: (Look) -> Unit) {
    val page = look.page(isSystemInDarkTheme())
    Column(
        Modifier.verticalScroll(rememberScrollState())
            .padding(horizontal = Space.lg)
            .padding(bottom = Space.xl),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.theme), style = MaterialTheme.typography.labelLarge)
        ChoiceGroup(
            Mode.entries,
            look.mode,
            { onChange(look.copy(mode = it)) },
            { stringResource(it.label) },
        )
        Text(stringResource(R.string.style), style = MaterialTheme.typography.labelLarge)
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            VisualSystem.entries.forEach { system ->
                // Each card renders inside its own theme, so it previews one that is not active.
                MargenTheme(page, system, look.accent) {
                    SystemPreview(system.label, look.system == system, Modifier.weight(1f)) {
                        onChange(look.copy(system = system))
                    }
                }
            }
        }
        Text(stringResource(R.string.color), style = MaterialTheme.typography.labelLarge)
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Accent.entries.forEach { accent ->
                AccentSwatch(accent, look.accent == accent) { onChange(look.copy(accent = accent)) }
            }
        }
        Text(
            stringResource(R.string.book_text, look.textSize),
            style = MaterialTheme.typography.labelLarge,
        )
        Slider(
            look.textSize.toFloat(),
            { onChange(look.copy(textSize = it.roundToInt())) },
            valueRange = 14f..32f,
            steps = 17,
        )
        if (Build.VERSION.SDK_INT >= 33) Languages()
    }
}

/** Android keeps the choice; before Android 13 the app follows the language of the phone. */
@RequiresApi(33)
@Composable
private fun Languages() {
    val manager = LocalContext.current.getSystemService(LocaleManager::class.java)
    val names = mapOf("" to stringResource(R.string.system), "es" to "Español", "en" to "English")
    Text(stringResource(R.string.language), style = MaterialTheme.typography.labelLarge)
    ChoiceGroup(
        names.keys.toList(),
        manager.applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language.orEmpty(),
        { manager.applicationLocales = LocaleList.forLanguageTags(it) },
        { names.getValue(it) },
    )
}

@Composable
private fun SystemPreview(
    label: String,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.selectable(selected, onClick = onClick, role = Role.RadioButton),
        shape = MaterialTheme.shapes.large,
        color = colors.surfaceContainer,
        border =
            BorderStroke(
                if (selected) 3.dp else 1.dp,
                if (selected) colors.primary else colors.outlineVariant,
            ),
    ) {
        Column(Modifier.padding(Space.sm), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                listOf(colors.primary, colors.primaryContainer, colors.surfaceContainerHighest)
                    .forEach {
                        Box(
                            Modifier.weight(1f)
                                .height(32.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(it),
                        )
                    }
            }
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = Space.sm),
            )
        }
    }
}

/**
 * The selected swatch morphs from a circle to a rounded square, animated by the Expressive motion
 * scheme.
 */
@Composable
private fun AccentSwatch(accent: Accent, selected: Boolean, onClick: () -> Unit) {
    val corner by
        animateDpAsState(
            if (selected) 10.dp else 18.dp,
            MaterialTheme.motionScheme.fastSpatialSpec(),
        )
    val name = stringResource(accent.label)
    Box(
        Modifier.size(48.dp)
            .selectable(selected, onClick = onClick, role = Role.RadioButton)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(36.dp)
                .background(accent.light, RoundedCornerShape(corner))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(corner)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected)
                Icon(
                    Phosphor.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
        }
    }
}
