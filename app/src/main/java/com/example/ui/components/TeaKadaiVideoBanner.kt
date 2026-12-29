package com.example.ui.components

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.SystemClock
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.abs

/**
 * Hardware-accelerated Chai Kadai video banner rendered via TextureView + MediaPlayer.
 * - When [syncProgress] is null: plays once with synced audio & polite audio focus, then shows Replay.
 * - When [syncProgress] is 0f..1f: keeps video, audio, and download progress aligned in real time —
 *   playing smoothly at a natural clamped speed (0.75x..1.45x) while bytes flow, re-syncing on large
 *   jumps, pausing cleanly if stalled or at 100%, and letting users replay with sound once ready.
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
    var lastAppliedSpeed by remember { mutableFloatStateOf(1.0f) }
    var lastSeekMs by remember { mutableLongStateOf(-1L) }
    var lastProgressValue by remember { mutableFloatStateOf(-1f) }
    var lastProgressChangeMs by remember { mutableLongStateOf(0L) }
    var replayingAtReady by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableIntStateOf(0) }

    val currentMuted by rememberUpdatedState(isMuted)
    val currentSyncProgress by rememberUpdatedState(syncProgress)
    val currentTurbo by rememberUpdatedState(turboSpeed)

    val audioFocus = remember(context) {
        VideoAudioFocusHelper(context) { change ->
            val mp = mediaPlayerRef ?: return@VideoAudioFocusHelper
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS,
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    runCatching { if (mp.isPlaying) mp.pause() }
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

    fun applySpeedIfChanged(mp: MediaPlayer, speed: Float) {
        val clampedSpeed = speed.coerceIn(0.75f, 1.45f)
        if (abs(clampedSpeed - lastAppliedSpeed) < 0.04f) return
        runCatching {
            mp.playbackParams = mp.playbackParams.setSpeed(clampedSpeed)
            lastAppliedSpeed = clampedSpeed
        }
    }

    fun seekCleanly(mp: MediaPlayer, seekMs: Long, exact: Boolean) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                mp.seekTo(seekMs, if (exact) MediaPlayer.SEEK_CLOSEST else MediaPlayer.SEEK_PREVIOUS_SYNC)
            } else {
                mp.seekTo(seekMs.toInt())
            }
            lastSeekMs = seekMs
            currentPosMs = seekMs.toInt()
        }
    }

    if (playbackFailed) {
        Box(modifier = modifier) { fallback() }
        return
    }

    LaunchedEffect(isMuted, mediaPlayerRef) {
        val vol = if (isMuted) 0f else 1f
        runCatching { mediaPlayerRef?.setVolume(vol, vol) }
        if (isMuted) {
            audioFocus.abandon()
        } else if (mediaPlayerRef?.isPlaying == true) {
            audioFocus.request()
        }
    }

    // Track timestamp when download progress last advanced so stalled downloads pause cleanly.
    LaunchedEffect(syncProgress) {
        val p = syncProgress
        if (p == null) {
            lastProgressValue = -1f
            replayingAtReady = false
            return@LaunchedEffect
        }
        val clamped = p.coerceIn(0f, 1f)
        if (clamped < 1f) replayingAtReady = false
        if (abs(clamped - lastProgressValue) >= 0.002f) {
            lastProgressValue = clamped
            lastProgressChangeMs = SystemClock.elapsedRealtime()
        }
    }

    // Handle Easter egg turbo speed cleanly when not in download-sync mode.
    LaunchedEffect(turboSpeed, mediaPlayerRef, syncProgress, isPrepared, replayingAtReady) {
        val mp = mediaPlayerRef ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        if (syncProgress != null && !replayingAtReady) return@LaunchedEffect
        val targetSpeed = if (turboSpeed) 1.35f else 1.0f
        if (mp.isPlaying) {
            applySpeedIfChanged(mp, targetSpeed)
        }
    }

    // Live audio+video+download time sync loop while downloading.
    LaunchedEffect(mediaPlayerRef, durationMs, isPrepared, syncProgress == null, replayingAtReady) {
        val mp = mediaPlayerRef ?: return@LaunchedEffect
        if (!isPrepared || durationMs <= 0) return@LaunchedEffect
        while (isActive) {
            val active = currentSyncProgress
            if (active == null || replayingAtReady) {
                currentPosMs = runCatching { mp.currentPosition }.getOrDefault(currentPosMs)
                delay(150L)
                continue
            }
            val clamped = active.coerceIn(0f, 1f)
            val targetMs = (clamped * durationMs).toLong().coerceIn(0L, durationMs.toLong())
            val nowMs = runCatching { mp.currentPosition }.getOrDefault(0).toLong()
            currentPosMs = nowMs.toInt()
            val driftMs = targetMs - nowMs
            val isStalled = lastProgressChangeMs <= 0L || (SystemClock.elapsedRealtime() - lastProgressChangeMs) > 950L

            when {
                clamped >= 1f -> {
                    if (mp.isPlaying) {
                        runCatching { mp.pause() }
                        audioFocus.abandon()
                    }
                    if (lastSeekMs < 0L || abs(durationMs.toLong() - lastSeekMs) >= 120L) {
                        seekCleanly(mp, durationMs.toLong(), exact = true)
                    }
                    hasCompleted = true
                }
                clamped <= 0f || isStalled -> {
                    if (mp.isPlaying) {
                        runCatching { mp.pause() }
                        audioFocus.abandon()
                    }
                    if (lastSeekMs < 0L || abs(targetMs - lastSeekMs) >= 120L) {
                        seekCleanly(mp, targetMs, exact = true)
                    }
                    hasCompleted = false
                }
                else -> {
                    hasCompleted = false
                    if (abs(driftMs) >= 900L) {
                        seekCleanly(mp, targetMs, exact = true)
                    }
                    if (!mp.isPlaying) {
                        if (!currentMuted) audioFocus.request()
                        runCatching { mp.start() }
                    }
                    val desiredSpeed = when {
                        driftMs > 280L -> (1.0f + (driftMs / 1600f)).coerceAtMost(1.45f)
                        driftMs < -280L -> (1.0f + (driftMs / 1800f)).coerceAtLeast(0.75f)
                        else -> 1.0f
                    }
                    applySpeedIfChanged(mp, desiredSpeed)
                }
            }
            delay(180L)
        }
    }

    DisposableEffect(lifecycleOwner, syncProgress, hasCompleted, replayingAtReady) {
        val observer = LifecycleEventObserver { _, event ->
            val mp = mediaPlayerRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    runCatching { if (mp.isPlaying) mp.pause() }
                    audioFocus.abandon()
                }
                Lifecycle.Event.ON_RESUME -> {
                    val canResumeNormal = (currentSyncProgress == null || replayingAtReady) && !hasCompleted
                    if (canResumeNormal) {
                        if (!currentMuted) audioFocus.request()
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
            audioFocus.abandon()
            runCatching { mediaPlayerRef?.stop() }
            runCatching { mediaPlayerRef?.release() }
            mediaPlayerRef = null
            isPrepared = false
            lastAppliedSpeed = 1.0f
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
                                    val vol = if (currentMuted) 0f else 1f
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
                                        lastAppliedSpeed = 1.0f
                                        applyCenterCropTransform(
                                            textureView,
                                            textureView.width.takeIf { it > 0 } ?: viewWidth,
                                            textureView.height.takeIf { it > 0 } ?: viewHeight,
                                            prepared.videoWidth,
                                            prepared.videoHeight
                                        )
                                        val activeProgress = currentSyncProgress
                                        if (activeProgress != null && !replayingAtReady && durationMs > 0) {
                                            val clamped = activeProgress.coerceIn(0f, 1f)
                                            val seekMs = (clamped * durationMs).toLong().coerceIn(0L, durationMs.toLong())
                                            seekCleanly(prepared, seekMs, exact = true)
                                            hasCompleted = clamped >= 1f
                                        } else {
                                            hasCompleted = false
                                            lastSeekMs = 0L
                                            if (!currentMuted) audioFocus.request()
                                            prepared.start()
                                            if (currentTurbo) {
                                                applySpeedIfChanged(prepared, 1.35f)
                                            }
                                        }
                                    }
                                    setOnCompletionListener {
                                        hasCompleted = true
                                        replayingAtReady = false
                                        lastSeekMs = durationMs.toLong()
                                        currentPosMs = durationMs
                                        audioFocus.abandon()
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        isPrepared = false
                                        audioFocus.abandon()
                                        playbackFailed = true
                                        true
                                    }
                                    prepareAsync()
                                }
                                mediaPlayerRef = mp
                            }.onFailure {
                                isPrepared = false
                                audioFocus.abandon()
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
                            audioFocus.abandon()
                            runCatching { mediaPlayerRef?.stop() }
                            runCatching { mediaPlayerRef?.release() }
                            mediaPlayerRef = null
                            isPrepared = false
                            lastAppliedSpeed = 1.0f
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
            val curSec = (currentPosMs / 1000f).coerceAtLeast(0f)
            val totSec = (durationMs / 1000f).coerceAtLeast(0f)
            val timePart = if (totSec > 0f && pct in 1..99) {
                String.format(Locale.US, " · %.1fs / %.1fs", curSec, totSec)
            } else {
                ""
            }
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
                    text = if (pct >= 100) "Ready • 100%" else "Sync • $pct%$timePart",
                    color = Color(0xFFFDE68A),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        val showReplay = hasCompleted && (syncProgress == null || syncProgress >= 1f)
        if (showReplay) {
            IconButton(
                onClick = {
                    val mp = mediaPlayerRef ?: return@IconButton
                    hasCompleted = false
                    if (syncProgress != null && syncProgress >= 1f) replayingAtReady = true
                    seekCleanly(mp, 0L, exact = false)
                    if (!currentMuted) audioFocus.request()
                    runCatching {
                        mp.start()
                        applySpeedIfChanged(mp, if (currentTurbo) 1.35f else 1.0f)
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

        val showMute = syncProgress == null || replayingAtReady || (syncProgress in 0.01f..0.99f)
        if (showMute) {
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
