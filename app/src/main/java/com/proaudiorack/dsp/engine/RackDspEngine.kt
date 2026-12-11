package com.proaudiorack.dsp.engine

import kotlin.math.*

/**
 * High-performance 48 kHz 32-bit Float Block DSP Engine.
 * Pre-allocates all filter states and delay buffers to ensure zero GC allocations on the audio thread.
 */
class RackDspEngine(initialSampleRate: Float = 48000f) {

    @Volatile
    private var sampleRate: Float = initialSampleRate.coerceIn(22050f, 96000f)

    class Biquad {
        private var b0 = 1f; private var b1 = 0f; private var b2 = 0f
        private var a1 = 0f; private var a2 = 0f
        private var z1L = 0f; private var z2L = 0f
        private var z1R = 0f; private var z2R = 0f

        fun setButterworthHPF(freq: Float, sr: Float) {
            val f = freq.coerceIn(10f, sr * 0.48f)
            val w0 = (2.0 * PI * f / sr)
            val cosW = cos(w0); val sinW = sin(w0)
            val alpha = sinW / sqrt(2.0)
            val a0 = 1.0 + alpha
            b0 = (((1.0 + cosW) * 0.5) / a0).toFloat()
            b1 = (-(1.0 + cosW) / a0).toFloat()
            b2 = (((1.0 + cosW) * 0.5) / a0).toFloat()
            a1 = ((-2.0 * cosW) / a0).toFloat()
            a2 = ((1.0 - alpha) / a0).toFloat()
        }

        fun setButterworthLPF(freq: Float, sr: Float) {
            val f = freq.coerceIn(10f, sr * 0.48f)
            val w0 = (2.0 * PI * f / sr)
            val cosW = cos(w0); val sinW = sin(w0)
            val alpha = sinW / sqrt(2.0)
            val a0 = 1.0 + alpha
            b0 = (((1.0 - cosW) * 0.5) / a0).toFloat()
            b1 = ((1.0 - cosW) / a0).toFloat()
            b2 = (((1.0 - cosW) * 0.5) / a0).toFloat()
            a1 = ((-2.0 * cosW) / a0).toFloat()
            a2 = ((1.0 - alpha) / a0).toFloat()
        }

        fun setBPF(freq: Float, q: Float, sr: Float) {
            val f = freq.coerceIn(15f, sr * 0.45f)
            val w0 = 2.0 * PI * f / sr
            val cosW = cos(w0); val sinW = sin(w0)
            val alpha = sinW / (2.0 * max(0.2f, q))
            val a0 = 1.0 + alpha
            b0 = (alpha / a0).toFloat()
            b1 = 0f
            b2 = (-alpha / a0).toFloat()
            a1 = ((-2.0 * cosW) / a0).toFloat()
            a2 = ((1.0 - alpha) / a0).toFloat()
        }

        fun setPeaking(freq: Float, q: Float, gainDb: Float, sr: Float) {
            if (abs(gainDb) < 0.01f) {
                b0 = 1f; b1 = 0f; b2 = 0f; a1 = 0f; a2 = 0f
                return
            }
            val f = freq.coerceIn(15f, sr * 0.46f)
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * f / sr
            val cosW = cos(w0); val sinW = sin(w0)
            val alpha = sinW / (2.0 * q)
            val a0 = 1.0 + alpha / a
            b0 = ((1.0 + alpha * a) / a0).toFloat()
            b1 = ((-2.0 * cosW) / a0).toFloat()
            b2 = ((1.0 - alpha * a) / a0).toFloat()
            a1 = ((-2.0 * cosW) / a0).toFloat()
            a2 = ((1.0 - alpha / a) / a0).toFloat()
        }

        fun setLowShelf(freq: Float, gainDb: Float, sr: Float) {
            if (abs(gainDb) < 0.01f) {
                b0 = 1f; b1 = 0f; b2 = 0f; a1 = 0f; a2 = 0f
                return
            }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / sr
            val cosW = cos(w0); val sinW = sin(w0)
            val alpha = (sinW / 2.0) * sqrt((a + 1.0 / a) * (1.0 / 0.707 - 1.0) + 2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
            b0 = ((a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)) / a0).toFloat()
            b1 = ((2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)) / a0).toFloat()
            b2 = ((a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)) / a0).toFloat()
            a1 = ((-2.0 * ((a - 1.0) + (a + 1.0) * cosW)) / a0).toFloat()
            a2 = (((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha) / a0).toFloat()
        }

        fun setHighShelf(freq: Float, gainDb: Float, sr: Float) {
            if (abs(gainDb) < 0.01f) {
                b0 = 1f; b1 = 0f; b2 = 0f; a1 = 0f; a2 = 0f
                return
            }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / sr
            val cosW = cos(w0); val sinW = sin(w0)
            val alpha = (sinW / 2.0) * sqrt((a + 1.0 / a) * (1.0 / 0.707 - 1.0) + 2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha
            b0 = ((a * ((a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha)) / a0).toFloat()
            b1 = ((-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW)) / a0).toFloat()
            b2 = ((a * ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha)) / a0).toFloat()
            a1 = ((2.0 * ((a - 1.0) - (a + 1.0) * cosW)) / a0).toFloat()
            a2 = (((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha) / a0).toFloat()
        }

        fun setAllPass(freq: Float, q: Float, sr: Float) {
            val f = freq.coerceIn(15f, sr * 0.46f)
            val w0 = 2.0 * PI * f / sr
            val cosW = cos(w0); val sinW = sin(w0)
            val alpha = sinW / (2.0 * max(0.2f, q))
            val a0 = 1.0 + alpha
            b0 = ((1.0 - alpha) / a0).toFloat()
            b1 = ((-2.0 * cosW) / a0).toFloat()
            b2 = ((1.0 + alpha) / a0).toFloat()
            a1 = ((-2.0 * cosW) / a0).toFloat()
            a2 = ((1.0 - alpha) / a0).toFloat()
        }

        fun reset() {
            z1L = 0f; z2L = 0f
            z1R = 0f; z2R = 0f
        }

        fun processL(x: Float): Float {
            val y = b0 * x + z1L
            z1L = b1 * x - a1 * y + z2L
            z2L = b2 * x - a2 * y
            return y
        }

        fun processR(x: Float): Float {
            val y = b0 * x + z1R
            z1R = b1 * x - a1 * y + z2R
            z2R = b2 * x - a2 * y
            return y
        }
    }

    @Volatile
    private var params = RackDspParams()

    // Stage 1: AI Auto-EQ (Spectral Restorer Motorizado)
    private val aeDetSub = Biquad()
    private val aeDetWarm = Biquad()
    private val aeDetClar = Biquad()
    private val aeDetAir = Biquad()
    private val aeFiltSub = Biquad()
    private val aeFiltWarm = Biquad()
    private val aeFiltClar = Biquad()
    private val aeFiltAir = Biquad()
    private var aeSubEnv = 0.02f
    private var aeWarmEnv = 0.02f
    private var aeClarEnv = 0.02f
    private var aeAirEnv = 0.02f
    private var aeSubDb = 0f
    private var aeWarmDb = 0f
    private var aeClarDb = 0f
    private var aeAirDb = 0f
    private var aeWetMix = 1f
    private var aeUpdateCounter = 0

    // PFM Subsonic LR24
    private val pfmHpf1 = Biquad()
    private val pfmHpf2 = Biquad()

    // Epicenter Subharmonic Synthesizer
    private val epiDetectBpf = Biquad()
    private val epiSubLpf1 = Biquad()
    private val epiSubLpf2 = Biquad()
    private var epiPrev = 0f
    private var epiFlipFlop = 1f
    private var epiEnv = 0f
    private var epiSmooth = 0f

    // Dual 31-Band ISO GEQ
    private val geqL = Array(31) { Biquad() }
    private val geqR = Array(31) { Biquad() }

    // DriveRack 260 LR24 Crossover + Contour
    private val drHpf1 = Biquad()
    private val drHpf2 = Biquad()
    private val drLpf1 = Biquad()
    private val drLpf2 = Biquad()
    private val drContourLow = Biquad()
    private val drContourHigh = Biquad()
    private var drCompEnv = 0f

    // BBE 882i Sonic Maximizer (Channel A & Channel B + Phase Alignment + 10 ms Crossfade)
    private val bbeLp1a = Biquad(); private val bbeLp1b = Biquad()
    private val bbeHp1a = Biquad(); private val bbeHp1b = Biquad()
    private val bbeLp2a = Biquad(); private val bbeLp2b = Biquad()
    private val bbeHp2a = Biquad(); private val bbeHp2b = Biquad()
    private val bbeLowAp1200 = Biquad()
    private val bbeApLow150 = Biquad()
    private val bbeApMid1200 = Biquad()
    private val maxBbeLowDelay = 256
    private val maxBbeMidDelay = 128
    private var bbeLowDelayLen = (sampleRate * 0.0025f).toInt().coerceIn(16, maxBbeLowDelay)
    private var bbeMidDelayLen = (sampleRate * 0.0012f).toInt().coerceIn(8, maxBbeMidDelay)
    private val bbeLowBufL = FloatArray(maxBbeLowDelay)
    private val bbeLowBufR = FloatArray(maxBbeLowDelay)
    private val bbeMidBufL = FloatArray(maxBbeMidDelay)
    private val bbeMidBufR = FloatArray(maxBbeMidDelay)
    private var bbeLowIdx = 0
    private var bbeMidIdx = 0
    private var bbeWetMix = 1f
    private var bbeNeedsReset = false
    private val bbeLowL = Biquad()
    private val bbeLowR = Biquad()
    private val bbeHighL = Biquad()
    private val bbeHighR = Biquad()
    private val loudLow = Biquad()
    private val loudHigh = Biquad()

    // Stage 5: Crystalizer HD (280 Hz Clarity + 3.2 kHz Presence + 11.5 kHz Air + Harmonic Sheen)
    private val crystClarity = Biquad()
    private val crystPresence = Biquad()
    private val crystAir = Biquad()
    private val crystExciterHpf = Biquad()
    private var crystWetMix = 1f

    // Breakaway 5-Band Multiband Splits
    private val mbLp1 = Biquad(); private val mbHp1 = Biquad()
    private val mbLp2 = Biquad(); private val mbHp2 = Biquad()
    private val mbLp3 = Biquad(); private val mbHp3 = Biquad()
    private val mbLp4 = Biquad(); private val mbHp4 = Biquad()
    private val mbEnv = FloatArray(5)

    // Master Tone
    private val toneBass = Biquad()
    private val toneMid = Biquad()
    private val toneTreble = Biquad()

    // Look-Ahead Limiter (2.5 ms @ up to 96 kHz)
    private val maxLookAheadLen = 256
    private var lookAheadLen = (sampleRate * 0.0025f).toInt().coerceIn(64, maxLookAheadLen)
    private val delayBufL = FloatArray(maxLookAheadLen)
    private val delayBufR = FloatArray(maxLookAheadLen)
    private var delayIdx = 0
    private var limGain = 1f

    // AI Smart Limiter & Auto-Leveler (ITU-R BS.1770 K-Weighting + Adaptive Crest Comp + 4 ms True-Peak Look-Ahead)
    private val aiKStage1 = Biquad()
    private val aiKStage2 = Biquad()
    private val maxAiLookAheadLen = 512
    private var aiLookAheadLen = (sampleRate * 0.004f).toInt().coerceIn(128, maxAiLookAheadLen)
    private val aiBufL = FloatArray(maxAiLookAheadLen)
    private val aiBufR = FloatArray(maxAiLookAheadLen)
    private val aiPreBufL = FloatArray(maxAiLookAheadLen)
    private val aiPreBufR = FloatArray(maxAiLookAheadLen)
    private var aiBufIdx = 0
    private var aiKMeanSq = 1e-4f
    private var aiLufs = -24f
    private var aiAutoGainDb = 0f
    private var aiPeakEnv = 0f
    private var aiRmsEnv = 1e-6f
    private var aiCompGain = 1f
    private var aiLimGain = 1f
    private var aiPrevSampleL = 0f
    private var aiPrevSampleR = 0f
    private var aiWetMix = 1f
    private var aiCrossfadeStep = 1f / (sampleRate * 0.010f).coerceAtLeast(1f)

    // LG TV / ThinQ Lip-Sync Ring Buffer (0..250 ms @ up to 96 kHz) + Clean Bypass Crossfade
    private val lipSyncMaxLen = (96000f * 0.25f).toInt() + 128
    private val lipSyncBufL = FloatArray(lipSyncMaxLen)
    private val lipSyncBufR = FloatArray(lipSyncMaxLen)
    private var lipSyncWriteIdx = 0
    private var tvBypassMix = 0f

    // Megamix Auto-Leveler & AGC (100 Hz Sidechain HPF + 2.0s RMS/LUFS + -0.3 dBFS Anti-Clip)
    private val mmSidechainHpf1 = Biquad()
    private val mmSidechainHpf2 = Biquad()
    private val maxMmAntiClipLen = 256
    private var mmAntiClipLen = (sampleRate * 0.0025f).toInt().coerceIn(64, maxMmAntiClipLen)
    private val mmBufL = FloatArray(maxMmAntiClipLen)
    private val mmBufR = FloatArray(maxMmAntiClipLen)
    private val mmPreBufL = FloatArray(maxMmAntiClipLen)
    private val mmPreBufR = FloatArray(maxMmAntiClipLen)
    private var mmBufIdx = 0
    private var mmRmsAlpha2s = (1.0 - exp(-1.0 / (sampleRate * 2.0))).toFloat()
    private var mmMeanSq = 1e-4f
    private var mmLufs = -24f
    private var mmGainDb = 0f
    private var mmWetMix = 1f
    private var mmAntiClipGain = 1f
    private var mmPrevL = 0f
    private var mmPrevR = 0f

    // Sub-Harmonic Phase Rotation (All-Pass), Polarity & < 80 Hz Mono Sum
    private val subMonoLp1 = Biquad(); private val subMonoLp2 = Biquad()
    private val subMonoHp1 = Biquad(); private val subMonoHp2 = Biquad()
    private val subAllPass1 = Biquad(); private val subAllPass2 = Biquad()

    // 5-Band Parametric EQ Nodes (Interactive Touch Curve)
    private val peqNodes = Array(5) { Biquad() }

    // 3-Way Time Alignment (Sub < 120 Hz, Mid 120-2800 Hz, High > 2800 Hz; 0..15 ms @ up to 96 kHz)
    private val taLp1 = Biquad(); private val taHp1 = Biquad()
    private val taLp2 = Biquad(); private val taHp2 = Biquad()
    private val taMaxLen = 2048
    private val taSubL = FloatArray(taMaxLen); private val taSubR = FloatArray(taMaxLen)
    private val taMidL = FloatArray(taMaxLen); private val taMidR = FloatArray(taMaxLen)
    private val taHighL = FloatArray(taMaxLen); private val taHighR = FloatArray(taMaxLen)
    private var taWriteIdx = 0

    // Global A/B Bypass + Auto-Gain Match + Car Audio Voltmeter + Hardware Transient Mute
    private var dryMeanSq = 1e-4f
    private var wetMeanSq = 1e-4f
    private var abBypassMix = 0f
    private var simVoltage = 14.4f
    @Volatile
    private var transientMuteFrames = 0
    private var transientEnv = 1f

    // Real-time 31-band RTA bandpass bank & Zero-Alloc Double-Buffered Telemetry Snapshots
    private val rtaDetectors = Array(31) { Biquad() }
    private val rtaLevels = FloatArray(31)
    private val waveRing = FloatArray(64)
    private val waveRingL = FloatArray(64)
    private val waveRingR = FloatArray(64)
    private var waveIdx = 0
    private var waveDecim = 0

    private val telRtaA = FloatArray(31); private val telRtaB = FloatArray(31)
    private val telWaveA = FloatArray(64); private val telWaveB = FloatArray(64)
    private val telWaveLA = FloatArray(64); private val telWaveLB = FloatArray(64)
    private val telWaveRA = FloatArray(64); private val telWaveRB = FloatArray(64)
    private var useBufferA = true

    @Volatile
    var latestTelemetry = DspTelemetry()
        private set

    init {
        recalcFilters(params)
    }

    fun triggerTransientProtection(durationMs: Int = 180) {
        val sr = sampleRate
        transientMuteFrames = ((durationMs.coerceIn(40, 600) / 1000f) * sr).toInt()
        transientEnv = 0f
    }

    fun ensureSampleRate(newSr: Float) {
        val clamped = newSr.coerceIn(22050f, 96000f)
        if (abs(clamped - sampleRate) > 1f) {
            sampleRate = clamped
            lookAheadLen = (clamped * 0.0025f).toInt().coerceIn(64, maxLookAheadLen)
            bbeLowDelayLen = (clamped * 0.0025f).toInt().coerceIn(16, maxBbeLowDelay)
            bbeMidDelayLen = (clamped * 0.0012f).toInt().coerceIn(8, maxBbeMidDelay)
            aiLookAheadLen = (clamped * 0.004f).toInt().coerceIn(128, maxAiLookAheadLen)
            mmAntiClipLen = (clamped * 0.0025f).toInt().coerceIn(64, maxMmAntiClipLen)
            aiCrossfadeStep = 1f / (clamped * 0.010f).coerceAtLeast(1f)
            mmRmsAlpha2s = (1.0 - exp(-1.0 / (clamped * 2.0))).toFloat()
            recalcFilters(params)
        }
    }

    fun updateParams(newParams: RackDspParams) {
        params = newParams
        recalcFilters(newParams)
    }

    @Synchronized
    private fun recalcFilters(p: RackDspParams) {
        aeDetSub.setButterworthLPF(110f, sampleRate)
        aeDetWarm.setBPF(250f, 1.0f, sampleRate)
        aeDetClar.setBPF(2800f, 1.0f, sampleRate)
        aeDetAir.setButterworthHPF(9500f, sampleRate)

        val subsonicHz = p.pfmCutoffHz.coerceIn(20f, 45f)
        pfmHpf1.setButterworthHPF(subsonicHz, sampleRate)
        pfmHpf2.setButterworthHPF(subsonicHz, sampleRate)

        val wideQ = 2.6f - (p.epicenterWide / 100f) * 1.8f
        epiDetectBpf.setBPF(p.epicenterSweep * 2f, wideQ, sampleRate)
        val subLp = min(115f, p.epicenterSweep * 1.85f)
        epiSubLpf1.setButterworthLPF(subLp, sampleRate)
        epiSubLpf2.setButterworthLPF(subLp, sampleRate)

        subMonoLp1.setButterworthLPF(80f, sampleRate); subMonoLp2.setButterworthLPF(80f, sampleRate)
        subMonoHp1.setButterworthHPF(80f, sampleRate); subMonoHp2.setButterworthHPF(80f, sampleRate)
        val apFreq = p.allPassFreqHz.coerceIn(30f, 250f)
        subAllPass1.setAllPass(apFreq, 0.7071f, sampleRate)
        subAllPass2.setAllPass(apFreq * 1.414f, 0.7071f, sampleRate)

        for (i in 0 until 5) {
            val f = p.peqFreqs.getOrElse(i) { 1000f }
            val g = p.peqGainsDb.getOrElse(i) { 0f }
            val q = p.peqQs.getOrElse(i) { 1.0f }
            peqNodes[i].setPeaking(f, q, g, sampleRate)
        }

        taLp1.setButterworthLPF(120f, sampleRate); taHp1.setButterworthHPF(120f, sampleRate)
        taLp2.setButterworthLPF(2800f, sampleRate); taHp2.setButterworthHPF(2800f, sampleRate)

        val rangeScale = if (p.geqRange12dB) 1.0f else 0.5f
        for (i in 0 until 31) {
            geqL[i].setPeaking(ISO_31_FREQS[i], 4.318f, p.geqBandsLeft[i] * rangeScale, sampleRate)
            geqR[i].setPeaking(ISO_31_FREQS[i], 4.318f, p.geqBandsRight[i] * rangeScale, sampleRate)
        }

        drHpf1.setButterworthHPF(p.xoverHpfHz, sampleRate)
        drHpf2.setButterworthHPF(p.xoverHpfHz, sampleRate)
        drLpf1.setButterworthLPF(p.xoverLpfHz, sampleRate)
        drLpf2.setButterworthLPF(p.xoverLpfHz, sampleRate)
        drContourLow.setPeaking(65f, 1.1f, p.drEncoderValue * 0.25f, sampleRate)
        drContourHigh.setHighShelf(10000f, p.drEncoderValue * 0.15f, sampleRate)

        bbeLp1a.setButterworthLPF(150f, sampleRate); bbeLp1b.setButterworthLPF(150f, sampleRate)
        bbeHp1a.setButterworthHPF(150f, sampleRate); bbeHp1b.setButterworthHPF(150f, sampleRate)
        bbeLp2a.setButterworthLPF(1200f, sampleRate); bbeLp2b.setButterworthLPF(1200f, sampleRate)
        bbeHp2a.setButterworthHPF(1200f, sampleRate); bbeHp2b.setButterworthHPF(1200f, sampleRate)
        bbeLowAp1200.setAllPass(1200f, 0.70710678f, sampleRate)
        bbeApLow150.setAllPass(150f, 0.70710678f, sampleRate)
        bbeApMid1200.setAllPass(1200f, 0.70710678f, sampleRate)
        bbeLowL.setLowShelf(100f, (p.bbeChannelALoContour / 100f) * 4.8f, sampleRate)
        bbeLowR.setLowShelf(100f, (p.bbeChannelBLoContour / 100f) * 4.8f, sampleRate)
        bbeHighL.setHighShelf(4500f, (p.bbeChannelAProcess / 100f) * 5.0f, sampleRate)
        bbeHighR.setHighShelf(4500f, (p.bbeChannelBProcess / 100f) * 5.0f, sampleRate)
        loudLow.setLowShelf(80f, if (p.loudnessEnabled) 3.2f else 0f, sampleRate)
        loudHigh.setHighShelf(10000f, if (p.loudnessEnabled) 2.4f else 0f, sampleRate)

        crystClarity.setPeaking(280f, 1.2f, (p.crystalClarity / 100f) * 4.2f, sampleRate)
        crystPresence.setPeaking(3200f, 1.1f, (p.crystalPresence / 100f) * 4.4f, sampleRate)
        crystAir.setHighShelf(11500f, (p.crystalAir / 100f) * 5.5f, sampleRate)
        crystExciterHpf.setButterworthHPF(3500f, sampleRate)

        mbLp1.setButterworthLPF(100f, sampleRate); mbHp1.setButterworthHPF(100f, sampleRate)
        mbLp2.setButterworthLPF(350f, sampleRate); mbHp2.setButterworthHPF(350f, sampleRate)
        mbLp3.setButterworthLPF(1500f, sampleRate); mbHp3.setButterworthHPF(1500f, sampleRate)
        mbLp4.setButterworthLPF(6000f, sampleRate); mbHp4.setButterworthHPF(6000f, sampleRate)

        toneBass.setLowShelf(85f, p.bassDb, sampleRate)
        toneMid.setPeaking(1000f, 0.9f, p.midDb, sampleRate)
        toneTreble.setHighShelf(8500f, p.trebleDb, sampleRate)

        aiKStage1.setHighShelf(1500f, 4.0f, sampleRate)
        aiKStage2.setButterworthHPF(38f, sampleRate)

        // Megamix Auto-Leveler 100 Hz LR24 Sidechain High-Pass Filter
        mmSidechainHpf1.setButterworthHPF(100f, sampleRate)
        mmSidechainHpf2.setButterworthHPF(100f, sampleRate)
        mmRmsAlpha2s = (1.0 - exp(-1.0 / (sampleRate * 2.0))).toFloat()

        for (i in 0 until 31) {
            rtaDetectors[i].setBPF(ISO_31_FREQS[i], 4.318f, sampleRate)
        }
    }

    private fun dbToLin(db: Float): Float = 10f.pow(db / 20f)

    fun processBlock(interleavedStereo: FloatArray, frameCount: Int, isLocalMedia3: Boolean = false) {
        val p = params
        val geqGainL = dbToLin(p.geqLeftGainDb)
        val geqGainR = dbToLin(p.geqRightGainDb)
        val masterLin = dbToLin(p.masterGainDb + p.headroomTrimDb)
        val balL = if (p.balance > 0f) 1f - p.balance else 1f
        val balR = if (p.balance < 0f) 1f + p.balance else 1f
        val epiWet = (p.epicenterEffect / 100f) * 0.85f
        val limCeiling = 0.966f
        val bypassLongLookAhead = p.lgTvModeEnabled && p.lgTvUltraLowLatency
        val lipSyncSamples = if (p.lgTvModeEnabled) {
            ((p.lgTvLipSyncMs / 1000f) * sampleRate).toInt().coerceIn(0, lipSyncMaxLen - 1)
        } else 0
        val tvCleanBypassTarget = when {
            isLocalMedia3 -> 0f
            p.tvSourceSelected -> if (!p.lgTvModeEnabled) 1f else 0f
            else -> if (!p.globalDspEnabled) 1f else 0f
        }
        val abTarget = if (p.globalBypassAb) 1f else 0f

        val subDelaySamples = ((p.delaySubMs.coerceIn(0f, 15f) / 1000f) * sampleRate).toInt().coerceIn(0, taMaxLen - 1)
        val midDelaySamples = ((p.delayMidMs.coerceIn(0f, 15f) / 1000f) * sampleRate).toInt().coerceIn(0, taMaxLen - 1)
        val highDelaySamples = ((p.delayHighMs.coerceIn(0f, 15f) / 1000f) * sampleRate).toInt().coerceIn(0, taMaxLen - 1)
        val phaseMix = (p.subPhaseDeg.coerceIn(0f, 180f) / 180f)
        val polaritySign = if (p.subPolarityInvert) -1f else 1f

        var pkInL = 0f; var pkInR = 0f
        var pkOutL = 0f; var pkOutR = 0f
        var pkSub = 0f; var maxGr = 0f
        var pkAiPre = 0f; var pkAiPost = 0f
        var maxAiGr = 0f
        var pkCrystal = 0f
        var clipHit = false
        var corrNum = 0f; var corrDenL = 1e-6f; var corrDenR = 1e-6f
        val aeSens = (p.aiAutoEqSens / 100f).coerceIn(0f, 1f)
        val crystExciterGain = (p.crystalAir / 100f).coerceIn(0f, 1f) * 0.085f
        val order = p.moduleOrder

        for (i in 0 until frameCount) {
            val idxL = i * 2
            val idxR = idxL + 1
            val dryInL = interleavedStereo[idxL]
            val dryInR = interleavedStereo[idxR]
            var sL = dryInL
            var sR = dryInR

            pkInL = max(pkInL, abs(sL))
            pkInR = max(pkInR, abs(sR))
            dryMeanSq += 0.0004f * ((0.5f * (dryInL * dryInL + dryInR * dryInR)) - dryMeanSq)

            // Execute reorderable DSP Rack Modules in exact user-dragged order
            for (mIdx in 0 until order.size) {
                when (order[mIdx]) {
                    RackModuleId.SUB_RESTORER -> {
                        if (p.pfmSubsonicEnabled) {
                            sL = pfmHpf2.processL(pfmHpf1.processL(sL))
                            sR = pfmHpf2.processR(pfmHpf1.processR(sR))
                        }
                        if (epiWet > 0.001f) {
                            val mono = 0.5f * (sL + sR)
                            val det = epiDetectBpf.processL(mono)
                            if (epiPrev <= 0f && det > 0f) epiFlipFlop = -epiFlipFlop
                            epiPrev = det
                            val absDet = abs(det)
                            epiEnv = if (absDet > epiEnv) 0.02f * absDet + 0.98f * epiEnv else 0.0008f * absDet + 0.9992f * epiEnv
                            val targetSub = epiFlipFlop * epiEnv * 2.2f
                            epiSmooth = 0.14f * targetSub + 0.86f * epiSmooth
                            var sub = epiSubLpf2.processL(epiSubLpf1.processL(epiSmooth))
                            sub = tanh(sub * 1.65f) * 0.78f
                            val subAdd = sub * epiWet
                            pkSub = max(pkSub, abs(subAdd))
                            sL += subAdd
                            sR += subAdd
                        }
                        // Continuous Phase Rotation (0..180 deg All-Pass) + Sub-Bass Mono Sum (< 80Hz) + Polarity
                        val subBandL = subMonoLp2.processL(subMonoLp1.processL(sL))
                        val subBandR = subMonoLp2.processR(subMonoLp1.processR(sR))
                        val hiBandL = subMonoHp2.processL(subMonoHp1.processL(sL))
                        val hiBandR = subMonoHp2.processR(subMonoHp1.processR(sR))

                        val monoSub = 0.5f * (subBandL + subBandR)
                        var pSubL = if (p.subMonoSumEnabled) monoSub else subBandL
                        var pSubR = if (p.subMonoSumEnabled) monoSub else subBandR

                        if (phaseMix > 0.002f) {
                            val apL = subAllPass2.processL(subAllPass1.processL(pSubL))
                            val apR = subAllPass2.processR(subAllPass1.processR(pSubR))
                            pSubL = pSubL * (1f - phaseMix) + apL * phaseMix
                            pSubR = pSubR * (1f - phaseMix) + apR * phaseMix
                        }
                        sL = pSubL * polaritySign + hiBandL
                        sR = pSubR * polaritySign + hiBandR
                    }

                    RackModuleId.SONIC_MAXIMIZER -> {
                        val targetBbeWet = if (p.isBbeEnabled) 1.0f else 0.0f
                        bbeWetMix = when {
                            bbeWetMix < targetBbeWet -> min(1.0f, bbeWetMix + aiCrossfadeStep)
                            bbeWetMix > targetBbeWet -> max(0.0f, bbeWetMix - aiCrossfadeStep)
                            else -> bbeWetMix
                        }
                        if (bbeWetMix > 0.0001f || p.isBbeEnabled) {
                            val preBbeL = sL; val preBbeR = sR
                            val lowRawL = bbeLp1b.processL(bbeLp1a.processL(preBbeL))
                            val midHiL = bbeHp1b.processL(bbeHp1a.processL(preBbeL))
                            val midRawL = bbeLp2b.processL(bbeLp2a.processL(midHiL))
                            val highRawL = bbeHp2b.processL(bbeHp2a.processL(midHiL))

                            val lowRawR = bbeLp1b.processR(bbeLp1a.processR(preBbeR))
                            val midHiR = bbeHp1b.processR(bbeHp1a.processR(preBbeR))
                            val midRawR = bbeLp2b.processR(bbeLp2a.processR(midHiR))
                            val highRawR = bbeHp2b.processR(bbeHp2a.processR(midHiR))

                            val lowPhL = bbeApLow150.processL(bbeLowAp1200.processL(lowRawL))
                            val lowPhR = bbeApLow150.processR(bbeLowAp1200.processR(lowRawR))
                            val midPhL = bbeApMid1200.processL(midRawL)
                            val midPhR = bbeApMid1200.processR(midRawR)

                            val lIdx = bbeLowIdx
                            val delLowL = bbeLowBufL[lIdx]; val delLowR = bbeLowBufR[lIdx]
                            bbeLowBufL[lIdx] = lowPhL; bbeLowBufR[lIdx] = lowPhR
                            bbeLowIdx = (lIdx + 1) % bbeLowDelayLen

                            val mIdx = bbeMidIdx
                            val delMidL = bbeMidBufL[mIdx]; val delMidR = bbeMidBufR[mIdx]
                            bbeMidBufL[mIdx] = midPhL; bbeMidBufR[mIdx] = midPhR
                            bbeMidIdx = (mIdx + 1) % bbeMidDelayLen

                            val bbeWetL = bbeLowL.processL(delLowL) + delMidL + bbeHighL.processL(highRawL)
                            val bbeWetR = bbeLowR.processR(delLowR) + delMidR + bbeHighR.processR(highRawR)

                            sL = preBbeL * (1.0f - bbeWetMix) + bbeWetL * bbeWetMix
                            sR = preBbeR * (1.0f - bbeWetMix) + bbeWetR * bbeWetMix
                            bbeNeedsReset = true
                        } else if (bbeNeedsReset) {
                            bbeLp1a.reset(); bbeLp1b.reset(); bbeHp1a.reset(); bbeHp1b.reset()
                            bbeLp2a.reset(); bbeLp2b.reset(); bbeHp2a.reset(); bbeHp2b.reset()
                            bbeLowAp1200.reset(); bbeApLow150.reset(); bbeApMid1200.reset()
                            bbeLowL.reset(); bbeLowR.reset(); bbeHighL.reset(); bbeHighR.reset()
                            bbeLowBufL.fill(0f); bbeLowBufR.fill(0f)
                            bbeMidBufL.fill(0f); bbeMidBufR.fill(0f)
                            bbeNeedsReset = false
                        }
                        if (p.loudnessEnabled) {
                            sL = loudHigh.processL(loudLow.processL(sL))
                            sR = loudHigh.processR(loudLow.processR(sR))
                        }
                        val crystTarget = if (p.crystalEnabled) 1f else 0f
                        crystWetMix += (crystTarget - crystWetMix) * aiCrossfadeStep
                        if (crystWetMix > 0.0001f) {
                            val preCL = sL; val preCR = sR
                            val eqCL = crystAir.processL(crystPresence.processL(crystClarity.processL(preCL)))
                            val eqCR = crystAir.processR(crystPresence.processR(crystClarity.processR(preCR)))
                            val hiL = crystExciterHpf.processL(preCL)
                            val hiR = crystExciterHpf.processR(preCR)
                            val wetCL = eqCL + tanh(hiL * 2.1f) * crystExciterGain
                            val wetCR = eqCR + tanh(hiR * 2.1f) * crystExciterGain
                            pkCrystal = max(pkCrystal, (max(abs(wetCL - preCL), abs(wetCR - preCR)) * 3.5f).coerceIn(0f, 1f))
                            sL = preCL * (1f - crystWetMix) + wetCL * crystWetMix
                            sR = preCR * (1f - crystWetMix) + wetCR * crystWetMix
                        }
                    }

                    RackModuleId.PARAMETRIC_AI_EQ -> {
                        val aeTarget = if (p.aiAutoEqEnabled) 1f else 0f
                        aeWetMix += (aeTarget - aeWetMix) * aiCrossfadeStep
                        val aeMono = 0.5f * (sL + sR)
                        val dSub = abs(aeDetSub.processL(aeMono))
                        val dWarm = abs(aeDetWarm.processL(aeMono))
                        val dClar = abs(aeDetClar.processL(aeMono))
                        val dAir = abs(aeDetAir.processL(aeMono))
                        aeSubEnv = if (dSub > aeSubEnv) 0.008f * dSub + 0.992f * aeSubEnv else 0.0002f * dSub + 0.9998f * aeSubEnv
                        aeWarmEnv = if (dWarm > aeWarmEnv) 0.008f * dWarm + 0.992f * aeWarmEnv else 0.0002f * dWarm + 0.9998f * aeWarmEnv
                        aeClarEnv = if (dClar > aeClarEnv) 0.008f * dClar + 0.992f * aeClarEnv else 0.0002f * dClar + 0.9998f * aeClarEnv
                        aeAirEnv = if (dAir > aeAirEnv) 0.008f * dAir + 0.992f * aeAirEnv else 0.0002f * dAir + 0.9998f * aeAirEnv
                        if ((++aeUpdateCounter and 255) == 0) {
                            val avg = 0.25f * (aeSubEnv + aeWarmEnv + aeClarEnv + aeAirEnv) + 1e-5f
                            if (avg > 0.002f && p.aiAutoEqEnabled) {
                                val tgtSub = (log10((avg * 1.15f) / (aeSubEnv + 1e-5f)) * 7.5f * aeSens).coerceIn(-4.5f, 5.5f)
                                val tgtWarm = (log10((avg * 0.95f) / (aeWarmEnv + 1e-5f)) * 6.0f * aeSens).coerceIn(-4.5f, 4.0f)
                                val tgtClar = (log10((avg * 0.95f) / (aeClarEnv + 1e-5f)) * 6.8f * aeSens).coerceIn(-4.0f, 5.0f)
                                val tgtAir = (log10((avg * 0.65f) / (aeAirEnv + 1e-5f)) * 7.5f * aeSens).coerceIn(-3.5f, 6.0f)
                                aeSubDb += (tgtSub - aeSubDb) * 0.08f
                                aeWarmDb += (tgtWarm - aeWarmDb) * 0.08f
                                aeClarDb += (tgtClar - aeClarDb) * 0.08f
                                aeAirDb += (tgtAir - aeAirDb) * 0.08f
                            } else {
                                aeSubDb *= 0.92f; aeWarmDb *= 0.92f; aeClarDb *= 0.92f; aeAirDb *= 0.92f
                            }
                            aeFiltSub.setLowShelf(85f, aeSubDb, sampleRate)
                            aeFiltWarm.setPeaking(240f, 0.9f, aeWarmDb, sampleRate)
                            aeFiltClar.setPeaking(2800f, 1.0f, aeClarDb, sampleRate)
                            aeFiltAir.setHighShelf(11500f, aeAirDb, sampleRate)
                        }
                        if (aeWetMix > 0.0001f) {
                            val eqL = aeFiltAir.processL(aeFiltClar.processL(aeFiltWarm.processL(aeFiltSub.processL(sL))))
                            val eqR = aeFiltAir.processR(aeFiltClar.processR(aeFiltWarm.processR(aeFiltSub.processR(sR))))
                            sL = sL * (1f - aeWetMix) + eqL * aeWetMix
                            sR = sR * (1f - aeWetMix) + eqR * aeWetMix
                        }
                        for (n in 0 until 5) {
                            sL = peqNodes[n].processL(sL)
                            sR = peqNodes[n].processR(sR)
                        }
                        if (!p.geqBypass) {
                            sL *= geqGainL
                            sR *= geqGainR
                            for (b in 0 until 31) {
                                if (abs(p.geqBandsLeft[b]) >= 0.05f) sL = geqL[b].processL(sL)
                                if (abs(p.geqBandsRight[b]) >= 0.05f) sR = geqR[b].processR(sR)
                            }
                        }
                        if (p.xoverEnabled) {
                            sL = drLpf2.processL(drLpf1.processL(drHpf2.processL(drHpf1.processL(sL))))
                            sR = drLpf2.processR(drLpf1.processR(drHpf2.processR(drHpf1.processR(sR))))
                        }
                        if (p.drEqEnabled) {
                            sL = drContourHigh.processL(drContourLow.processL(sL))
                            sR = drContourHigh.processR(drContourLow.processR(sR))
                        }
                        sL = toneTreble.processL(toneMid.processL(toneBass.processL(sL))) * masterLin * balL
                        sR = toneTreble.processR(toneMid.processR(toneBass.processR(sR))) * masterLin * balR
                    }

                    RackModuleId.TIME_ALIGNMENT -> {
                        val tSubL = taLp1.processL(sL); val remL = taHp1.processL(sL)
                        val tMidL = taLp2.processL(remL); val tHighL = taHp2.processL(remL)
                        val tSubR = taLp1.processR(sR); val remR = taHp1.processR(sR)
                        val tMidR = taLp2.processR(remR); val tHighR = taHp2.processR(remR)

                        taSubL[taWriteIdx] = tSubL; taSubR[taWriteIdx] = tSubR
                        taMidL[taWriteIdx] = tMidL; taMidR[taWriteIdx] = tMidR
                        taHighL[taWriteIdx] = tHighL; taHighR[taWriteIdx] = tHighR

                        var rSub = taWriteIdx - subDelaySamples; if (rSub < 0) rSub += taMaxLen
                        var rMid = taWriteIdx - midDelaySamples; if (rMid < 0) rMid += taMaxLen
                        var rHigh = taWriteIdx - highDelaySamples; if (rHigh < 0) rHigh += taMaxLen

                        sL = taSubL[rSub] + taMidL[rMid] + taHighL[rHigh]
                        sR = taSubR[rSub] + taMidR[rMid] + taHighR[rHigh]
                        taWriteIdx = (taWriteIdx + 1) % taMaxLen
                    }

                    RackModuleId.AGC_BRICKWALL -> {
                        if (p.drCompEnabled) {
                            val lvl = max(abs(sL), abs(sR))
                            drCompEnv = if (lvl > drCompEnv) 0.015f * lvl + 0.985f * drCompEnv else 0.0005f * lvl + 0.9995f * drCompEnv
                            if (drCompEnv > 0.52f) {
                                val g = (0.52f + (drCompEnv - 0.52f) * 0.35f) / (drCompEnv + 1e-9f)
                                sL *= g; sR *= g
                                maxGr = max(maxGr, -20f * log10(max(0.05f, g)))
                            }
                        }

                        // Breakaway 5-Band Multiband Dynamics
                        val b1L = mbLp1.processL(sL); val r1L = mbHp1.processL(sL)
                        val b2L = mbLp2.processL(r1L); val r2L = mbHp2.processL(r1L)
                        val b3L = mbLp3.processL(r2L); val r3L = mbHp3.processL(r2L)
                        val b4L = mbLp4.processL(r3L); val b5L = mbHp4.processL(r3L)

                        val b1R = mbLp1.processR(sR); val r1R = mbHp1.processR(sR)
                        val b2R = mbLp2.processR(r1R); val r2R = mbHp2.processR(r1R)
                        val b3R = mbLp3.processR(r2R); val r3R = mbHp3.processR(r2R)
                        val b4R = mbLp4.processR(r3R); val b5R = mbHp4.processR(r3R)

                        sL = compressBand(0, b1L, b1R, 0.42f) + compressBand(1, b2L, b2R, 0.38f) +
                            compressBand(2, b3L, b3R, 0.35f) + compressBand(3, b4L, b4R, 0.32f) + compressBand(4, b5L, b5R, 0.28f)
                        sR = compressBandR(0, b1R) + compressBandR(1, b2R) + compressBandR(2, b3R) + compressBandR(3, b4R) + compressBandR(4, b5R)

                        if (p.drLimiterEnabled) {
                            if (bypassLongLookAhead) {
                                val curPk = max(abs(sL), abs(sR))
                                val targetG = if (curPk > limCeiling) limCeiling / curPk else 1f
                                limGain = if (targetG < limGain) 0.65f * targetG + 0.35f * limGain else 0.01f * targetG + 0.99f * limGain
                                sL = (sL * limGain).coerceIn(-0.99f, 0.99f)
                                sR = (sR * limGain).coerceIn(-0.99f, 0.99f)
                            } else {
                                val delL = delayBufL[delayIdx]; val delR = delayBufR[delayIdx]
                                delayBufL[delayIdx] = sL; delayBufR[delayIdx] = sR
                                delayIdx = (delayIdx + 1) % lookAheadLen
                                val ahead = max(abs(sL), abs(sR))
                                val targetG = if (ahead > limCeiling) limCeiling / ahead else 1f
                                limGain = if (targetG < limGain) 0.35f * targetG + 0.65f * limGain else 0.003f * targetG + 0.997f * limGain
                                sL = (delL * limGain).coerceIn(-0.99f, 0.99f)
                                sR = (delR * limGain).coerceIn(-0.99f, 0.99f)
                            }
                        }

                        // AI Smart Limiter & Auto-Leveler
                        val preAiL = sL; val preAiR = sR
                        pkAiPre = max(pkAiPre, max(abs(preAiL), abs(preAiR)))
                        val kL = aiKStage2.processL(aiKStage1.processL(preAiL))
                        val kR = aiKStage2.processR(aiKStage1.processR(preAiR))
                        val kMono = 0.5f * (kL + kR)
                        aiKMeanSq = 0.00012f * (kMono * kMono) + 0.99988f * aiKMeanSq
                        val kRms = sqrt(aiKMeanSq)
                        aiLufs = (-0.691f + 10f * log10(aiKMeanSq + 1e-10f)).coerceIn(-60f, 0f)
                        val stabNorm = (p.aiStability / 100f).coerceIn(0f, 1f)
                        if (kRms > 0.004f) {
                            val targetAutoDb = ((-14.0f - aiLufs) * (0.25f + stabNorm * 0.75f)).coerceIn(-9.0f, 9.0f)
                            aiAutoGainDb += (targetAutoDb - aiAutoGainDb) * 0.000045f
                        }
                        val autoGainLin = dbToLin(aiAutoGainDb)
                        var aiL = preAiL * autoGainLin
                        var aiR = preAiR * autoGainLin

                        val aiAbs = max(abs(aiL), abs(aiR))
                        aiPeakEnv = if (aiAbs > aiPeakEnv) 0.08f * aiAbs + 0.92f * aiPeakEnv else 0.0008f * aiAbs + 0.9992f * aiPeakEnv
                        aiRmsEnv = 0.0003f * (aiAbs * aiAbs) + 0.9997f * aiRmsEnv
                        val crest = aiPeakEnv / (sqrt(aiRmsEnv) + 1e-6f)
                        val crestNorm = ((crest - 1.4f) / 4.5f).coerceIn(0f, 1f)
                        val relMs = p.aiReleaseMs.coerceIn(20f, 300f)
                        val baseRelease = (1.0 - exp(-1.0 / (sampleRate * (relMs / 1000f)))).toFloat()
                        val autoAttack = 0.008f + crestNorm * 0.032f
                        val autoRelease = baseRelease * (0.65f + crestNorm * 0.7f)
                        val compThreshDb = p.aiThresholdDb.coerceIn(-18.0f, -0.3f)
                        val compRatio = p.aiRatio.coerceIn(1.5f, 20.0f)
                        val envDb = 20f * log10(max(1e-5f, aiPeakEnv))
                        val overDb = envDb - compThreshDb
                        val knee = 4.0f
                        val compGrDb = when {
                            overDb <= -knee * 0.5f -> 0f
                            overDb < knee * 0.5f -> {
                                val x = overDb + knee * 0.5f
                                ((1f - 1f / compRatio) * x * x) / (2f * knee)
                            }
                            else -> (1f - 1f / compRatio) * overDb
                        }
                        val targetCompGain = dbToLin(-compGrDb)
                        aiCompGain += (targetCompGain - aiCompGain) * (if (targetCompGain < aiCompGain) autoAttack else autoRelease)
                        aiL *= aiCompGain; aiR *= aiCompGain

                        val ceilingLin = dbToLin(p.aiCeilingDb.coerceIn(-3.0f, -0.1f))
                        val ispL = max(abs(aiL), abs(0.56f * (aiL + aiPrevSampleL)))
                        val ispR = max(abs(aiR), abs(0.56f * (aiR + aiPrevSampleR)))
                        aiPrevSampleL = aiL; aiPrevSampleR = aiR
                        val truePeak = max(ispL, ispR)
                        val desiredAiLim = if (truePeak > ceilingLin) ceilingLin / truePeak else 1.0f
                        aiLimGain = if (desiredAiLim < aiLimGain) {
                            (if (bypassLongLookAhead) 0.72f else 0.45f) * desiredAiLim + (if (bypassLongLookAhead) 0.28f else 0.55f) * aiLimGain
                        } else {
                            0.0025f * desiredAiLim + 0.9975f * aiLimGain
                        }

                        val limitedL: Float; val limitedR: Float; val alignedPreL: Float; val alignedPreR: Float
                        if (bypassLongLookAhead) {
                            alignedPreL = preAiL; alignedPreR = preAiR
                            limitedL = (aiL * aiLimGain).coerceIn(-ceilingLin, ceilingLin)
                            limitedR = (aiR * aiLimGain).coerceIn(-ceilingLin, ceilingLin)
                        } else {
                            val delAiL = aiBufL[aiBufIdx]; val delAiR = aiBufR[aiBufIdx]
                            alignedPreL = aiPreBufL[aiBufIdx]; alignedPreR = aiPreBufR[aiBufIdx]
                            aiBufL[aiBufIdx] = aiL; aiBufR[aiBufIdx] = aiR
                            aiPreBufL[aiBufIdx] = preAiL; aiPreBufR[aiBufIdx] = preAiR
                            aiBufIdx = (aiBufIdx + 1) % aiLookAheadLen
                            limitedL = (delAiL * aiLimGain).coerceIn(-ceilingLin, ceilingLin)
                            limitedR = (delAiR * aiLimGain).coerceIn(-ceilingLin, ceilingLin)
                        }

                        val targetWet = if (p.aiLimiterEnabled) 1.0f else 0.0f
                        aiWetMix = when {
                            aiWetMix < targetWet -> min(1.0f, aiWetMix + aiCrossfadeStep)
                            aiWetMix > targetWet -> max(0.0f, aiWetMix - aiCrossfadeStep)
                            else -> aiWetMix
                        }
                        sL = alignedPreL * (1.0f - aiWetMix) + limitedL * aiWetMix
                        sR = alignedPreR * (1.0f - aiWetMix) + limitedR * aiWetMix

                        pkAiPost = max(pkAiPost, max(abs(sL), abs(sR)))
                        if (p.aiLimiterEnabled) {
                            val totalAiGrDb = -20f * log10(max(0.05f, aiCompGain * aiLimGain))
                            maxAiGr = max(maxAiGr, totalAiGrDb)
                        }

                        // Megamix Auto-Leveler & AGC (100 Hz Sidechain HPF + 2.0s RMS/LUFS + -0.3 dBFS Anti-Clip)
                        val preMmL = sL; val preMmR = sR
                        val scL = mmSidechainHpf2.processL(mmSidechainHpf1.processL(preMmL))
                        val scR = mmSidechainHpf2.processR(mmSidechainHpf1.processR(preMmR))
                        val scMono = 0.5f * (scL + scR)
                        mmMeanSq += (scMono * scMono - mmMeanSq) * mmRmsAlpha2s
                        val scRms = sqrt(max(1e-12f, mmMeanSq))
                        mmLufs = (-0.691f + 10f * log10(mmMeanSq + 1e-10f)).coerceIn(-60f, 0f)

                        val mmTargetLufs = p.megamixTargetLufs.coerceIn(-18.0f, -6.0f)
                        val mmMaxBoost = p.megamixMaxBoostDb.coerceIn(3.0f, 12.0f)
                        val mmSpeedNorm = (p.megamixSpeed / 100f).coerceIn(0f, 1f)
                        val mmTauSec = 2.8f - mmSpeedNorm * 2.2f
                        val mmGainAlpha = (1.0 - exp(-1.0 / (sampleRate * mmTauSec))).toFloat()

                        if (p.megamixAgcEnabled && scRms > 0.004f) {
                            val desiredMmDb = (mmTargetLufs - mmLufs).coerceIn(-12.0f, mmMaxBoost)
                            mmGainDb += (desiredMmDb - mmGainDb) * mmGainAlpha
                        } else if (!p.megamixAgcEnabled) {
                            mmGainDb += (0f - mmGainDb) * 0.001f
                        }

                        val mmGainLin = dbToLin(mmGainDb)
                        val boostedL = preMmL * mmGainLin; val boostedR = preMmR * mmGainLin
                        val mmCeiling = 0.96605f
                        val mmIspL = max(abs(boostedL), abs(0.56f * (boostedL + mmPrevL)))
                        val mmIspR = max(abs(boostedR), abs(0.56f * (boostedR + mmPrevR)))
                        mmPrevL = boostedL; mmPrevR = boostedR
                        val mmPeak = max(mmIspL, mmIspR)
                        val desiredAntiClip = if (mmPeak > mmCeiling) mmCeiling / mmPeak else 1.0f
                        mmAntiClipGain = if (desiredAntiClip < mmAntiClipGain) {
                            (if (bypassLongLookAhead) 0.78f else 0.55f) * desiredAntiClip + (if (bypassLongLookAhead) 0.22f else 0.45f) * mmAntiClipGain
                        } else {
                            0.003f * desiredAntiClip + 0.997f * mmAntiClipGain
                        }

                        val mmOutL: Float; val mmOutR: Float; val mmAlignedPreL: Float; val mmAlignedPreR: Float
                        if (bypassLongLookAhead) {
                            mmAlignedPreL = preMmL; mmAlignedPreR = preMmR
                            mmOutL = (boostedL * mmAntiClipGain).coerceIn(-mmCeiling, mmCeiling)
                            mmOutR = (boostedR * mmAntiClipGain).coerceIn(-mmCeiling, mmCeiling)
                        } else {
                            val delMmL = mmBufL[mmBufIdx]; val delMmR = mmBufR[mmBufIdx]
                            mmAlignedPreL = mmPreBufL[mmBufIdx]; mmAlignedPreR = mmPreBufR[mmBufIdx]
                            mmBufL[mmBufIdx] = boostedL; mmBufR[mmBufIdx] = boostedR
                            mmPreBufL[mmBufIdx] = preMmL; mmPreBufR[mmBufIdx] = preMmR
                            mmBufIdx = (mmBufIdx + 1) % mmAntiClipLen
                            mmOutL = (delMmL * mmAntiClipGain).coerceIn(-mmCeiling, mmCeiling)
                            mmOutR = (delMmR * mmAntiClipGain).coerceIn(-mmCeiling, mmCeiling)
                        }

                        val targetMmWet = if (p.megamixAgcEnabled) 1.0f else 0.0f
                        mmWetMix = when {
                            mmWetMix < targetMmWet -> min(1.0f, mmWetMix + aiCrossfadeStep)
                            mmWetMix > targetMmWet -> max(0.0f, mmWetMix - aiCrossfadeStep)
                            else -> mmWetMix
                        }
                        sL = mmAlignedPreL * (1.0f - mmWetMix) + mmOutL * mmWetMix
                        sR = mmAlignedPreR * (1.0f - mmWetMix) + mmOutR * mmWetMix
                    }
                }
            }

            wetMeanSq += 0.0004f * ((0.5f * (sL * sL + sR * sR)) - wetMeanSq)

            // Global A/B Bypass with Auto-Gain Match (equal perceived loudness comparison)
            abBypassMix = when {
                abBypassMix < abTarget -> min(1f, abBypassMix + aiCrossfadeStep)
                abBypassMix > abTarget -> max(0f, abBypassMix - aiCrossfadeStep)
                else -> abBypassMix
            }
            if (abBypassMix > 0.0001f) {
                val matchGain = if (p.autoGainMatch) {
                    sqrt(wetMeanSq / (dryMeanSq + 1e-7f)).coerceIn(0.4f, 2.8f)
                } else 1f
                val abCleanL = (dryInL * matchGain).coerceIn(-0.99f, 0.99f)
                val abCleanR = (dryInR * matchGain).coerceIn(-0.99f, 0.99f)
                sL = sL * (1f - abBypassMix) + abCleanL * abBypassMix
                sR = sR * (1f - abBypassMix) + abCleanR * abBypassMix
            }

            // LG TV Clean Bypass + Lip-Sync Delay
            tvBypassMix = when {
                tvBypassMix < tvCleanBypassTarget -> min(1.0f, tvBypassMix + aiCrossfadeStep)
                tvBypassMix > tvCleanBypassTarget -> max(0.0f, tvBypassMix - aiCrossfadeStep)
                else -> tvBypassMix
            }
            if (tvBypassMix > 0.0001f) {
                val cleanL = dryInL.coerceIn(-0.99f, 0.99f)
                val cleanR = dryInR.coerceIn(-0.99f, 0.99f)
                sL = sL * (1.0f - tvBypassMix) + cleanL * tvBypassMix
                sR = sR * (1.0f - tvBypassMix) + cleanR * tvBypassMix
            }

            lipSyncBufL[lipSyncWriteIdx] = sL
            lipSyncBufR[lipSyncWriteIdx] = sR
            if (lipSyncSamples > 0) {
                var readIdx = lipSyncWriteIdx - lipSyncSamples
                if (readIdx < 0) readIdx += lipSyncMaxLen
                sL = lipSyncBufL[readIdx]
                sR = lipSyncBufR[readIdx]
            }
            lipSyncWriteIdx = (lipSyncWriteIdx + 1) % lipSyncMaxLen

            // Hardware Plug/Unplug Transient Mute Protection
            if (transientMuteFrames > 0) {
                transientMuteFrames--
                transientEnv = 0f
            } else if (transientEnv < 1f) {
                transientEnv = min(1f, transientEnv + aiCrossfadeStep)
            }
            sL *= transientEnv
            sR *= transientEnv

            if (abs(sL) >= 0.995f || abs(sR) >= 0.995f) {
                clipHit = true
            }

            interleavedStereo[idxL] = sL
            interleavedStereo[idxR] = sR

            pkOutL = max(pkOutL, abs(sL))
            pkOutR = max(pkOutR, abs(sR))
            corrNum += sL * sR
            corrDenL += sL * sL
            corrDenR += sR * sR

            val monoOut = 0.5f * (sL + sR)
            if (i % 4 == 0) {
                for (b in 0 until 31) {
                    val v = abs(rtaDetectors[b].processL(monoOut))
                    rtaLevels[b] = if (v > rtaLevels[b]) 0.3f * v + 0.7f * rtaLevels[b] else 0.96f * rtaLevels[b]
                }
            }
            if (++waveDecim >= 8) {
                waveDecim = 0
                waveRing[waveIdx] = monoOut
                waveRingL[waveIdx] = sL
                waveRingR[waveIdx] = sR
                waveIdx = (waveIdx + 1) and 63
            }
        }

        val phaseCorr = (corrNum / (sqrt(corrDenL * corrDenR) + 1e-7f)).coerceIn(-1f, 1f)
        val subDraw = (pkSub * 0.55f + rtaLevels[1] * 1.4f + rtaLevels[3] * 1.1f).coerceIn(0f, 1f)
        val targetVolt = (14.4f - subDraw * 0.85f).coerceIn(13.2f, 14.4f)
        simVoltage += (targetVolt - simVoltage) * if (targetVolt < simVoltage) 0.35f else 0.08f

        // Zero-allocation alternating snapshot fill
        val outRta = if (useBufferA) telRtaA else telRtaB
        val outWave = if (useBufferA) telWaveA else telWaveB
        val outWaveL = if (useBufferA) telWaveLA else telWaveLB
        val outWaveR = if (useBufferA) telWaveRA else telWaveRB
        useBufferA = !useBufferA

        for (b in 0 until 31) {
            outRta[b] = (rtaLevels[b] * 3.5f).coerceIn(0f, 1f)
        }
        for (idx in 0 until 64) {
            val rIdx = (waveIdx + idx) and 63
            outWave[idx] = waveRing[rIdx]
            outWaveL[idx] = waveRingL[rIdx]
            outWaveR[idx] = waveRingR[rIdx]
        }

        latestTelemetry = DspTelemetry(
            inputPeakL = pkInL, inputPeakR = pkInR,
            outputPeakL = pkOutL, outputPeakR = pkOutR,
            captureSignalLevel = if (!isLocalMedia3) max(pkInL, pkInR) else 0f,
            subharmonicLevel = pkSub, gainReductionDb = maxGr,
            aiPreEnvelope = pkAiPre, aiPostEnvelope = pkAiPost,
            aiGainReductionDb = maxAiGr, aiLufs = aiLufs,
            megamixGainDb = if (p.megamixAgcEnabled) mmGainDb else 0f,
            megamixLufs = mmLufs,
            autoEqSubDb = if (p.aiAutoEqEnabled) aeSubDb else 0f,
            autoEqWarmthDb = if (p.aiAutoEqEnabled) aeWarmDb else 0f,
            autoEqClarityDb = if (p.aiAutoEqEnabled) aeClarDb else 0f,
            autoEqAirDb = if (p.aiAutoEqEnabled) aeAirDb else 0f,
            crystalActivity = if (p.crystalEnabled) pkCrystal else 0f,
            phaseCorrelation = phaseCorr,
            clippingDetected = clipHit,
            simulatedVoltage = simVoltage,
            rtaBands = outRta, waveform = outWave,
            waveformL = outWaveL, waveformR = outWaveR
        )
    }

    private val lastBandGains = FloatArray(5) { 1f }

    private fun compressBand(idx: Int, l: Float, r: Float, thresh: Float): Float {
        val pk = max(abs(l), abs(r))
        mbEnv[idx] = if (pk > mbEnv[idx]) 0.01f * pk + 0.99f * mbEnv[idx] else 0.0004f * pk + 0.9996f * mbEnv[idx]
        var g = 1.05f
        if (mbEnv[idx] > thresh) {
            g *= (thresh + (mbEnv[idx] - thresh) * 0.4f) / (mbEnv[idx] + 1e-9f)
        }
        lastBandGains[idx] = g
        return l * g
    }

    private fun compressBandR(idx: Int, r: Float): Float = r * lastBandGains[idx]
}
