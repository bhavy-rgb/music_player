package app.scorp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.scorp.theme.DarkPalette
import app.scorp.theme.ScorpPalette

val LocalScorp = staticCompositionLocalOf { DarkPalette }

@Composable
fun ScorpText(
    text: String,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = LocalScorp.current.text,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    Text(text = text, modifier = modifier, style = style, color = color, maxLines = maxLines, overflow = overflow)
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall,
        color = LocalScorp.current.faint,
    )
}

@Composable
fun Hairline(modifier: Modifier = Modifier, color: Color = LocalScorp.current.line) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

@Composable
fun ScorpButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    icon: Icon? = null,
) {
    val palette = LocalScorp.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()

    val background = when {
        !enabled -> palette.raised
        primary -> palette.accent
        hovered -> palette.overlay
        else -> palette.raised
    }
    val content = when {
        !enabled -> palette.faint
        primary -> if (palette.isDark) palette.base else palette.base
        else -> palette.text
    }

    Row(
        modifier = modifier
            .height(34.dp)
            .background(background, RoundedCornerShape(6.dp))
            .border(
                1.dp,
                when {
                    focused -> palette.text
                    primary -> Color.Transparent
                    else -> palette.line
                },
                RoundedCornerShape(6.dp),
            )
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) ScorpIcon(icon, size = 14.dp, tint = content, strokeWidth = 1.7f)
        Text(label, style = MaterialTheme.typography.titleSmall, color = content)
    }
}

@Composable
fun GhostButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Icon? = null,
    enabled: Boolean = true,
) {
    val palette = LocalScorp.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()

    Row(
        modifier = modifier
            .height(28.dp)
            .background(if (hovered || focused) palette.overlay else Color.Transparent, RoundedCornerShape(5.dp))
            .border(
                1.dp,
                if (focused) palette.accent else Color.Transparent,
                RoundedCornerShape(5.dp),
            )
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) ScorpIcon(icon, size = 13.dp, tint = if (enabled) palette.muted else palette.faint)
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = if (enabled) palette.muted else palette.faint,
        )
    }
}

@Composable
fun ScorpTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    monospace: Boolean = false,
) {
    val palette = LocalScorp.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = singleLine,
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = palette.text,
            fontFamily = if (monospace) app.scorp.theme.ScorpFonts.numeric else app.scorp.theme.ScorpFonts.ui,
        ),
        cursorBrush = SolidColor(palette.accent),
        decorationBox = { inner ->
            Box(
                Modifier
                    .background(palette.raised, RoundedCornerShape(6.dp))
                    .border(1.dp, palette.line, RoundedCornerShape(6.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                if (value.isEmpty()) {
                    Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = palette.faint, maxLines = 1)
                }
                inner()
            }
        },
    )
}

@Composable
fun StatusPill(text: String, positive: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalScorp.current
    Row(
        modifier = modifier
            .background(
                if (positive) palette.positive.copy(alpha = 0.12f) else palette.line.copy(alpha = 0.4f),
                RoundedCornerShape(4.dp),
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(5.dp)
                .background(if (positive) palette.positive else palette.faint, CircleShape),
        )
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = if (positive) palette.positive else palette.muted,
        )
    }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val palette = LocalScorp.current
    Column(
        modifier = modifier.width(420.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = palette.text)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = palette.muted, maxLines = 6)
        if (action != null) {
            Box(Modifier.padding(top = 6.dp)) { action() }
        }
    }
}

@Composable
fun KeyValueRow(key: String, value: String, modifier: Modifier = Modifier) {
    val palette = LocalScorp.current
    Row(modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(key, style = MaterialTheme.typography.bodySmall, color = palette.muted)
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = palette.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 24.dp),
        )
    }
}

fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}
