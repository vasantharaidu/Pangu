package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Compresses user-picked photos (via zero-permission Android Photo Picker) into tiny
 * JPEG data URLs (<= 112px, <= 18,000 chars) suitable for offline/online avatar sync
 * directly inside Firestore without requiring Firebase Storage or extra permissions.
 */
object ImageCompressor {
    private const val MAX_DIMENSION_PX = 112
    private const val MAX_DATA_URL_LENGTH = 18_000
    private val bitmapCache = object : LruCache<String, Bitmap>(24) {}

    private fun isSafeImageDataUrl(value: String): Boolean =
        value.length <= 20_000 && (
            value.startsWith("data:image/jpeg;base64,") ||
                value.startsWith("data:image/png;base64,") ||
                value.startsWith("data:image/webp;base64,")
            )

    private fun decodeUriToSquareBitmap(
        context: Context,
        uri: Uri,
        targetSizePx: Int
    ): Bitmap {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                val source = ImageDecoder.createSource(resolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val minSide = min(info.size.width, info.size.height).coerceAtLeast(1)
                    if (minSide > targetSizePx * 2) {
                        val scale = (targetSizePx * 2f) / minSide.toFloat()
                        val w = max(1, (info.size.width * scale).toInt())
                        val h = max(1, (info.size.height * scale).toInt())
                        decoder.setTargetSize(w, h)
                    }
                }
            }.getOrNull()
            if (decoded != null) {
                val square = centerCropAndScale(decoded, targetSizePx)
                if (square !== decoded) decoded.recycle()
                return square
            }
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: error("Unable to open selected image.")

        require(bounds.outWidth > 0 && bounds.outHeight > 0) {
            "Selected file is not a valid image."
        }

        var sampleSize = 1
        val minSide = min(bounds.outWidth, bounds.outHeight)
        while (minSide / (sampleSize * 2) >= targetSizePx) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: error("Unable to decode selected image.")

        val squareBitmap = centerCropAndScale(decoded, targetSizePx)
        if (squareBitmap !== decoded) decoded.recycle()
        return squareBitmap
    }

    suspend fun compressUriToDataUrl(
        context: Context,
        uri: Uri,
        targetSizePx: Int = MAX_DIMENSION_PX
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val squareBitmap = decodeUriToSquareBitmap(context, uri, targetSizePx)

            var currentBitmap = squareBitmap
            var resultUrl = ""
            val qualities = intArrayOf(68, 56, 46, 36, 28)

            try {
                for (attempt in 0..1) {
                    val sizeForPass = if (attempt == 0) targetSizePx else 88
                    if (attempt == 1) {
                        val smaller = centerCropAndScale(currentBitmap, sizeForPass)
                        if (smaller !== currentBitmap) {
                            currentBitmap.recycle()
                            currentBitmap = smaller
                        }
                    }
                    for (quality in qualities) {
                        val out = ByteArrayOutputStream()
                        currentBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        val dataUrl = "data:image/jpeg;base64,$b64"
                        if (dataUrl.length <= MAX_DATA_URL_LENGTH) {
                            resultUrl = dataUrl
                            break
                        }
                    }
                    if (resultUrl.isNotEmpty()) break
                }
            } finally {
                currentBitmap.recycle()
            }

            check(resultUrl.isNotEmpty()) {
                "Image could not be compressed small enough. Try another photo."
            }
            resultUrl
        }
    }

    suspend fun decodeUriForCrop(
        context: Context,
        uri: Uri,
        maxSidePx: Int = 720
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val decoded = runCatching {
                    val source = ImageDecoder.createSource(resolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val maxSide = max(info.size.width, info.size.height).coerceAtLeast(1)
                        if (maxSide > maxSidePx) {
                            val scale = maxSidePx.toFloat() / maxSide.toFloat()
                            decoder.setTargetSize(
                                max(1, (info.size.width * scale).toInt()),
                                max(1, (info.size.height * scale).toInt())
                            )
                        }
                    }
                }.getOrNull()
                if (decoded != null) return@runCatching decoded
            }

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            } ?: error("Unable to open selected image.")

            require(bounds.outWidth > 0 && bounds.outHeight > 0) {
                "Selected file is not a valid image."
            }

            var sampleSize = 1
            val maxSide = max(bounds.outWidth, bounds.outHeight)
            while (maxSide / (sampleSize * 2) >= maxSidePx) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: error("Unable to decode selected image.")
        }
    }

    /**
     * Renders the user-framed crop (matching the exact transform used in ImageCropDialog)
     * and compresses it into a tiny JPEG data URL (<= 112px, <= 18,000 chars).
     */
    suspend fun cropAndCompressToDataUrl(
        source: Bitmap,
        zoom: Float,
        offsetXFrac: Float,
        offsetYFrac: Float,
        rotationDeg: Int,
        targetSizePx: Int = MAX_DIMENSION_PX
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            check(!source.isRecycled) { "Selected image is no longer available." }
            var currentBitmap = renderCroppedSquare(
                source = source,
                zoom = zoom.coerceIn(1f, 4f),
                offsetXFrac = offsetXFrac,
                offsetYFrac = offsetYFrac,
                rotationDeg = ((rotationDeg % 360) + 360) % 360,
                targetPx = targetSizePx
            )
            var resultUrl = ""
            val qualities = intArrayOf(68, 56, 46, 36, 28)

            try {
                for (attempt in 0..1) {
                    if (attempt == 1) {
                        val smaller = centerCropAndScale(currentBitmap, 88)
                        if (smaller !== currentBitmap) {
                            currentBitmap.recycle()
                            currentBitmap = smaller
                        }
                    }
                    for (quality in qualities) {
                        val out = ByteArrayOutputStream()
                        currentBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                        val dataUrl = "data:image/jpeg;base64,$b64"
                        if (dataUrl.length <= MAX_DATA_URL_LENGTH) {
                            resultUrl = dataUrl
                            break
                        }
                    }
                    if (resultUrl.isNotEmpty()) break
                }
            } finally {
                currentBitmap.recycle()
            }

            check(resultUrl.isNotEmpty()) {
                "Image could not be compressed small enough. Try another photo."
            }
            resultUrl
        }
    }

    private fun renderCroppedSquare(
        source: Bitmap,
        zoom: Float,
        offsetXFrac: Float,
        offsetYFrac: Float,
        rotationDeg: Int,
        targetPx: Int
    ): Bitmap {
        val output = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(android.graphics.Color.WHITE)
        val srcW = source.width.toFloat().coerceAtLeast(1f)
        val srcH = source.height.toFloat().coerceAtLeast(1f)
        val swapped = (rotationDeg % 180) != 0
        val effW = if (swapped) srcH else srcW
        val effH = if (swapped) srcW else srcH
        val baseScale = targetPx.toFloat() / min(effW, effH)
        val scale = baseScale * zoom
        val maxPanX = max(0f, (effW * scale - targetPx) / 2f)
        val maxPanY = max(0f, (effH * scale - targetPx) / 2f)
        val panX = (offsetXFrac * targetPx).coerceIn(-maxPanX, maxPanX)
        val panY = (offsetYFrac * targetPx).coerceIn(-maxPanY, maxPanY)

        canvas.save()
        canvas.translate(targetPx / 2f + panX, targetPx / 2f + panY)
        canvas.rotate(rotationDeg.toFloat())
        canvas.scale(scale, scale)
        canvas.translate(-srcW / 2f, -srcH / 2f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, 0f, 0f, paint)
        canvas.restore()
        return output
    }

    fun decodeDataUrl(dataUrl: String?): Bitmap? {
        if (dataUrl.isNullOrBlank() || !isSafeImageDataUrl(dataUrl)) return null
        val cacheKey = "${dataUrl.length}:${dataUrl.hashCode()}"
        bitmapCache.get(cacheKey)?.let { if (!it.isRecycled) return it }
        return runCatching {
            val comma = dataUrl.indexOf(',')
            if (comma < 0 || comma + 1 >= dataUrl.length) return null
            val bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { bmp ->
                bitmapCache.put(cacheKey, bmp)
            }
        }.getOrNull()
    }

    private fun centerCropAndScale(source: Bitmap, targetPx: Int): Bitmap {
        val side = min(source.width, source.height).coerceAtLeast(1)
        val left = (source.width - side) / 2
        val top = (source.height - side) / 2
        val output = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val srcRect = Rect(left, top, left + side, top + side)
        val dstRect = Rect(0, 0, targetPx, targetPx)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, srcRect, dstRect, paint)
        return output
    }
}
