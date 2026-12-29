package com.example.ui.components

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.abs
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

/**
 * Hardware-accelerated Chai Kadai video banner rendered via TextureView + MediaPlayer.
 * - When [syncProgress] is null: plays once (no infinite loop) and offers a Replay button when finished.
 * - When [syncProgress] is non-null (0f..1f): pauses auto-play and scrubs dynamically to match
 *   the update/download progress from 0% to 100%.
 */
@Composable
fun TeaKadaiVideoBanner(
    modifier: Modifier = Modifier,
    turboSpeed: Boolean = false,
    syncProgress: Float? = null,
    fallback: @Composable () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isMuted by remember { mutableStateOf(false) }
    var playbackFailed by remember { mutableStateOf(false) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var durationMs by remember { mutableIntStateOf(0) }
    var hasCompleted by remember { mutableStateOf(false) }
    var isPrepared by remember { mutableStateOf(false) }
    var lastAppliedTurbo by remember { mutableStateOf(false) }
    var lastSeekMs by remember { mutableLongStateOf(-1L) }

    if (playbackFailed) {
        Box(modifier = modifier) { fallback() }
        return
    }

    LaunchedEffect(isMuted, mediaPlayerRef) {
        val vol = if (isMuted) 0f else 1f
        runCatching { mediaPlayerRef?.setVolume(vol, vol) }
    }

    LaunchedEffect(turboSpeed, mediaPlayerRef, syncProgress, isPrepared) {
        val mp = mediaPlayerRef ?: return@LaunchedEffect
        if (!isPrepared || syncProgress != null) return@LaunchedEffect
        if (turboSpeed == lastAppliedTurbo) return@LaunchedEffect
        runCatching {
            val speed = if (turboSpeed) 1.35f else 1.0f
            mp.playbackParams = mp.playbackParams.setSpeed(speed)
            lastAppliedTurbo = turboSpeed
        }
    }

    LaunchedEffect(syncProgress, mediaPlayerRef, durationMs, isPrepared) {
        val mp = mediaPlayerRef ?: return@LaunchedEffect
        val target = syncProgress ?: return@LaunchedEffect
        if (!isPrepared || durationMs <= 0) return@LaunchedEffect
        val clamped = target.coerceIn(0f, 1f)
        val seekMs = (clamped * durationMs).toLong().coerceIn(0L, durationMs.toLong())
        val shouldSeek = lastSeekMs < 0L || abs(seekMs - lastSeekMs) >= 120L || clamped == 0f || clamped >= 1f
        if (shouldSeek) {
            runCatching {
                if (mp.isPlaying) mp.pause()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    mp.seekTo(seekMs, MediaPlayer.SEEK_CLOSEST)
                } else {
                    mp.seekTo(seekMs.toInt())
                }
                lastSeekMs = seekMs
            }
        }
        hasCompleted = clamped >= 1f
    }

    DisposableEffect(lifecycleOwner, syncProgress, hasCompleted) {
        val observer = LifecycleEventObserver { _, event ->
            val mp = mediaPlayerRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> runCatching { if (mp.isPlaying) mp.pause() }
                Lifecycle.Event.ON_RESUME -> {
                    if (syncProgress == null && !hasCompleted) {
                        runCatching { if (!mp.isPlaying) mp.start() }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { mediaPlayerRef?.stop() }
            runCatching { mediaPlayerRef?.release() }
            mediaPlayerRef = null
            isPrepared = false
            lastAppliedTurbo = false
            lastSeekMs = -1L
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
                                    isLooping = false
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
                                        durationMs = prepared.duration.coerceAtLeast(0)
                                        isPrepared = true
                                        lastAppliedTurbo = false
                                        applyCenterCropTransform(
                                            textureView,
                                            textureView.width.takeIf { it > 0 } ?: viewWidth,
                                            textureView.height.takeIf { it > 0 } ?: viewHeight,
                                            prepared.videoWidth,
                                            prepared.videoHeight
                                        )
                                        val activeProgress = syncProgress
                                        if (activeProgress != null && durationMs > 0) {
                                            val clamped = activeProgress.coerceIn(0f, 1f)
                                            val seekMs = (clamped * durationMs).toLong().coerceIn(0L, durationMs.toLong())
                                            runCatching {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                    prepared.seekTo(seekMs, MediaPlayer.SEEK_CLOSEST)
                                                } else {
                                                    prepared.seekTo(seekMs.toInt())
                                                }
                                                lastSeekMs = seekMs
                                            }
                                            hasCompleted = clamped >= 1f
                                        } else {
                                            hasCompleted = false
                                            lastSeekMs = 0L
                                            prepared.start()
                                            if (turboSpeed) {
                                                runCatching {
                                                    prepared.playbackParams = prepared.playbackParams.setSpeed(1.35f)
                                                    lastAppliedTurbo = true
                                                }
                                            }
                                        }
                                    }
                                    setOnCompletionListener {
                                        hasCompleted = true
                                        lastSeekMs = durationMs.toLong()
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        isPrepared = false
                                        playbackFailed = true
                                        true
                                    }
                                    prepareAsync()
                                }
                                mediaPlayerRef = mp
                            }.onFailure {
                                isPrepared = false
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
                            isPrepared = false
                            lastAppliedTurbo = false
                            lastSeekMs = -1L
                            surface?.release()
                            surface = null
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                }
            }
        )

        if (syncProgress != null) {
            val pct = (syncProgress.coerceIn(0f, 1f) * 100f).toInt()
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("upgrade_video_sync_badge")
            ) {
                Text(
                    text = if (pct >= 100) "Ready • 100%" else "Update • $pct%",
                    color = Color(0xFFFDE68A),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (syncProgress == null && hasCompleted) {
            IconButton(
                onClick = {
                    val mp = mediaPlayerRef ?: return@IconButton
                    hasCompleted = false
                    lastSeekMs = 0L
                    runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            mp.seekTo(0L, MediaPlayer.SEEK_PREVIOUS_SYNC)
                        } else {
                            mp.seekTo(0)
                        }
                        mp.start()
                        if (turboSpeed != lastAppliedTurbo) {
                            mp.playbackParams = mp.playbackParams.setSpeed(if (turboSpeed) 1.35f else 1.0f)
                            lastAppliedTurbo = turboSpeed
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(2.dp)
                    .testTag("upgrade_video_replay_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.56f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = "Replay update video",
                        tint = Color(0xFFFDE68A),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (syncProgress == null) {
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
