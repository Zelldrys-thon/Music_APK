package com.auralis.music.ui.poster

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

/**
 * MP4 exporter (1080x1920, 30fps, 10s = 300 frames) saved straight into Gallery.
 * Renders frames into a single reusable offscreen Bitmap and blits onto MediaCodec's InputSurface
 * to avoid HWUI RenderThread / gralloc crashes on budget/midrange devices.
 */
object PosterLiveMp4Exporter {

    private const val TAG = "PosterLiveMp4Exporter"
    private const val WIDTH = 1080
    private const val HEIGHT = 1920
    private const val FPS = 30
    private const val DURATION_SEC = 10
    private const val TOTAL_FRAMES = FPS * DURATION_SEC
    private const val BITRATE = 6_000_000

    suspend fun exportToGallery(
        context: Context,
        theme: PosterTheme,
        musicCards: List<PosterMusicCard>,
        photoLayer: PosterPhotoLayer,
        durationSec: Int = DURATION_SEC,
        motionFrequency: Float = 1.0f,
        cardStyle: PosterCardStyle = PosterCardStyle.SEMI_3D_GLASS,
        customBgBitmap: Bitmap? = null,
        audioUri: String? = null,
        audioStartSec: Int = 0,
        onProgress: (Int) -> Unit
    ): Uri? = withContext(Dispatchers.IO) {
        val safeDuration = durationSec.coerceIn(5, 20)
        val totalFrames = FPS * safeDuration
        val tempFile = File(context.cacheDir, "zellora_poster_live_${System.currentTimeMillis()}.mp4")
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: android.view.Surface? = null
        var frameBitmap: Bitmap? = null

        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, WIDTH, HEIGHT).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, BITRATE)
                setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = encoder.createInputSurface()
            encoder.start()

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            var encodedFrameCount = 0L
            val bufferInfo = MediaCodec.BufferInfo()

            frameBitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
            val offscreenCanvas = Canvas(frameBitmap)

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) {
                    encoder.signalEndOfInputStream()
                }
                var tryAgainCount = 0
                while (true) {
                    val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                    if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                        tryAgainCount++
                        if (tryAgainCount > 150) break
                    } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (outIdx >= 0) {
                        tryAgainCount = 0
                        val encoded = encoder.getOutputBuffer(outIdx)
                        if (encoded != null && bufferInfo.size > 0 && muxerStarted) {
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                // Force deterministic 30fps PTS so slow CPU rendering never stretches video duration past 10s
                                bufferInfo.presentationTimeUs = (encodedFrameCount * 1_000_000L) / FPS
                                encodedFrameCount++
                                encoded.position(bufferInfo.offset)
                                encoded.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(trackIndex, encoded, bufferInfo)
                            }
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }

            var lastPct = -1
            for (frameIdx in 0 until totalFrames) {
                val loopFraction = frameIdx.toFloat() / totalFrames.toFloat()
                PosterSceneRenderer.renderFrame(
                    canvas = offscreenCanvas,
                    width = WIDTH.toFloat(),
                    height = HEIGHT.toFloat(),
                    loopFraction = loopFraction,
                    theme = theme,
                    musicCards = musicCards,
                    photoLayer = photoLayer,
                    selection = PosterLayerSelection.None,
                    showSelectionOverlay = false,
                    motionFrequency = motionFrequency,
                    cardStyle = cardStyle,
                    customBgBitmap = customBgBitmap
                )

                val surfaceCanvas = inputSurface.lockCanvas(null)
                try {
                    surfaceCanvas.drawBitmap(frameBitmap, 0f, 0f, null)
                } finally {
                    inputSurface.unlockCanvasAndPost(surfaceCanvas)
                }

                drainEncoder(endOfStream = false)
                val pct = ((frameIdx + 1) * 95 / totalFrames).coerceIn(1, 95)
                if (pct != lastPct) {
                    lastPct = pct
                    withContext(Dispatchers.Main) { onProgress(pct) }
                }
            }

            drainEncoder(endOfStream = true)
            try {
                if (muxerStarted) muxer.stop()
            } catch (_: Exception) {
            }

            val finalMp4 = if (!audioUri.isNullOrBlank()) {
                muxCustomAudioIntoMp4(context, tempFile, Uri.parse(audioUri), audioStartSec, safeDuration) ?: tempFile
            } else {
                tempFile
            }

            val savedUri = saveMp4ToGallery(context, finalMp4)
            if (finalMp4 != tempFile && finalMp4.exists()) finalMp4.delete()
            withContext(Dispatchers.Main) { onProgress(100) }
            savedUri
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to export Poster Live MP4", t)
            null
        } finally {
            try { frameBitmap?.recycle() } catch (_: Exception) {}
            try { encoder?.stop() } catch (_: Exception) {}
            try { encoder?.release() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { inputSurface?.release() } catch (_: Exception) {}
            if (tempFile.exists()) tempFile.delete()
        }
    }

    private fun muxCustomAudioIntoMp4(
        context: Context,
        videoFile: File,
        audioUri: Uri,
        startSec: Int,
        durationSec: Int
    ): File? {
        val outFile = File(context.cacheDir, "zellora_poster_muxed_${System.currentTimeMillis()}.mp4")
        var videoExtractor: MediaExtractor? = null
        var audioExtractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        return try {
            videoExtractor = MediaExtractor().apply { setDataSource(videoFile.absolutePath) }
            audioExtractor = MediaExtractor().apply { setDataSource(context, audioUri, null) }

            val vTrack = (0 until videoExtractor.trackCount).firstOrNull {
                videoExtractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return null
            val aTrack = (0 until audioExtractor.trackCount).firstOrNull {
                audioExtractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null

            videoExtractor.selectTrack(vTrack)
            audioExtractor.selectTrack(aTrack)

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outVideoIdx = muxer.addTrack(videoExtractor.getTrackFormat(vTrack))
            val outAudioIdx = muxer.addTrack(audioExtractor.getTrackFormat(aTrack))
            muxer.start()

            val buffer = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()

            while (true) {
                val sampleSize = videoExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = videoExtractor.sampleTime
                info.flags = videoExtractor.sampleFlags
                muxer.writeSampleData(outVideoIdx, buffer, info)
                videoExtractor.advance()
            }

            val startUs = startSec.coerceAtLeast(0) * 1_000_000L
            val endUs = startUs + durationSec * 1_000_000L
            audioExtractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            while (true) {
                val sampleSize = audioExtractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val sampleTime = audioExtractor.sampleTime
                if (sampleTime > endUs) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = (sampleTime - startUs).coerceAtLeast(0L)
                info.flags = audioExtractor.sampleFlags
                muxer.writeSampleData(outAudioIdx, buffer, info)
                audioExtractor.advance()
            }

            muxer.stop()
            outFile
        } catch (t: Throwable) {
            Log.w(TAG, "Audio mux skipped (unsupported container/codec), keeping video-only MP4", t)
            if (outFile.exists()) outFile.delete()
            null
        } finally {
            try { videoExtractor?.release() } catch (_: Exception) {}
            try { audioExtractor?.release() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
        }
    }

    private fun saveMp4ToGallery(context: Context, sourceMp4: File): Uri? {
        if (!sourceMp4.exists()) return null
        val displayName = "Zellora_PosterLive_${System.currentTimeMillis()}.mp4"
        val resolver = context.contentResolver

        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Zellora")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }

        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)?.use { out ->
            sourceMp4.inputStream().use { input -> input.copyTo(out) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }
}
