package com.proaudiorack.dsp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proaudiorack.dsp.engine.BreakawayPreset
import com.proaudiorack.dsp.engine.DspTelemetry
import com.proaudiorack.dsp.engine.RackDspParams
import com.proaudiorack.dsp.engine.RackModuleId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

@Composable
fun RackModuleReorderHeader(
    moduleId: RackModuleId,
    index: Int,
    totalCount: Int,
    style: RackSkinStyle,
    locked: Boolean,
    trailingBadge: String? = null,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                Icons.Rounded.DragIndicator,
                contentDescription = "Orden",
                tint = style.accentPrimary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = moduleId.title,
                color = style.textPrimary,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = style.fontFamily,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (trailingBadge != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(style.displayBg)
                        .border(0.7.dp, style.accentPrimary.copy(alpha = 0.6f), RoundedCornerShape(3.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = trailingBadge,
                        color = style.accentPrimary,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            if (!locked) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(style.displayBg.copy(alpha = 0.65f))
                        .clickable(enabled = index > 0, onClick = onMoveUp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.ArrowUpward,
                        contentDescription = "Subir módulo",
                        tint = if (index > 0) style.accentPrimary else style.textMuted.copy(alpha = 0.35f),
                        modifier = Modifier.size(12.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(style.displayBg.copy(alpha = 0.65f))
                        .clickable(enabled = index < totalCount - 1, onClick = onMoveDown),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.ArrowDownward,
                        contentDescription = "Bajar módulo",
                        tint = if (index < totalCount - 1) style.accentPrimary else style.textMuted.copy(alpha = 0.35f),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

/**
 * Module 1: Sub-Harmonic Restorer + Continuous Phase Alignment (0..180 deg) + All-Pass + Mono Sum (<80Hz).
 */
@Composable
fun SubHarmonicPhaseModule(
    params: RackDspParams,
    telemetryProvider: () -> DspTelemetry,
    style: RackSkinStyle,
    index: Int,
    totalCount: Int,
    viewModel: RackViewModel
) {
    val subLevel = telemetryProvider().subharmonicLevel
    RackHardwarePanel(style = style) {
        Column {
            RackModuleReorderHeader(
                moduleId = RackModuleId.SUB_RESTORER,
                index = index,
                totalCount = totalCount,
                style = style,
                locked = params.rackLocked,
                trailingBadge = if (params.subPolarityInvert) "Ø INV 180°" else String.format(Locale.US, "FASE %d°", params.subPhaseDeg.toInt()),
                onMoveUp = { viewModel.moveModule(index, index - 1) },
                onMoveDown = { viewModel.moveModule(index, index + 1) }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProAudioKnob(
                    label = "WIDE",
                    value = params.epicenterWide,
                    min = 0f, max = 100f, defaultValue = 64f,
                    style = style, sizeDp = 50.dp,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { "${it.toInt()}%" }
                ) { v -> viewModel.updateParams { it.copy(epicenterWide = v) } }

                ProAudioKnob(
                    label = "SWEEP",
                    value = params.epicenterSweep,
                    min = 27f, max = 63f, defaultValue = 42f,
                    style = style, sizeDp = 50.dp, step = 1f,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { "${it.toInt()}Hz" }
                ) { v -> viewModel.updateParams { it.copy(epicenterSweep = v) } }

                ProAudioKnob(
                    label = "EFFECT",
                    value = params.epicenterEffect,
                    min = 0f, max = 100f, defaultValue = 58f,
                    style = style, sizeDp = 50.dp,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { "${it.toInt()}%" }
                ) { v -> viewModel.updateParams { it.copy(epicenterEffect = v) } }

                ProAudioKnob(
                    label = "FASE 0-180°",
                    value = params.subPhaseDeg,
                    min = 0f, max = 180f, defaultValue = 0f,
                    style = style, sizeDp = 50.dp, step = 1f,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    accentOverride = style.accentSecondary,
                    formatValue = { "${it.toInt()}°" }
                ) { v -> viewModel.updateParams { it.copy(subPhaseDeg = v) } }

                ProAudioKnob(
                    label = "ALL-PASS",
                    value = params.allPassFreqHz,
                    min = 35f, max = 200f, defaultValue = 80f,
                    style = style, sizeDp = 50.dp, step = 1f,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { "${it.toInt()}Hz" }
                ) { v -> viewModel.updateParams { it.copy(allPassFreqHz = v) } }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HardwareTactileButton(
                    label = "POLARIDAD Ø",
                    active = params.subPolarityInvert,
                    style = style,
                    activeColor = style.ledClip,
                    locked = params.rackLocked,
                    modifier = Modifier.weight(1f)
                ) { viewModel.updateParams { it.copy(subPolarityInvert = !it.subPolarityInvert) } }

                HardwareTactileButton(
                    label = "MONO SUB <80Hz",
                    active = params.subMonoSumEnabled,
                    style = style,
                    locked = params.rackLocked,
                    modifier = Modifier.weight(1f)
                ) { viewModel.updateParams { it.copy(subMonoSumEnabled = !it.subMonoSumEnabled) } }

                HardwareTactileButton(
                    label = "PFM ${params.pfmCutoffHz.toInt()}Hz",
                    active = params.pfmSubsonicEnabled,
                    style = style,
                    locked = params.rackLocked,
                    modifier = Modifier.weight(0.9f)
                ) { viewModel.updateParams { it.copy(pfmSubsonicEnabled = !it.pfmSubsonicEnabled) } }

                // Animated Sub/Phase LED Indicator
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(style.accentPrimary.copy(alpha = (0.25f + subLevel * 2.2f).coerceIn(0.25f, 1f)))
                        .border(1.dp, style.accentPrimary, CircleShape)
                )
            }
        }
    }
}

/**
 * Module 2: Sonic Maximizer BBE 882i + Crystalizer HD + Process ON/BYPASS.
 */
@Composable
fun SonicMaximizerModule(
    params: RackDspParams,
    telemetryProvider: () -> DspTelemetry,
    style: RackSkinStyle,
    index: Int,
    totalCount: Int,
    viewModel: RackViewModel
) {
    val crystAct = telemetryProvider().crystalActivity
    RackHardwarePanel(style = style) {
        Column {
            RackModuleReorderHeader(
                moduleId = RackModuleId.SONIC_MAXIMIZER,
                index = index,
                totalCount = totalCount,
                style = style,
                locked = params.rackLocked,
                trailingBadge = if (params.isBbeEnabled) "PROCESS: ON" else "BYPASS",
                onMoveUp = { viewModel.moveModule(index, index - 1) },
                onMoveDown = { viewModel.moveModule(index, index + 1) }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProAudioKnob(
                    label = "LO CONTOUR",
                    value = params.bbeChannelALoContour,
                    min = 0f, max = 100f, defaultValue = 55f,
                    style = style, sizeDp = 50.dp,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { "${it.toInt()}%" }
                ) { v ->
                    viewModel.updateParams {
                        it.copy(bbeLoContour = v, bbeChannelALoContour = v, bbeChannelBLoContour = v)
                    }
                }

                ProAudioKnob(
                    label = "PROCESS",
                    value = params.bbeChannelAProcess,
                    min = 0f, max = 100f, defaultValue = 62f,
                    style = style, sizeDp = 50.dp,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { "${it.toInt()}%" }
                ) { v ->
                    viewModel.updateParams {
                        it.copy(bbeProcess = v, bbeChannelAProcess = v, bbeChannelBProcess = v)
                    }
                }

                ProAudioKnob(
                    label = "CLARITY",
                    value = params.crystalClarity,
                    min = 0f, max = 100f, defaultValue = 58f,
                    style = style, sizeDp = 50.dp,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    accentOverride = style.accentSecondary,
                    formatValue = { "${it.toInt()}%" }
                ) { v -> viewModel.updateParams { it.copy(crystalClarity = v) } }

                ProAudioKnob(
                    label = "AIR",
                    value = params.crystalAir,
                    min = 0f, max = 100f, defaultValue = 52f,
                    style = style, sizeDp = 50.dp,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    accentOverride = style.accentSecondary,
                    formatValue = { "${it.toInt()}%" }
                ) { v -> viewModel.updateParams { it.copy(crystalAir = v) } }

                ProAudioKnob(
                    label = "BALANCE",
                    value = params.balance,
                    min = -1f, max = 1f, defaultValue = 0f,
                    style = style, sizeDp = 50.dp, step = 0.05f,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = {
                        when {
                            abs(it) < 0.04f -> "C"
                            it < 0f -> "L${(-it * 100).toInt()}"
                            else -> "R${(it * 100).toInt()}"
                        }
                    }
                ) { v -> viewModel.updateParams { it.copy(balance = v) } }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HardwareTactileButton(
                    label = if (params.isBbeEnabled) "BBE PROCESS: ON" else "BBE BYPASS",
                    active = params.isBbeEnabled,
                    style = style,
                    activeColor = style.ledOn,
                    locked = params.rackLocked,
                    modifier = Modifier.weight(1.2f)
                ) { viewModel.toggleBbeEnabled() }

                HardwareTactileButton(
                    label = "CRYSTAL HD",
                    active = params.crystalEnabled,
                    style = style,
                    activeColor = style.accentSecondary.copy(alpha = (0.7f + crystAct * 0.3f).coerceIn(0.7f, 1f)),
                    locked = params.rackLocked,
                    modifier = Modifier.weight(1f)
                ) { viewModel.updateParams { it.copy(crystalEnabled = !it.crystalEnabled) } }

                HardwareTactileButton(
                    label = "LOUDNESS",
                    active = params.loudnessEnabled,
                    style = style,
                    locked = params.rackLocked,
                    modifier = Modifier.weight(0.9f)
                ) { viewModel.updateParams { it.copy(loudnessEnabled = !it.loudnessEnabled) } }
            }
        }
    }
}

/**
 * Module 3: Interactive Touch Parametric EQ (5 draggable nodes) + AI Auto-EQ + DriveRack XOVER readout.
 */
@Composable
fun ParametricAiEqModule(
    params: RackDspParams,
    telemetryProvider: () -> DspTelemetry,
    style: RackSkinStyle,
    index: Int,
    totalCount: Int,
    viewModel: RackViewModel
) {
    var activeNodeIdx by remember { mutableIntStateOf(-1) }
    val nodeColors = remember {
        listOf(
            Color(0xFF00E5FF),
            Color(0xFF22FF66),
            Color(0xFFFACC15),
            Color(0xFFFF7A18),
            Color(0xFFFF2A85)
        )
    }
    val curvePath = remember { Path() }

    RackHardwarePanel(style = style) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RackModuleReorderHeader(
                moduleId = RackModuleId.PARAMETRIC_AI_EQ,
                index = index,
                totalCount = totalCount,
                style = style,
                locked = params.rackLocked,
                trailingBadge = if (params.aiAutoEqEnabled) "AI AUTO-EQ ON" else "MANUAL PEQ",
                onMoveUp = { viewModel.moveModule(index, index - 1) },
                onMoveDown = { viewModel.moveModule(index, index + 1) }
            )

            // Interactive Parametric EQ Touch Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(106.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(style.displayBg)
                    .border(1.dp, style.displayBorder.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .pointerInput(params.rackLocked, params.peqFreqs, params.peqGainsDb) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    if (params.rackLocked) return@detectDragGestures
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    var bestIdx = 0
                                    var bestDist = Float.MAX_VALUE
                                    for (n in 0 until 5) {
                                        val f = params.peqFreqs.getOrElse(n) { 1000f }.coerceIn(25f, 18000f)
                                        val g = params.peqGainsDb.getOrElse(n) { 0f }.coerceIn(-12f, 12f)
                                        val nx = ((ln(f / 25f) / ln(18000f / 25f)) * w)
                                        val ny = ((0.5f - g / 24f) * h)
                                        val dx = offset.x - nx
                                        val dy = offset.y - ny
                                        val d = dx * dx + dy * dy
                                        if (d < bestDist) {
                                            bestDist = d
                                            bestIdx = n
                                        }
                                    }
                                    activeNodeIdx = bestIdx
                                },
                                onDragEnd = { activeNodeIdx = -1 },
                                onDragCancel = { activeNodeIdx = -1 },
                                onDrag = { change, _ ->
                                    if (params.rackLocked || activeNodeIdx !in 0..4) return@detectDragGestures
                                    change.consume()
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    val nx = (change.position.x / w).coerceIn(0f, 1f)
                                    val ny = (change.position.y / h).coerceIn(0f, 1f)
                                    val newFreq = (25f * (18000f / 25f).pow(nx)).coerceIn(25f, 18000f)
                                    val newGain = ((0.5f - ny) * 24f).coerceIn(-12f, 12f)
                                    viewModel.updatePeqNode(activeNodeIdx, newFreq, newGain)
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val midY = h * 0.5f

                    drawLine(Color.White.copy(alpha = 0.16f), Offset(0f, midY), Offset(w, midY), 1f)
                    listOf(60f, 250f, 1000f, 4000f, 12000f).forEach { fq ->
                        val fx = (ln(fq / 25f) / ln(18000f / 25f)) * w
                        drawLine(Color.White.copy(alpha = 0.08f), Offset(fx, 0f), Offset(fx, h), 1f)
                    }

                    // Draw smooth EQ response approximation curve
                    curvePath.reset()
                    val steps = 48
                    for (s in 0..steps) {
                        val u = s.toFloat() / steps
                        val fEval = 25f * (18000f / 25f).pow(u)
                        var sumDb = 0f
                        for (n in 0 until 5) {
                            val fn = params.peqFreqs.getOrElse(n) { 1000f }.coerceIn(25f, 18000f)
                            val gn = params.peqGainsDb.getOrElse(n) { 0f }
                            val octDist = abs(ln(fEval / fn) / ln(2f))
                            sumDb += gn * kotlin.math.exp(-octDist * octDist * 1.15f)
                        }
                        val y = (0.5f - (sumDb.coerceIn(-12f, 12f) / 24f)) * h
                        val x = u * w
                        if (s == 0) curvePath.moveTo(x, y) else curvePath.lineTo(x, y)
                    }
                    drawPath(curvePath, style.accentPrimary, style = Stroke(2.4f))

                    // Draw draggable colored touch nodes
                    for (n in 0 until 5) {
                        val f = params.peqFreqs.getOrElse(n) { 1000f }.coerceIn(25f, 18000f)
                        val g = params.peqGainsDb.getOrElse(n) { 0f }.coerceIn(-12f, 12f)
                        val nx = (ln(f / 25f) / ln(18000f / 25f)) * w
                        val ny = (0.5f - g / 24f) * h
                        val isSel = activeNodeIdx == n
                        val col = nodeColors[n]
                        drawCircle(col.copy(alpha = 0.25f), radius = if (isSel) 15f else 11f, center = Offset(nx, ny))
                        drawCircle(col, radius = if (isSel) 7f else 5.5f, center = Offset(nx, ny))
                        drawCircle(Color.White, radius = 2f, center = Offset(nx, ny))
                    }
                }

                // Single-decimal formatted DriveRack / PEQ status line (never wraps or overlaps)
                val drText = if (activeNodeIdx in 0..4) {
                    val f = params.peqFreqs[activeNodeIdx]
                    val g = params.peqGainsDb[activeNodeIdx]
                    String.format(Locale.US, "N%d: %.0fHz  %+.1fdB", activeNodeIdx + 1, f, g)
                } else {
                    val tel = telemetryProvider()
                    String.format(
                        Locale.US,
                        "HPF %.1fHz  AUTO-SUB %+.1f  AIR %+.1f",
                        params.xoverHpfHz,
                        tel.autoEqSubDb,
                        tel.autoEqAirDb
                    )
                }
                Text(
                    text = drText,
                    color = style.accentPrimary,
                    fontSize = 7.4.sp,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                )
            }

            // Master Tone & AI Sens knobs + Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProAudioKnob(
                    label = "BASS",
                    value = params.bassDb,
                    min = -12f, max = 12f, defaultValue = 2.5f,
                    style = style, sizeDp = 46.dp, step = 0.5f,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { String.format(Locale.US, "%+.1f", it) }
                ) { v -> viewModel.updateParams { it.copy(bassDb = v) } }

                ProAudioKnob(
                    label = "MID",
                    value = params.midDb,
                    min = -12f, max = 12f, defaultValue = 0.5f,
                    style = style, sizeDp = 46.dp, step = 0.5f,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { String.format(Locale.US, "%+.1f", it) }
                ) { v -> viewModel.updateParams { it.copy(midDb = v) } }

                ProAudioKnob(
                    label = "TREBLE",
                    value = params.trebleDb,
                    min = -12f, max = 12f, defaultValue = 2.0f,
                    style = style, sizeDp = 46.dp, step = 0.5f,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { String.format(Locale.US, "%+.1f", it) }
                ) { v -> viewModel.updateParams { it.copy(trebleDb = v) } }

                ProAudioKnob(
                    label = "AI SENS",
                    value = params.aiAutoEqSens,
                    min = 0f, max = 100f, defaultValue = 64f,
                    style = style, sizeDp = 46.dp,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    accentOverride = style.accentSecondary,
                    formatValue = { "${it.toInt()}%" }
                ) { v -> viewModel.updateParams { it.copy(aiAutoEqSens = v) } }

                ProAudioKnob(
                    label = "MASTER",
                    value = params.masterGainDb,
                    min = -24f, max = 6f, defaultValue = -2.5f,
                    style = style, sizeDp = 46.dp, step = 0.5f,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { String.format(Locale.US, "%+.1fdB", it) }
                ) { v -> viewModel.updateParams { it.copy(masterGainDb = v) } }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                HardwareTactileButton(
                    label = "AI AUTO-EQ",
                    active = params.aiAutoEqEnabled,
                    style = style,
                    locked = params.rackLocked,
                    modifier = Modifier.weight(1.3f)
                ) { viewModel.updateParams { it.copy(aiAutoEqEnabled = !it.aiAutoEqEnabled) } }

                listOf(
                    BreakawayPreset.Dance to "DANCE",
                    BreakawayPreset.HipHop to "HIPHOP",
                    BreakawayPreset.Rock to "ROCK",
                    BreakawayPreset.Flat to "FLAT"
                ).forEach { (preset, lbl) ->
                    val sel = params.activePreset == preset
                    Box(
                        modifier = Modifier
                            .weight(0.85f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (sel) style.accentPrimary else style.displayBg.copy(alpha = 0.7f))
                            .border(0.8.dp, if (sel) style.accentPrimary else style.textMuted.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                            .clickable(enabled = !params.rackLocked) { viewModel.selectBreakawayPreset(preset) }
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lbl,
                            color = if (sel) Color(0xFF05080E) else Color.White,
                            fontSize = 6.9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }
        }
    }
}

/**
 * Module 4: 3-Way Time Alignment (Sub / Mid / High in 0.00-15.00 ms + cm acoustic distance).
 */
@Composable
fun TimeAlignmentModule(
    params: RackDspParams,
    style: RackSkinStyle,
    index: Int,
    totalCount: Int,
    viewModel: RackViewModel
) {
    RackHardwarePanel(style = style) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RackModuleReorderHeader(
                moduleId = RackModuleId.TIME_ALIGNMENT,
                index = index,
                totalCount = totalCount,
                style = style,
                locked = params.rackLocked,
                trailingBadge = "34.3 cm/ms",
                onMoveUp = { viewModel.moveModule(index, index - 1) },
                onMoveDown = { viewModel.moveModule(index, index + 1) }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ProAudioKnob(
                        label = "DELAY SUB",
                        value = params.delaySubMs,
                        min = 0f, max = 15f, defaultValue = 0f,
                        style = style, sizeDp = 50.dp, step = 0.1f,
                        fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                        formatValue = { String.format(Locale.US, "%.2fms", it) }
                    ) { v -> viewModel.updateParams { it.copy(delaySubMs = v) } }
                    Text(
                        text = String.format(Locale.US, "%.1f cm", params.delaySubMs * 34.3f),
                        color = style.accentPrimary,
                        fontSize = 7.2.sp,
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum")
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ProAudioKnob(
                        label = "DELAY MID",
                        value = params.delayMidMs,
                        min = 0f, max = 15f, defaultValue = 1.15f,
                        style = style, sizeDp = 50.dp, step = 0.1f,
                        fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                        formatValue = { String.format(Locale.US, "%.2fms", it) }
                    ) { v -> viewModel.updateParams { it.copy(delayMidMs = v) } }
                    Text(
                        text = String.format(Locale.US, "%.1f cm", params.delayMidMs * 34.3f),
                        color = style.accentPrimary,
                        fontSize = 7.2.sp,
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum")
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ProAudioKnob(
                        label = "DELAY HIGH",
                        value = params.delayHighMs,
                        min = 0f, max = 15f, defaultValue = 2.40f,
                        style = style, sizeDp = 50.dp, step = 0.1f,
                        fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                        formatValue = { String.format(Locale.US, "%.2fms", it) }
                    ) { v -> viewModel.updateParams { it.copy(delayHighMs = v) } }
                    Text(
                        text = String.format(Locale.US, "%.1f cm", params.delayHighMs * 34.3f),
                        color = style.accentPrimary,
                        fontSize = 7.2.sp,
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum")
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.width(92.dp)) {
                    HardwareTactileButton(
                        label = "CAR FRONT",
                        active = params.delayHighMs > 1.5f,
                        style = style,
                        locked = params.rackLocked,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        viewModel.updateParams {
                            it.copy(delaySubMs = 0.00f, delayMidMs = 1.45f, delayHighMs = 2.85f)
                        }
                    }
                    HardwareTactileButton(
                        label = "ZERO 0.0ms",
                        active = params.delaySubMs == 0f && params.delayMidMs == 0f && params.delayHighMs == 0f,
                        style = style,
                        locked = params.rackLocked,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        viewModel.updateParams {
                            it.copy(delaySubMs = 0f, delayMidMs = 0f, delayHighMs = 0f)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Module 5: Megamix AGC + AI Brickwall Limiter + Subsonic 20-35 Hz HPF + Real Ballistics GR Meter.
 */
@Composable
fun AgcBrickwallModule(
    params: RackDspParams,
    telemetryProvider: () -> DspTelemetry,
    style: RackSkinStyle,
    visualSleepMode: Boolean,
    index: Int,
    totalCount: Int,
    viewModel: RackViewModel
) {
    var frameTick by remember { mutableLongStateOf(0L) }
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

    val telNow = telemetryProvider()
    RackHardwarePanel(style = style) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RackModuleReorderHeader(
                moduleId = RackModuleId.AGC_BRICKWALL,
                index = index,
                totalCount = totalCount,
                style = style,
                locked = params.rackLocked,
                trailingBadge = String.format(Locale.US, "%.1f LUFS • GR %.1fdB", telNow.megamixLufs, telNow.aiGainReductionDb),
                onMoveUp = { viewModel.moveModule(index, index - 1) },
                onMoveDown = { viewModel.moveModule(index, index + 1) }
            )

            // Real-time Gain Reduction Ballistics Strip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(style.displayBg)
                    .border(0.8.dp, style.displayBorder.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 3.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { }
                ) {
                    val t = frameTick
                    if (t == -1L) return@Canvas
                    val tel = telemetryProvider()
                    val grNorm = (tel.aiGainReductionDb / 14f).coerceIn(0f, 1f)
                    val segs = 28
                    val segW = size.width / segs
                    val lit = (grNorm * segs).toInt()
                    for (s in 0 until segs) {
                        val revIdx = segs - 1 - s
                        val on = s < lit
                        val col = when {
                            s > 18 -> if (on) style.ledClip else Color(0xFF280B12)
                            s > 10 -> if (on) style.meterWarn else Color(0xFF261E09)
                            else -> if (on) style.accentPrimary else Color(0xFF0A1D24)
                        }
                        drawRoundRect(
                            color = col,
                            topLeft = Offset(revIdx * segW + 1f, 0f),
                            size = Size((segW - 2f).coerceAtLeast(2f), size.height),
                            cornerRadius = CornerRadius(1.5f, 1.5f)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProAudioKnob(
                    label = "AGC TARGET",
                    value = params.megamixTargetLufs,
                    min = -18f, max = -6f, defaultValue = -12f,
                    style = style, sizeDp = 46.dp, step = 0.5f,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { String.format(Locale.US, "%.1f", it) }
                ) { v -> viewModel.updateParams { it.copy(megamixTargetLufs = v) } }

                ProAudioKnob(
                    label = "AGC SPEED",
                    value = params.megamixSpeed,
                    min = 0f, max = 100f, defaultValue = 50f,
                    style = style, sizeDp = 46.dp,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { "${it.toInt()}%" }
                ) { v -> viewModel.updateParams { it.copy(megamixSpeed = v) } }

                ProAudioKnob(
                    label = "LIM THRESH",
                    value = params.aiThresholdDb,
                    min = -18f, max = -0.3f, defaultValue = -6.5f,
                    style = style, sizeDp = 46.dp, step = 0.5f,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { String.format(Locale.US, "%.1fdB", it) }
                ) { v -> viewModel.updateParams { it.copy(aiThresholdDb = v) } }

                ProAudioKnob(
                    label = "CEILING",
                    value = params.aiCeilingDb,
                    min = -3.0f, max = -0.1f, defaultValue = -0.3f,
                    style = style, sizeDp = 46.dp, step = 0.1f,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { String.format(Locale.US, "%.1f", it) }
                ) { v -> viewModel.updateParams { it.copy(aiCeilingDb = v) } }

                ProAudioKnob(
                    label = "SUBSONIC",
                    value = params.pfmCutoffHz,
                    min = 20f, max = 35f, defaultValue = 28f,
                    style = style, sizeDp = 46.dp, step = 1f,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { "${it.toInt()}Hz" }
                ) { v -> viewModel.updateParams { it.copy(pfmCutoffHz = v) } }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                HardwareTactileButton(
                    label = "MEGAMIX AGC",
                    active = params.megamixAgcEnabled,
                    style = style,
                    locked = params.rackLocked,
                    modifier = Modifier.weight(1f)
                ) { viewModel.updateParams { it.copy(megamixAgcEnabled = !it.megamixAgcEnabled) } }

                HardwareTactileButton(
                    label = "AI LIMITER",
                    active = params.aiLimiterEnabled,
                    style = style,
                    locked = params.rackLocked,
                    modifier = Modifier.weight(1f)
                ) { viewModel.updateParams { it.copy(aiLimiterEnabled = !it.aiLimiterEnabled) } }

                HardwareTactileButton(
                    label = "BRICKWALL",
                    active = params.drLimiterEnabled,
                    style = style,
                    locked = params.rackLocked,
                    modifier = Modifier.weight(1f)
                ) { viewModel.updateParams { it.copy(drLimiterEnabled = !it.drLimiterEnabled) } }
            }
        }
    }
}
