package com.proaudiorack.dsp.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.proaudiorack.dsp.engine.OutputProfile
import com.proaudiorack.dsp.engine.OutputRoute
import com.proaudiorack.dsp.engine.RackDspParams
import com.proaudiorack.dsp.engine.RackModuleId
import com.proaudiorack.dsp.engine.RackSide
import com.proaudiorack.dsp.engine.TestSignalMode
import java.util.Locale
import kotlin.math.max

@Composable
fun AudioRackScreen(
    viewModel: RackViewModel,
    onRequestMediaProjection: () -> Unit,
    onRequestExportFilePick: () -> Unit
) {
    val params by viewModel.params.collectAsState()
    val telemetry by viewModel.telemetry.collectAsState()
    val clipMemory by viewModel.clipMemoryActive.collectAsState()
    val tracks by viewModel.tracks.collectAsState()
    val currentTrack by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()

    var drawerOpen by remember { mutableStateOf(false) }
    var skinsOpen by remember { mutableStateOf(false) }
    var calibOpen by remember { mutableStateOf(false) }

    val skinStyle = rememberAnimatedSkinStyle(params.rackSkin)
    val dimAlpha = if (params.alwaysOnCarMode && params.activeSide == RackSide.LADO_1) 0.78f else 1f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(skinStyle.rackBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // MASTER TOP BAR (Profiles, A/B Bypass + Auto-Gain Match, Clip LED, Voltmeter, Lock, Car/Studio Always-On, Skins)
            TopMasterControlBar(
                params = params,
                telemetryProvider = { telemetry },
                clipMemory = clipMemory,
                style = skinStyle,
                calibOpen = calibOpen,
                onOpenDrawer = { drawerOpen = true },
                onOpenSkins = { skinsOpen = true },
                onToggleCalib = { calibOpen = !calibOpen },
                viewModel = viewModel
            )

            // Hideable Calibration Signal Generator (Sine 20Hz-20kHz, Sweep, Pink Noise, Groove)
            AnimatedVisibility(visible = calibOpen) {
                CalibrationGeneratorBar(
                    params = params,
                    style = skinStyle,
                    viewModel = viewModel
                )
            }

            if (params.activeSide == RackSide.LADO_1) {
                // 20.5:9 Ergonomic Portrait Body with Dual IN/OUT 19" Rail Gain Staging Meters
                Row(modifier = Modifier.fillMaxSize()) {
                    RackRailWithMeter(
                        label = "IN",
                        levelProvider = { max(telemetry.inputPeakL, telemetry.inputPeakR) },
                        style = skinStyle,
                        visualSleepMode = params.visualSleepMode
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 5.dp, vertical = 6.dp)
                            .alpha(dimAlpha),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        // Telemetry Visual Suite stays full 1.0f luminance in Always-On Car Mode
                        TelemetryVisualSuitePanel(
                            telemetryProvider = { telemetry },
                            mode = params.telemetryMode,
                            style = skinStyle,
                            visualSleepMode = params.visualSleepMode,
                            onSelectMode = { viewModel.setTelemetryMode(it) }
                        )

                        // Reorderable DSP Rack Modules
                        params.moduleOrder.forEachIndexed { idx, modId ->
                            when (modId) {
                                RackModuleId.SUB_RESTORER -> SubHarmonicPhaseModule(
                                    params = params,
                                    telemetryProvider = { telemetry },
                                    style = skinStyle,
                                    index = idx,
                                    totalCount = params.moduleOrder.size,
                                    viewModel = viewModel
                                )
                                RackModuleId.SONIC_MAXIMIZER -> SonicMaximizerModule(
                                    params = params,
                                    telemetryProvider = { telemetry },
                                    style = skinStyle,
                                    index = idx,
                                    totalCount = params.moduleOrder.size,
                                    viewModel = viewModel
                                )
                                RackModuleId.PARAMETRIC_AI_EQ -> ParametricAiEqModule(
                                    params = params,
                                    telemetryProvider = { telemetry },
                                    style = skinStyle,
                                    index = idx,
                                    totalCount = params.moduleOrder.size,
                                    viewModel = viewModel
                                )
                                RackModuleId.TIME_ALIGNMENT -> TimeAlignmentModule(
                                    params = params,
                                    style = skinStyle,
                                    index = idx,
                                    totalCount = params.moduleOrder.size,
                                    viewModel = viewModel
                                )
                                RackModuleId.AGC_BRICKWALL -> AgcBrickwallModule(
                                    params = params,
                                    telemetryProvider = { telemetry },
                                    style = skinStyle,
                                    visualSleepMode = params.visualSleepMode,
                                    index = idx,
                                    totalCount = params.moduleOrder.size,
                                    viewModel = viewModel
                                )
                            }
                        }

                        // Compact Mini Player Transport Strip on Lado 1 for single-thumb Car/Studio control
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(skinStyle.displayBg)
                                .border(0.9.dp, skinStyle.accentPrimary.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentTrack?.title ?: if (tracks.isEmpty()) "Presiona Play o Lado 2" else tracks.first().title,
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${params.detectedHardware.label} • ${params.outputProfile.label}",
                                    color = skinStyle.accentPrimary,
                                    fontSize = 7.4.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { viewModel.playPrevTrack() }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Anterior", tint = Color.White)
                                }
                                IconButton(
                                    onClick = { viewModel.togglePlayPause() },
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(skinStyle.accentPrimary)
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = "Play/Pause",
                                        tint = Color(0xFF05080E)
                                    )
                                }
                                IconButton(onClick = { viewModel.playNextTrack() }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Rounded.SkipNext, contentDescription = "Siguiente", tint = Color.White)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }

                    RackRailWithMeter(
                        label = "OUT",
                        levelProvider = { max(telemetry.outputPeakL, telemetry.outputPeakR) },
                        style = skinStyle,
                        visualSleepMode = params.visualSleepMode
                    )
                }
            } else {
                // LADO 2 • CONTROLES (Crimson Studio Finish: Media3 Player, LG TV ThinQ, Shizuku, Offline AAC Export)
                Side2ControlsFace(
                    viewModel = viewModel,
                    style = skinStyle,
                    onRequestMediaProjection = onRequestMediaProjection,
                    onRequestExportFilePick = onRequestExportFilePick
                )
            }
        }

        if (drawerOpen) {
            SideDrawerSheet(
                viewModel = viewModel,
                onOpenSkinsGallery = {
                    drawerOpen = false
                    skinsOpen = true
                },
                onClose = { drawerOpen = false },
                onRequestMediaProjection = onRequestMediaProjection,
                onRequestExportFilePick = onRequestExportFilePick
            )
        }

        if (skinsOpen) {
            SkinsGallerySheet(
                currentSkin = params.rackSkin,
                onSelectSkin = { viewModel.setRackSkin(it) },
                onClose = { skinsOpen = false }
            )
        }
    }
}

@Composable
private fun TopMasterControlBar(
    params: RackDspParams,
    telemetryProvider: () -> com.proaudiorack.dsp.engine.DspTelemetry,
    clipMemory: Boolean,
    style: RackSkinStyle,
    calibOpen: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenSkins: () -> Unit,
    onToggleCalib: () -> Unit,
    viewModel: RackViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xFF070B12), Color(0xFF0F172A))))
            .border(0.8.dp, style.accentPrimary.copy(alpha = 0.45f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Row 1: Branding + Hardware Badge + Voltmeter + Clipping LED + Quick Icons
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(onClick = onOpenDrawer, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Menu, contentDescription = "Menú", tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Column {
                    Text(
                        text = "BY. JESÚS CAZARES.",
                        color = style.accentPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "HW: ${params.detectedHardware.label}",
                        color = Color(0xFF94A3B8),
                        fontSize = 7.2.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                // Clipping LED w/ 2s latch & tap-to-reset
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (clipMemory) style.ledClip else Color(0xFF1E1115))
                        .border(0.8.dp, if (clipMemory) Color.White else Color(0xFF7F1D1D), RoundedCornerShape(4.dp))
                        .clickable { viewModel.resetClipMemory() }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "CLIP",
                        color = if (clipMemory) Color.White else Color(0xFFFCA5A5),
                        fontSize = 7.4.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                // Dynamic Car Audio Voltmeter
                CarAudioVoltmeterBadge(voltageProvider = { telemetryProvider().simulatedVoltage }, style = style)

                // Rack Lock (Candado)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (params.rackLocked) Color(0xFF7C2D12) else Color(0xFF1E293B))
                        .border(0.8.dp, if (params.rackLocked) Color(0xFFF59E0B) else Color(0xFF475569), RoundedCornerShape(4.dp))
                        .clickable { viewModel.toggleRackLock() }
                        .padding(5.dp)
                ) {
                    Icon(
                        imageVector = if (params.rackLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = "Candado Rack",
                        tint = if (params.rackLocked) Color(0xFFFBBF24) else Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }

                // Skins Gallery Modal (10 Skins)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(style.accentPrimary.copy(alpha = 0.2f))
                        .border(0.8.dp, style.accentPrimary, RoundedCornerShape(4.dp))
                        .clickable { onOpenSkins() }
                        .padding(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = "Skins",
                        tint = style.accentPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Row 2: 3 Quick Output Profiles + Global A/B Bypass + Auto-Gain Match + Fine Tune + Always-On + Side Switch
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutputProfile.entries.forEach { prof ->
                val active = params.outputProfile == prof
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (active) style.accentPrimary else Color(0xFF141B29))
                        .border(0.7.dp, if (active) style.accentPrimary else Color(0xFF334155), RoundedCornerShape(4.dp))
                        .clickable(enabled = !params.rackLocked) { viewModel.setOutputProfile(prof) }
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when (prof) {
                            OutputProfile.HEADPHONES -> "AUDÍFONOS"
                            OutputProfile.PHONE_SPEAKER -> "ALTAVOZ"
                            OutputProfile.CAR_3WAY -> "CAR 3-VÍAS"
                        },
                        color = if (active) Color(0xFF05080E) else Color(0xFFCBD5E1),
                        fontSize = 6.7.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip
                    )
                }
            }

            // Global A/B Bypass
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (params.globalBypassAb) Color(0xFFD97706) else Color(0xFF141B29))
                    .border(0.7.dp, if (params.globalBypassAb) Color(0xFFFBBF24) else Color(0xFF334155), RoundedCornerShape(4.dp))
                    .clickable { viewModel.toggleGlobalBypassAb() }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (params.globalBypassAb) "BYPASS A/B" else "DSP A/B",
                    color = Color.White,
                    fontSize = 6.7.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            // Calibration Generator Toggle
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (calibOpen) style.accentSecondary else Color(0xFF141B29))
                    .border(0.7.dp, if (calibOpen) style.accentSecondary else Color(0xFF334155), RoundedCornerShape(4.dp))
                    .clickable { onToggleCalib() }
                    .padding(horizontal = 5.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = "Calibrador", tint = Color.White, modifier = Modifier.size(12.dp))
            }
        }

        // Row 3: Fine-Tune x0.25 + Auto-Headroom -6dB + Modo Car Always-On + LADO 1 / LADO 2
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HardwareTactileButton(
                label = "FINE x0.25",
                active = params.fineTuneMode,
                style = style,
                modifier = Modifier.weight(0.95f)
            ) { viewModel.toggleFineTuneMode() }

            HardwareTactileButton(
                label = "ALWAYS-ON",
                active = params.alwaysOnCarMode,
                style = style,
                modifier = Modifier.weight(0.95f)
            ) { viewModel.toggleAlwaysOnCarMode() }

            Box(
                modifier = Modifier
                    .weight(0.9f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF131B2B))
                    .border(0.8.dp, style.accentPrimary.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .clickable { viewModel.calibrateAutoHeadroom() }
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "HEADROOM -6dB",
                    color = style.accentPrimary,
                    fontSize = 6.6.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            val isL1 = params.activeSide == RackSide.LADO_1
            Box(
                modifier = Modifier
                    .weight(1.1f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isL1) style.accentPrimary else Color(0xFFDC2626))
                    .clickable {
                        viewModel.setActiveSide(if (isL1) RackSide.LADO_2 else RackSide.LADO_1)
                    }
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isL1) "LADO 1 • DSP" else "LADO 2 • CTRL",
                    color = if (isL1) Color(0xFF05080E) else Color.White,
                    fontSize = 7.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun CalibrationGeneratorBar(
    params: RackDspParams,
    style: RackSkinStyle,
    viewModel: RackViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF090D16))
            .border(0.8.dp, style.accentSecondary.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "GENERADOR DE CALIBRACIÓN (20Hz-20kHz)",
                color = style.accentSecondary,
                fontSize = 8.2.sp,
                fontWeight = FontWeight.ExtraBold
            )
            HardwareTactileButton(
                label = if (params.autoGainMatch) "MATCH A/B: ON" else "MATCH A/B: OFF",
                active = params.autoGainMatch,
                style = style
            ) { viewModel.toggleAutoGainMatch() }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                TestSignalMode.SINE to "SENO",
                TestSignalMode.SUB_SWEEP to "BARRIDO",
                TestSignalMode.PINK_NOISE to "R. ROSA",
                TestSignalMode.SUB_BASS_GROOVE to "SUB",
                TestSignalMode.NONE to "STOP"
            ).forEach { (sig, lbl) ->
                val active = params.activeTestSignal == sig && sig != TestSignalMode.NONE
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (active) style.accentSecondary else Color(0xFF141B29))
                        .border(0.7.dp, if (active) style.accentSecondary else Color(0xFF334155), RoundedCornerShape(4.dp))
                        .clickable { viewModel.startTestSignal(sig) }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(lbl, color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
            }

            if (params.activeTestSignal == TestSignalMode.SINE) {
                ProAudioKnob(
                    label = "FREQ",
                    value = params.calibrationSineHz,
                    min = 20f, max = 20000f, defaultValue = 60f,
                    style = style, sizeDp = 40.dp, step = 5f,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { "${it.toInt()}Hz" }
                ) { v -> viewModel.updateParams { it.copy(calibrationSineHz = v) } }
            }
        }
    }
}

@Composable
private fun Side2ControlsFace(
    viewModel: RackViewModel,
    style: RackSkinStyle,
    onRequestMediaProjection: () -> Unit,
    onRequestExportFilePick: () -> Unit
) {
    val params by viewModel.params.collectAsState()
    val tracks by viewModel.tracks.collectAsState()
    val currentTrack by viewModel.currentTrack.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val posMs by viewModel.positionMs.collectAsState()
    val durMs by viewModel.durationMs.collectAsState()
    val shizukuCap by viewModel.isShizukuCapturing.collectAsState()
    val shizukuAuth by viewModel.isShizukuAuthorized.collectAsState()
    val shizukuAvail by viewModel.isShizukuAvailable.collectAsState()
    val fallbackCap by viewModel.isFallbackCapturing.collectAsState()
    val isExporting by viewModel.isOfflineExporting.collectAsState()
    val exportPct by viewModel.offlineProgressPct.collectAsState()

    val crimson = Color(0xFFFF2A3B)
    val crimsonDark = Color(0xFF991B1B)
    val panelBrush = Brush.verticalGradient(listOf(Color(0xFF21090E), Color(0xFF130508)))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Local Media3 Player Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(panelBrush)
                .border(1.dp, crimson, RoundedCornerShape(8.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("REPRODUCTOR LOCAL (MEDIA3 READ-ONLY)", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF28080E))
                        .border(1.dp, crimson, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = currentTrack?.albumArt
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Cover",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = crimson)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentTrack?.title ?: "Sin pista seleccionada",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentTrack?.artist ?: "${tracks.size} canciones detectadas",
                        color = Color(0xFFFDA4AF),
                        fontSize = 8.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(crimsonDark)
                        .clickable { viewModel.scanLibrary() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text("ESCANEAR", color = Color.White, fontSize = 7.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            Slider(
                value = if (durMs > 0L) (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f,
                onValueChange = { frac -> if (durMs > 0L) viewModel.seekTo((frac * durMs).toLong()) },
                colors = SliderDefaults.colors(
                    thumbColor = crimson,
                    activeTrackColor = crimson,
                    inactiveTrackColor = Color(0xFF450A0A)
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.playPrevTrack() }) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Prev", tint = Color.White)
                }
                IconButton(
                    onClick = { viewModel.togglePlayPause() },
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(crimson)
                ) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White
                    )
                }
                IconButton(onClick = { viewModel.playNextTrack() }) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White)
                }
            }

            if (tracks.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF0E0406))
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    items(tracks) { trk ->
                        val active = trk.id == currentTrack?.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (active) crimsonDark.copy(alpha = 0.55f) else Color.Transparent)
                                .clickable { viewModel.playTrack(trk) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = trk.title,
                                color = if (active) Color.White else Color(0xFFE2E8F0),
                                fontSize = 8.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = trk.folderName,
                                color = Color(0xFFFDA4AF),
                                fontSize = 7.5.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 2. LG TV / ThinQ & Lip-Sync Delay Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(panelBrush)
                .border(1.dp, crimson, RoundedCornerShape(8.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("MODO TV LG / THINQ & LIP-SYNC", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(
                            OutputRoute.SPEAKER to "ALTAVOZ",
                            OutputRoute.BLUETOOTH to "BT",
                            OutputRoute.TV_LG to "TV LG"
                        ).forEach { (r, lbl) ->
                            val act = params.outputRoute == r
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (act) crimson else Color(0xFF1A070B))
                                    .clickable { viewModel.setOutputRoute(r) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lbl, color = Color.White, fontSize = 7.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (params.lgTvUltraLowLatency) crimsonDark else Color(0xFF1A070B))
                            .border(0.8.dp, crimson, RoundedCornerShape(4.dp))
                            .clickable { viewModel.setLgTvUltraLowLatency(!params.lgTvUltraLowLatency) }
                            .padding(vertical = 6.dp, horizontal = 8.dp)
                    ) {
                        Text(
                            text = if (params.lgTvUltraLowLatency) "ULTRA LOW LATENCY: 192 FRAMES" else "BUFFER ESTÁNDAR: 512 FRAMES",
                            color = Color.White,
                            fontSize = 7.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                ProAudioKnob(
                    label = "LIP-SYNC",
                    value = params.lgTvLipSyncMs,
                    min = 0f, max = 250f, defaultValue = 0f,
                    style = style.copy(knobRingActive = crimson, knobPointer = crimson, textPrimary = Color.White, textMuted = Color(0xFFFDA4AF)),
                    sizeDp = 50.dp, step = 1f,
                    fineTuneActive = params.fineTuneMode, locked = params.rackLocked,
                    formatValue = { "${it.toInt()}ms" }
                ) { v -> viewModel.updateParams { it.copy(lgTvLipSyncMs = v) } }
            }
        }

        // 3. Global Audio Shizuku / MediaProjection + Offline AAC Export + Battery Sleep Mode
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(panelBrush)
                .border(1.dp, crimson, RoundedCornerShape(8.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("AUDIO GLOBAL SHIZUKU & EXPORTACIÓN AAC", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (shizukuCap) crimson else Color(0xFF1E080C))
                        .border(0.8.dp, crimson, RoundedCornerShape(5.dp))
                        .clickable { viewModel.activateShizukuCapture() }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when {
                            shizukuCap -> "SHIZUKU ACTIVO"
                            shizukuAuth -> "INICIAR SHIZUKU"
                            shizukuAvail -> "AUTORIZAR SHIZUKU"
                            else -> "SHIZUKU INACTIVO"
                        },
                        color = Color.White,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (fallbackCap) crimson else Color(0xFF1E080C))
                        .border(0.8.dp, crimson, RoundedCornerShape(5.dp))
                        .clickable { onRequestMediaProjection() }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (fallbackCap) "CAPTURA ACTIVA" else "MEDIAPROJECTION",
                        color = Color.White,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (params.globalDspEnabled) crimsonDark else Color(0xFF1E080C))
                        .clickable { viewModel.toggleGlobalDsp() }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (params.globalDspEnabled) "GLOBAL DSP: ON" else "GLOBAL DSP: BYPASS", color = Color.White, fontSize = 7.5.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF1E080C))
                        .border(0.8.dp, Color(0xFF7F1D1D), RoundedCornerShape(5.dp))
                        .clickable { viewModel.stopAllGlobalCapture() }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("DETENER CAPTURA", color = Color(0xFFFCA5A5), fontSize = 7.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(crimsonDark)
                        .clickable(enabled = !isExporting) {
                            if (currentTrack != null) viewModel.exportCurrentTrackOffline() else onRequestExportFilePick()
                        }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isExporting) "EXPORTANDO $exportPct%..." else "EXPORTAR AUDIO PROCESADO (M4A)",
                        color = Color.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (isExporting) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF280507))
                            .border(0.8.dp, crimson, RoundedCornerShape(5.dp))
                            .clickable { viewModel.cancelOfflineExport() }
                            .padding(horizontal = 10.dp, vertical = 9.dp)
                    ) {
                        Text("CANCELAR", color = Color(0xFFFCA5A5), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (params.visualSleepMode) crimsonDark else Color(0xFF1A070B))
                    .border(0.8.dp, crimson.copy(alpha = 0.6f), RoundedCornerShape(5.dp))
                    .clickable { viewModel.toggleVisualSleepMode() }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (params.visualSleepMode) "AHORRO VISUAL ACTIVO (4 FPS)" else "RENDIMIENTO VISUAL MÁXIMO (90/120 FPS)",
                    color = Color.White,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
