package com.example.ui.screens

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

data class ChangelogReelChapter(
    val fromVersion: String,
    val toVersion: String,
    val headline: String,
    val tag: String,
    val accentStart: Color,
    val accentEnd: Color,
    val highlights: List<String>
)

val DEFAULT_CHANGELOG_CHAPTERS: List<ChangelogReelChapter> = listOf(
    ChangelogReelChapter(
        fromVersion = "v1.0.43",
        toVersion = "v1.0.44",
        headline = "Instant Web PWA Launch",
        tag = "FIX",
        accentStart = Color(0xFF0EA5E9),
        accentEnd = Color(0xFF6366F1),
        highlights = listOf(
            "Fixed Web PWA startup SyntaxError on ourpangu.web.app",
            "Network-first Service Worker prevents stale module crashes",
            "Non-blocking auth boot & preserved Follow Phone theme"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.44",
        toVersion = "v1.0.45",
        headline = "Cycle Safety & Festivals",
        tag = "NEW",
        accentStart = Color(0xFF10B981),
        accentEnd = Color(0xFF06B6D4),
        highlights = listOf(
            "Two-person Revert Close Month with zero-sum checks",
            "Worldwide festivals across 12 currencies & Christmas FX",
            "Animated Chai Kadai update showcase under 20 MB"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.45",
        toVersion = "v1.0.46",
        headline = "Wrap Accuracy & Reversals",
        tag = "FIX",
        accentStart = Color(0xFFF59E0B),
        accentEnd = Color(0xFFEA580C),
        highlights = listOf(
            "Early Close Notice when closing before month end",
            "Unblocked revert when cancelled late entries net to ₹0",
            "Cycle-scoped Monthly Wrap & Sync Stored Balances"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.46",
        toVersion = "v1.0.47",
        headline = "Tea Kadai Polish & Privacy",
        tag = "NEW",
        accentStart = Color(0xFFEC4899),
        accentEnd = Color(0xFF8B5CF6),
        highlights = listOf(
            "Meter-tea pouring upgrade scene with 5-tap Easter egg",
            "Harmonized Theme Pack switches & faster Sign Out",
            "Truly anonymous Feedback & Photo Picker DP upload"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.47",
        toVersion = "v1.0.48",
        headline = "Owner Reset & Character Voices",
        tag = "NEW",
        accentStart = Color(0xFF14B8A6),
        accentEnd = Color(0xFF0284C7),
        highlights = listOf(
            "Archive & Start Fresh (₹0.00) or double-confirm reset",
            "Full Revert Close Month with email approval notices",
            "Transaction popups, spring buttons & natural voices"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.48",
        toVersion = "v1.0.49",
        headline = "Liquid Glass Splash & Wrap Share",
        tag = "NEW",
        accentStart = Color(0xFFF97316),
        accentEnd = Color(0xFF14B8A6),
        highlights = listOf(
            "6-scene Pangu (பங்கு) startup splash with Replay controls",
            "Re-importable backup CSV before archiving & clearing",
            "Readable Group Email + Monthly Wrap PNG for WhatsApp",
            "Clean launcher app name: plain \"Pangu\""
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.49",
        toVersion = "v1.0.50",
        headline = "Member Photos, Cropper & Share Sheet",
        tag = "NEW",
        accentStart = Color(0xFF0EA5E9),
        accentEnd = Color(0xFF8B5CF6),
        highlights = listOf(
            "Member avatars visible across Member, Settlements & Chat",
            "Interactive zoom, pan & rotate image cropper (DP & Group)",
            "Share App (APK or Link) bottom sheet with live APK size"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.50",
        toVersion = "v1.0.51",
        headline = "Pull-to-Refresh, Web Link & Chai Kadai Video",
        tag = "NEW",
        accentStart = Color(0xFFF59E0B),
        accentEnd = Color(0xFF10B981),
        highlights = listOf(
            "Pull down to refresh on all main tabs & group tabs",
            "Share Download Link now includes iOS & Web URL",
            "New animated Chai Kadai update screen video with audio"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.51",
        toVersion = "v1.0.52",
        headline = "Opening Video, Chai Kadai v3 & Release Fix",
        tag = "NEW",
        accentStart = Color(0xFFF97316),
        accentEnd = Color(0xFF14B8A6),
        highlights = listOf(
            "Opening app video with audio, mute, Skip & fallback",
            "Chai Kadai update video with drink close-ups & token line",
            "Removed stray Studio Mobile workflow — always Pangu.apk"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.52",
        toVersion = "v1.0.53",
        headline = "Phone-Number Groups & 1-Tap Group SMS",
        tag = "NEW",
        accentStart = Color(0xFF10B981),
        accentEnd = Color(0xFF0EA5E9),
        highlights = listOf(
            "Bulk paste phone numbers (optional names) in Create Group",
            "Optional email at creation — link Google login later",
            "1-tap Group SMS with all numbers & cycle balance summary"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.53",
        toVersion = "v1.0.54",
        headline = "Tanglish SMS Composer & Updater Fallback",
        tag = "RELEASE",
        accentStart = Color(0xFFF59E0B),
        accentEnd = Color(0xFF14B8A6),
        highlights = listOf(
            "Editable Group SMS with Summary, Reminder & Quick Note",
            "Tanglish greeting, Total Spend & Share/Copy actions",
            "Updater falls back across releases for newest Pangu.apk"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.54",
        toVersion = "v1.0.55",
        headline = "Member-Only Push Security & Token Cleanup",
        tag = "RELEASE",
        accentStart = Color(0xFF10B981),
        accentEnd = Color(0xFF6366F1),
        highlights = listOf(
            "Device FCM token cleared automatically on sign-out & delete",
            "Hardened free-forever reminder sender (active members only)",
            "Server-only Firestore lock prevents replayed alerts"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.55",
        toVersion = "v1.0.56",
        headline = "Clean Opening Video, Synced Updates & Smart Greetings",
        tag = "RELEASE",
        accentStart = Color(0xFFF59E0B),
        accentEnd = Color(0xFFEC4899),
        highlights = listOf(
            "Gemini sparkle logo removed from opening splash video",
            "Update video plays once or syncs 0% → 100% with download",
            "Festivals auto-advance cleanly or stay blank when over"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.56",
        toVersion = "v1.0.57",
        headline = "Perpetual Global Festivals & Calendar Picker",
        tag = "RELEASE",
        accentStart = Color(0xFFF97316),
        accentEnd = Color(0xFF38BDF8),
        highlights = listOf(
            "64 Indian & International festivals auto-computed every year",
            "Perpetual festival browser with year stepper & filters",
            "Calendar date pickers for custom manual festivals"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.57",
        toVersion = "v1.0.58",
        headline = "Video, Audio & Download Sync + Audio Focus",
        tag = "RELEASE",
        accentStart = Color(0xFFF59E0B),
        accentEnd = Color(0xFF10B981),
        highlights = listOf(
            "Update video, audio & download progress synced live 0% → 100%",
            "Boost-without-sugar timing & polished celebration ending",
            "Zero-B-frame opening video + polite Android audio focus"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.58",
        toVersion = "v1.0.59",
        headline = "Install & Upgrade Welcome Showcase Video",
        tag = "RELEASE",
        accentStart = Color(0xFF16A34A),
        accentEnd = Color(0xFFF59E0B),
        highlights = listOf(
            "New Tamil voiceover Pangu opening video (logo-free, 2.1 MB)",
            "Plays only on first install or newer version upgrade",
            "Instant daily launches & manual replay in Theme Packs"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.59",
        toVersion = "v1.0.60",
        headline = "Peer Confirmation for Expense Changes",
        tag = "RELEASE",
        accentStart = Color(0xFF0A66FF),
        accentEnd = Color(0xFF14B8A6),
        highlights = listOf(
            "All multi-member expense edits & deletes queue for confirmation",
            "Balances & adjustments stay untouched until a peer confirms",
            "Original payer, admin, or any other member can confirm/reject"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.60",
        toVersion = "v1.0.61",
        headline = "Creator & Admin Review Controls",
        tag = "RELEASE",
        accentStart = Color(0xFF10B981),
        accentEnd = Color(0xFF0A66FF),
        highlights = listOf(
            "Group creators & app admin can confirm, reject, or cancel own requests",
            "Regular members still require another member's confirmation",
            "Clearer eligible-approver labels excluding the requester"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.61",
        toVersion = "v1.0.62",
        headline = "Quick Nav, Bottom Audit & Smart Categories",
        tag = "RELEASE",
        accentStart = Color(0xFF14B8A6),
        accentEnd = Color(0xFF6366F1),
        highlights = listOf(
            "Back & Home navigation bar with history on Web & Android",
            "Pinned Activity Audit bar inside Group Details",
            "Simplified Add Expense & offline Smart Category auto-detection"
        )
    ),
    ChangelogReelChapter(
        fromVersion = "v1.0.62",
        toVersion = "v1.0.63",
        headline = "Silent Background Updates",
        tag = "LATEST",
        accentStart = Color(0xFF0EA5E9),
        accentEnd = Color(0xFF10B981),
        highlights = listOf(
            "Silent Android APK downloads with archive validation & 1-tap Install",
            "Auto-cleans stale update files after manual or in-app upgrades",
            "Silent Web PWA cache refresh & safe auto-reload when idle"
        )
    )
)

private const val CHAPTER_DURATION_MS = 5600L

@Composable
fun ChangelogVideoBannerCard(
    onPlayFullReel: () -> Unit,
    onPlayLatestUpgrade: () -> Unit,
    modifier: Modifier = Modifier
) {
    val inf = rememberInfiniteTransition(label = "cl_banner")
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "cl_banner_phase"
    )
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("changelog_video_banner_card"),
        shape = RoundedCornerShape(22.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(0xFF23160E),
                            Color(0xFF16272B),
                            Color(0xFF1B1931)
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.linearGradient(listOf(Color(0xFFF97316), Color(0xFF14B8A6)))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Watch Release Video",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Release Changelog Video",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "v1.0.44 → v1.0.63 • Animated reel with BGM",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFD6E2EA)
                            )
                        }
                    }
                    EqualizerBars(phase = phase, active = true, color = Color(0xFF5EEAD4))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPlayFullReel,
                        shape = RoundedCornerShape(99.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF14B8A6),
                            contentColor = Color(0xFF042F2E)
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("play_full_changelog_video_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Play Full Reel", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    TextButton(
                        onClick = onPlayLatestUpgrade,
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(99.dp))
                            .testTag("play_latest_changelog_video_button")
                    ) {
                        Text("62 → 63", color = Color(0xFFFDE68A), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun ChangelogVideoDialog(
    chapters: List<ChangelogReelChapter> = DEFAULT_CHANGELOG_CHAPTERS,
    initialChapterIndex: Int = 0,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        ChangelogVideoPlayerContent(
            chapters = chapters,
            initialChapterIndex = initialChapterIndex,
            onClose = onDismiss
        )
    }
}

@Composable
private fun ChangelogVideoPlayerContent(
    chapters: List<ChangelogReelChapter>,
    initialChapterIndex: Int,
    onClose: () -> Unit
) {
    val safeChapters = chapters.ifEmpty { DEFAULT_CHANGELOG_CHAPTERS }
    var chapterIndex by remember { mutableIntStateOf(initialChapterIndex.coerceIn(0, safeChapters.lastIndex)) }
    var isPlaying by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var progress by remember { mutableFloatStateOf(0f) }
    var finished by remember { mutableStateOf(false) }

    val chapter = safeChapters[chapterIndex]

    // Synthesized ambient lo-fi BGM using native AudioTrack (0 KB bundled audio bloat).
    val bgmPlayer = remember { PanguAmbientBgmPlayer() }
    DisposableEffect(Unit) {
        onDispose { bgmPlayer.stop() }
    }
    LaunchedEffect(isPlaying, isMuted, finished) {
        if (isPlaying && !isMuted && !finished) {
            withContext(Dispatchers.IO) { bgmPlayer.start() }
        } else {
            bgmPlayer.pause()
        }
    }

    LaunchedEffect(chapterIndex, isPlaying, playbackSpeed, finished) {
        if (!isPlaying || finished) return@LaunchedEffect
        val stepMs = 40L
        val inc = (stepMs.toFloat() * playbackSpeed) / CHAPTER_DURATION_MS.toFloat()
        while (isActive && isPlaying && !finished) {
            delay(stepMs)
            val next = progress + inc
            if (next >= 1f) {
                if (chapterIndex < safeChapters.lastIndex) {
                    progress = 0f
                    chapterIndex += 1
                } else {
                    progress = 1f
                    isPlaying = false
                    finished = true
                }
                break
            } else {
                progress = next
            }
        }
    }

    val inf = rememberInfiniteTransition(label = "cl_player_bg")
    val drift by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing)),
        label = "cl_drift"
    )
    val eqPhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "cl_eq"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E131B))
    ) {
        // Animated ambient Liquid Glass canvas backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(
                Brush.verticalGradient(
                    listOf(Color(0xFF0D111A), Color(0xFF141D26), Color(0xFF1B1410))
                )
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(chapter.accentStart.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(w * (0.28f + 0.14f * cos(drift)), h * (0.24f + 0.08f * sin(drift))),
                    radius = w * 0.72f
                ),
                radius = w * 0.72f,
                center = Offset(w * (0.28f + 0.14f * cos(drift)), h * (0.24f + 0.08f * sin(drift)))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(chapter.accentEnd.copy(alpha = 0.36f), Color.Transparent),
                    center = Offset(w * (0.76f + 0.12f * sin(drift)), h * (0.70f + 0.08f * cos(drift))),
                    radius = w * 0.68f
                ),
                radius = w * 0.68f,
                center = Offset(w * (0.76f + 0.12f * sin(drift)), h * (0.70f + 0.08f * cos(drift)))
            )
            // Floating subtle bokeh sparks
            repeat(12) { i ->
                val t = drift + i * 0.65f
                val bx = ((i * 0.173f + 0.08f * sin(t)) % 1f + 1f) % 1f * w
                val by = ((i * 0.291f + 0.05f * cos(t * 0.8f)) % 1f + 1f) % 1f * h
                drawCircle(
                    color = Color.White.copy(alpha = 0.08f + 0.06f * abs(sin(t))),
                    radius = (3f + (i % 4) * 2.2f).dp.toPx(),
                    center = Offset(bx, by)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: version transition + equalizer + mute + close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = Color.White.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = Color(0xFF5EEAD4),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${chapter.fromVersion} → ${chapter.toVersion}",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EqualizerBars(
                        phase = eqPhase,
                        active = isPlaying && !isMuted && !finished,
                        color = chapter.accentEnd
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = { isMuted = !isMuted },
                        modifier = Modifier.testTag("changelog_video_mute_button")
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (isMuted) "Unmute BGM" else "Mute BGM",
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("changelog_video_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Release Video",
                            tint = Color.White
                        )
                    }
                }
            }

            // Center animated reel card
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = chapterIndex,
                    transitionSpec = {
                        val forward = targetState >= initialState
                        (slideInHorizontally(tween(420, easing = FastOutSlowInEasing)) { w ->
                            if (forward) w / 4 else -w / 4
                        } + fadeIn(tween(340))) togetherWith (slideOutHorizontally(tween(320)) { w ->
                            if (forward) -w / 4 else w / 4
                        } + fadeOut(tween(240)))
                    },
                    label = "cl_chapter_transition"
                ) { idx ->
                    val current = safeChapters[idx]
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 460.dp),
                        shape = RoundedCornerShape(28.dp),
                        color = Color.White.copy(alpha = 0.11f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = current.accentStart.copy(alpha = 0.28f),
                                    border = BorderStroke(1.dp, current.accentStart.copy(alpha = 0.6f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = Color(0xFFFDE68A),
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = current.tag,
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.8.sp
                                        )
                                    }
                                }
                                Text(
                                    text = "${idx + 1} / ${safeChapters.size}",
                                    color = Color(0xFFD6E2EA),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "${current.fromVersion}  →  ${current.toVersion}",
                                    color = Color(0xFFFDE68A),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                Text(
                                    text = current.headline,
                                    color = Color.White,
                                    fontSize = 26.sp,
                                    lineHeight = 32.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                current.highlights.forEachIndexed { bIdx, line ->
                                    val threshold = 0.08f + bIdx * 0.16f
                                    val visible = progress >= threshold || !isPlaying || finished
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (visible) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.04f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (visible) current.accentEnd.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.08f)
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = if (visible) Color(0xFF5EEAD4) else Color.White.copy(alpha = 0.28f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = line,
                                                color = if (visible) Color.White else Color.White.copy(alpha = 0.55f),
                                                fontSize = 13.5.sp,
                                                lineHeight = 19.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom timeline + playback controls + version jump strip
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Version jump pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    safeChapters.forEachIndexed { idx, c ->
                        val active = idx == chapterIndex
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(99.dp))
                                .clickable {
                                    chapterIndex = idx
                                    progress = 0f
                                    finished = false
                                    isPlaying = true
                                }
                                .testTag("changelog_jump_${c.toVersion}"),
                            shape = RoundedCornerShape(99.dp),
                            color = if (active) chapter.accentStart else Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, if (active) Color.White.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.18f))
                        ) {
                            Text(
                                text = c.toVersion,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // Segmented progress bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    safeChapters.indices.forEach { idx ->
                        val fill = when {
                            idx < chapterIndex -> 1f
                            idx == chapterIndex -> progress
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(99.dp))
                                .background(Color.White.copy(alpha = 0.22f))
                        ) {
                            if (fill > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fill)
                                        .fillMaxSize()
                                        .background(
                                            Brush.horizontalGradient(listOf(chapter.accentStart, chapter.accentEnd))
                                        )
                                )
                            }
                        }
                    }
                }

                // Transport controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = { playbackSpeed = if (playbackSpeed >= 1.4f) 1f else 1.5f },
                        modifier = Modifier.testTag("changelog_video_speed_button")
                    ) {
                        Text(
                            text = if (playbackSpeed >= 1.4f) "1.5x" else "1x",
                            color = Color(0xFFFDE68A),
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (chapterIndex > 0) {
                                    chapterIndex -= 1
                                    progress = 0f
                                    finished = false
                                }
                            },
                            enabled = chapterIndex > 0
                        ) {
                            Icon(
                                Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous version",
                                tint = if (chapterIndex > 0) Color.White else Color.White.copy(alpha = 0.3f)
                            )
                        }
                        Surface(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .clickable {
                                    if (finished) {
                                        chapterIndex = 0
                                        progress = 0f
                                        finished = false
                                        isPlaying = true
                                    } else {
                                        isPlaying = !isPlaying
                                    }
                                }
                                .testTag("changelog_video_play_pause_button"),
                            shape = CircleShape,
                            color = Color(0xFF14B8A6)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when {
                                        finished -> Icons.Rounded.Replay
                                        isPlaying -> Icons.Rounded.Pause
                                        else -> Icons.Rounded.PlayArrow
                                    },
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color(0xFF042F2E),
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                if (chapterIndex < safeChapters.lastIndex) {
                                    chapterIndex += 1
                                    progress = 0f
                                    finished = false
                                }
                            },
                            enabled = chapterIndex < safeChapters.lastIndex
                        ) {
                            Icon(
                                Icons.Rounded.SkipNext,
                                contentDescription = "Next version",
                                tint = if (chapterIndex < safeChapters.lastIndex) Color.White else Color.White.copy(alpha = 0.3f)
                            )
                        }
                    }

                    TextButton(
                        onClick = {
                            chapterIndex = 0
                            progress = 0f
                            finished = false
                            isPlaying = true
                        },
                        modifier = Modifier.testTag("changelog_video_replay_button")
                    ) {
                        Text("Replay", color = Color.White.copy(alpha = 0.88f))
                    }
                }
            }
        }
    }
}

@Composable
private fun EqualizerBars(
    phase: Float,
    active: Boolean,
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 24.dp, height = 18.dp)) {
        val barCount = 4
        val gap = 3.dp.toPx()
        val barW = (size.width - gap * (barCount - 1)) / barCount
        repeat(barCount) { i ->
            val wave = if (active) {
                0.28f + 0.68f * abs(sin((phase * 2 * PI + i * 0.9).toFloat()))
            } else {
                0.20f
            }
            val barH = size.height * wave
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (barW + gap), size.height - barH),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2, barW / 2)
            )
        }
    }
}

/**
 * Lightweight, zero-asset ambient lo-fi BGM synthesizer using Android's AudioTrack.
 * Plays a gentle Fmaj7 -> Em7 -> Dm7 -> Cmaj7 Rhodes-like arpeggio with soft shimmer.
 */
private class PanguAmbientBgmPlayer {
    @Volatile
    private var playing = false

    @Volatile
    private var released = false

    private var track: AudioTrack? = null
    private var sampleCursor = 0L

    private val sampleRate = 22050
    // Fmaj7, Em7, Dm7, Cmaj7 in Hz
    private val chords = arrayOf(
        doubleArrayOf(174.61, 220.00, 261.63, 329.63),
        doubleArrayOf(164.81, 196.00, 246.94, 293.66),
        doubleArrayOf(146.83, 174.61, 220.00, 261.63),
        doubleArrayOf(130.81, 164.81, 196.00, 246.94)
    )
    private val arpNotes = arrayOf(
        doubleArrayOf(523.25, 659.25, 440.00, 659.25),
        doubleArrayOf(493.88, 587.33, 392.00, 587.33),
        doubleArrayOf(440.00, 523.25, 349.23, 523.25),
        doubleArrayOf(392.00, 493.88, 329.63, 493.88)
    )

    fun start() {
        if (released) return
        playing = true
        runCatching {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            val audioTrack = track ?: AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build().also { track = it }

            audioTrack.play()
            val chunk = ShortArray(1024)
            val chordLenSamples = (sampleRate * 2.8).toInt()
            val noteLenSamples = chordLenSamples / 4

            while (playing && !released) {
                for (i in chunk.indices) {
                    val s = sampleCursor++
                    val chordIdx = ((s / chordLenSamples) % chords.size).toInt()
                    val posInChord = (s % chordLenSamples).toDouble()
                    val chordT = posInChord / chordLenSamples

                    // Soft pad envelope
                    val padEnv = when {
                        chordT < 0.08 -> chordT / 0.08
                        chordT > 0.85 -> (1.0 - chordT) / 0.15
                        else -> 1.0
                    }

                    val timeSec = s.toDouble() / sampleRate
                    var sample = 0.0
                    val chord = chords[chordIdx]
                    for (freq in chord) {
                        sample += sin(2.0 * PI * freq * timeSec) * 0.10 * padEnv
                    }

                    // Gentle plucked arpeggio bell
                    val noteIdx = ((posInChord / noteLenSamples).toInt()).coerceIn(0, 3)
                    val notePosSec = (posInChord % noteLenSamples) / sampleRate
                    val bellEnv = exp(-notePosSec * 4.5) * (1.0 - exp(-notePosSec * 85.0))
                    val bellFreq = arpNotes[chordIdx][noteIdx]
                    sample += sin(2.0 * PI * bellFreq * timeSec) * 0.11 * bellEnv
                    sample += sin(2.0 * PI * bellFreq * 2.0 * timeSec) * 0.025 * bellEnv

                    // Master soft gain so BGM feels warm and never harsh
                    val pcm = (sample * 0.55 * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    chunk[i] = pcm.toShort()
                }
                audioTrack.write(chunk, 0, chunk.size)
            }
        }
    }

    fun pause() {
        playing = false
        runCatching { track?.pause() }
    }

    fun stop() {
        released = true
        playing = false
        runCatching {
            track?.pause()
            track?.flush()
            track?.release()
        }
        track = null
    }
}
