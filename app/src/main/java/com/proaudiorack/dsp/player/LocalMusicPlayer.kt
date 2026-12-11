package com.proaudiorack.dsp.player

import android.content.ContentUris
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.proaudiorack.dsp.engine.LocalAudioTrack
import com.proaudiorack.dsp.engine.RackDspEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Custom Media3 AudioProcessor supporting 44.1 kHz, 48 kHz, and 22.05-96 kHz streams
 * across PCM 16-bit, 24-bit, 32-bit, and Float32 without throwing UnhandledAudioFormatException.
 */
@UnstableApi
class RackExoAudioProcessor(private val dspEngine: RackDspEngine) : BaseAudioProcessor() {
    private var floatScratch = FloatArray(8192)
    private var inputEncoding = C.ENCODING_PCM_16BIT
    private var outputEncoding = C.ENCODING_PCM_16BIT
    private var inputChannels = 2

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val sr = inputAudioFormat.sampleRate
        val ch = inputAudioFormat.channelCount
        val enc = inputAudioFormat.encoding
        if (sr <= 0 || ch <= 0) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        val supported = enc == C.ENCODING_PCM_16BIT ||
            enc == C.ENCODING_PCM_FLOAT ||
            enc == C.ENCODING_PCM_24BIT ||
            enc == C.ENCODING_PCM_32BIT
        if (!supported) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }

        inputEncoding = enc
        inputChannels = ch
        // Hardware-safe output: ALWAYS output ENCODING_PCM_16BIT to prevent ERROR_CODE_AUDIO_TRACK_INIT_FAILED on Helio G99 / Infinix
        outputEncoding = C.ENCODING_PCM_16BIT
        dspEngine.ensureSampleRate(sr.toFloat())
        return AudioProcessor.AudioFormat(
            sr,
            2,
            C.ENCODING_PCM_16BIT
        )
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val bytesPerSample = when (inputEncoding) {
            C.ENCODING_PCM_FLOAT, C.ENCODING_PCM_32BIT -> 4
            C.ENCODING_PCM_24BIT -> 3
            else -> 2
        }
        val totalInSamples = remaining / bytesPerSample
        val frameCount = totalInSamples / inputChannels
        if (frameCount <= 0) {
            inputBuffer.position(inputBuffer.position() + remaining)
            return
        }

        val stereoSamples = frameCount * 2
        if (floatScratch.size < stereoSamples) floatScratch = FloatArray(stereoSamples)

        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        when (inputEncoding) {
            C.ENCODING_PCM_FLOAT -> {
                val floatView = inputBuffer.asFloatBuffer()
                if (inputChannels == 2) {
                    floatView.get(floatScratch, 0, stereoSamples)
                } else {
                    for (f in 0 until frameCount) {
                        val s0 = floatView.get()
                        val s1 = if (inputChannels > 1) floatView.get() else s0
                        floatScratch[f * 2] = s0
                        floatScratch[f * 2 + 1] = s1
                        for (c in 2 until inputChannels) floatView.get()
                    }
                }
            }
            C.ENCODING_PCM_24BIT -> {
                val inv24 = 1f / 8388608f
                for (f in 0 until frameCount) {
                    var l = 0f
                    var r = 0f
                    for (c in 0 until inputChannels) {
                        val b0 = inputBuffer.get().toInt() and 0xFF
                        val b1 = inputBuffer.get().toInt() and 0xFF
                        val b2 = inputBuffer.get().toInt()
                        val sample = ((b2 shl 16) or (b1 shl 8) or b0) * inv24
                        if (c == 0) l = sample
                        if (c == 1) r = sample
                    }
                    floatScratch[f * 2] = l
                    floatScratch[f * 2 + 1] = if (inputChannels == 1) l else r
                }
            }
            C.ENCODING_PCM_32BIT -> {
                val inv32 = 1f / 2147483648f
                val intView = inputBuffer.asIntBuffer()
                for (f in 0 until frameCount) {
                    val s0 = intView.get() * inv32
                    val s1 = if (inputChannels > 1) intView.get() * inv32 else s0
                    floatScratch[f * 2] = s0
                    floatScratch[f * 2 + 1] = s1
                    for (c in 2 until inputChannels) intView.get()
                }
            }
            else -> {
                val shortView = inputBuffer.asShortBuffer()
                val inv32768 = 1f / 32768f
                if (inputChannels == 2) {
                    for (s in 0 until stereoSamples) {
                        floatScratch[s] = shortView.get() * inv32768
                    }
                } else {
                    for (f in 0 until frameCount) {
                        val s0 = shortView.get() * inv32768
                        val s1 = if (inputChannels > 1) shortView.get() * inv32768 else s0
                        floatScratch[f * 2] = s0
                        floatScratch[f * 2 + 1] = s1
                        for (c in 2 until inputChannels) shortView.get()
                    }
                }
            }
        }
        inputBuffer.position(inputBuffer.position() + remaining)

        // Internal DSP strictly in Float32
        dspEngine.processBlock(floatScratch, frameCount, isLocalMedia3 = true)

        val outBytes = stereoSamples * 2
        val outBuf = replaceOutputBuffer(outBytes)
        outBuf.order(ByteOrder.LITTLE_ENDIAN)
        val shortOut = outBuf.asShortBuffer()
        for (s in 0 until stereoSamples) {
            val clamped = floatScratch[s].coerceIn(-1f, 1f)
            shortOut.put((clamped * 32767f).toInt().toShort())
        }
        outBuf.limit(outBytes)
        outBuf.position(0)
    }
}

/**
 * Strictly read-only Media3 local player & MediaStore scanner.
 * Reads metadata and album art strictly on Dispatchers.IO inside try-catch blocks.
 * Disables float hardware sink output to eliminate AudioTrack init failures on Android 13 devices.
 */
@UnstableApi
class LocalMusicPlayer(
    private val context: Context,
    private val dspEngine: RackDspEngine
) {
    private val rackProcessor = RackExoAudioProcessor(dspEngine)

    val exoPlayer: ExoPlayer by lazy {
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setAudioProcessors(arrayOf(rackProcessor))
                    .build()
            }
        }
        ExoPlayer.Builder(context, renderersFactory).build()
    }

    suspend fun scanLocalAudioReadOnly(): List<LocalAudioTrack> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<LocalAudioTrack>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.BUCKET_DISPLAY_NAME
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        try {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val bucketCol = cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)

                if (idCol < 0) return@use
                while (cursor.moveToNext()) {
                    try {
                        val id = cursor.getLong(idCol)
                        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                        val art = extractCoverArtReadOnly(uri)
                        tracks.add(
                            LocalAudioTrack(
                                id = id,
                                contentUri = uri,
                                folderName = if (bucketCol >= 0) cursor.getString(bucketCol) ?: "Music" else "Music",
                                title = if (titleCol >= 0) cursor.getString(titleCol) ?: "Untitled" else "Untitled",
                                artist = if (artistCol >= 0) cursor.getString(artistCol) ?: "Unknown Artist" else "Unknown Artist",
                                album = if (albumCol >= 0) cursor.getString(albumCol) ?: "" else "",
                                durationMs = if (durCol >= 0) cursor.getLong(durCol) else 0L,
                                mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "audio/*" else "audio/*",
                                albumArt = art
                            )
                        )
                    } catch (_: Throwable) {
                        // Skip malformed MediaStore entry safely
                    }
                }
            }
        } catch (_: Throwable) {
            // Return gracefully if permission denied or MediaStore unavailable
        }
        tracks
    }

    private fun extractCoverArtReadOnly(uri: android.net.Uri): android.graphics.Bitmap? {
        var retriever: MediaMetadataRetriever? = null
        return try {
            retriever = MediaMetadataRetriever()
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                retriever.setDataSource(pfd.fileDescriptor)
                retriever.embeddedPicture?.let { bytes ->
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                }
            }
        } catch (_: Throwable) {
            null
        } finally {
            try { retriever?.release() } catch (_: Throwable) {}
        }
    }

    fun playTrack(track: LocalAudioTrack) {
        exoPlayer.setMediaItem(MediaItem.fromUri(track.contentUri))
        exoPlayer.prepare()
        exoPlayer.play()
    }

    fun release() {
        exoPlayer.release()
    }
}
