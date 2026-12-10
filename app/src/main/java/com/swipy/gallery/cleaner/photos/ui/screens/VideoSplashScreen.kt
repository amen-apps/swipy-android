package com.swipy.gallery.cleaner.photos.ui.screens

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.swipy.gallery.cleaner.photos.R
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyBlack
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyGold
import com.swipy.gallery.cleaner.photos.ui.theme.SwipyGoldBorder
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private class MediaPlayerHolder(var player: MediaPlayer? = null)

/**
 * Full-screen edge-to-edge welcome video splash screen backed by `res/raw/welcome_intro.mp4`.
 *
 * Uses a [TextureView] with an aspect-fill (center-crop) transform matrix so the portrait video
 * fills the entire viewport without letterbox bars, and places a transparent clickable hit-target
 * over the bottom "لنبدأ الآن" button baked into the video plus a top-end Skip fallback.
 */
@Composable
fun VideoSplashScreen(
    onFinished: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnFinished by rememberUpdatedState(onFinished)
    var hasNavigated by remember { mutableStateOf(false) }
    var isPrepared by remember { mutableStateOf(false) }
    var videoDurationMs by remember { mutableIntStateOf(0) }
    val playerHolder = remember { MediaPlayerHolder() }

    fun finishSplash() {
        if (hasNavigated) return
        hasNavigated = true
        runCatching {
            playerHolder.player?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.release()
            }
        }
        playerHolder.player = null
        latestOnFinished()
    }

    // Safety watchdogs so missing codecs, unplayable files, or stalled completion never hang startup.
    LaunchedEffect(isPrepared, videoDurationMs) {
        if (!isPrepared) {
            delay(4.5.seconds)
            finishSplash()
        } else if (videoDurationMs > 0) {
            delay((videoDurationMs + 1500).milliseconds)
            finishSplash()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val player = playerHolder.player ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> runCatching {
                    if (player.isPlaying) player.pause()
                }
                Lifecycle.Event.ON_RESUME -> runCatching {
                    if (isPrepared && !hasNavigated && !player.isPlaying) {
                        player.start()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching {
                playerHolder.player?.release()
            }
            playerHolder.player = null
        }
    }

    val startNowLabel = stringResource(R.string.splash_start_now)
    val skipLabel = stringResource(R.string.splash_skip)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SwipyBlack)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    val textureView = this
                    isOpaque = true

                    var videoWidth = 0
                    var videoHeight = 0
                    var surfaceWidth = 0
                    var surfaceHeight = 0
                    var surfaceRef: Surface? = null

                    fun applyCenterCropTransform(targetW: Int, targetH: Int) {
                        val vw = if (targetW > 0) targetW else surfaceWidth
                        val vh = if (targetH > 0) targetH else surfaceHeight
                        if (videoWidth <= 0 || videoHeight <= 0 || vw <= 0 || vh <= 0) {
                            return
                        }
                        val viewRatio = vw.toFloat() / vh.toFloat()
                        val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()

                        val scaleX: Float
                        val scaleY: Float
                        if (videoRatio > viewRatio) {
                            // Video is wider than screen -> scale X up to fill height cleanly
                            scaleX = videoRatio / viewRatio
                            scaleY = 1f
                        } else {
                            // Video is taller than screen -> scale Y up to fill width cleanly
                            scaleX = 1f
                            scaleY = viewRatio / videoRatio
                        }

                        val matrix = Matrix().apply {
                            setScale(scaleX, scaleY, vw / 2f, vh / 2f)
                        }
                        setTransform(matrix)
                        invalidate()
                    }

                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(
                            surfaceTexture: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            surfaceWidth = width
                            surfaceHeight = height
                            val surface = Surface(surfaceTexture)
                            surfaceRef = surface
                            try {
                                val videoUri = Uri.parse(
                                    "android.resource://${ctx.packageName}/${R.raw.welcome_intro}"
                                )
                                val player = MediaPlayer().apply {
                                    setAudioAttributes(
                                        AudioAttributes.Builder()
                                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                            .setUsage(AudioAttributes.USAGE_MEDIA)
                                            .build()
                                    )
                                    setDataSource(ctx, videoUri)
                                    setSurface(surface)
                                    isLooping = false
                                    setOnVideoSizeChangedListener { _, vw, vh ->
                                        videoWidth = vw
                                        videoHeight = vh
                                        applyCenterCropTransform(textureView.width, textureView.height)
                                    }
                                    setOnPreparedListener { mp ->
                                        if (hasNavigated) {
                                            runCatching { mp.release() }
                                            return@setOnPreparedListener
                                        }
                                        isPrepared = true
                                        videoDurationMs = runCatching { mp.duration }.getOrDefault(0)
                                        applyCenterCropTransform(textureView.width, textureView.height)
                                        mp.start()
                                    }
                                    setOnCompletionListener {
                                        finishSplash()
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        finishSplash()
                                        true
                                    }
                                    prepareAsync()
                                }
                                playerHolder.player = player
                            } catch (_: Exception) {
                                finishSplash()
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(
                            surfaceTexture: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            surfaceWidth = width
                            surfaceHeight = height
                            applyCenterCropTransform(width, height)
                        }

                        override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                            isPrepared = false
                            runCatching { playerHolder.player?.release() }
                            playerHolder.player = null
                            surfaceRef?.release()
                            surfaceRef = null
                            return true
                        }

                        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                    }
                }
            }
        )

        // Subtle fallback Skip chip in the top-end corner
        Surface(
            onClick = { finishSplash() },
            shape = RoundedCornerShape(20.dp),
            color = SwipyBlack.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, SwipyGoldBorder),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 14.dp, end = 16.dp)
        ) {
            Text(
                text = skipLabel,
                color = SwipyGold,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }

        // Transparent interactive hit-target aligned over the golden "لنبدأ الآن" button in the full-bleed video
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 28.dp)
                .fillMaxWidth(0.88f)
                .height(116.dp)
                .semantics {
                    contentDescription = startNowLabel
                }
                .clickable(
                    role = Role.Button,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    finishSplash()
                }
        )
    }
}
