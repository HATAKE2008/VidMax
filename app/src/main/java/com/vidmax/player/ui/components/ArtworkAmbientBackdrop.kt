package com.vidmax.player.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.bumptech.glide.Glide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Artwork-matched color palette paired with a pre-blurred thumbnail bitmap.
 * Pre-blurring a 56x56 bitmap with a 3-pass separable box blur runs in < 0.5 ms
 * and renders identically from Android 7 (minSdk 24) through Android 16 without
 * relying on API 31+ RenderEffect Modifier.blur().
 */
data class ArtworkVisualTheme(
    val blurredBitmap: ImageBitmap?,
    val primaryColor: Color,
    val secondaryColor: Color,
    val deepScrimColor: Color,
    val buttonAccentColor: Color,
    val pastelAccentColor: Color,
    val onPastelAccentColor: Color,
    val actionContainerColor: Color,
    val isLoaded: Boolean,
) {
    companion object {
        val Default = ArtworkVisualTheme(
            blurredBitmap = null,
            primaryColor = Color(0xFF252830),
            secondaryColor = Color(0xFF191C22),
            deepScrimColor = Color(0xFF12141A),
            buttonAccentColor = Color(0xFF1E222B),
            pastelAccentColor = Color(0xFFD8DCE8),
            onPastelAccentColor = Color(0xFF151820),
            actionContainerColor = Color(0xFF262A34),
            isLoaded = false,
        )
    }
}

private const val SMALL_FETCH_SIZE = 64
private const val BLUR_SIZE = 56
private const val BLUR_RADIUS = 5
private const val BLUR_PASSES = 3

private val artworkThemeCache = LruCache<String, ArtworkVisualTheme>(160)

@Composable
fun rememberArtworkVisualTheme(
    videoId: String?,
    imageUrl: String?,
): ArtworkVisualTheme {
    val context = LocalContext.current.applicationContext
    val (primaryUrl, secondaryUrl) = remember(videoId, imageUrl) {
        resolveArtworkUrls(videoId, imageUrl)
    }
    val cacheKey = primaryUrl ?: secondaryUrl

    var theme by remember(cacheKey) {
        mutableStateOf(cacheKey?.let { artworkThemeCache.get(it) } ?: ArtworkVisualTheme.Default)
    }

    LaunchedEffect(cacheKey, secondaryUrl) {
        if (cacheKey.isNullOrBlank()) {
            theme = ArtworkVisualTheme.Default
            return@LaunchedEffect
        }
        val cached = artworkThemeCache.get(cacheKey)
        if (cached != null) {
            theme = cached
            return@LaunchedEffect
        }
        val bitmap = withContext(Dispatchers.IO) {
            fetchSmallBitmap(context, primaryUrl, secondaryUrl)
        } ?: return@LaunchedEffect

        val extracted = withContext(Dispatchers.Default) {
            runCatching { extractThemeFromBitmap(bitmap) }.getOrNull()
        } ?: return@LaunchedEffect

        artworkThemeCache.put(cacheKey, extracted)
        theme = extracted
    }

    return theme
}

/**
 * Extracts a blurred ambient bitmap and color palette from raw offline album
 * artwork bytes (embedded tags or cached cover JPEG). Runs safely off the main
 * thread and caches results alongside online artwork themes.
 */
@Composable
fun rememberOfflineArtworkVisualTheme(
    cacheKey: String,
    artBytes: ByteArray?,
): ArtworkVisualTheme {
    val fullKey = if (cacheKey.isNotBlank() && artBytes != null && artBytes.isNotEmpty()) {
        "offline:$cacheKey:${artBytes.size}"
    } else {
        null
    }

    var theme by remember(fullKey) {
        mutableStateOf(fullKey?.let { artworkThemeCache.get(it) } ?: ArtworkVisualTheme.Default)
    }

    LaunchedEffect(fullKey) {
        if (fullKey == null || artBytes == null || artBytes.isEmpty()) {
            theme = ArtworkVisualTheme.Default
            return@LaunchedEffect
        }
        val cached = artworkThemeCache.get(fullKey)
        if (cached != null) {
            theme = cached
            return@LaunchedEffect
        }
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(artBytes, 0, artBytes.size, bounds)
                var sampleSize = 1
                val longest = maxOf(bounds.outWidth, bounds.outHeight)
                if (longest > SMALL_FETCH_SIZE * 2) {
                    while (longest / (sampleSize * 2) >= SMALL_FETCH_SIZE) {
                        sampleSize *= 2
                    }
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                BitmapFactory.decodeByteArray(artBytes, 0, artBytes.size, opts)
            }.getOrNull()
        } ?: run {
            theme = ArtworkVisualTheme.Default
            return@LaunchedEffect
        }

        val extracted = withContext(Dispatchers.Default) {
            runCatching { extractThemeFromBitmap(bitmap) }.getOrNull()
        }
        if (!bitmap.isRecycled) bitmap.recycle()
        if (extracted != null) {
            artworkThemeCache.put(fullKey, extracted)
            theme = extracted
        }
    }

    return theme
}

@Composable
fun ArtworkBlurredCardBackdrop(
    theme: ArtworkVisualTheme,
    modifier: Modifier = Modifier,
    imageAlpha: Float = 0.74f,
    scrimAlpha: Float = 0.62f,
) {
    val animPrimary by animateColorAsState(theme.primaryColor, tween(360), label = "artPrimary")
    val animSecondary by animateColorAsState(theme.secondaryColor, tween(360), label = "artSecondary")
    val animDeep by animateColorAsState(theme.deepScrimColor, tween(360), label = "artDeep")

    Box(modifier = modifier.background(animDeep)) {
        val bmp = theme.blurredBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier
                    .fillMaxSize()
                    .scale(1.24f)
                    .alpha(imageAlpha),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(
                            animPrimary.copy(alpha = (scrimAlpha * 0.52f).coerceIn(0f, 1f)),
                            animSecondary.copy(alpha = (scrimAlpha * 0.82f).coerceIn(0f, 1f)),
                            animDeep.copy(alpha = (scrimAlpha * 1.12f).coerceAtMost(0.88f)),
                        ),
                    ),
                ),
        )
    }
}

@Composable
fun ArtworkBlurredHeroHeaderBackdrop(
    theme: ArtworkVisualTheme,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
) {
    val animPrimary by animateColorAsState(theme.primaryColor, tween(420), label = "heroPrimary")
    val animDeep by animateColorAsState(theme.deepScrimColor, tween(420), label = "heroDeep")

    Box(modifier = modifier.background(animDeep)) {
        val bmp = theme.blurredBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier
                    .fillMaxSize()
                    .scale(1.30f)
                    .alpha(0.76f),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to animPrimary.copy(alpha = 0.44f),
                        0.52f to animDeep.copy(alpha = 0.68f),
                        0.86f to backgroundColor.copy(alpha = 0.94f),
                        1.0f to backgroundColor,
                    ),
                ),
        )
    }
}

private fun fetchSmallBitmap(
    context: Context,
    primaryUrl: String?,
    secondaryUrl: String?,
): Bitmap? {
    fun loadUrl(url: String): Bitmap? = runCatching {
        Glide.with(context)
            .asBitmap()
            .load(url)
            .override(SMALL_FETCH_SIZE, SMALL_FETCH_SIZE)
            .disallowHardwareConfig()
            .centerCrop()
            .submit()
            .get()
    }.getOrNull()

    if (!primaryUrl.isNullOrBlank()) {
        val first = loadUrl(primaryUrl)
        if (first != null) return first
    }
    if (!secondaryUrl.isNullOrBlank() && secondaryUrl != primaryUrl) {
        return loadUrl(secondaryUrl)
    }
    return null
}

private fun extractThemeFromBitmap(src: Bitmap): ArtworkVisualTheme {
    val scaled = if (src.width == BLUR_SIZE && src.height == BLUR_SIZE) {
        src.copy(Bitmap.Config.ARGB_8888, false)
    } else {
        Bitmap.createScaledBitmap(src, BLUR_SIZE, BLUR_SIZE, true)
    }

    val pixels = IntArray(BLUR_SIZE * BLUR_SIZE)
    scaled.getPixels(pixels, 0, BLUR_SIZE, 0, 0, BLUR_SIZE, BLUR_SIZE)
    if (scaled !== src) scaled.recycle()

    val hsv = FloatArray(3)
    val binWeights = FloatArray(12)
    val binHueSin = FloatArray(12)
    val binHueCos = FloatArray(12)
    val binSatSum = FloatArray(12)
    val binValSum = FloatArray(12)
    val binCounts = IntArray(12)

    var totalSampled = 0
    var colorfulCount = 0
    var satSum = 0f
    var valSum = 0f

    // Ignore top/bottom ~11% rows to avoid dark letterbox bars on 16:9 YouTube thumbnails
    for (y in 6 until (BLUR_SIZE - 6)) {
        val rowOffset = y * BLUR_SIZE
        for (x in 0 until BLUR_SIZE) {
            val c = pixels[rowOffset + x]
            AndroidColor.colorToHSV(c, hsv)
            val s = hsv[1]
            val v = hsv[2]
            totalSampled++
            satSum += s
            valSum += v

            if (s >= 0.15f && v in 0.12f..0.96f) {
                colorfulCount++
                val w = s * (0.35f + 0.65f * v)
                val bin = (hsv[0] / 30f).toInt().coerceIn(0, 11)
                val rad = Math.toRadians(hsv[0].toDouble())
                binWeights[bin] += w
                binHueSin[bin] += (kotlin.math.sin(rad) * w).toFloat()
                binHueCos[bin] += (kotlin.math.cos(rad) * w).toFloat()
                binSatSum[bin] += s * w
                binValSum[bin] += v * w
                binCounts[bin]++
            }
        }
    }

    val safeTotal = totalSampled.coerceAtLeast(1)
    val meanSat = satSum / safeTotal
    val isMonochrome = colorfulCount < (safeTotal * 0.08f) || meanSat < 0.13f

    val primaryColor: Color
    val secondaryColor: Color
    val deepScrimColor: Color
    val buttonAccentColor: Color
    val pastelAccentColor: Color
    val onPastelAccentColor: Color
    val actionContainerColor: Color

    if (isMonochrome) {
        val meanVal = (valSum / safeTotal).coerceIn(0.15f, 0.7f)
        val primaryTone = (0.16f + meanVal * 0.10f).coerceIn(0.16f, 0.25f)
        val secondaryTone = (0.10f + meanVal * 0.06f).coerceIn(0.10f, 0.16f)
        primaryColor = Color(AndroidColor.HSVToColor(floatArrayOf(220f, 0.10f, primaryTone)))
        secondaryColor = Color(AndroidColor.HSVToColor(floatArrayOf(220f, 0.10f, secondaryTone)))
        deepScrimColor = Color(0xFF111318)
        buttonAccentColor = Color(0xFF1A1D24)
        pastelAccentColor = Color(0xFFE6E8EF)
        onPastelAccentColor = Color(0xFF14161C)
        actionContainerColor = Color(0xFF252830)
    } else {
        var bestBin = 0
        var bestWeight = -1f
        for (i in 0 until 12) {
            if (binWeights[i] > bestWeight) {
                bestWeight = binWeights[i]
                bestBin = i
            }
        }

        var secondBin = (bestBin + 1) % 12
        var secondWeight = -1f
        for (i in 0 until 12) {
            val dist = kotlin.math.min(kotlin.math.abs(i - bestBin), 12 - kotlin.math.abs(i - bestBin))
            if (dist >= 2 && binWeights[i] > secondWeight) {
                secondWeight = binWeights[i]
                secondBin = i
            }
        }
        val useSecond = secondWeight >= bestWeight * 0.22f

        val domHue = computeMeanHue(binHueSin[bestBin], binHueCos[bestBin], bestBin * 30f + 15f)
        val domSat = if (bestWeight > 0f) binSatSum[bestBin] / bestWeight else 0.55f
        val domVal = if (bestWeight > 0f) binValSum[bestBin] / bestWeight else 0.45f

        val secHue = if (useSecond) {
            computeMeanHue(binHueSin[secondBin], binHueCos[secondBin], secondBin * 30f + 15f)
        } else {
            (domHue + 18f) % 360f
        }
        val secSat = if (useSecond && secondWeight > 0f) binSatSum[secondBin] / secondWeight else domSat * 0.85f

        primaryColor = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(domHue, domSat.coerceIn(0.45f, 0.82f), domVal.coerceIn(0.34f, 0.52f))
            )
        )
        secondaryColor = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(secHue, secSat.coerceIn(0.40f, 0.78f), 0.24f)
            )
        )
        deepScrimColor = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(domHue, (domSat * 0.75f).coerceIn(0.24f, 0.65f), 0.13f)
            )
        )
        buttonAccentColor = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(domHue, domSat.coerceIn(0.55f, 0.88f), 0.38f)
            )
        )
        pastelAccentColor = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(domHue, domSat.coerceIn(0.42f, 0.68f), 0.96f)
            )
        )
        onPastelAccentColor = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(domHue, domSat.coerceIn(0.72f, 0.94f), 0.28f)
            )
        )
        actionContainerColor = Color(
            AndroidColor.HSVToColor(
                floatArrayOf(domHue, domSat.coerceIn(0.62f, 0.88f), 0.32f)
            )
        )

        // Subtle saturation lift before blurring so colorful artwork feels lush behind scrims
        for (i in pixels.indices) {
            AndroidColor.colorToHSV(pixels[i], hsv)
            hsv[1] = (hsv[1] * 1.18f).coerceAtMost(1f)
            pixels[i] = AndroidColor.HSVToColor(hsv)
        }
    }

    blurArgbPixels(pixels, BLUR_SIZE, BLUR_SIZE, BLUR_RADIUS, BLUR_PASSES)
    val blurredBmp = Bitmap.createBitmap(BLUR_SIZE, BLUR_SIZE, Bitmap.Config.ARGB_8888)
    blurredBmp.setPixels(pixels, 0, BLUR_SIZE, 0, 0, BLUR_SIZE, BLUR_SIZE)

    return ArtworkVisualTheme(
        blurredBitmap = blurredBmp.asImageBitmap(),
        primaryColor = primaryColor,
        secondaryColor = secondaryColor,
        deepScrimColor = deepScrimColor,
        buttonAccentColor = buttonAccentColor,
        pastelAccentColor = pastelAccentColor,
        onPastelAccentColor = onPastelAccentColor,
        actionContainerColor = actionContainerColor,
        isLoaded = true,
    )
}

private fun computeMeanHue(sinSum: Float, cosSum: Float, fallback: Float): Float {
    if (sinSum == 0f && cosSum == 0f) return fallback
    val deg = Math.toDegrees(kotlin.math.atan2(sinSum.toDouble(), cosSum.toDouble())).toFloat()
    return if (deg < 0f) deg + 360f else deg
}

private fun blurArgbPixels(
    pixels: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    passes: Int,
) {
    val temp = IntArray(width * height)
    val window = radius * 2 + 1

    repeat(passes) {
        // Horizontal pass
        for (y in 0 until height) {
            val rowOffset = y * width
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (k in -radius..radius) {
                val px = pixels[rowOffset + k.coerceIn(0, width - 1)]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (x in 0 until width) {
                temp[rowOffset + x] =
                    (0xFF shl 24) or ((rSum / window) shl 16) or ((gSum / window) shl 8) or (bSum / window)

                val outPx = pixels[rowOffset + (x - radius).coerceIn(0, width - 1)]
                val inPx = pixels[rowOffset + (x + radius + 1).coerceIn(0, width - 1)]
                rSum += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                gSum += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                bSum += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }

        // Vertical pass
        for (x in 0 until width) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (k in -radius..radius) {
                val px = temp[k.coerceIn(0, height - 1) * width + x]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (y in 0 until height) {
                pixels[y * width + x] =
                    (0xFF shl 24) or ((rSum / window) shl 16) or ((gSum / window) shl 8) or (bSum / window)

                val outPx = temp[(y - radius).coerceIn(0, height - 1) * width + x]
                val inPx = temp[(y + radius + 1).coerceIn(0, height - 1) * width + x]
                rSum += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                gSum += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                bSum += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
    }
}
