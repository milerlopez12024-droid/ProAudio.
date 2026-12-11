package com.proaudiorack.dsp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proaudiorack.dsp.engine.DspTelemetry
import com.proaudiorack.dsp.engine.TelemetrySuiteMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Zero-Recomposition 90/120 FPS Visual Telemetry Suite.
 * Reads deferred state lambdas inside Canvas draw phase synchronized via withFrameNanos,
 * avoiding Compose recompositions and GC allocations on Helio G99 / Mali-G57.
 */
@Composable
fun TelemetryVisualSuitePanel(
    telemetryProvider: () -> DspTelemetry,
    mode: TelemetrySuiteMode,
    style: RackSkinStyle,
    visualSleepMode: Boolean,
    onSelectMode: (TelemetrySuiteMode) -> Unit
) {
    var frameTick by remember { mutableLongStateOf(0L) }
    val peakHoldBars = remember { FloatArray(31) }
    val peakHoldTimer = remember { IntArray(31) }
    val wavePathL = remember { Path() }
    val wavePathR = remember { Path() }

    LaunchedEffect(visualSleepMode) {
        var skip = 0
        while (true) {
            withFrameNanos { nanos ->
                if (!visualSleepMode || (++skip and 7) == 0) {
                    frameTick = nanos
                }
            }
        }
    }

    RackHardwarePanel(style = style) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "SUITE VISUAL EN TIEMPO REAL",
                        color = style.textPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = style.fontFamily,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "90/120 FPS ZERO-ALLOCATION • 20Hz-20kHz",
                        color = style.textMuted,
                        fontSize = 7.4.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        TelemetrySuiteMode.RTA to "RTA 31B",
                        TelemetrySuiteMode.OSCILLOSCOPE to "OSCILOS.",
                        TelemetrySuiteMode.GONIOMETER to "GONIÓM."
                    ).forEach { (m, label) ->
                        val active = mode == m
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (active) style.accentPrimary else style.displayBg)
                                .border(0.8.dp, style.displayBorder.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                .clickable { onSelectMode(m) }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color(0xFF05080E) else Color.White,
                                fontSize = 7.2.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Hardware-accelerated graphicsLayer Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(style.displayBg)
                    .border(1.dp, style.displayBorder.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { }
                        .padding(6.dp)
                ) {
                    // Read frameTick inside draw phase ONLY -> zero recomposition
                    val tick = frameTick
                    if (tick == -1L) return@Canvas
                    val t = telemetryProvider()
                    val w = size.width
                    val h = size.height

                    // Subtle grid backdrop
                    for (g in 1..3) {
                        val gy = h * (g / 4f)
                        drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, gy), Offset(w, gy), 1f)
                    }

                    when (mode) {
                        TelemetrySuiteMode.RTA -> {
                            val bands = t.rtaBands
                            val slotW = w / 31f
                            val barW = (slotW * 0.72f).coerceAtLeast(2f)

                            // Sub-Bass 20-80Hz Aura Glow (bands 0..6)
                            var subEnergy = 0f
                            for (sb in 0..6) subEnergy += bands[sb]
                            subEnergy = (subEnergy / 7f).coerceIn(0f, 1f)
                            if (subEnergy > 0.03f) {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        listOf(Color.Transparent, style.accentPrimary.copy(alpha = subEnergy * 0.38f))
                                    ),
                                    topLeft = Offset(0f, 0f),
                                    size = Size(slotW * 7f, h)
                                )
                            }

                            for (i in 0 until 31) {
                                val mag = bands[i].coerceIn(0f, 1f)
                                if (mag >= peakHoldBars[i]) {
                                    peakHoldBars[i] = mag
                                    peakHoldTimer[i] = 28
                                } else if (peakHoldTimer[i] > 0) {
                                    peakHoldTimer[i]--
                                } else {
                                    peakHoldBars[i] = max(mag, peakHoldBars[i] - 0.018f)
                                }

                                val bx = i * slotW + (slotW - barW) * 0.5f
                                val bh = mag * (h - 6f)
                                val barColor = when {
                                    mag > 0.86f -> style.meterPeak
                                    i <= 6 -> style.accentPrimary
                                    mag > 0.65f -> style.meterWarn
                                    else -> style.meterGood
                                }
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(bx, h - bh),
                                    size = Size(barW, bh),
                                    cornerRadius = CornerRadius(2f, 2f)
                                )

                                // Peak Hold tick
                                val phY = h - peakHoldBars[i] * (h - 6f)
                                drawLine(
                                    color = Color.White.copy(alpha = 0.9f),
                                    start = Offset(bx, phY),
                                    end = Offset(bx + barW, phY),
                                    strokeWidth = 1.6f
                                )
                            }
                        }

                        TelemetrySuiteMode.OSCILLOSCOPE -> {
                            val wL = t.waveformL
                            val wR = t.waveformR
                            val midY = h * 0.5f
                            val clipYTop = h * 0.08f
                            val clipYBot = h * 0.92f
                            val isClip = t.clippingDetected
                            drawLine(
                                color = if (isClip) style.ledClip else Color.White.copy(alpha = 0.16f),
                                start = Offset(0f, clipYTop),
                                end = Offset(w, clipYTop),
                                strokeWidth = 1f
                            )
                            drawLine(
                                color = if (isClip) style.ledClip else Color.White.copy(alpha = 0.16f),
                                start = Offset(0f, clipYBot),
                                end = Offset(w, clipYBot),
                                strokeWidth = 1f
                            )

                            wavePathL.reset()
                            wavePathR.reset()
                            val n = wL.size
                            for (i in 0 until n) {
                                val x = (i.toFloat() / (n - 1)) * w
                                val yL = midY - wL[i].coerceIn(-1f, 1f) * (midY * 0.86f)
                                val yR = midY - wR[i].coerceIn(-1f, 1f) * (midY * 0.86f)
                                if (i == 0) {
                                    wavePathL.moveTo(x, yL)
                                    wavePathR.moveTo(x, yR)
                                } else {
                                    wavePathL.lineTo(x, yL)
                                    wavePathR.lineTo(x, yR)
                                }
                            }
                            drawPath(wavePathR, style.accentSecondary.copy(alpha = 0.68f), style = Stroke(2.2f))
                            drawPath(wavePathL, if (isClip) style.ledClip else style.accentPrimary, style = Stroke(2.6f))
                        }

                        TelemetrySuiteMode.GONIOMETER -> {
                            val cx = w * 0.36f
                            val cy = h * 0.5f
                            val rad = (h * 0.44f)
                            drawCircle(Color.White.copy(alpha = 0.12f), radius = rad, center = Offset(cx, cy), style = Stroke(1f))
                            drawLine(Color.White.copy(alpha = 0.14f), Offset(cx - rad, cy - rad), Offset(cx + rad, cy + rad), 1f)
                            drawLine(Color.White.copy(alpha = 0.14f), Offset(cx - rad, cy + rad), Offset(cx + rad, cy - rad), 1f)

                            val wL = t.waveformL
                            val wR = t.waveformR
                            for (i in wL.indices) {
                                val l = wL[i].coerceIn(-1f, 1f)
                                val r = wR[i].coerceIn(-1f, 1f)
                                // Classic 45-deg M/S Lissajous projection
                                val x = cx + (l - r) * 0.707f * rad
                                val y = cy - (l + r) * 0.707f * rad
                                drawCircle(
                                    color = style.accentPrimary.copy(alpha = 0.75f),
                                    radius = 2.4f,
                                    center = Offset(x, y)
                                )
                            }

                            // Phase Correlometer Bar (-1 .. +1) on the right side
                            val corrX = w * 0.68f
                            val corrW = w * 0.29f
                            val corrY = h * 0.48f
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.12f),
                                topLeft = Offset(corrX, corrY - 7f),
                                size = Size(corrW, 14f),
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                            val corr = t.phaseCorrelation.coerceIn(-1f, 1f)
                            val midCorrX = corrX + corrW * 0.5f
                            val targetX = midCorrX + corr * (corrW * 0.48f)
                            val corrCol = when {
                                corr < 0f -> style.ledClip
                                corr < 0.35f -> style.meterWarn
                                else -> style.ledOn
                            }
                            drawLine(
                                color = corrCol,
                                start = Offset(midCorrX, corrY),
                                end = Offset(targetX, corrY),
                                strokeWidth = 8f,
                                cap = StrokeCap.Round
                            )
                            drawLine(Color.White, Offset(midCorrX, corrY - 10f), Offset(midCorrX, corrY + 10f), 1.5f)
                        }
                    }
                }

                if (mode == TelemetrySuiteMode.GONIOMETER) {
                    val corrVal = telemetryProvider().phaseCorrelation
                    Text(
                        text = String.format(Locale.US, "CORR %+.2f", corrVal),
                        color = if (corrVal < 0f) style.ledClip else style.ledOn,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum"),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 8.dp, top = 6.dp)
                    )
                }
            }
        }
    }
}

/**
 * Compact 19" Rack Side Rail with integrated 90/120 FPS Gain Staging Meter (IN or OUT) & Screw holes.
 */
@Composable
fun RackRailWithMeter(
    label: String,
    levelProvider: () -> Float,
    style: RackSkinStyle,
    visualSleepMode: Boolean,
    modifier: Modifier = Modifier
) {
    var frameTick by remember { mutableLongStateOf(0L) }
    var peakHold by remember { mutableLongStateOf(0L) }
    val peakState = remember { FloatArray(1) }

    LaunchedEffect(visualSleepMode) {
        var skip = 0
        while (true) {
            withFrameNanos { nanos ->
                if (!visualSleepMode || (++skip and 7) == 0) {
                    frameTick = nanos
                }
            }
        }
    }

    Column(
        modifier = modifier
            .width(12.dp)
            .fillMaxHeight()
            .background(Brush.verticalGradient(listOf(style.railTop, style.railBottom)))
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 5.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        )
        Spacer(Modifier.height(4.dp))
        Canvas(
            modifier = Modifier
                .width(7.dp)
                .weight(1f)
                .graphicsLayer { }
        ) {
            val t = frameTick
            if (t == -1L) return@Canvas
            val lvl = levelProvider().coerceIn(0f, 1f)
            if (lvl >= peakState[0]) {
                peakState[0] = lvl
                peakHold = 30L
            } else if (peakHold > 0) {
                peakHold--
            } else {
                peakState[0] = max(lvl, peakState[0] - 0.015f)
            }

            // Screws top & bottom
            drawRackScrew(Offset(size.width * 0.5f, 8f), 4.2f, style)
            drawRackScrew(Offset(size.width * 0.5f, size.height - 8f), 4.2f, style)

            val meterTop = 22f
            val meterBot = size.height - 22f
            val meterH = (meterBot - meterTop).coerceAtLeast(24f)
            val segments = 24
            val segH = meterH / segments
            val litSegs = (lvl * segments).toInt()
            val peakSeg = (peakState[0] * (segments - 1)).toInt()

            for (s in 0 until segments) {
                val y = meterBot - (s + 1) * segH
                val active = s < litSegs || s == peakSeg
                val col = when {
                    s >= segments - 3 -> if (active) style.meterPeak else Color(0xFF280B12)
                    s >= segments - 8 -> if (active) style.meterWarn else Color(0xFF261E09)
                    else -> if (active) style.meterGood else Color(0xFF0A1D24)
                }
                drawRoundRect(
                    color = col,
                    topLeft = Offset(0.5f, y + 1f),
                    size = Size(size.width - 1f, (segH - 2f).coerceAtLeast(1.5f)),
                    cornerRadius = CornerRadius(1.5f, 1.5f)
                )
            }
        }
    }
}

@Composable
fun CarAudioVoltmeterBadge(
    voltageProvider: () -> Float,
    style: RackSkinStyle
) {
    val v = voltageProvider()
    val vColor = when {
        v < 13.75f -> style.meterPeak
        v < 14.05f -> style.meterWarn
        else -> style.ledOn
    }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(style.displayBg)
            .border(0.9.dp, vColor.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "BATT",
            color = style.textMuted,
            fontSize = 6.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = String.format(Locale.US, "%.1fV", v),
            color = vColor,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            style = TextStyle(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum"),
            maxLines = 1,
            softWrap = false
        )
    }
}
