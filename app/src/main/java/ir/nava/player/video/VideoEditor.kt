package ir.nava.player.video

import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.OverlaySettings
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.TextOverlay
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.pow
import kotlin.coroutines.resume

/** Something went wrong while exporting; [message] is already in Persian. */
class VideoEditException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Renders an edited video on the phone with Media3 Transformer: trimming,
 * speed, crop and aspect, rotation and mirroring, colour filters, a caption,
 * volume, audio extraction and joining two clips. The source file is never
 * modified and nothing is uploaded anywhere.
 */
object VideoEditor {

    /**
     * Video effects for the live preview (everything except output size and
     * the caption, which the editor draws itself as a Compose overlay so the
     * text is always visible while typing).
     */
    fun previewEffects(config: VideoEditConfig): List<Effect> {
        val effects = ArrayList<Effect>()
        rotationEffect(config)?.let(effects::add)
        // The aspect ratio crop is handled by the preview frame itself (it
        // zooms the player surface to fill the chosen frame), so it is not
        // added again here.
        colorEffect(config.filter)?.let(effects::add)
        tuneEffect(config).forEach(effects::add)
        contrastEffect(config)?.let(effects::add)
        warmthEffect(config)?.let(effects::add)
        return effects
    }

    suspend fun export(
        context: Context,
        source: Uri,
        output: File,
        config: VideoEditConfig,
        onProgress: (Float) -> Unit = {}
    ): Result<Unit> {
        output.parentFile?.mkdirs()
        output.delete()

        return withContext(Dispatchers.Main) {
            var progressJob: Job? = null
            var running: Transformer? = null
            var finished = false
            try {
                suspendCancellableCoroutine<Result<Unit>> { continuation ->
                    val encoderFactory = DefaultEncoderFactory.Builder(context.applicationContext)
                        .apply {
                            if (!config.audioOnly && config.quality.bitrate > 0) {
                                setRequestedVideoEncoderSettings(
                                    VideoEncoderSettings.Builder()
                                        .setBitrate(config.quality.bitrate)
                                        .build()
                                )
                            }
                            if (config.audioBitrateKbps > 0) {
                                setRequestedAudioEncoderSettings(
                                    AudioEncoderSettings.Builder()
                                        .setBitrate(config.audioBitrateKbps * 1000)
                                        .build()
                                )
                            }
                        }
                        .build()

                    val videoMime = if (config.audioOnly) {
                        MimeTypes.VIDEO_H264
                    } else {
                        config.format.videoMimeType
                    }
                    val builder = Transformer.Builder(context.applicationContext)
                        .setVideoMimeType(videoMime)
                        .setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .setEncoderFactory(encoderFactory)
                    if (!config.audioOnly && config.format == VideoOutputFormat.THREE_GP) {
                        // The default muxer only writes MP4; 3GP needs its own muxer.
                        builder.setMuxerFactory(ContainerMuxer.threeGpFactory())
                    }
                    val transformer = builder
                        .setListener(object : Transformer.Listener {
                            override fun onCompleted(
                                composition: Composition,
                                exportResult: ExportResult
                            ) {
                                finished = true
                                if (continuation.isActive) continuation.resume(Result.success(Unit))
                            }

                            override fun onError(
                                composition: Composition,
                                exportResult: ExportResult,
                                exportException: ExportException
                            ) {
                                finished = true
                                if (continuation.isActive) {
                                    continuation.resume(
                                        Result.failure(
                                            VideoEditException(
                                                describe(exportException),
                                                exportException
                                            )
                                        )
                                    )
                                }
                            }
                        })
                        .build()
                    running = transformer

                    val composition = try {
                        buildComposition(source, config)
                    } catch (error: Exception) {
                        finished = true
                        if (continuation.isActive) {
                            continuation.resume(
                                Result.failure(
                                    VideoEditException(
                                        error.message ?: "ساختن پروژهٔ ویرایش ممکن نشد",
                                        error
                                    )
                                )
                            )
                        }
                        return@suspendCancellableCoroutine
                    }

                    progressJob = CoroutineScope(Dispatchers.Main).launch {
                        val holder = ProgressHolder()
                        while (isActive) {
                            runCatching {
                                transformer.getProgress(holder)
                                onProgress(holder.progress / 100f)
                            }
                            delay(200)
                        }
                    }

                    try {
                        transformer.start(composition, output.absolutePath)
                    } catch (error: Throwable) {
                        // Transformer rejects some projects in start() (unsupported
                        // effects, busy codec). Report it as a normal failure.
                        finished = true
                        progressJob?.cancel()
                        if (continuation.isActive) {
                            continuation.resume(
                                Result.failure(
                                    VideoEditException(
                                        error.message?.takeIf { it.isNotBlank() }
                                            ?: "شروع ویرایش ممکن نشد؛ با تنظیمات ساده‌تر امتحان کن.",
                                        error
                                    )
                                )
                            )
                        }
                        return@suspendCancellableCoroutine
                    }

                    continuation.invokeOnCancellation {
                        runCatching { transformer.cancel() }
                        progressJob?.cancel()
                    }
                }
            } finally {
                progressJob?.cancel()
                // A successful or failed export releases its codecs itself; only a
                // cancelled one (or one that never reported back) is stopped here
                // so the encoder does not stay locked for the next export.
                if (!finished) runCatching { running?.cancel() }
            }
        }
    }

    /* ---------------- composition ---------------- */

    private fun buildComposition(source: Uri, config: VideoEditConfig): Composition {
        val audioProcessors = ArrayList<AudioProcessor>()
        val videoEffects = ArrayList<Effect>()

        if (config.speed != 1f && !config.audioOnly) {
            // One effect changes the audio speed and the video timestamps
            // together, which is what keeps sound and picture in sync.
            val speedProvider = object : SpeedProvider {
                override fun getSpeed(timeUs: Long): Float = config.speed
                override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
            }
            val pair = Effects.createExperimentalSpeedChangingEffect(speedProvider)
            audioProcessors.add(pair.first)
            videoEffects.add(pair.second)
        }
        // The intro image keeps its own duration, so it must not get the
        // speed effect (which is always the first video effect when present).
        val speedVideoEffect: Effect? =
            if (config.speed != 1f && !config.audioOnly) videoEffects.firstOrNull() else null

        rotationEffect(config)?.let(videoEffects::add)

        if (config.aspectRatio != null) {
            videoEffects.add(
                Presentation.createForAspectRatio(
                    config.aspectRatio,
                    Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
                )
            )
        }
        if (config.targetHeight != null) {
            videoEffects.add(Presentation.createForHeight(config.targetHeight))
        }

        colorEffect(config.filter)?.let(videoEffects::add)
        tuneEffect(config).forEach(videoEffects::add)
        contrastEffect(config)?.let(videoEffects::add)
        warmthEffect(config)?.let(videoEffects::add)
        captionEffect(config)?.let(videoEffects::add)
        stickerEffect(config)?.let(videoEffects::add)

        if (config.mute) {
            // nothing to process; the audio track is dropped below
        } else if (config.volume != 1f) {
            audioProcessors.add(VolumeAudioProcessor(config.volume))
        }
        if (config.pitchSemitones != 0f) {
            // Shifts the pitch on its own without touching the length.
            val pitchFactor = 2.0.pow(config.pitchSemitones / 12.0).toFloat()
            val pitchProcessor = SonicAudioProcessor()
            pitchProcessor.setPitch(pitchFactor.coerceIn(0.25f, 4f))
            audioProcessors.add(pitchProcessor)
        }

        // A removed track has nothing to apply effects to, and passing them
        // anyway makes Transformer reject the project.
        if (config.audioOnly) videoEffects.clear()
        if (config.mute) audioProcessors.clear()

        val effects = Effects(audioProcessors, videoEffects)

        val clipping = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(config.startMs.coerceAtLeast(0L))
            .setEndPositionMs(
                if (config.endMs > config.startMs) config.endMs else C.TIME_UNSET
            )
            .build()

        val items = ArrayList<EditedMediaItem>()
        // An optional still image shown at the very start, before the clip.
        // Transformer turns image inputs into video frames at the given frame
        // rate and duration, so it becomes a normal part of the same sequence.
        if (!config.audioOnly) {
            config.introImageUri?.let { image ->
                val durationUs = config.introDurationMs.coerceIn(500L, 10_000L) * 1000L
                items.add(
                    EditedMediaItem.Builder(MediaItem.fromUri(image))
                        .setDurationUs(durationUs)
                        .setFrameRate(30)
                        .setEffects(
                            Effects(
                                emptyList(),
                                videoEffects.filterNot { it === speedVideoEffect }
                            )
                        )
                        .setRemoveAudio(true)
                        .build()
                )
            }
        }
        items.add(
            EditedMediaItem.Builder(
                MediaItem.Builder()
                    .setUri(source)
                    .setClippingConfiguration(clipping)
                    .build()
            )
                .setEffects(effects)
                .setRemoveAudio(config.mute)
                .setRemoveVideo(config.audioOnly)
                .build()
        )

        config.appendUri?.let { second ->
            items.add(
                EditedMediaItem.Builder(MediaItem.fromUri(second))
                    .setEffects(Effects(audioProcessors, videoEffects))
                    .setRemoveAudio(config.mute)
                    .setRemoveVideo(config.audioOnly)
                    .build()
            )
        }

        val sequence = EditedMediaItemSequence.Builder(items).build()
        val sequences = ArrayList<EditedMediaItemSequence>()
        sequences.add(sequence)
        val bgMusic = config.bgMusicUri
        if (bgMusic != null) {
            // A separate, audio-only sequence laid over the main clip. The
            // looping flag makes the track repeat until the video ends.
            val bgItem = EditedMediaItem.Builder(MediaItem.fromUri(bgMusic))
                .setEffects(
                    Effects(
                        listOf(VolumeAudioProcessor(config.bgMusicVolume.coerceIn(0f, 2f))),
                        emptyList()
                    )
                )
                .setRemoveVideo(true)
                .build()
            val bgSequence = EditedMediaItemSequence.Builder(listOf(bgItem))
                .setIsLooping(config.bgMusicLoop)
                .build()
            sequences.add(bgSequence)
        }
        val builder = Composition.Builder(sequences)
        if ((config.speed != 1f && !config.audioOnly) || bgMusic != null ||
            config.introImageUri != null
        ) {
            // Needed so every sequence has an audio timeline to follow when
            // one of them has no sound (or the clip itself is muted).
            builder.experimentalSetForceAudioTrack(true)
        }
        return builder.build()
    }

    private fun rotationEffect(config: VideoEditConfig): Effect? {
        if (config.rotationDegrees == 0f && !config.flipHorizontal && !config.flipVertical) return null
        val builder = ScaleAndRotateTransformation.Builder()
            .setRotationDegrees(config.rotationDegrees)
        if (config.flipHorizontal || config.flipVertical) {
            builder.setScale(
                if (config.flipHorizontal) -1f else 1f,
                if (config.flipVertical) -1f else 1f
            )
        }
        return builder.build()
    }

    private fun colorEffect(filter: VideoFilter): Effect? = when (filter) {
        VideoFilter.NONE -> null
        VideoFilter.VIVID -> HslAdjustment.Builder()
            .adjustSaturation(35f)
            .adjustLightness(4f)
            .build()

        VideoFilter.WARM -> HslAdjustment.Builder()
            .adjustHue(-8f)
            .adjustSaturation(12f)
            .build()

        VideoFilter.COOL -> HslAdjustment.Builder()
            .adjustHue(12f)
            .adjustSaturation(8f)
            .build()

        VideoFilter.MONO -> HslAdjustment.Builder()
            .adjustSaturation(-100f)
            .build()

        VideoFilter.CONTRAST -> HslAdjustment.Builder()
            .adjustLightness(-6f)
            .adjustSaturation(14f)
            .build()

        VideoFilter.SOFT -> HslAdjustment.Builder()
            .adjustLightness(6f)
            .adjustSaturation(-10f)
            .build()

        VideoFilter.SEPIA -> HslAdjustment.Builder()
            .adjustHue(-18f)
            .adjustSaturation(-45f)
            .adjustLightness(2f)
            .build()

        VideoFilter.FADED -> HslAdjustment.Builder()
            .adjustSaturation(-35f)
            .adjustLightness(8f)
            .build()
    }

    /** Brightness (lightness), saturation and hue tuning sliders. */
    private fun tuneEffect(config: VideoEditConfig): List<Effect> {
        if (config.brightness == 0f && config.saturation == 0f && config.hue == 0f) return emptyList()
        val builder = HslAdjustment.Builder()
        if (config.hue != 0f) builder.adjustHue(config.hue.coerceIn(-180f, 180f))
        if (config.saturation != 0f) builder.adjustSaturation(config.saturation.coerceIn(-100f, 100f))
        if (config.brightness != 0f) builder.adjustLightness(config.brightness.coerceIn(-100f, 100f))
        return listOf(builder.build())
    }

    /** Contrast slider: -100..100 is mapped to Media3's -1..1 range. */
    private fun contrastEffect(config: VideoEditConfig): Effect? {
        if (config.contrast == 0f) return null
        return Contrast((config.contrast / 100f).coerceIn(-1f, 1f))
    }

    /** Warmth/coolness slider: shifts red up and blue down (or the reverse). */
    private fun warmthEffect(config: VideoEditConfig): Effect? {
        if (config.warmth == 0f) return null
        val amount = (config.warmth / 100f).coerceIn(-1f, 1f) * 0.3f
        return RgbAdjustment.Builder()
            .setRedScale(1f + amount)
            .setBlueScale(1f - amount)
            .build()
    }

    private fun textOverlay(
        text: String,
        color: Int,
        xFraction: Float,
        yFraction: Float,
        scale: Float
    ): OverlayEffect {
        val styled = SpannableString(text).apply {
            setSpan(
                ForegroundColorSpan(color),
                0,
                length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        // 0..1 from the top-left corner becomes -1..1 NDC (Y points up).
        val ndcX = (xFraction.coerceIn(0f, 1f) * 2f - 1f)
        val ndcY = (1f - yFraction.coerceIn(0f, 1f) * 2f)
        val settings = OverlaySettings.Builder()
            .setBackgroundFrameAnchor(ndcX, ndcY)
            .setOverlayFrameAnchor(0f, 0f)
            .setScale(scale, scale)
            .setAlphaScale(1f)
            .build()
        return OverlayEffect(listOf(TextOverlay.createStaticTextOverlay(styled, settings)))
    }

    private fun captionEffect(config: VideoEditConfig): Effect? {
        val text = config.caption?.trim().orEmpty()
        if (text.isEmpty()) return null
        return textOverlay(
            text, config.captionColor, config.captionX, config.captionY, config.captionScale
        )
    }

    private fun stickerEffect(config: VideoEditConfig): Effect? {
        val text = config.sticker?.trim().orEmpty()
        if (text.isEmpty()) return null
        return textOverlay(
            text, config.stickerColor, config.stickerX, config.stickerY, config.stickerScale
        )
    }

    private fun describe(error: ExportException): String = when (error.errorCode) {
        ExportException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        ExportException.ERROR_CODE_DECODER_INIT_FAILED ->
            "رمزگشای این ویدیو باز نشد. ممکن است فایل خراب یا با کدک ناشناخته باشد."

        ExportException.ERROR_CODE_ENCODING_FORMAT_UNSUPPORTED ->
            "گوشی نمی‌تواند ویدیو را با این فرمت بسازد. فرمت MP4 · H.264 را انتخاب کن."

        ExportException.ERROR_CODE_IO_FILE_NOT_FOUND ->
            "فایل ورودی پیدا نشد."

        ExportException.ERROR_CODE_MUXING_FAILED ->
            "نوشتن فایل خروجی کامل نشد. فضای خالی گوشی را بررسی کن."

        else -> "ویرایش ویدیو انجام نشد. با تنظیمات ساده‌تر دوباره امتحان کن."
    }

    /** A sensible default colour list used by the caption tool. */
    val captionColors: List<Pair<String, Int>> = listOf(
        "سفید" to Color.WHITE,
        "زرد" to Color.parseColor("#FFD54F"),
        "فیروزه‌ای" to Color.parseColor("#2DD4BF"),
        "نارنجی" to Color.parseColor("#FF8A65"),
        "صورتی" to Color.parseColor("#F48FB1")
    )
}
