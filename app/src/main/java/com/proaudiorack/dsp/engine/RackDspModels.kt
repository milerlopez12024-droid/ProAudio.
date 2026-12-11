package com.proaudiorack.dsp.engine

import android.graphics.Bitmap
import android.net.Uri

enum class DriveRackMode { RTA, XOVER, EQ, COMP, LIMITER }
enum class BreakawayPreset { Dance, Rock, HipHop, Flat, Normal, Pop }
enum class CaptureRouteMode { LOCAL_PLAYER, SHIZUKU_ELEVATED, MEDIA_PROJECTION_FALLBACK }
enum class TestSignalMode { NONE, SUB_BASS_GROOVE, DANCE_CLUB, SUB_SWEEP, PINK_NOISE, SINE }
enum class RackSkin(val displayName: String, val tagline: String) {
    ARCTIC_SILVER_STUDIO("Arctic Silver Studio", "Aluminio anodizado y LED azul hielo"),
    CLASSIC_VINTAGE_TUBE("Classic Vintage Tube", "Nogal cálido 1970s y vúmetros ámbar"),
    STEALTH_CARBON_PRO("Stealth Carbon Pro", "Fibra de carbono y acentos carmesí"),
    CYBERPUNK_NEON_RACK("Cyberpunk Neon Rack", "Negro #050508, magenta/cian holográfico"),
    CAR_AUDIO_SPL("Car Audio Competition", "Estilo SPL Taramps / voltímetro extremo"),
    GOLD_MASTER_EDITION("Gold Master Edition", "Negro piano y oro cepillado hi-end"),
    MILITARY_TACTICAL_FIELD("Military Tactical Field", "Verde oliva stencil y LCD táctico"),
    CRYSTAL_GLASSMORPHISM("Crystal Glassmorphism", "Paneles esmerilados y ondas aurora"),
    RETRO_SYNTHWAVE_84("Retro Synthwave '84", "Atardecer púrpura/naranja ochentero"),
    HIGH_CONTRAST_DAYLIGHT("High-Contrast Daylight", "Visibilidad total bajo luz solar")
}
enum class RackSide { LADO_1, LADO_2 }
enum class OutputRoute { SPEAKER, BLUETOOTH, TV_LG }
enum class OutputProfile(val label: String) {
    HEADPHONES("Audífonos"),
    PHONE_SPEAKER("Altavoz Teléfono"),
    CAR_3WAY("Audio Car 3 Vías")
}
enum class PhysicalAudioHardware(val label: String) {
    SPEAKER("Altavoz Interno"),
    WIRED_JACK("Jack 3.5mm"),
    BLUETOOTH("Bluetooth A2DP"),
    USB_DAC("USB DAC Hi-Res")
}
enum class RackModuleId(val title: String) {
    SUB_RESTORER("1. SUB-ARMÓNICOS & FASE"),
    SONIC_MAXIMIZER("2. SONIC MAXIMIZER BBE"),
    PARAMETRIC_AI_EQ("3. EQ PARAMÉTRICO + AI AUTO-EQ"),
    TIME_ALIGNMENT("4. ALINEACIÓN TEMPORAL (MS / CM)"),
    AGC_BRICKWALL("5. AGC MEGAMIX & LIMITER BRICKWALL")
}
enum class TelemetrySuiteMode { RTA, OSCILLOSCOPE, GONIOMETER }

val ISO_31_FREQS = floatArrayOf(
    20f, 25f, 31.5f, 40f, 50f, 63f, 80f, 100f, 125f, 160f,
    200f, 250f, 315f, 400f, 500f, 630f, 800f, 1000f, 1250f, 1600f,
    2000f, 2500f, 3150f, 4000f, 5000f, 6300f, 8000f, 10000f, 12500f, 16000f, 20000f
)

data class RackDspParams(
    val rackSkin: RackSkin = RackSkin.ARCTIC_SILVER_STUDIO,
    val activeSide: RackSide = RackSide.LADO_1,
    val visualSleepMode: Boolean = false,
    val rackLocked: Boolean = false,
    val alwaysOnCarMode: Boolean = false,
    val fineTuneMode: Boolean = false,
    val outputRoute: OutputRoute = OutputRoute.SPEAKER,
    val outputProfile: OutputProfile = OutputProfile.HEADPHONES,
    val detectedHardware: PhysicalAudioHardware = PhysicalAudioHardware.SPEAKER,
    val telemetryMode: TelemetrySuiteMode = TelemetrySuiteMode.RTA,
    val globalBypassAb: Boolean = false,
    val autoGainMatch: Boolean = true,
    val headroomTrimDb: Float = 0f,

    val moduleOrder: List<RackModuleId> = listOf(
        RackModuleId.SUB_RESTORER,
        RackModuleId.SONIC_MAXIMIZER,
        RackModuleId.PARAMETRIC_AI_EQ,
        RackModuleId.TIME_ALIGNMENT,
        RackModuleId.AGC_BRICKWALL
    ),

    val aiAutoEqEnabled: Boolean = true,
    val aiAutoEqSens: Float = 64f,
    val peqFreqs: List<Float> = listOf(60f, 220f, 950f, 3600f, 11500f),
    val peqGainsDb: List<Float> = listOf(3.0f, -0.5f, 0.5f, 2.0f, 3.0f),
    val peqQs: List<Float> = listOf(0.9f, 1.1f, 1.0f, 1.1f, 0.8f),

    val epicenterWide: Float = 64f,
    val epicenterSweep: Float = 42f,
    val epicenterEffect: Float = 58f,
    val pfmSubsonicEnabled: Boolean = true,
    val pfmCutoffHz: Float = 28f,
    val subPhaseDeg: Float = 0f,
    val subPolarityInvert: Boolean = false,
    val allPassFreqHz: Float = 80f,
    val subMonoSumEnabled: Boolean = true,

    val delaySubMs: Float = 0.00f,
    val delayMidMs: Float = 1.15f,
    val delayHighMs: Float = 2.40f,

    val driveRackView: DriveRackMode = DriveRackMode.RTA,
    val xoverEnabled: Boolean = true,
    val xoverHpfHz: Float = 28f,
    val xoverLpfHz: Float = 18500f,
    val drEqEnabled: Boolean = true,
    val drCompEnabled: Boolean = true,
    val drLimiterEnabled: Boolean = true,
    val drEncoderValue: Float = 0f,
    val geqRange12dB: Boolean = true,

    val geqLeftGainDb: Float = 0f,
    val geqRightGainDb: Float = 0f,
    val geqBandsLeft: List<Float> = listOf(
        5.5f, 6.0f, 6.5f, 5.5f, 4.5f, 3.0f, 1.5f, 0.5f, 0.0f, -0.5f,
        -1.0f, -0.5f, 0.0f, 0.5f, 1.0f, 1.5f, 2.0f, 2.5f, 3.0f, 3.5f,
        4.0f, 4.5f, 4.5f, 5.0f, 5.5f, 6.0f, 6.5f, 6.0f, 5.0f, 4.0f, 3.0f
    ),
    val geqBandsRight: List<Float> = listOf(
        5.5f, 6.0f, 6.5f, 5.5f, 4.5f, 3.0f, 1.5f, 0.5f, 0.0f, -0.5f,
        -1.0f, -0.5f, 0.0f, 0.5f, 1.0f, 1.5f, 2.0f, 2.5f, 3.0f, 3.5f,
        4.0f, 4.5f, 4.5f, 5.0f, 5.5f, 6.0f, 6.5f, 6.0f, 5.0f, 4.0f, 3.0f
    ),
    val geqBypass: Boolean = false,
    val geqLink: Boolean = true,
    val selectedBandIndex: Int = 4,

    val activePreset: BreakawayPreset = BreakawayPreset.Dance,
    val isBbeEnabled: Boolean = true,
    val bbeProcess: Float = 62f,
    val bbeLoContour: Float = 55f,
    val bbeChannelALoContour: Float = 55f,
    val bbeChannelAProcess: Float = 62f,
    val bbeChannelBLoContour: Float = 55f,
    val bbeChannelBProcess: Float = 62f,
    val loudnessEnabled: Boolean = true,
    val balance: Float = 0f,

    val crystalEnabled: Boolean = true,
    val crystalClarity: Float = 58f,
    val crystalAir: Float = 52f,
    val crystalPresence: Float = 46f,

    val bassDb: Float = 2.5f,
    val midDb: Float = 0.5f,
    val trebleDb: Float = 2.0f,
    val masterGainDb: Float = -2.5f,

    val aiLimiterEnabled: Boolean = true,
    val aiStability: Float = 68f,
    val aiCeilingDb: Float = -0.3f,
    val aiThresholdDb: Float = -6.5f,
    val aiReleaseMs: Float = 95f,
    val aiRatio: Float = 4.5f,

    val lgTvModeEnabled: Boolean = false,
    val lgTvLipSyncMs: Float = 0f,
    val lgTvUltraLowLatency: Boolean = true,
    val globalDspEnabled: Boolean = true,
    val tvSourceSelected: Boolean = false,
    val activeTestSignal: TestSignalMode = TestSignalMode.NONE,
    val calibrationSineHz: Float = 60f,

    val megamixAgcEnabled: Boolean = true,
    val megamixTargetLufs: Float = -12.0f,
    val megamixSpeed: Float = 50f,
    val megamixMaxBoostDb: Float = 9.0f
)

data class DspTelemetry(
    val inputPeakL: Float = 0f,
    val inputPeakR: Float = 0f,
    val outputPeakL: Float = 0f,
    val outputPeakR: Float = 0f,
    val captureSignalLevel: Float = 0f,
    val subharmonicLevel: Float = 0f,
    val gainReductionDb: Float = 0f,
    val aiPreEnvelope: Float = 0f,
    val aiPostEnvelope: Float = 0f,
    val aiGainReductionDb: Float = 0f,
    val aiLufs: Float = -24f,
    val megamixGainDb: Float = 0f,
    val megamixLufs: Float = -24f,
    val autoEqSubDb: Float = 0f,
    val autoEqWarmthDb: Float = 0f,
    val autoEqClarityDb: Float = 0f,
    val autoEqAirDb: Float = 0f,
    val crystalActivity: Float = 0f,
    val phaseCorrelation: Float = 1f,
    val clippingDetected: Boolean = false,
    val simulatedVoltage: Float = 14.4f,
    val rtaBands: FloatArray = FloatArray(31),
    val waveform: FloatArray = FloatArray(64),
    val waveformL: FloatArray = FloatArray(64),
    val waveformR: FloatArray = FloatArray(64)
)

data class LocalAudioTrack(
    val id: Long,
    val contentUri: Uri,
    val folderName: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val mimeType: String,
    val albumArt: Bitmap? = null
)
