package com.example.ui.editor

import android.graphics.Color as AColor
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.shapes.ShapeVectorRenderer
import com.example.ui.theme.MonoFontFamily
import kotlin.math.roundToInt

private val drawioClassicPalette = listOf(
    "#FFFFFF", "#F8FAFC", "#E2E8F0", "#94A3B8", "#475569", "#0F172A",
    "#DAE8FC", "#D5E8D4", "#FFF2CC", "#FFE6CC", "#F8CECC", "#E1D5E7",
    "#6C8EBF", "#82B366", "#D6B656", "#D79B00", "#B85450", "#9673A6",
    "#3B82F6", "#10B981", "#F59E0B", "#F97316", "#EF4444", "#8B5CF6",
    "#1D4ED8", "#047857", "#B45309", "#C2410C", "#B91C1C", "#6D28D9",
)

/**
 * Full draw.io-style RGB & HSV color spectrum picker dialog with 2D saturation/value box,
 * rainbow hue bar, R/G/B sliders, hex input, quick palette grid, and No Color option.
 */
@Composable
fun ColorPickerDialog(
    title: String,
    initialHex: String,
    allowNone: Boolean = true,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val initColorInt = remember(initialHex) {
        if (initialHex.equals("none", true)) AColor.parseColor("#DAE8FC")
        else ShapeVectorRenderer.parseColorSafe(initialHex, AColor.parseColor("#DAE8FC"))
    }
    val initHsv = remember(initColorInt) {
        FloatArray(3).also { AColor.colorToHSV(initColorInt, it) }
    }

    var hue by remember { mutableFloatStateOf(initHsv[0]) }
    var sat by remember { mutableFloatStateOf(initHsv[1]) }
    var value by remember { mutableFloatStateOf(initHsv[2]) }
    var hexText by remember {
        mutableStateOf(
            if (initialHex.equals("none", true)) "#DAE8FC"
            else String.format("#%06X", 0xFFFFFF and initColorInt)
        )
    }

    fun syncFromHsv(h: Float, s: Float, v: Float) {
        hue = h.coerceIn(0f, 360f)
        sat = s.coerceIn(0f, 1f)
        value = v.coerceIn(0f, 1f)
        val c = AColor.HSVToColor(floatArrayOf(hue, sat, value))
        hexText = String.format("#%06X", 0xFFFFFF and c)
    }

    fun syncFromRgb(r: Int, g: Int, b: Int) {
        val c = AColor.rgb(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
        val hsv = FloatArray(3)
        AColor.colorToHSV(c, hsv)
        hue = hsv[0]; sat = hsv[1]; value = hsv[2]
        hexText = String.format("#%06X", 0xFFFFFF and c)
    }

    val currentColorInt = AColor.HSVToColor(floatArrayOf(hue, sat, value))
    val currentColor = Color(currentColorInt)
    val rVal = AColor.red(currentColorInt)
    val gVal = AColor.green(currentColorInt)
    val bVal = AColor.blue(currentColorInt)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(currentColor)
                        .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                )
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 2D Saturation / Brightness Spectrum Box
                val pureHueColor = Color(AColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                        .pointerInput(hue) {
                            detectTapGestures { pos ->
                                syncFromHsv(hue, pos.x / size.width, 1f - (pos.y / size.height))
                            }
                        }
                        .pointerInput(hue) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                syncFromHsv(hue, change.position.x / size.width, 1f - (change.position.y / size.height))
                            }
                        },
                ) {
                    drawRect(Brush.horizontalGradient(listOf(Color.White, pureHueColor)))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    val cx = sat * size.width
                    val cy = (1f - value) * size.height
                    drawCircle(Color.White, radius = 9.dp.toPx(), center = Offset(cx, cy), style = Stroke(2.5.dp.toPx()))
                    drawCircle(Color.Black, radius = 7.dp.toPx(), center = Offset(cx, cy), style = Stroke(1.dp.toPx()))
                }

                // Rainbow Hue Bar
                val hueStops = remember {
                    listOf(
                        Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red,
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(13.dp))
                        .pointerInput(Unit) {
                            detectTapGestures { pos ->
                                syncFromHsv((pos.x / size.width) * 360f, sat, value)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                syncFromHsv((change.position.x / size.width) * 360f, sat, value)
                            }
                        },
                ) {
                    drawRect(Brush.horizontalGradient(hueStops))
                    val hx = (hue / 360f) * size.width
                    drawCircle(Color.White, radius = 10.dp.toPx(), center = Offset(hx, size.height / 2f), style = Stroke(3.dp.toPx()))
                }

                // RGB Sliders
                RgbSliderRow("R", rVal, Color(0xFFEF4444)) { syncFromRgb(it, gVal, bVal) }
                RgbSliderRow("G", gVal, Color(0xFF10B981)) { syncFromRgb(rVal, it, bVal) }
                RgbSliderRow("B", bVal, Color(0xFF3B82F6)) { syncFromRgb(rVal, gVal, it) }

                // Hex input & None button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { input ->
                            hexText = input.uppercase()
                            val clean = if (input.startsWith("#")) input else "#$input"
                            if (clean.length == 7) {
                                runCatching { AColor.parseColor(clean) }.onSuccess { c ->
                                    val hsv = FloatArray(3)
                                    AColor.colorToHSV(c, hsv)
                                    hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                                }
                            }
                        },
                        label = { Text("Hex") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                        modifier = Modifier.weight(1f),
                    )
                    if (allowNone) {
                        OutlinedButton(
                            onClick = { onSelect("none") },
                            modifier = Modifier.height(52.dp),
                        ) {
                            Text("None")
                        }
                    }
                }

                // Quick draw.io preset swatch grid
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    drawioClassicPalette.chunked(6).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            row.forEach { hex ->
                                val c = Color(ShapeVectorRenderer.parseColorSafe(hex))
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(26.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(c)
                                        .border(
                                            width = if (hex.equals(hexText, true)) 2.dp else 0.8.dp,
                                            color = if (hex.equals(hexText, true)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            shape = RoundedCornerShape(6.dp),
                                        )
                                        .clickable {
                                            val parsed = ShapeVectorRenderer.parseColorSafe(hex)
                                            val hsv = FloatArray(3)
                                            AColor.colorToHSV(parsed, hsv)
                                            hue = hsv[0]; sat = hsv[1]; value = hsv[2]
                                            hexText = hex.uppercase()
                                        },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSelect(hexText) }) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun RgbSliderRow(
    channel: String,
    value: Int,
    accent: Color,
    onChange: (Int) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = channel,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, color = accent),
            modifier = Modifier.width(18.dp),
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = 0f..255f,
            modifier = Modifier.weight(1f).height(28.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
            modifier = Modifier.width(30.dp),
        )
    }
}
