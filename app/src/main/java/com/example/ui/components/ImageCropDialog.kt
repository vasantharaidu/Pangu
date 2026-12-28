package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.util.ImageCompressor
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Interactive zero-dependency image crop dialog supporting pinch-zoom, drag-pan,
 * zoom slider, 90° rotation, and reset. Outputs a compressed JPEG data URL (<= 112px).
 */
@Composable
fun ImageCropDialog(
    bitmap: Bitmap,
    title: String = "Crop Photo",
    isCircle: Boolean = true,
    onDismiss: () -> Unit,
    onCropped: (String) -> Unit,
    onError: (String) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val srcW = bitmap.width.toFloat().coerceAtLeast(1f)
    val srcH = bitmap.height.toFloat().coerceAtLeast(1f)

    var zoom by remember { mutableFloatStateOf(1f) }
    var offsetXFrac by remember { mutableFloatStateOf(0f) }
    var offsetYFrac by remember { mutableFloatStateOf(0f) }
    var rotationDeg by remember { mutableIntStateOf(0) }
    var viewportPx by remember { mutableFloatStateOf(1f) }
    var isSaving by remember { mutableStateOf(false) }

    fun maxPanFrac(targetZoom: Float, targetRot: Int): Pair<Float, Float> {
        val swapped = (targetRot % 180) != 0
        val effW = if (swapped) srcH else srcW
        val effH = if (swapped) srcW else srcH
        val baseScale = 1f / min(effW, effH)
        val scale = baseScale * targetZoom
        val maxX = max(0f, (effW * scale - 1f) / 2f)
        val maxY = max(0f, (effH * scale - 1f) / 2f)
        return maxX to maxY
    }

    fun applyClamped(newZoom: Float, newOffX: Float, newOffY: Float, newRot: Int) {
        val clampedZoom = newZoom.coerceIn(1f, 4f)
        val normalizedRot = ((newRot % 360) + 360) % 360
        val (maxX, maxY) = maxPanFrac(clampedZoom, normalizedRot)
        zoom = clampedZoom
        rotationDeg = normalizedRot
        offsetXFrac = newOffX.coerceIn(-maxX, maxX)
        offsetYFrac = newOffY.coerceIn(-maxY, maxY)
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .testTag("image_crop_dialog")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Pinch or drag to frame your photo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { if (!isSaving) onDismiss() },
                        enabled = !isSaving,
                        modifier = Modifier.testTag("image_crop_close_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close cropper")
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFF0F172A))
                        .onSizeChanged { size ->
                            viewportPx = size.width.toFloat().coerceAtLeast(1f)
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                if (isSaving) return@detectTransformGestures
                                val v = viewportPx.coerceAtLeast(1f)
                                val nextZoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                                applyClamped(
                                    newZoom = nextZoom,
                                    newOffX = offsetXFrac + pan.x / v,
                                    newOffY = offsetYFrac + pan.y / v,
                                    newRot = rotationDeg
                                )
                            }
                        }
                        .testTag("image_crop_canvas")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val v = min(size.width, size.height)
                        val swapped = (rotationDeg % 180) != 0
                        val effW = if (swapped) srcH else srcW
                        val effH = if (swapped) srcW else srcH
                        val baseScale = v / min(effW, effH)
                        val scale = baseScale * zoom
                        val panX = offsetXFrac * v
                        val panY = offsetYFrac * v

                        withTransform({
                            translate(left = size.width / 2f + panX, top = size.height / 2f + panY)
                            rotate(degrees = rotationDeg.toFloat(), pivot = Offset.Zero)
                            scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                            translate(left = -srcW / 2f, top = -srcH / 2f)
                        }) {
                            drawImage(
                                image = imageBitmap,
                                srcOffset = IntOffset.Zero,
                                srcSize = IntSize(bitmap.width, bitmap.height),
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(bitmap.width, bitmap.height)
                            )
                        }

                        val maskPath = Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(Rect(0f, 0f, size.width, size.height))
                            val inset = v * 0.05f
                            val cropSide = v - inset * 2f
                            val cropRect = Rect(
                                left = (size.width - cropSide) / 2f,
                                top = (size.height - cropSide) / 2f,
                                right = (size.width + cropSide) / 2f,
                                bottom = (size.height + cropSide) / 2f
                            )
                            if (isCircle) {
                                addOval(cropRect)
                            } else {
                                addRoundRect(
                                    RoundRect(
                                        rect = cropRect,
                                        cornerRadius = CornerRadius(cropSide * 0.22f, cropSide * 0.22f)
                                    )
                                )
                            }
                        }
                        drawPath(path = maskPath, color = Color.Black.copy(alpha = 0.56f))

                        val inset = v * 0.05f
                        val cropSide = v - inset * 2f
                        val left = (size.width - cropSide) / 2f
                        val top = (size.height - cropSide) / 2f
                        val borderStroke = Stroke(width = 2.dp.toPx())
                        if (isCircle) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.92f),
                                radius = cropSide / 2f,
                                center = Offset(size.width / 2f, size.height / 2f),
                                style = borderStroke
                            )
                        } else {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.92f),
                                topLeft = Offset(left, top),
                                size = Size(cropSide, cropSide),
                                cornerRadius = CornerRadius(cropSide * 0.22f, cropSide * 0.22f),
                                style = borderStroke
                            )
                        }

                        // Subtle rule-of-thirds guides for balanced framing
                        val guideColor = Color.White.copy(alpha = 0.22f)
                        val third = cropSide / 3f
                        drawLine(guideColor, Offset(left + third, top + cropSide * 0.08f), Offset(left + third, top + cropSide * 0.92f), 1.dp.toPx())
                        drawLine(guideColor, Offset(left + third * 2f, top + cropSide * 0.08f), Offset(left + third * 2f, top + cropSide * 0.92f), 1.dp.toPx())
                        drawLine(guideColor, Offset(left + cropSide * 0.08f, top + third), Offset(left + cropSide * 0.92f, top + third), 1.dp.toPx())
                        drawLine(guideColor, Offset(left + cropSide * 0.08f, top + third * 2f), Offset(left + cropSide * 0.92f, top + third * 2f), 1.dp.toPx())
                    }
                }

                // Zoom Slider + Rotate / Reset controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ZoomIn,
                        contentDescription = "Zoom level",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Slider(
                        value = zoom,
                        onValueChange = { next ->
                            applyClamped(next, offsetXFrac, offsetYFrac, rotationDeg)
                        },
                        valueRange = 1f..4f,
                        enabled = !isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("image_crop_zoom_slider")
                    )
                    Text(
                        text = "${"%.1f".format(zoom)}×",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { applyClamped(zoom, offsetXFrac, offsetYFrac, rotationDeg + 90) },
                        enabled = !isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("image_crop_rotate_button")
                    ) {
                        Icon(Icons.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Rotate")
                    }
                    TextButton(
                        onClick = { applyClamped(1f, 0f, 0f, 0) },
                        enabled = !isSaving && (zoom != 1f || offsetXFrac != 0f || offsetYFrac != 0f || rotationDeg != 0),
                        modifier = Modifier.testTag("image_crop_reset_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reset")
                    }
                }

                Spacer(Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("image_crop_cancel_button")
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            if (isSaving) return@Button
                            isSaving = true
                            scope.launch {
                                val res = ImageCompressor.cropAndCompressToDataUrl(
                                    source = bitmap,
                                    zoom = zoom,
                                    offsetXFrac = offsetXFrac,
                                    offsetYFrac = offsetYFrac,
                                    rotationDeg = rotationDeg
                                )
                                isSaving = false
                                res.onSuccess(onCropped)
                                    .onFailure { err ->
                                        onError(err.message ?: "Could not crop photo.")
                                    }
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("image_crop_save_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text("Use Photo")
                        }
                    }
                }
            }
        }
    }
}
