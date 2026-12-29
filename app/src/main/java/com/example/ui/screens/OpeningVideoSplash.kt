package com.example.ui.screens

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import com.example.ui.components.VideoAudioFocusHelper
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Full-screen opening app video splash with audio enabled by default.
 * Uses TextureView + MediaPlayer (zero extra dependencies) and falls back cleanly on error.
 */
@Composable
fun OpeningVideoSplash(
    onComplete: () -> Unit,
    onFallback: () -> Unit,
    showDebugControls: Boolean = false
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnComplete by rememberUpdatedState(onComplete)
    val currentOnFallback by rememberUpdatedState(onFallback)

    var isMuted by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var exited by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var durationMs by remember { mutableStateOf(10_000) }
    var preparedOnce by remember { mutableStateOf(false) }

    val overlayAlpha = remember { Animatable(1f) }
    val currentMuted by rememberUpdatedState(isMuted)
    val currentPlaying by rememberUpdatedState(isPlaying)
    val currentExited by rememberUpdatedState(exited)

    val audioFocus = remember(context) {
        VideoAudioFocusHelper(context) { change ->
            val mp = mediaPlayerRef ?: return@VideoAudioFocusHelper
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS,
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    runCatching { if (mp.isPlaying) mp.pause() }
                    isPlaying = false
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    if (!currentMuted) runCatching { mp.setVolume(0.25f, 0.25f) }
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    val vol = if (currentMuted) 0f else 1f
                    runCatching { mp.setVolume(vol, vol) }
                }
            }
        }
    }

    fun finishSplash() {
        if (!exited) exited = true
    }

    LaunchedEffect(exited) {
        if (exited) {
            runCatching { mediaPlayerRef?.pause() }
            audioFocus.abandon()
            overlayAlpha.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
            currentOnComplete()
        }
    }

    LaunchedEffect(isMuted, mediaPlayerRef, isPlaying, exited) {
        val vol = if (isMuted) 0f else 1f
        runCatching { mediaPlayerRef?.setVolume(vol, vol) }
        if (!isMuted && isPlaying && !exited && mediaPlayerRef != null) {
            audioFocus.request()
        } else {
            audioFocus.abandon()
        }
    }

    // Track live video progress smoothly
    LaunchedEffect(mediaPlayerRef, isPlaying, exited) {
        while (isActive && !exited) {
            val mp = mediaPlayerRef
            if (mp != null && preparedOnce) {
                val dur = durationMs.coerceAtLeast(1)
                val pos = runCatching { mp.currentPosition }.getOrDefault(0)
                progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            }
            delay(50L)
        }
    }

    // Safety net: if a device never emits onCompletion, auto-exit after 14s while playing
    LaunchedEffect(preparedOnce, isPlaying, exited) {
        if (exited || !isPlaying) return@LaunchedEffect
        delay(if (preparedOnce) (durationMs + 2500L) else 8000L)
        if (!exited && isPlaying) {
            if (!preparedOnce) currentOnFallback() else finishSplash()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val mp = mediaPlayerRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    runCatching { if (mp.isPlaying) mp.pause() }
                    audioFocus.abandon()
                }
                Lifecycle.Event.ON_RESUME -> runCatching {
                    if (currentPlaying && !currentExited && !mp.isPlaying) {
                        if (!currentMuted) audioFocus.request()
                        mp.start()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            audioFocus.abandon()
            runCatching { mediaPlayerRef?.stop() }
            runCatching { mediaPlayerRef?.release() }
            mediaPlayerRef = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(Color(0xFF0A0807))
            .testTag("startup_splash_screen")
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    val textureView = this
                    isOpaque = true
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
                                        Uri.parse("android.resource://${context.packageName}/${R.raw.pangu_opening_video}")
                                    )
                                    setSurface(s)
                                    isLooping = false
                                    val vol = if (currentMuted) 0f else 1f
                                    setVolume(vol, vol)
                                    setOnVideoSizeChangedListener { _, vw, vh ->
                                        applySplashTransform(
                                            textureView,
                                            textureView.width.takeIf { it > 0 } ?: viewWidth,
                                            textureView.height.takeIf { it > 0 } ?: viewHeight,
                                            vw,
                                            vh
                                        )
                                    }
                                    setOnPreparedListener { prepared ->
                                        durationMs = prepared.duration.takeIf { it > 0 } ?: 10_000
                                        preparedOnce = true
                                        applySplashTransform(
                                            textureView,
                                            textureView.width.takeIf { it > 0 } ?: viewWidth,
                                            textureView.height.takeIf { it > 0 } ?: viewHeight,
                                            prepared.videoWidth,
                                            prepared.videoHeight
                                        )
                                        if (isPlaying && !exited) {
                                            if (!currentMuted) audioFocus.request()
                                            prepared.start()
                                        }
                                    }
                                    setOnCompletionListener {
                                        progress = 1f
                                        audioFocus.abandon()
                                        if (!showDebugControls) {
                                            finishSplash()
                                        } else {
                                            isPlaying = false
                                        }
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        audioFocus.abandon()
                                        currentOnFallback()
                                        true
                                    }
                                    prepareAsync()
                                }
                                mediaPlayerRef = mp
                            }.onFailure {
                                audioFocus.abandon()
                                currentOnFallback()
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(
                            st: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            val mp = mediaPlayerRef ?: return
                            applySplashTransform(textureView, width, height, mp.videoWidth, mp.videoHeight)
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

        // Subtle top & bottom gradient scrims so controls stay crisp over embers/chai
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f))
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top controls row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.36f),
                    border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "Pangu · பங்கு",
                        color = Color(0xFFFFF3DC),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { isMuted = !isMuted },
                        modifier = Modifier.testTag("startup_splash_mute_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.42f))
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                contentDescription = if (isMuted) "Unmute opening video" else "Mute opening video",
                                tint = Color(0xFFFDE68A),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    TextButton(
                        onClick = { finishSplash() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                            .testTag("startup_splash_skip_button")
                    ) {
                        Text(
                            text = "Skip",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }
                }
            }

            // Bottom progress + optional replay controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (showDebugControls) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.50f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable {
                                        val mp = mediaPlayerRef ?: return@clickable
                                        if (isPlaying) {
                                            runCatching { mp.pause() }
                                            isPlaying = false
                                        } else {
                                            runCatching {
                                                if (progress >= 0.99f) mp.seekTo(0)
                                                mp.start()
                                            }
                                            isPlaying = true
                                        }
                                    }
                                    .testTag("splash_debug_play_pause"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .clickable {
                                        val mp = mediaPlayerRef ?: return@clickable
                                        runCatching {
                                            mp.seekTo(0)
                                            progress = 0f
                                            mp.start()
                                        }
                                        isPlaying = true
                                    }
                                    .testTag("splash_debug_replay"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay,
                                    contentDescription = "Replay",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            TextButton(
                                onClick = { finishSplash() },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(
                                    text = "Done",
                                    color = Color(0xFFFDE68A),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .padding(bottom = 0.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.22f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFFFBBF24), Color(0xFFF59E0B), Color(0xFF34D399))
                                )
                            )
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

/**
 * Center-crops cleanly on portrait phones; fits without cropping on wide tablets/foldables.
 */
private fun applySplashTransform(
    textureView: TextureView,
    viewWidth: Int,
    viewHeight: Int,
    videoWidth: Int,
    videoHeight: Int
) {
    if (viewWidth <= 0 || viewHeight <= 0 || videoWidth <= 0 || videoHeight <= 0) return
    val viewRatio = viewWidth.toFloat() / viewHeight.toFloat()
    val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
    val useCenterCrop = viewRatio <= videoRatio * 1.25f
    val scaleX: Float
    val scaleY: Float
    if (useCenterCrop) {
        if (videoRatio > viewRatio) {
            scaleX = videoRatio / viewRatio
            scaleY = 1f
        } else {
            scaleX = 1f
            scaleY = viewRatio / videoRatio
        }
    } else {
        if (videoRatio > viewRatio) {
            scaleX = 1f
            scaleY = viewRatio / videoRatio
        } else {
            scaleX = videoRatio / viewRatio
            scaleY = 1f
        }
    }
    val matrix = Matrix().apply {
        setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
    }
    textureView.setTransform(matrix)
}
