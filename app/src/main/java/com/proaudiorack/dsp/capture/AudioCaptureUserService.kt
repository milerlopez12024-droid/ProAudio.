package com.proaudiorack.dsp.capture

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.ParcelFileDescriptor
import com.proaudiorack.dsp.IRackAudioService
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Shizuku UserService running in elevated Shell/Root process (UID 2000 / 0).
 * Inherits strictly from IRackAudioService.Stub() with zero invalid Shizuku lifecycle imports.
 */
class AudioCaptureUserService : IRackAudioService.Stub() {

    private val capturing = AtomicBoolean(false)
    private val lowLatency = AtomicBoolean(false)
    private var captureThread: Thread? = null
    private var audioRecord: AudioRecord? = null

    override fun destroy() {
        stopSystemAudioCapture()
        exitProcess(0)
    }

    override fun getUid(): Int = android.os.Process.myUid()

    override fun setLowLatencyMode(enabled: Boolean) {
        lowLatency.set(enabled)
    }

    @SuppressLint("MissingPermission")
    override fun startSystemAudioCapture(
        sampleRate: Int,
        channelCount: Int,
        lowLatencyMode: Boolean,
        writePipe: ParcelFileDescriptor
    ): Boolean {
        if (capturing.get()) return true
        lowLatency.set(lowLatencyMode)

        val channelMask = if (channelCount == 1) AudioFormat.CHANNEL_IN_MONO else AudioFormat.CHANNEL_IN_STEREO
        val preferredSr = if (sampleRate == 44100 || sampleRate == 48000) sampleRate else 48000
        var activeRecord: AudioRecord? = null

        for (srCandidate in intArrayOf(preferredSr, if (preferredSr == 48000) 44100 else 48000)) {
            val minBuf = AudioRecord.getMinBufferSize(srCandidate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
            if (minBuf <= 0) continue

            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(srCandidate)
                .setChannelMask(channelMask)
                .build()

            val bufBytes = if (lowLatencyMode) maxOf(minBuf * 2, 4096) else maxOf(minBuf * 2, 8192)
            val candidate = try {
                AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.REMOTE_SUBMIX)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufBytes)
                    .build()
            } catch (_: Throwable) {
                null
            }
            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                activeRecord = candidate
                break
            } else {
                try { candidate?.release() } catch (_: Throwable) {}
            }
        }

        val record = activeRecord ?: run {
            try { writePipe.close() } catch (_: Throwable) {}
            return false
        }

        audioRecord = record
        capturing.set(true)
        record.startRecording()

        captureThread = thread(name = "ShizukuAudioPipe", priority = Thread.MAX_PRIORITY) {
            val normalFrames = 512
            val lowLatFrames = 192
            val shortBuf = ShortArray(normalFrames * channelCount)
            val byteBuf = ByteBuffer.allocate(shortBuf.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            try {
                FileOutputStream(writePipe.fileDescriptor).use { out ->
                    while (capturing.get()) {
                        val activeSamples = (if (lowLatency.get()) lowLatFrames else normalFrames) * channelCount
                        val read = record.read(shortBuf, 0, activeSamples, AudioRecord.READ_BLOCKING)
                        if (read > 0) {
                            byteBuf.clear()
                            byteBuf.asShortBuffer().put(shortBuf, 0, read)
                            out.write(byteBuf.array(), 0, read * 2)
                        }
                    }
                }
            } catch (_: Throwable) {
                // Pipe closed by client
            } finally {
                try { writePipe.close() } catch (_: Throwable) {}
            }
        }
        return true
    }

    override fun stopSystemAudioCapture() {
        capturing.set(false)
        captureThread?.join(300)
        audioRecord?.run {
            try { stop() } catch (_: Throwable) {}
            release()
        }
        audioRecord = null
    }

    override fun isCapturing(): Boolean = capturing.get()
}
