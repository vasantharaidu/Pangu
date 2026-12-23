package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.util.ImageCompressor

@Composable
fun UserAvatar(
    photoDataUrl: String?,
    displayName: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
    email: String = "",
    showCameraBadge: Boolean = false,
    onClick: (() -> Unit)? = null,
    testTag: String? = null
) {
    val bitmap = remember(photoDataUrl) { ImageCompressor.decodeDataUrl(photoDataUrl) }
    val seedLabel = remember(displayName, email) {
        displayName.trim().ifBlank { email.substringBefore("@").ifBlank { "P" } }
    }
    val initials = remember(seedLabel) { extractInitials(seedLabel, "P") }
    val fallbackGradient = remember(email, seedLabel) {
        val seed = email.trim().lowercase().ifBlank { seedLabel.lowercase() }
        emailAvatarGradient(seed)
    }
    val gradient = if (email.isNotBlank()) {
        fallbackGradient
    } else {
        Brush.linearGradient(
            listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary)
        )
    }
    val baseModifier = modifier
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        .then(
            if (onClick != null) {
                Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onClick)
            } else Modifier
        )

    Box(modifier = baseModifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(gradient)
                .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "$displayName profile picture",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = initials,
                    color = if (email.isNotBlank()) Color.White else MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = (size.value * 0.36f).coerceIn(11f, 28f).sp
                )
            }
        }
        if (showCameraBadge) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 2.dp, y = 2.dp)
                    .size(24.dp)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = "Change photo",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun GroupAvatar(
    photoDataUrl: String?,
    groupName: String,
    size: Dp = 44.dp,
    shape: Shape = RoundedCornerShape(14.dp),
    modifier: Modifier = Modifier,
    showCameraBadge: Boolean = false,
    onClick: (() -> Unit)? = null,
    testTag: String? = null
) {
    val bitmap = remember(photoDataUrl) { ImageCompressor.decodeDataUrl(photoDataUrl) }
    val containerColor = MaterialTheme.colorScheme.primaryContainer
    val contentColor = MaterialTheme.colorScheme.onPrimaryContainer

    val baseModifier = modifier
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        .then(
            if (onClick != null) {
                Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onClick)
            } else Modifier
        )

    Box(modifier = baseModifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(containerColor)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "$groupName group picture",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val letter = extractInitials(groupName, "")
                if (letter.isNotEmpty() && size >= 36.dp) {
                    Text(
                        text = letter,
                        color = contentColor,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = (size.value * 0.36f).coerceIn(12f, 24f).sp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Group,
                        contentDescription = "$groupName icon",
                        tint = contentColor,
                        modifier = Modifier.size((size.value * 0.52f).dp)
                    )
                }
            }
        }
        if (showCameraBadge) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 3.dp, y = 3.dp)
                    .size(22.dp)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = "Change group photo",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

private fun extractInitials(name: String, fallback: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (parts.isEmpty()) return fallback
    return if (parts.size == 1) {
        parts[0].take(2).uppercase()
    } else {
        "${parts[0].first()}${parts[1].first()}".uppercase()
    }
}

private fun emailAvatarGradient(seed: String): Brush {
    val palettes = listOf(
        Color(0xFF0F766E) to Color(0xFF0284C7),
        Color(0xFF4F46E5) to Color(0xFF7C3AED),
        Color(0xFFBE185D) to Color(0xFFEA580C),
        Color(0xFF047857) to Color(0xFF16A34A),
        Color(0xFFB45309) to Color(0xFFDC2626),
        Color(0xFF0369A1) to Color(0xFF1D4ED8),
        Color(0xFF6D28D9) to Color(0xFFC026D3),
        Color(0xFF334155) to Color(0xFF0E7490)
    )
    var hash = 0
    for (ch in seed) hash = (hash * 31 + ch.code)
    val idx = (hash and 0x7FFFFFFF) % palettes.size
    val (start, end) = palettes[idx]
    return Brush.linearGradient(listOf(start, end))
}
