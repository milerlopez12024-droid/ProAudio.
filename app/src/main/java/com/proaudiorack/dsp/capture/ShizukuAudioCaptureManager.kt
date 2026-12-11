package com.proaudiorack.dsp.capture

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.IBinder
import android.os.ParcelFileDescriptor
import com.proaudiorack.dsp.BuildConfig
import com.proaudiorack.dsp.IRackAudioService
import com.proaudiorack.dsp.engine.RackDspEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class ShizukuAudioCaptureManager(
    private val context: Context,
    private val dspEngine: RackDspEngine
) {
    private val _isShizukuAvailable = MutableStateFlow(false)
    val isShizukuAvailable = _isShizukuAvailable.asStateFlow()

    private val _isShizukuAuthorized = MutableStateFlow(false)
    val isShizukuAuthorized = _isShizukuAuthorized.asStateFlow()

    private val _isCapturing = MutableStateFlow(false)
    val isCapturing = _isCapturing.asStateFlow()

    private var remoteService: IRackAudioService? = null
    private val readingPipe = AtomicBoolean(false)
    private val lowLatencyMode = AtomicBoolean(false)
    private val pendingStartAfterPermission = AtomicBoolean(false)
    private var dspThread: Thread? = null

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, AudioCaptureUserService::class.java.name)
    )
        .tag("ProAudioRackCapture")
        .processNameSuffix("audiocapture")
        .version(BuildConfig.VERSION_CODE)
        .daemon(false)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            remoteService = IRackAudioService.Stub.asInterface(service)
            startPipeStreaming()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            remoteService = null
            stopCapture()
        }
    }

    private val binderListener = Shizuku.OnBinderReceivedListener { refreshStatus() }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        _isShizukuAvailable.value = false
        _isShizukuAuthorized.value = false
    }
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, result ->
        val granted = (result == PackageManager.PERMISSION_GRANTED)
        _isShizukuAuthorized.value = granted
        if (granted && pendingStartAfterPermission.getAndSet(false)) {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        }
    }

    fun register() {
        Shizuku.addBinderReceivedListenerSticky(binderListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        refreshStatus()
    }

    fun unregister() {
        Shizuku.removeBinderReceivedListener(binderListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        stopCapture()
    }

    fun refreshStatus() {
        val alive = Shizuku.pingBinder()
        _isShizukuAvailable.value = alive
        _isShizukuAuthorized.value = alive && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }

    fun setLowLatencyMode(enabled: Boolean) {
        val prev = lowLatencyMode.getAndSet(enabled)
        try { remoteService?.setLowLatencyMode(enabled) } catch (_: Throwable) {}
        if (prev != enabled && _isCapturing.value) {
            stopCapture()
            requestPermissionOrBind()
        }
    }

    fun requestPermissionOrBind() {
        refreshStatus()
        if (!_isShizukuAvailable.value) return
        if (!_isShizukuAuthorized.value) {
            pendingStartAfterPermission.set(true)
            Shizuku.requestPermission(1001)
            return
        }
        if (_isCapturing.value) return
        dspEngine.ensureSampleRate(48000f)
        Shizuku.bindUserService(userServiceArgs, serviceConnection)
    }

    private fun startPipeStreaming() {
        val svc = remoteService ?: return
        val pipe = ParcelFileDescriptor.createPipe()
        val readFd = pipe[0]
        val writeFd = pipe[1]
        val isLowLat = lowLatencyMode.get()

        if (!svc.startSystemAudioCapture(48000, 2, isLowLat, writeFd)) {
            readFd.close()
            return
        }

        readingPipe.set(true)
        _isCapturing.value = true

        dspThread = thread(name = "RackDspOut", priority = Thread.MAX_PRIORITY) {
            var activeSr = 48000
            var activeTrack: AudioTrack? = null
            for (srCandidate in intArrayOf(48000, 44100)) {
                val minOut = AudioTrack.getMinBufferSize(srCandidate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
                if (minOut <= 0) continue
                val trackBufBytes = maxOf(minOut * 2, 4096)
                val candidate = try {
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
                                .setSampleRate(srCandidate)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                                .build()
                        )
                        .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                        .setBufferSizeInBytes(trackBufBytes)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build()
                } catch (_: Throwable) {
                    null
                }
                if (candidate != null && candidate.state == AudioTrack.STATE_INITIALIZED) {
                    activeTrack = candidate
                    activeSr = srCandidate
                    break
                } else {
                    try { candidate?.release() } catch (_: Throwable) {}
                }
            }

            val track = activeTrack ?: run {
                try { readFd.close() } catch (_: Throwable) {}
                _isCapturing.value = false
                return@thread
            }

            dspEngine.ensureSampleRate(activeSr.toFloat())
            track.play()
            val framesPerRead = if (isLowLat) 192 else 512
            val byteArr = ByteArray(framesPerRead * 2 * 2)
            val shortArr = ShortArray(framesPerRead * 2)
            val floatArr = FloatArray(framesPerRead * 2)
            val inv32768 = 1f / 32768f

            try {
                FileInputStream(readFd.fileDescriptor).use { input ->
                    while (readingPipe.get()) {
                        val read = input.read(byteArr)
                        if (read <= 0) break
                        val sampleCount = read / 2
                        ByteBuffer.wrap(byteArr, 0, read).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shortArr, 0, sampleCount)
                        for (s in 0 until sampleCount) {
                            floatArr[s] = shortArr[s] * inv32768
                        }
                        dspEngine.processBlock(floatArr, sampleCount / 2, isLocalMedia3 = false)
                        for (s in 0 until sampleCount) {
                            shortArr[s] = (floatArr[s].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                        }
                        track.write(shortArr, 0, sampleCount, AudioTrack.WRITE_BLOCKING)
                    }
                }
            } catch (_: Throwable) {
                // Stream closed cleanly
            } finally {
                try { track.stop() } catch (_: Throwable) {}
                try { track.release() } catch (_: Throwable) {}
                try { readFd.close() } catch (_: Throwable) {}
            }
        }
    }

    fun stopCapture() {
        readingPipe.set(false)
        _isCapturing.value = false
        try { remoteService?.stopSystemAudioCapture() } catch (_: Throwable) {}
        try { Shizuku.unbindUserService(userServiceArgs, serviceConnection, true) } catch (_: Throwable) {}
    }
}
