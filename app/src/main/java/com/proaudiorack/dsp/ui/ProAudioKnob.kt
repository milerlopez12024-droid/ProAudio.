package com.proaudiorack.dsp.ui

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ProAudioKnob(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    defaultValue: Float,
    style: RackSkinStyle,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 54.dp,
    step: Float = 0f,
    fineTuneActive: Boolean = false,
    locked: Boolean = false,
    accentOverride: Color? = null,
    formatValue: (Float) -> String,
    onValueChange: (Float) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var isDragging by remember { mutableStateOf(false) }
    var isSlideFineMode by remember { mutableStateOf(false) }
    var accumDragX by remember { mutableFloatStateOf(0f) }
    var currentVal by remember(value) { mutableFloatStateOf(value) }
    var lastDetentBucket by remember { mutableStateOf(-999) }

    val activeColor = accentOverride ?: style.knobRingActive
    val effectiveFine = fineTuneActive || isSlideFineMode
    val norm = ((value - min) / (max - min).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isDragging) {
                Popup(
                    alignment = Alignment.TopCenter,
                    offset = IntOffset(0, -108),
                    properties = PopupProperties(focusable = false)
                ) {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xF2060911))
                            .border(1.2.dp, activeColor, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = formatValue(value),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            style = TextStyle(
                                fontFamily = FontFamily.Monospace,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                        if (effectiveFine) {
                            Text(
                                text = "FINE x0.25",
                                color = activeColor,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Canvas(
                modifier = Modifier
                    .size(sizeDp)
                    .pointerInput(min, max, defaultValue, locked) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (!locked) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onValueChange(defaultValue)
                                }
                            }
                        )
                    }
                    .pointerInput(min, max, step, fineTuneActive, locked) {
                        detectDragGestures(
                            onDragStart = {
                                if (locked) return@detectDragGestures
                                isDragging = true
                                isSlideFineMode = false
                                accumDragX = 0f
                                currentVal = value
                                lastDetentBucket = (norm * 20f).roundToInt()
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onDragEnd = {
                                isDragging = false
                                isSlideFineMode = false
                            },
                            onDragCancel = {
                                isDragging = false
                                isSlideFineMode = false
                            },
                            onDrag = { change, dragAmount ->
                                if (locked) return@detectDragGestures
                                change.consume()
                                accumDragX += abs(dragAmount.x)
                                // Horizontal slide >= 28px dynamically switches finger into 0.25x Fine-Tune mode
                                if (accumDragX > 28f) {
                                    isSlideFineMode = true
                                }
                                val span = (max - min)
                                val precisionMultiplier = if (fineTuneActive || isSlideFineMode) 0.25f else 1.0f
                                val delta = (-dragAmount.y / 260f) * span * precisionMultiplier
                                val raw = (currentVal + delta).coerceIn(min, max)
                                currentVal = raw
                                val quantized = if (step > 0f) {
                                    val effStep = if (fineTuneActive || isSlideFineMode) step * 0.25f else step
                                    ((raw / effStep).roundToInt() * effStep).coerceIn(min, max)
                                } else raw

                                val newBucket = (((quantized - min) / span.coerceAtLeast(0.0001f)) * 24f).roundToInt()
                                val nearCenter = abs(quantized - defaultValue) < span * 0.015f
                                if (newBucket != lastDetentBucket || nearCenter) {
                                    if (nearCenter && lastDetentBucket != -1) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        lastDetentBucket = -1
                                    } else if (newBucket != lastDetentBucket) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        lastDetentBucket = newBucket
                                    }
                                }
                                onValueChange(quantized)
                            }
                        )
                    }
            ) {
                val r = this.size.minDimension * 0.5f
                val cx = center.x
                val cy = center.y
                val ringRadius = r - 4.dp.toPx()

                // Track arc (-225 deg to +45 deg -> sweep 270 deg)
                drawArc(
                    color = style.knobRingTrack.copy(alpha = 0.45f),
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = Offset(cx - ringRadius, cy - ringRadius),
                    size = Size(ringRadius * 2f, ringRadius * 2f),
                    style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
                )

                // Active LED Arc
                drawArc(
                    color = if (locked) style.textMuted.copy(alpha = 0.5f) else activeColor,
                    startAngle = 135f,
                    sweepAngle = 270f * norm,
                    useCenter = false,
                    topLeft = Offset(cx - ringRadius, cy - ringRadius),
                    size = Size(ringRadius * 2f, ringRadius * 2f),
                    style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round)
                )

                // Outer Metallic Collar
                val capRadius = r * 0.68f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(style.knobCapInner, style.knobCapOuter),
                        center = Offset(cx - capRadius * 0.25f, cy - capRadius * 0.25f),
                        radius = capRadius * 1.4f
                    ),
                    radius = capRadius,
                    center = center
                )
                drawCircle(
                    color = if (isDragging) activeColor else Color.Black.copy(alpha = 0.55f),
                    radius = capRadius,
                    center = center,
                    style = Stroke(width = if (isDragging) 1.6.dp.toPx() else 1.0.dp.toPx())
                )

                // Tactile Pointer Line
                val angleDeg = 135f + 270f * norm
                val angleRad = (angleDeg * PI / 180.0).toFloat()
                val pStart = Offset(
                    cx + cos(angleRad) * (capRadius * 0.28f),
                    cy + sin(angleRad) * (capRadius * 0.28f)
                )
                val pEnd = Offset(
                    cx + cos(angleRad) * (capRadius * 0.88f),
                    cy + sin(angleRad) * (capRadius * 0.88f)
                )
                drawLine(
                    color = if (locked) Color.Gray else style.knobPointer,
                    start = pStart,
                    end = pEnd,
                    strokeWidth = 2.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            color = style.textMuted,
            fontSize = 7.4.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        )
        Text(
            text = formatValue(value),
            color = if (isDragging) activeColor else style.textPrimary,
            fontSize = 8.4.sp,
            fontWeight = FontWeight.ExtraBold,
            style = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        )
    }
}

@Composable
fun HardwareTactileButton(
    label: String,
    active: Boolean,
    style: RackSkinStyle,
    modifier: Modifier = Modifier,
    activeColor: Color = style.accentPrimary,
    locked: Boolean = false,
    onClick: () -> Unit
) {
    val bg = if (active) {
        activeColor.copy(alpha = if (style.isLightSurface) 0.22f else 0.28f)
    } else {
        style.displayBg.copy(alpha = 0.72f)
    }
    val borderCol = if (active) activeColor else style.textMuted.copy(alpha = 0.35f)
    val textCol = if (active) {
        if (style.isLightSurface) style.textPrimary else Color.White
    } else {
        if (style.isLightSurface) Color(0xFFCBD5E1) else style.textMuted
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .border(1.dp, borderCol, RoundedCornerShape(4.dp))
            .clickable(enabled = !locked, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (active) activeColor else Color(0xFF334155))
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            color = textCol,
            fontSize = 7.6.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        )
    }
}

@Composable
fun LedDotIndicator(
    label: String,
    active: Boolean,
    color: Color,
    labelColor: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (active) color else Color(0xFF1E293B))
                .border(0.6.dp, Color.White.copy(alpha = 0.25f), CircleShape)
        )
        Text(
            text = label,
            color = labelColor,
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}
