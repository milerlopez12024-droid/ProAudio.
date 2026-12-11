package com.proaudiorack.dsp.ui

import android.app.Application
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.proaudiorack.dsp.capture.PlaybackCaptureFallbackService
import com.proaudiorack.dsp.capture.ShizukuAudioCaptureManager
import com.proaudiorack.dsp.engine.BreakawayPreset
import com.proaudiorack.dsp.engine.CaptureRouteMode
import com.proaudiorack.dsp.engine.DspTelemetry
import com.proaudiorack.dsp.engine.LocalAudioTrack
import com.proaudiorack.dsp.engine.OfflineDspExporter
import com.proaudiorack.dsp.engine.OutputProfile
import com.proaudiorack.dsp.engine.OutputRoute
import com.proaudiorack.dsp.engine.PhysicalAudioHardware
import com.proaudiorack.dsp.engine.RackDspEngine
import com.proaudiorack.dsp.engine.RackDspParams
import com.proaudiorack.dsp.engine.RackSide
import com.proaudiorack.dsp.engine.RackSkin
import com.proaudiorack.dsp.engine.TelemetrySuiteMode
import com.proaudiorack.dsp.engine.TestSignalMode
import com.proaudiorack.dsp.player.LocalMusicPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

@OptIn(UnstableApi::class)
class RackViewModel(application: Application) : AndroidViewModel(application) {

    val dspEngine = RackDspEngine(48000f)
    val localPlayer = LocalMusicPlayer(application, dspEngine)
    val shizukuManager = ShizukuAudioCaptureManager(application, dspEngine)
    val offlineExporter = OfflineDspExporter(application)

    private val _params = MutableStateFlow(RackDspParams())
    val params: StateFlow<RackDspParams> = _params.asStateFlow()

    private val _telemetry = MutableStateFlow(DspTelemetry())
    val telemetry: StateFlow<DspTelemetry> = _telemetry.asStateFlow()

    private val _clipMemoryActive = MutableStateFlow(false)
    val clipMemoryActive: StateFlow<Boolean> = _clipMemoryActive.asStateFlow()
    private var clipHoldUntilMs = 0L

    private val _tracks = MutableStateFlow<List<LocalAudioTrack>>(emptyList())
    val tracks: StateFlow<List<LocalAudioTrack>> = _tracks.asStateFlow()

    private val _currentTrack = MutableStateFlow<LocalAudioTrack?>(null)
    val currentTrack: StateFlow<LocalAudioTrack?> = _currentTrack.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _captureRoute = MutableStateFlow(CaptureRouteMode.LOCAL_PLAYER)
    val captureRoute: StateFlow<CaptureRouteMode> = _captureRoute.asStateFlow()

    val isShizukuAvailable: StateFlow<Boolean> = shizukuManager.isShizukuAvailable
    val isShizukuAuthorized: StateFlow<Boolean> = shizukuManager.isShizukuAuthorized
    val isShizukuCapturing: StateFlow<Boolean> = shizukuManager.isCapturing
    val isFallbackCapturing: StateFlow<Boolean> = PlaybackCaptureFallbackService.isCapturingFlow
    val isOfflineExporting: StateFlow<Boolean> = offlineExporter.isExporting
    val offlineProgressPct: StateFlow<Int> = offlineExporter.progressPct

    private var testSignalJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (_params.value.activeTestSignal == TestSignalMode.NONE) {
                _isPlaying.value = isPlaying
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                playNextTrack()
            }
        }
    }

    init {
        PlaybackCaptureFallbackService.sharedDspEngine = dspEngine
        dspEngine.updateParams(_params.value)
        shizukuManager.register()
        localPlayer.exoPlayer.addListener(playerListener)

        viewModelScope.launch {
            while (isActive) {
                val tel = dspEngine.latestTelemetry
                _telemetry.value = tel
                val now = System.currentTimeMillis()
                if (tel.clippingDetected) {
                    clipHoldUntilMs = now + 2000L
                    _clipMemoryActive.value = true
                } else if (_clipMemoryActive.value && now > clipHoldUntilMs) {
                    _clipMemoryActive.value = false
                }

                if (_params.value.activeTestSignal == TestSignalMode.NONE && _currentTrack.value != null) {
                    val pos = localPlayer.exoPlayer.currentPosition.coerceAtLeast(0L)
                    val dur = localPlayer.exoPlayer.duration.coerceAtLeast(_currentTrack.value?.durationMs ?: 0L)
                    _positionMs.value = pos
                    _durationMs.value = dur
                }
                delay(if (_params.value.visualSleepMode) 250L else 16L)
            }
        }
    }

    fun updateParams(transform: (RackDspParams) -> RackDspParams) {
        val next = transform(_params.value)
        _params.value = next
        dspEngine.updateParams(next)
    }

    fun setRackSkin(skin: RackSkin) = updateParams { it.copy(rackSkin = skin) }
    fun setActiveSide(side: RackSide) = updateParams { it.copy(activeSide = side) }
    fun setTelemetryMode(mode: TelemetrySuiteMode) = updateParams { it.copy(telemetryMode = mode) }
    fun toggleVisualSleepMode() = updateParams { it.copy(visualSleepMode = !it.visualSleepMode) }
    fun toggleRackLock() = updateParams { it.copy(rackLocked = !it.rackLocked) }
    fun toggleAlwaysOnCarMode() = updateParams { it.copy(alwaysOnCarMode = !it.alwaysOnCarMode) }
    fun toggleFineTuneMode() = updateParams { it.copy(fineTuneMode = !it.fineTuneMode) }
    fun toggleGlobalBypassAb() = updateParams { it.copy(globalBypassAb = !it.globalBypassAb) }
    fun toggleAutoGainMatch() = updateParams { it.copy(autoGainMatch = !it.autoGainMatch) }
    fun toggleBbeEnabled() = updateParams { it.copy(isBbeEnabled = !it.isBbeEnabled) }

    fun resetClipMemory() {
        clipHoldUntilMs = 0L
        _clipMemoryActive.value = false
    }

    fun calibrateAutoHeadroom() {
        val tel = dspEngine.latestTelemetry
        val pk = max(tel.outputPeakL, tel.outputPeakR).coerceAtLeast(0.05f)
        val curDb = 20f * log10(pk)
        val neededTrim = (-6.0f - curDb).coerceIn(-12f, 4f)
        updateParams { it.copy(headroomTrimDb = neededTrim) }
    }

    fun moveModule(fromIdx: Int, toIdx: Int) {
        val cur = _params.value.moduleOrder.toMutableList()
        if (fromIdx !in cur.indices || toIdx !in cur.indices || fromIdx == toIdx) return
        val item = cur.removeAt(fromIdx)
        cur.add(toIdx, item)
        updateParams { it.copy(moduleOrder = cur) }
    }

    fun updatePeqNode(index: Int, freqHz: Float, gainDb: Float) {
        if (index !in 0..4) return
        updateParams { p ->
            val nf = p.peqFreqs.toMutableList()
            val ng = p.peqGainsDb.toMutableList()
            nf[index] = freqHz.coerceIn(25f, 18000f)
            ng[index] = gainDb.coerceIn(-12f, 12f)
            p.copy(peqFreqs = nf, peqGainsDb = ng)
        }
    }

    fun setOutputProfile(profile: OutputProfile) {
        when (profile) {
            OutputProfile.HEADPHONES -> updateParams {
                it.copy(
                    outputProfile = profile,
                    pfmCutoffHz = 24f,
                    subMonoSumEnabled = false,
                    delaySubMs = 0f,
                    delayMidMs = 0f,
                    delayHighMs = 0f,
                    bassDb = 2.0f,
                    trebleDb = 2.0f,
                    aiCeilingDb = -0.5f
                )
            }
            OutputProfile.PHONE_SPEAKER -> updateParams {
                it.copy(
                    outputProfile = profile,
                    pfmCutoffHz = 35f,
                    subMonoSumEnabled = true,
                    delaySubMs = 0f,
                    delayMidMs = 0.25f,
                    delayHighMs = 0.40f,
                    bassDb = 1.0f,
                    trebleDb = 3.5f,
                    aiCeilingDb = -0.8f
                )
            }
            OutputProfile.CAR_3WAY -> updateParams {
                it.copy(
                    outputProfile = profile,
                    pfmCutoffHz = 28f,
                    subMonoSumEnabled = true,
                    delaySubMs = 0.00f,
                    delayMidMs = 1.45f,
                    delayHighMs = 2.85f,
                    bassDb = 3.5f,
                    trebleDb = 2.5f,
                    aiCeilingDb = -0.3f
                )
            }
        }
    }

    fun onHardwareDeviceChanged(hw: PhysicalAudioHardware) {
        if (_params.value.detectedHardware == hw) return
        dspEngine.triggerTransientProtection(200)
        val autoProf = when (hw) {
            PhysicalAudioHardware.SPEAKER -> OutputProfile.PHONE_SPEAKER
            PhysicalAudioHardware.BLUETOOTH -> OutputProfile.CAR_3WAY
            PhysicalAudioHardware.WIRED_JACK, PhysicalAudioHardware.USB_DAC -> OutputProfile.HEADPHONES
        }
        updateParams { it.copy(detectedHardware = hw) }
        setOutputProfile(autoProf)
    }

    fun selectBreakawayPreset(preset: BreakawayPreset) {
        val curve = when (preset) {
            BreakawayPreset.Dance -> listOf(
                5.5f, 6.0f, 6.5f, 5.5f, 4.5f, 3.0f, 1.5f, 0.5f, 0.0f, -0.5f,
                -1.0f, -0.5f, 0.0f, 0.5f, 1.0f, 1.5f, 2.0f, 2.5f, 3.0f, 3.5f,
                4.0f, 4.5f, 4.5f, 5.0f, 5.5f, 6.0f, 6.5f, 6.0f, 5.0f, 4.0f, 3.0f
            )
            BreakawayPreset.Rock -> listOf(
                4.0f, 4.5f, 4.0f, 3.0f, 2.0f, 1.0f, 0.5f, -0.5f, -1.5f, -2.0f,
                -1.5f, -1.0f, 0.0f, 1.0f, 2.0f, 2.5f, 2.0f, 1.5f, 2.0f, 3.0f,
                3.5f, 4.0f, 4.5f, 5.0f, 4.5f, 4.0f, 3.5f, 3.0f, 2.5f, 2.0f, 1.5f
            )
            BreakawayPreset.HipHop -> listOf(
                6.5f, 7.5f, 8.0f, 7.0f, 5.5f, 4.0f, 2.0f, 0.5f, 0.0f, -1.0f,
                -1.5f, -1.0f, -0.5f, 0.0f, 0.5f, 1.0f, 1.5f, 1.5f, 2.0f, 2.5f,
                3.0f, 3.5f, 3.5f, 4.0f, 4.5f, 4.0f, 3.5f, 3.0f, 2.5f, 2.0f, 1.5f
            )
            BreakawayPreset.Flat -> List(31) { 0f }
            BreakawayPreset.Normal -> listOf(
                1.5f, 2.0f, 2.0f, 1.5f, 1.0f, 0.5f, 0.5f, 0.0f, 0.0f, 0.0f,
                0.0f, 0.0f, 0.0f, 0.5f, 0.5f, 1.0f, 1.0f, 1.0f, 1.5f, 1.5f,
                1.5f, 2.0f, 2.0f, 2.0f, 1.5f, 1.5f, 1.5f, 1.0f, 1.0f, 0.5f, 0.5f
            )
            BreakawayPreset.Pop -> listOf(
                2.5f, 3.0f, 3.5f, 3.0f, 2.0f, 1.0f, 0.0f, -0.5f, -0.5f, 0.0f,
                0.5f, 1.0f, 1.5f, 2.0f, 2.5f, 2.5f, 2.0f, 1.5f, 2.0f, 2.5f,
                3.0f, 3.5f, 4.0f, 4.5f, 4.5f, 4.0f, 3.5f, 3.0f, 2.5f, 2.0f, 1.5f
            )
        }
        val paramsArr = when (preset) {
            BreakawayPreset.Dance -> floatArrayOf(3.5f, 0.0f, 3.0f, 68f, 64f)
            BreakawayPreset.Rock -> floatArrayOf(2.5f, -1.0f, 3.5f, 60f, 50f)
            BreakawayPreset.HipHop -> floatArrayOf(5.5f, 0.5f, 2.0f, 55f, 78f)
            BreakawayPreset.Flat -> floatArrayOf(0.0f, 0.0f, 0.0f, 35f, 35f)
            BreakawayPreset.Normal -> floatArrayOf(1.5f, 0.5f, 1.5f, 50f, 48f)
            BreakawayPreset.Pop -> floatArrayOf(2.0f, 1.5f, 2.5f, 62f, 52f)
        }
        updateParams {
            it.copy(
                activePreset = preset,
                geqBandsLeft = curve,
                geqBandsRight = curve,
                bassDb = paramsArr[0],
                midDb = paramsArr[1],
                trebleDb = paramsArr[2],
                bbeProcess = paramsArr[3],
                bbeLoContour = paramsArr[4],
                bbeChannelALoContour = paramsArr[4],
                bbeChannelAProcess = paramsArr[3],
                bbeChannelBLoContour = paramsArr[4],
                bbeChannelBProcess = paramsArr[3]
            )
        }
    }

    fun scanLibrary() {
        viewModelScope.launch {
            val found = localPlayer.scanLocalAudioReadOnly()
            _tracks.value = found
            if (_currentTrack.value == null && found.isNotEmpty()) {
                _currentTrack.value = found.first()
                _durationMs.value = found.first().durationMs
            }
        }
    }

    fun playTrack(track: LocalAudioTrack) {
        stopTestSignal()
        _currentTrack.value = track
        _durationMs.value = track.durationMs
        _positionMs.value = 0L
        _captureRoute.value = CaptureRouteMode.LOCAL_PLAYER
        updateParams { it.copy(tvSourceSelected = false, activeTestSignal = TestSignalMode.NONE) }
        localPlayer.playTrack(track)
        _isPlaying.value = true
    }

    fun togglePlayPause() {
        if (_params.value.activeTestSignal != TestSignalMode.NONE) {
            stopTestSignal()
            return
        }
        val player = localPlayer.exoPlayer
        if (_currentTrack.value == null && _tracks.value.isNotEmpty()) {
            playTrack(_tracks.value.first())
            return
        }
        if (player.isPlaying) {
            player.pause()
            _isPlaying.value = false
        } else if (_currentTrack.value != null) {
            player.play()
            _isPlaying.value = true
        } else {
            startTestSignal(TestSignalMode.SUB_BASS_GROOVE)
        }
    }

    fun playNextTrack() {
        val list = _tracks.value
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == _currentTrack.value?.id }
        playTrack(list[(idx + 1).mod(list.size)])
    }

    fun playPrevTrack() {
        val list = _tracks.value
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == _currentTrack.value?.id }
        playTrack(list[(if (idx <= 0) list.size - 1 else idx - 1)])
    }

    fun seekTo(posMs: Long) {
        localPlayer.exoPlayer.seekTo(posMs.coerceAtLeast(0L))
        _positionMs.value = posMs.coerceAtLeast(0L)
    }

    fun startTestSignal(mode: TestSignalMode) {
        if (mode == TestSignalMode.NONE) {
            stopTestSignal()
            return
        }
        localPlayer.exoPlayer.pause()
        stopTestSignal()
        updateParams { it.copy(activeTestSignal = mode, tvSourceSelected = false) }
        _isPlaying.value = true

        testSignalJob = viewModelScope.launch(Dispatchers.Default) {
            val sr = 48000
            val minOut = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    .setBufferSizeInBytes(maxOf(minOut * 2, 4096))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Throwable) {
                null
            }
            if (track == null || track.state != AudioTrack.STATE_INITIALIZED) {
                try { track?.release() } catch (_: Throwable) {}
                return@launch
            }

            dspEngine.ensureSampleRate(sr.toFloat())
            track.play()
            val frames = 512
            val floatBuf = FloatArray(frames * 2)
            val shortBuf = ShortArray(frames * 2)
            var phase1 = 0.0
            var phase2 = 0.0
            var sampleCounter = 0L
            // Simple Voss-like pink noise approximation state
            var b0 = 0f; var b1 = 0f; var b2 = 0f

            try {
                while (isActive && _params.value.activeTestSignal == mode) {
                    val sineFreq = _params.value.calibrationSineHz.coerceIn(20f, 20000f).toDouble()
                    for (i in 0 until frames) {
                        val tSec = sampleCounter.toDouble() / sr
                        val sample = when (mode) {
                            TestSignalMode.SUB_BASS_GROOVE -> {
                                val beat = (tSec * 2.0) % 1.0
                                val env = if (beat < 0.35) 1.0 - beat * 2.2 else 0.18
                                phase1 += 2.0 * PI * 42.0 / sr
                                phase2 += 2.0 * PI * 126.0 / sr
                                ((sin(phase1) * 0.55 + sin(phase2) * 0.25) * env).toFloat()
                            }
                            TestSignalMode.DANCE_CLUB -> {
                                val kick = ((tSec * 2.1) % 1.0)
                                val kFreq = 110.0 - 68.0 * kick.coerceAtMost(0.2) * 5.0
                                phase1 += 2.0 * PI * kFreq / sr
                                phase2 += 2.0 * PI * 440.0 / sr
                                (sin(phase1) * 0.5 + sin(phase2) * 0.15 + (Random.nextFloat() - 0.5f) * 0.06).toFloat()
                            }
                            TestSignalMode.SUB_SWEEP -> {
                                val cyc = (tSec % 4.0) / 4.0
                                val freq = 20.0 * Math.pow(1000.0, cyc) // 20Hz..20kHz log sweep
                                phase1 += 2.0 * PI * freq / sr
                                (sin(phase1) * 0.45).toFloat()
                            }
                            TestSignalMode.PINK_NOISE -> {
                                val white = Random.nextFloat() * 2f - 1f
                                b0 = 0.99765f * b0 + white * 0.0990460f
                                b1 = 0.96300f * b1 + white * 0.2965164f
                                b2 = 0.57000f * b2 + white * 1.0526913f
                                ((b0 + b1 + b2 + white * 0.1848f) * 0.12f).coerceIn(-0.6f, 0.6f)
                            }
                            TestSignalMode.SINE -> {
                                phase1 += 2.0 * PI * sineFreq / sr
                                (sin(phase1) * 0.52).toFloat()
                            }
                            TestSignalMode.NONE -> 0f
                        }
                        floatBuf[i * 2] = sample
                        floatBuf[i * 2 + 1] = sample
                        sampleCounter++
                    }
                    dspEngine.processBlock(floatBuf, frames, isLocalMedia3 = true)
                    for (s in 0 until frames * 2) {
                        shortBuf[s] = (floatBuf[s].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    }
                    track.write(shortBuf, 0, shortBuf.size, AudioTrack.WRITE_BLOCKING)
                }
            } catch (_: Throwable) {
            } finally {
                try { track.stop() } catch (_: Throwable) {}
                try { track.release() } catch (_: Throwable) {}
            }
        }
    }

    fun stopTestSignal() {
        testSignalJob?.cancel()
        testSignalJob = null
        if (_params.value.activeTestSignal != TestSignalMode.NONE) {
            updateParams { it.copy(activeTestSignal = TestSignalMode.NONE) }
        }
        if (!localPlayer.exoPlayer.isPlaying) {
            _isPlaying.value = false
        }
    }

    fun setOutputRoute(route: OutputRoute) {
        val isTv = route == OutputRoute.TV_LG
        updateParams {
            it.copy(
                outputRoute = route,
                lgTvModeEnabled = isTv,
                tvSourceSelected = isTv
            )
        }
        shizukuManager.setLowLatencyMode(isTv && _params.value.lgTvUltraLowLatency)
        PlaybackCaptureFallbackService.updateLowLatencyMode(isTv && _params.value.lgTvUltraLowLatency)
    }

    fun setLgTvMode(enabled: Boolean) {
        updateParams {
            it.copy(
                lgTvModeEnabled = enabled,
                tvSourceSelected = enabled,
                outputRoute = if (enabled) OutputRoute.TV_LG else OutputRoute.SPEAKER
            )
        }
        shizukuManager.setLowLatencyMode(enabled && _params.value.lgTvUltraLowLatency)
        PlaybackCaptureFallbackService.updateLowLatencyMode(enabled && _params.value.lgTvUltraLowLatency)
    }

    fun setLgTvUltraLowLatency(enabled: Boolean) {
        updateParams { it.copy(lgTvUltraLowLatency = enabled) }
        val activeLowLat = _params.value.lgTvModeEnabled && enabled
        shizukuManager.setLowLatencyMode(activeLowLat)
        PlaybackCaptureFallbackService.updateLowLatencyMode(activeLowLat)
    }

    fun toggleGlobalDsp() = updateParams { it.copy(globalDspEnabled = !it.globalDspEnabled) }

    fun activateShizukuCapture() {
        _captureRoute.value = CaptureRouteMode.SHIZUKU_ELEVATED
        shizukuManager.requestPermissionOrBind()
    }

    fun stopAllGlobalCapture() {
        shizukuManager.stopCapture()
        val stopIntent = Intent(getApplication(), PlaybackCaptureFallbackService::class.java).apply {
            action = PlaybackCaptureFallbackService.ACTION_STOP
        }
        getApplication<Application>().startService(stopIntent)
        _captureRoute.value = CaptureRouteMode.LOCAL_PLAYER
    }

    fun startFallbackService(resultCode: Int, data: Intent) {
        PlaybackCaptureFallbackService.sharedDspEngine = dspEngine
        _captureRoute.value = CaptureRouteMode.MEDIA_PROJECTION_FALLBACK
        val svcIntent = Intent(getApplication(), PlaybackCaptureFallbackService::class.java).apply {
            putExtra(PlaybackCaptureFallbackService.EXTRA_RESULT_CODE, resultCode)
            putExtra(PlaybackCaptureFallbackService.EXTRA_RESULT_DATA, data)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getApplication<Application>().startForegroundService(svcIntent)
        } else {
            getApplication<Application>().startService(svcIntent)
        }
    }

    fun exportTrackOffline(uri: Uri, suggestedTitle: String? = null) {
        offlineExporter.startExport(viewModelScope, uri, _params.value, suggestedTitle)
    }

    fun exportCurrentTrackOffline() {
        val track = _currentTrack.value ?: return
        offlineExporter.startExport(viewModelScope, track.contentUri, _params.value, track.title)
    }

    fun cancelOfflineExport() = offlineExporter.cancelExport()

    override fun onCleared() {
        stopTestSignal()
        shizukuManager.unregister()
        localPlayer.exoPlayer.removeListener(playerListener)
        localPlayer.release()
        super.onCleared()
    }
}
