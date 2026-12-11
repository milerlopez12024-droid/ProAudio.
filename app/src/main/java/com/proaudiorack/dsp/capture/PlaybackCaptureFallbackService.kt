package com.proaudiorack.dsp.capture

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.proaudiorack.dsp.engine.RackDspEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Standard Android fallback when Shizuku is unavailable/inactive.
 * Captures global playback (YouTube, Spotify, browsers, LG ThinQ) via AudioPlaybackCaptureConfiguration
 * inside a ForegroundService with excludeUid(myUid) anti-feedback, Partial WakeLock, and PCM_16BIT hardware I/O.
 */
class PlaybackCaptureFallbackService : Service() {

    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val ACTION_STOP = "com.proaudiorack.dsp.ACTION_STOP_FALLBACK"
        const val LG_THINQ_PACKAGE = "com.lgeha.nuts"
        var sharedDspEngine: RackDspEngine? = null

        private val _isCapturingFlow = MutableStateFlow(false)
        val isCapturingFlow = _isCapturingFlow.asStateFlow()

        @Volatile
        var lowLatencyTvMode: Boolean = false
            private set

        @Volatile
        private var activeInstance: PlaybackCaptureFallbackService? = null

        fun updateLowLatencyMode(enabled: Boolean) {
            val changed = lowLatencyTvMode != enabled
            lowLatencyTvMode = enabled
            if (changed) {
                activeInstance?.requestTrackRebuild()
            }
        }
    }

    private val running = AtomicBoolean(false)
    private val rebuildRequested = AtomicBoolean(false)
    private var projection: MediaProjection? = null
    private var captureThread: Thread? = null
    private var wakeLock: PowerManager.WakeLock? = null

    fun requestTrackRebuild() {
        rebuildRequested.set(true)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            running.set(false)
            _isCapturingFlow.value = false
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        activeInstance = this
        startForegroundNotification()
        acquireWakeLock()

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || data == null) {
            _isCapturingFlow.value = false
            releaseWakeLock()
            stopSelf()
            return START_NOT_STICKY
        }

        val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = mgr.getMediaProjection(resultCode, data)

        // Exclude self UID to prevent infinite audio feedback loops with YouTube / system playback
        val config = AudioPlaybackCaptureConfiguration.Builder(projection!!)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .excludeUid(android.os.Process.myUid())
            .build()

        var activeRecord: AudioRecord? = null
        var activeSampleRate = 48000
        for (srCandidate in intArrayOf(48000, 44100)) {
            val minInBuf = AudioRecord.getMinBufferSize(srCandidate, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            if (minInBuf <= 0) continue
            val inFormat = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(srCandidate)
                .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                .build()
            val recBufBytes = maxOf(minInBuf * 2, 4096)
            val candidate = try {
                AudioRecord.Builder()
                    .setAudioFormat(inFormat)
                    .setBufferSizeInBytes(recBufBytes)
                    .setAudioPlaybackCaptureConfig(config)
                    .build()
            } catch (_: Throwable) {
                null
            }
            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                activeRecord = candidate
                activeSampleRate = srCandidate
                break
            } else {
                try { candidate?.release() } catch (_: Throwable) {}
            }
        }

        val record = activeRecord ?: run {
            _isCapturingFlow.value = false
            releaseWakeLock()
            stopSelf()
            return START_NOT_STICKY
        }

        running.set(true)
        _isCapturingFlow.value = true
        record.startRecording()

        val engine = sharedDspEngine ?: RackDspEngine(activeSampleRate.toFloat())
        engine.ensureSampleRate(activeSampleRate.toFloat())
        val finalSr = activeSampleRate

        captureThread = thread(name = "MediaProjFallbackDsp", priority = Thread.MAX_PRIORITY) {
            val inv32768 = 1f / 32768f
            while (running.get()) {
                val isLowLat = lowLatencyTvMode
                rebuildRequested.set(false)
                val outTrack = buildLowLatencyOutputTrack(finalSr, isLowLat) ?: break
                outTrack.play()

                val frames = if (isLowLat) 192 else 512
                val shortBuf = ShortArray(frames * 2)
                val floatBuf = FloatArray(frames * 2)
                while (running.get() && !rebuildRequested.get()) {
                    val read = record.read(shortBuf, 0, shortBuf.size, AudioRecord.READ_BLOCKING)
                    if (read > 0) {
                        for (s in 0 until read) {
                            floatBuf[s] = shortBuf[s] * inv32768
                        }
                        engine.processBlock(floatBuf, read / 2, isLocalMedia3 = false)
                        for (s in 0 until read) {
                            shortBuf[s] = (floatBuf[s].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                        }
                        outTrack.write(shortBuf, 0, read, AudioTrack.WRITE_BLOCKING)
                    }
                }
                try { outTrack.stop() } catch (_: Throwable) {}
                try { outTrack.release() } catch (_: Throwable) {}
            }
            try { record.stop() } catch (_: Throwable) {}
            try { record.release() } catch (_: Throwable) {}
        }

        return START_STICKY
    }

    private fun buildLowLatencyOutputTrack(sampleRate: Int, lowLatency: Boolean): AudioTrack? {
        val minOut = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        if (minOut <= 0) return null
        val bufBytes = if (lowLatency) maxOf(minOut * 2, 4096) else maxOf(minOut * 2, 8192)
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
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (_: Throwable) {
            null
        }
        return if (track != null && track.state == AudioTrack.STATE_INITIALIZED) track else {
            try { track?.release() } catch (_: Throwable) {}
            null
        }
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ProAudioRack:CaptureWakeLock")
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire()
            }
        } catch (_: Throwable) {}
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Throwable) {}
    }

    private fun startForegroundNotification() {
        val channelId = "rack_dsp_capture"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(channelId, "Pro Audio Rack DSP", NotificationManager.IMPORTANCE_LOW)
        )
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Pro Audio Rack DSP Activo")
            .setContentText("Procesando YouTube, navegador y audio global en Float32 DSP")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                101,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(101, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(101, notification)
        }
    }

    override fun onDestroy() {
        running.set(false)
        _isCapturingFlow.value = false
        activeInstance = null
        captureThread?.join(300)
        projection?.stop()
        releaseWakeLock()
        super.onDestroy()
    }
}
