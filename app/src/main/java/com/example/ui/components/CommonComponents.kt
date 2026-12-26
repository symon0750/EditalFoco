package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.domain.SubjectColorPalette
import com.example.ui.theme.LocalSemanticColors

@Composable
fun subjectAccentColor(token: String): Color {
    val cs = MaterialTheme.colorScheme
    val sem = LocalSemanticColors.current
    return when (token) {
        "primary" -> cs.primary
        "tertiary" -> cs.tertiary
        "secondary" -> cs.secondary
        "warning" -> sem.warning
        "error" -> cs.error
        else -> {
            val rgb = SubjectColorPalette.parseHexRgb(token)
            if (rgb != null) Color(0xFF000000L or rgb.toLong()) else cs.primary
        }
    }
}

fun Color.toRgbInt(): Int = toArgb() and 0xFFFFFF

fun contrastingIconColor(background: Color): Color {
    val rgb = SubjectColorPalette.bestForegroundRgb(background.toRgbInt())
    return Color(0xFF000000L or rgb.toLong())
}

fun adaptiveOutlineColor(accentColor: Color, surfaceColor: Color): Color? {
    val fgRgb = accentColor.toRgbInt()
    val surfRgb = surfaceColor.toRgbInt()
    return if (SubjectColorPalette.needsBoundaryOutline(fgRgb, surfRgb)) {
        Color(0xFF000000L or SubjectColorPalette.boundaryOutlineRgb(surfRgb).toLong())
    } else {
        null
    }
}

@Composable
fun SubjectColorDot(
    token: String,
    size: Dp = 10.dp,
    surfaceColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    modifier: Modifier = Modifier,
) {
    val accent = subjectAccentColor(token)
    val outline = adaptiveOutlineColor(accent, surfaceColor)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(accent)
            .then(
                if (outline != null) Modifier.border(1.dp, outline, CircleShape)
                else Modifier,
            ),
    )
}

fun activityIcon(iconName: String): ImageVector = when (iconName) {
    "headphones" -> Icons.Rounded.Headphones
    "quiz" -> Icons.Rounded.Quiz
    "style" -> Icons.Rounded.Style
    "gavel" -> Icons.Rounded.Gavel
    "balance" -> Icons.Rounded.Balance
    "edit_note" -> Icons.Rounded.EditNote
    "account_tree" -> Icons.Rounded.AccountTree
    "history" -> Icons.Rounded.History
    "play_circle" -> Icons.Rounded.PlayCircle
    "school" -> Icons.Rounded.School
    else -> Icons.Rounded.MenuBook
}

@Composable
fun QuietCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val container = MaterialTheme.colorScheme.surfaceContainerLowest
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = container,
            border = border,
        ) {
            Column(modifier = Modifier.padding(16.dp), content = content)
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = container,
            border = border,
        ) {
            Column(modifier = Modifier.padding(16.dp), content = content)
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        trailing?.invoke()
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.size(40.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}

@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    confirmLabel: String = "Excluir",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}

@Composable
fun StatusBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        contentColor = contentColor,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
