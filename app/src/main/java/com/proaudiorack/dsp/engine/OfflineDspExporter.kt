package com.proaudiorack.dsp.engine

import android.content.ContentValues
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Offline DSP Exporter running on Dispatchers.IO.
 * Reads source audio strictly read-only ("r") via MediaExtractor + MediaCodec,
 * processes all frames through a dedicated RackDspEngine instance without disturbing
 * live playback, and saves the processed output to Music/ProAudioRack_Processed/ via MediaStore.
 */
class OfflineDspExporter(private val context: Context) {

    private val _isExporting = MutableStateFlow(false)
    val isExporting = _isExporting.asStateFlow()

    private val _progressPct = MutableStateFlow(0)
    val progressPct = _progressPct.asStateFlow()

    private val cancelled = AtomicBoolean(false)
    private var activeJob: Job? = null

    fun startExport(
        scope: CoroutineScope,
        sourceUri: Uri,
        paramsSnapshot: RackDspParams,
        suggestedTitle: String? = null
    ) {
        if (_isExporting.value) return
        cancelled.set(false)
        _isExporting.value = true
        _progressPct.value = 0

        activeJob = scope.launch(Dispatchers.IO) {
            var outputUri: Uri? = null
            var extractor: MediaExtractor? = null
            var decoder: MediaCodec? = null
            var encoder: MediaCodec? = null
            var muxer: MediaMuxer? = null
            var muxerStarted = false

            try {
                extractor = MediaExtractor()
                context.contentResolver.openFileDescriptor(sourceUri, "r")?.use { pfd ->
                    extractor.setDataSource(pfd.fileDescriptor)
                } ?: throw IllegalStateException("No se pudo abrir el archivo de origen en solo lectura")

                var audioTrackIndex = -1
                var inputFormat: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        inputFormat = fmt
                        break
                    }
                }
                if (audioTrackIndex < 0 || inputFormat == null) {
                    throw IllegalStateException("Pista sin flujo de audio compatible")
                }

                extractor.selectTrack(audioTrackIndex)
                val inMime = inputFormat.getString(MediaFormat.KEY_MIME)!!
                val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                    inputFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
                } else 1L

                decoder = MediaCodec.createDecoderByType(inMime)
                decoder.configure(inputFormat, null, null, 0)
                decoder.start()

                var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                    inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                } else 48000
                var channelCount = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                    inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else 2
                var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

                val offlineEngine = RackDspEngine(sampleRate.toFloat())
                offlineEngine.updateParams(paramsSnapshot)

                val baseName = resolveDisplayName(sourceUri, suggestedTitle)
                val outName = "${baseName}_ProAudioRack.m4a"
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, outName)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(
                            MediaStore.Audio.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_MUSIC}/ProAudioRack_Processed"
                        )
                        put(MediaStore.Audio.Media.IS_PENDING, 1)
                    }
                }
                outputUri = context.contentResolver.insert(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    values
                ) ?: throw IllegalStateException("No se pudo crear el archivo de destino en MediaStore")

                val outPfd = context.contentResolver.openFileDescriptor(outputUri, "rw")
                    ?: throw IllegalStateException("Descriptor de escritura nulo")

                muxer = MediaMuxer(outPfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

                fun createAndStartEncoder(sr: Int): MediaCodec {
                    val encFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sr, 2).apply {
                        setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                        setInteger(MediaFormat.KEY_BIT_RATE, 320_000)
                        setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65536)
                    }
                    return MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                        configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                        start()
                    }
                }

                encoder = createAndStartEncoder(sampleRate)

                val decInfo = MediaCodec.BufferInfo()
                val encInfo = MediaCodec.BufferInfo()
                var muxerTrackIdx = -1
                var inputEos = false
                var decodeEos = false
                var encodeEos = false
                var floatScratch = FloatArray(8192)

                while (!encodeEos && isActive && !cancelled.get()) {
                    if (!inputEos) {
                        val inIdx = decoder.dequeueInputBuffer(5000)
                        if (inIdx >= 0) {
                            val inBuf = decoder.getInputBuffer(inIdx)!!
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputEos = true
                            } else {
                                val pts = extractor.sampleTime
                                decoder.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                                if (durationUs > 1L) {
                                    val pct = ((pts.toDouble() / durationUs.toDouble()) * 95.0).toInt().coerceIn(0, 95)
                                    _progressPct.value = pct
                                }
                            }
                        }
                    }

                    if (!decodeEos) {
                        val outIdx = decoder.dequeueOutputBuffer(decInfo, 5000)
                        when {
                            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                val newFmt = decoder.outputFormat
                                val newSr = if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                    newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                                } else sampleRate
                                channelCount = if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                    newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                                } else channelCount
                                pcmEncoding = if (newFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                    newFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                                } else AudioFormat.ENCODING_PCM_16BIT
                                if (newSr != sampleRate) {
                                    sampleRate = newSr
                                    offlineEngine.ensureSampleRate(sampleRate.toFloat())
                                    if (!muxerStarted) {
                                        encoder?.stop()
                                        encoder?.release()
                                        encoder = createAndStartEncoder(sampleRate)
                                    }
                                }
                            }
                            outIdx >= 0 -> {
                                val decBuf = decoder.getOutputBuffer(outIdx)
                                if (decBuf != null && decInfo.size > 0) {
                                    decBuf.position(decInfo.offset)
                                    decBuf.limit(decInfo.offset + decInfo.size)
                                    decBuf.order(ByteOrder.LITTLE_ENDIAN)

                                    val bytesPerSample = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                                    val frameCount = (decInfo.size / bytesPerSample) / maxOf(1, channelCount)
                                    val stereoSamples = frameCount * 2
                                    if (floatScratch.size < stereoSamples) floatScratch = FloatArray(stereoSamples)

                                    if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                        val fb = decBuf.asFloatBuffer()
                                        for (f in 0 until frameCount) {
                                            val l = fb.get()
                                            val r = if (channelCount > 1) fb.get() else l
                                            floatScratch[f * 2] = l
                                            floatScratch[f * 2 + 1] = r
                                            for (c in 2 until channelCount) fb.get()
                                        }
                                    } else {
                                        val sb = decBuf.asShortBuffer()
                                        val inv = 1f / 32768f
                                        for (f in 0 until frameCount) {
                                            val l = sb.get() * inv
                                            val r = if (channelCount > 1) sb.get() * inv else l
                                            floatScratch[f * 2] = l
                                            floatScratch[f * 2 + 1] = r
                                            for (c in 2 until channelCount) sb.get()
                                        }
                                    }

                                    if (frameCount > 0) {
                                        offlineEngine.processBlock(floatScratch, frameCount, isLocalMedia3 = true)
                                    }

                                    var sampleCursor = 0
                                    while (sampleCursor < stereoSamples && !cancelled.get()) {
                                        val encInIdx = encoder!!.dequeueInputBuffer(10000)
                                        if (encInIdx >= 0) {
                                            val encInBuf = encoder.getInputBuffer(encInIdx)!!
                                            encInBuf.clear()
                                            encInBuf.order(ByteOrder.LITTLE_ENDIAN)
                                            val maxSamples = encInBuf.capacity() / 2
                                            val count = minOf(maxSamples, stereoSamples - sampleCursor)
                                            val outShorts = encInBuf.asShortBuffer()
                                            for (s in 0 until count) {
                                                val v = floatScratch[sampleCursor + s].coerceIn(-1f, 1f)
                                                outShorts.put((v * 32767f).toInt().toShort())
                                            }
                                            encoder.queueInputBuffer(
                                                encInIdx,
                                                0,
                                                count * 2,
                                                decInfo.presentationTimeUs,
                                                0
                                            )
                                            sampleCursor += count
                                        } else {
                                            drainEncoder(encoder, muxer, encInfo) { fmt ->
                                                if (!muxerStarted) {
                                                    muxerTrackIdx = muxer.addTrack(fmt)
                                                    muxer.start()
                                                    muxerStarted = true
                                                }
                                                muxerTrackIdx
                                            }
                                        }
                                    }
                                }
                                decoder.releaseOutputBuffer(outIdx, false)
                                if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    decodeEos = true
                                    val eosIdx = encoder!!.dequeueInputBuffer(10000)
                                    if (eosIdx >= 0) {
                                        encoder.queueInputBuffer(eosIdx, 0, 0, decInfo.presentationTimeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    }
                                }
                            }
                        }
                    }

                    val reachedEos = drainEncoder(encoder!!, muxer, encInfo) { fmt ->
                        if (!muxerStarted) {
                            muxerTrackIdx = muxer.addTrack(fmt)
                            muxer.start()
                            muxerStarted = true
                        }
                        muxerTrackIdx
                    }
                    if (reachedEos) encodeEos = true
                }

                if (cancelled.get() || !isActive) {
                    throw CancellationException("Exportación cancelada")
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && outputUri != null) {
                    val doneValues = ContentValues().apply {
                        put(MediaStore.Audio.Media.IS_PENDING, 0)
                    }
                    context.contentResolver.update(outputUri, doneValues, null, null)
                }
                _progressPct.value = 100
                outPfd.close()
            } catch (_: CancellationException) {
                outputUri?.let { uri ->
                    try { context.contentResolver.delete(uri, null, null) } catch (_: Throwable) {}
                }
            } catch (_: Throwable) {
                outputUri?.let { uri ->
                    try { context.contentResolver.delete(uri, null, null) } catch (_: Throwable) {}
                }
            } finally {
                try { decoder?.stop() } catch (_: Throwable) {}
                try { decoder?.release() } catch (_: Throwable) {}
                try { encoder?.stop() } catch (_: Throwable) {}
                try { encoder?.release() } catch (_: Throwable) {}
                try { if (muxerStarted) muxer?.stop() } catch (_: Throwable) {}
                try { muxer?.release() } catch (_: Throwable) {}
                try { extractor?.release() } catch (_: Throwable) {}
                _isExporting.value = false
            }
        }
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        info: MediaCodec.BufferInfo,
        onFormatReady: (MediaFormat) -> Int
    ): Boolean {
        var sawEos = false
        var trackIdx = -1
        while (true) {
            val outIdx = encoder.dequeueOutputBuffer(info, 2000)
            when {
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    trackIdx = onFormatReady(encoder.outputFormat)
                }
                outIdx >= 0 -> {
                    val buf: ByteBuffer? = encoder.getOutputBuffer(outIdx)
                    if (buf != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) {
                        if (trackIdx < 0) trackIdx = onFormatReady(encoder.outputFormat)
                        buf.position(info.offset)
                        buf.limit(info.offset + info.size)
                        muxer.writeSampleData(trackIdx, buf, info)
                    }
                    encoder.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        sawEos = true
                        break
                    }
                }
                else -> break
            }
        }
        return sawEos
    }

    fun cancelExport() {
        cancelled.set(true)
        activeJob?.cancel()
        _isExporting.value = false
    }

    private fun resolveDisplayName(uri: Uri, fallback: String?): String {
        if (!fallback.isNullOrBlank()) return fallback.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val raw = c.getString(0) ?: "Track"
                    return raw.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9._-]"), "_")
                }
            }
        } catch (_: Throwable) {}
        return "ProAudioRack_Track"
    }
}
