package com.example.ui.components

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R

/**
 * Hardware-accelerated looping Chai Kadai video banner rendered via TextureView + MediaPlayer
 * so Compose rounded corners, scale animations, and audio toggle overlays clip cleanly.
 */
@Composable
fun TeaKadaiVideoBanner(
    modifier: Modifier = Modifier,
    turboSpeed: Boolean = false,
    fallback: @Composable () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isMuted by remember { mutableStateOf(false) }
    var playbackFailed by remember { mutableStateOf(false) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    if (playbackFailed) {
        Box(modifier = modifier) { fallback() }
        return
    }

    LaunchedEffect(isMuted, mediaPlayerRef) {
        val vol = if (isMuted) 0f else 1f
        runCatching { mediaPlayerRef?.setVolume(vol, vol) }
    }

    LaunchedEffect(turboSpeed, mediaPlayerRef) {
        val mp = mediaPlayerRef ?: return@LaunchedEffect
        runCatching {
            val speed = if (turboSpeed) 1.35f else 1.0f
            mp.playbackParams = mp.playbackParams.setSpeed(speed)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val mp = mediaPlayerRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> runCatching { if (mp.isPlaying) mp.pause() }
                Lifecycle.Event.ON_RESUME -> runCatching { if (!mp.isPlaying) mp.start() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { mediaPlayerRef?.stop() }
            runCatching { mediaPlayerRef?.release() }
            mediaPlayerRef = null
        }
    }

    Box(modifier = modifier.background(Color(0xFF141118))) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    val textureView = this
                    isOpaque = false
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        private var surface: Surface? = null

                        override fun onSurfaceTextureAvailable(
                            st: SurfaceTexture,
                            viewWidth: Int,
                            viewHeight: Int
                        ) {
                            val s = Surface(st)
                            surface = s
                            runCatching {
                                val mp = MediaPlayer().apply {
                                    setAudioAttributes(
                                        AudioAttributes.Builder()
                                            .setUsage(AudioAttributes.USAGE_MEDIA)
                                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                            .build()
                                    )
                                    setDataSource(
                                        context,
                                        Uri.parse("android.resource://${context.packageName}/${R.raw.pangu_tea_kadai_update}")
                                    )
                                    setSurface(s)
                                    isLooping = true
                                    val vol = if (isMuted) 0f else 1f
                                    setVolume(vol, vol)
                                    setOnVideoSizeChangedListener { _, vw, vh ->
                                        applyCenterCropTransform(
                                            textureView,
                                            textureView.width.takeIf { it > 0 } ?: viewWidth,
                                            textureView.height.takeIf { it > 0 } ?: viewHeight,
                                            vw,
                                            vh
                                        )
                                    }
                                    setOnPreparedListener { prepared ->
                                        applyCenterCropTransform(
                                            textureView,
                                            textureView.width.takeIf { it > 0 } ?: viewWidth,
                                            textureView.height.takeIf { it > 0 } ?: viewHeight,
                                            prepared.videoWidth,
                                            prepared.videoHeight
                                        )
                                        runCatching {
                                            val speed = if (turboSpeed) 1.35f else 1.0f
                                            prepared.playbackParams = prepared.playbackParams.setSpeed(speed)
                                        }
                                        prepared.start()
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        playbackFailed = true
                                        true
                                    }
                                    prepareAsync()
                                }
                                mediaPlayerRef = mp
                            }.onFailure {
                                playbackFailed = true
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(
                            st: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            val mp = mediaPlayerRef ?: return
                            applyCenterCropTransform(textureView, width, height, mp.videoWidth, mp.videoHeight)
                        }

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            runCatching { mediaPlayerRef?.stop() }
                            runCatching { mediaPlayerRef?.release() }
                            mediaPlayerRef = null
                            surface?.release()
                            surface = null
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                }
            }
        )

        IconButton(
            onClick = { isMuted = !isMuted },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(2.dp)
                .testTag("upgrade_video_mute_toggle")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f))
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                    contentDescription = if (isMuted) "Unmute update video" else "Mute update video",
                    tint = Color(0xFFFDE68A),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private fun applyCenterCropTransform(
    textureView: TextureView,
    viewWidth: Int,
    viewHeight: Int,
    videoWidth: Int,
    videoHeight: Int
) {
    if (viewWidth <= 0 || viewHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) return
    val viewRatio = viewWidth.toFloat() / viewHeight.toFloat()
    val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
    val scaleX: Float
    val scaleY: Float
    if (videoRatio > viewRatio) {
        scaleX = videoRatio / viewRatio
        scaleY = 1f
    } else {
        scaleX = 1f
        scaleY = viewRatio / videoRatio
    }
    val matrix = Matrix().apply {
        setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
    }
    textureView.setTransform(matrix)
}
