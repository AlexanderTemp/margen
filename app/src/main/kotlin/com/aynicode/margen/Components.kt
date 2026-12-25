package com.aynicode.margen

// Copied from the Praxis design system, so that both apps look alike.
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One choice among a few options: a track where the selected option is filled. */
@Composable
fun <T> ChoiceGroup(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraExtraLarge
    Row(
        modifier
            .background(colors.surfaceContainerHighest, shape)
            .padding(Space.xs)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                Modifier.weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .background(if (isSelected) colors.primary else Color.Transparent)
                    .selectable(isSelected, role = Role.RadioButton) { onSelect(option) }
                    .padding(horizontal = Space.sm),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) colors.onPrimary else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Icon action on a white circle; [label] is read aloud. */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    label: String,
    container: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    onClick: () -> Unit,
) {
    FilledIconButton(
        onClick = onClick,
        modifier = Modifier.padding(horizontal = Space.xs).size(44.dp),
        shape = MaterialTheme.shapes.extraExtraLarge,
        colors =
            IconButtonDefaults.filledIconButtonColors(
                containerColor = container,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
    ) {
        Icon(icon, contentDescription = label, Modifier.size(20.dp))
    }
}

/** Accent-filled surface with thin rings; its content is white in light and dark. */
@Composable
fun HeroSurface(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val deep = lerp(colors.primaryFixed, Color.Black, 0.45f)
    val interactions = remember { MutableInteractionSource() }
    val ripple =
        rememberInfiniteTransition()
            .animateFloat(0f, 1f, infiniteRepeatable(tween(5000, easing = LinearEasing)))
    CompositionLocalProvider(LocalContentColor provides colors.onPrimaryFixed) {
        Column(
            modifier
                .springPress(interactions)
                .fillMaxWidth()
                .clip(shape)
                .background(Brush.linearGradient(listOf(colors.primaryFixed, deep)))
                .rings { ripple.value }
                .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
                .then(
                    if (onClick == null) Modifier
                    else
                        Modifier.clickable(
                            interactions,
                            LocalIndication.current,
                            onClickLabel = stringResource(R.string.open),
                            role = Role.Button,
                            onClick = onClick,
                        ),
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(Space.md),
            content = content,
        )
    }
}

/** Thin rings from the top corner: they keep rippling with [ripple]. */
private fun Modifier.rings(ripple: () -> Float) = drawBehind {
    repeat(8) {
        val step = it + ripple()
        drawCircle(
            Color.White.copy(alpha = (0.13f - step * 0.015f).coerceAtLeast(0f) * minOf(1f, step)),
            radius = (40 + step * 34).dp.toPx(),
            center = Offset(size.width * 0.86f, size.height * 0.1f),
            style = Stroke(1.5.dp.toPx()),
        )
    }
}

/** Gives a card weight: it sinks slightly while pressed and springs back. */
@Composable
fun Modifier.springPress(interactions: InteractionSource): Modifier {
    val pressed by interactions.collectIsPressedAsState()
    val scale by
        animateFloatAsState(
            if (pressed) 0.97f else 1f,
            MaterialTheme.motionScheme.fastSpatialSpec(),
        )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Decorative: the number is always next to it in words. */
@Composable
fun ProgressBar(
    value: Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    height: Dp = 6.dp,
) {
    val shown by animateFloatAsState(value.coerceIn(0f, 1f), tween(400))
    LinearProgressIndicator(
        progress = { shown },
        modifier.fillMaxWidth().height(height).clearAndSetSemantics {},
        color = color,
        trackColor = color.copy(alpha = 0.15f),
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}
