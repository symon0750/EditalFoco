package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.domain.SubjectColorPalette

/**
 * Compact color preview button shown inside SubjectFormDialog.
 * Tapping opens the visual 24-color grid + custom picker.
 */
@Composable
fun SubjectColorSwatchButton(
    colorToken: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = subjectAccentColor(colorToken)
    val surface = MaterialTheme.colorScheme.surfaceContainerLowest
    val outline = adaptiveOutlineColor(accent, surface) ?: MaterialTheme.colorScheme.outlineVariant

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("subject_color_picker_trigger"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent)
                    .border(1.dp, outline, RoundedCornerShape(6.dp)),
            )
            Text(
                text = "Cor",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Escolher cor da disciplina",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Minimal visual color selector with 24 preset squares and 1 custom visual square.
 * Zero color names, zero HEX/RGB labels, zero explanatory copy.
 */
@Composable
fun SubjectColorGridDialog(
    currentToken: String,
    onSelectToken: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var showCustomPicker by remember { mutableStateOf(false) }
    val normalizedCurrent = remember(currentToken) { SubjectColorPalette.normalizeColorToken(currentToken) }
    val currentResolvedColor = subjectAccentColor(currentToken)
    val isCustomSelected = remember(normalizedCurrent) {
        !SubjectColorPalette.isLegacyToken(normalizedCurrent) &&
            !SubjectColorPalette.isPresetHex(normalizedCurrent)
    }

    val dialogSurface = MaterialTheme.colorScheme.surfaceContainerHigh
    val presets = SubjectColorPalette.presetHexColors
    // 25 slots total (24 presets + 1 custom) arranged in 5 columns × 5 rows.
    val columns = 5
    val totalSlots = presets.size + 1
    val rows = (totalSlots + columns - 1) / columns

    if (showCustomPicker) {
        CustomColorPickerDialog(
            initialRgb = currentResolvedColor.toRgbInt(),
            onConfirm = { rgb ->
                showCustomPicker = false
                onSelectToken(SubjectColorPalette.rgbToHex(rgb))
            },
            onDismiss = { showCustomPicker = false },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = dialogSurface,
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subject_color_grid_dialog"),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                for (r in 0 until rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (c in 0 until columns) {
                            val idx = r * columns + c
                            if (idx < presets.size) {
                                val hex = presets[idx]
                                val isSelected = normalizedCurrent == hex
                                val swatchColor = subjectAccentColor(hex)
                                val outline = if (isSelected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    adaptiveOutlineColor(swatchColor, dialogSurface)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(role = Role.RadioButton) {
                                            onSelectToken(hex)
                                        }
                                        .semantics {
                                            selected = isSelected
                                            contentDescription = "Cor ${idx + 1}"
                                        }
                                        .testTag("color_preset_$idx"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(swatchColor)
                                            .then(
                                                if (outline != null) {
                                                    Modifier.border(
                                                        width = if (isSelected) 2.5.dp else 1.dp,
                                                        color = outline,
                                                        shape = RoundedCornerShape(8.dp),
                                                    )
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = contrastingIconColor(swatchColor),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            } else if (idx == presets.size) {
                                val customOutline = if (isCustomSelected) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    adaptiveOutlineColor(currentResolvedColor, dialogSurface)
                                        ?: MaterialTheme.colorScheme.outlineVariant
                                }
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(role = Role.Button) {
                                            showCustomPicker = true
                                        }
                                        .semantics {
                                            selected = isCustomSelected
                                            contentDescription = "Cor personalizada"
                                        }
                                        .testTag("color_custom_option"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val sweep = remember {
                                        Brush.sweepGradient(
                                            colors = listOf(
                                                Color.Red,
                                                Color.Yellow,
                                                Color.Green,
                                                Color.Cyan,
                                                Color.Blue,
                                                Color.Magenta,
                                                Color.Red,
                                            ),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .then(
                                                if (isCustomSelected) {
                                                    Modifier.background(currentResolvedColor)
                                                } else {
                                                    Modifier.background(sweep)
                                                },
                                            )
                                            .border(
                                                width = if (isCustomSelected) 2.5.dp else 1.dp,
                                                color = customOutline,
                                                shape = RoundedCornerShape(8.dp),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isCustomSelected) {
                                                        Color.Transparent
                                                    } else {
                                                        Color.Black.copy(alpha = 0.45f)
                                                    },
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = null,
                                                tint = if (isCustomSelected) {
                                                    contrastingIconColor(currentResolvedColor)
                                                } else {
                                                    Color.White
                                                },
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            } else {
                                Spacer(Modifier.size(48.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("color_grid_cancel_button"),
            ) {
                Text("Cancelar")
            }
        },
    )
}

/**
 * Purely visual HSV color picker: 2D saturation/value gradient square + hue slider bar.
 * No color names, no HEX/RGB codes, no explanatory text.
 */
@Composable
fun CustomColorPickerDialog(
    initialRgb: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialHsv = remember(initialRgb) { SubjectColorPalette.rgbToHsv(initialRgb) }
    var hue by remember(initialRgb) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(initialRgb) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(initialRgb) { mutableFloatStateOf(initialHsv[2]) }

    val selectedRgb = remember(hue, saturation, value) {
        SubjectColorPalette.hsvToRgb(hue, saturation, value)
    }
    val selectedColor = Color(0xFF000000L or selectedRgb.toLong())
    val pureHueColor = Color(0xFF000000L or SubjectColorPalette.hsvToRgb(hue, 1f, 1f).toLong())
    val dialogSurface = MaterialTheme.colorScheme.surfaceContainerHigh
    val previewOutline = adaptiveOutlineColor(selectedColor, dialogSurface)
        ?: MaterialTheme.colorScheme.outlineVariant

    val hueGradientColors = remember {
        listOf(
            Color(0xFFFF0000),
            Color(0xFFFFFF00),
            Color(0xFF00FF00),
            Color(0xFF00FFFF),
            Color(0xFF0000FF),
            Color(0xFFFF00FF),
            Color(0xFFFF0000),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = dialogSurface,
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_color_picker_dialog"),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 2D Saturation × Value gradient square
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.15f)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                saturation = (offset.x / size.width).coerceIn(0f, 1f)
                                value = (1f - offset.y / size.height).coerceIn(0f, 1f)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                saturation = (change.position.x / size.width).coerceIn(0f, 1f)
                                value = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                            }
                        }
                        .semantics { contentDescription = "Seletor de saturação e brilho" }
                        .testTag("custom_color_sv_canvas"),
                ) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(Color.White, pureHueColor),
                        ),
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black),
                        ),
                    )
                    val cx = saturation * size.width
                    val cy = (1f - value) * size.height
                    // Double-ring indicator stays visible on pure white, pure black, and vivid hues.
                    drawCircle(
                        color = Color.Black,
                        radius = 10.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 3.dp.toPx()),
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 8.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }

                // Hue slider bar (48.dp touch target)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(selectedColor)
                            .border(1.5.dp, previewOutline, RoundedCornerShape(10.dp))
                            .testTag("custom_color_preview"),
                    )
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    hue = ((offset.x / size.width).coerceIn(0f, 1f) * 360f)
                                }
                            }
                            .pointerInput(Unit) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    hue = ((change.position.x / size.width).coerceIn(0f, 1f) * 360f)
                                }
                            }
                            .semantics { contentDescription = "Seletor de matiz" }
                            .testTag("custom_color_hue_slider"),
                    ) {
                        val barHeight = 20.dp.toPx()
                        val top = (size.height - barHeight) / 2f
                        drawRoundRect(
                            brush = Brush.horizontalGradient(hueGradientColors),
                            topLeft = Offset(0f, top),
                            size = androidx.compose.ui.geometry.Size(size.width, barHeight),
                            cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f),
                        )
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.25f),
                            topLeft = Offset(0f, top),
                            size = androidx.compose.ui.geometry.Size(size.width, barHeight),
                            cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f),
                            style = Stroke(width = 1.dp.toPx()),
                        )
                        val tx = ((hue / 360f).coerceIn(0f, 1f) * size.width)
                        val ty = size.height / 2f
                        drawCircle(color = Color.Black, radius = 12.dp.toPx(), center = Offset(tx, ty))
                        drawCircle(color = Color.White, radius = 10.dp.toPx(), center = Offset(tx, ty))
                        drawCircle(color = pureHueColor, radius = 7.dp.toPx(), center = Offset(tx, ty))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedRgb) },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("custom_color_confirm_button"),
            ) {
                Text("Confirmar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("custom_color_cancel_button"),
            ) {
                Text("Cancelar")
            }
        },
    )
}
