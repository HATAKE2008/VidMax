package com.vidmax.player.ui.components

import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.integration.compose.placeholder

private val GOOGLE_USER_CONTENT_SIZE_REGEX = Regex("=w\\d+-h\\d+[^/]*$|=s\\d+[^/]*$")
private val MZSTATIC_SIZE_REGEX = Regex("\\d+x\\d+bb\\.jpg")

/**
 * Upgrades known music artwork CDN URLs to crisp square high-resolution variants.
 */
fun upgradeMusicArtworkUrl(url: String?): String? {
    if (url.isNullOrBlank()) return null
    return when {
        url.contains("lh3.googleusercontent.com") || url.contains("yt3.googleusercontent.com") -> {
            if (GOOGLE_USER_CONTENT_SIZE_REGEX.containsMatchIn(url)) {
                url.replace(GOOGLE_USER_CONTENT_SIZE_REGEX, "=w544-h544-l90-rj")
            } else {
                url
            }
        }
        url.contains("mzstatic.com") -> {
            if (MZSTATIC_SIZE_REGEX.containsMatchIn(url)) {
                url.replace(MZSTATIC_SIZE_REGEX, "600x600bb.jpg")
            } else {
                url
            }
        }
        else -> url
    }
}

/**
 * Resolves `(primaryUrl, secondaryUrl)` for a music track or cover URL,
 * preferring crisp 1:1 square artwork (YouTube Music / Apple Music) over
 * 16:9 ytimg thumbnails, and skipping lazy `am:` chart IDs.
 */
fun resolveArtworkUrls(videoId: String?, fallbackUrl: String?): Pair<String?, String?> {
    val upgradedFallback = upgradeMusicArtworkUrl(fallbackUrl)
    val isSquareMusicArt = upgradedFallback != null && (
        upgradedFallback.contains("googleusercontent.com") ||
            upgradedFallback.contains("mzstatic.com")
        )
    val ytId = videoId?.takeIf { !it.startsWith("am:") && it.length in 10..12 }

    return if (isSquareMusicArt) {
        upgradedFallback to ytId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
    } else {
        val primary = ytId?.let { "https://i.ytimg.com/vi/$it/maxresdefault.jpg" } ?: upgradedFallback
        val secondary = upgradedFallback ?: ytId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
        primary to secondary
    }
}

/**
 * Music artwork loader — prefers crisp 1:1 square album covers (YouTube Music /
 * Apple Music) when available, otherwise falls back to YouTube maxresdefault ->
 * stored thumbnail -> hqdefault.
 */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun ArtworkImage(
    videoId: String?,
    fallbackUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    loadingPlaceholder: (@Composable () -> Unit)? = null,
    requestBuilder: (RequestBuilder<Drawable>) -> RequestBuilder<Drawable> = { it },
) {
    val (primaryUrl, secondaryUrl) = resolveArtworkUrls(videoId, fallbackUrl)
    if (primaryUrl == null) return

    val fallbackOnError = secondaryUrl != null && secondaryUrl != primaryUrl
    val shimmerPlaceholder = if (loadingPlaceholder != null) placeholder { loadingPlaceholder() } else null

    GlideImage(
        model = primaryUrl,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        loading = shimmerPlaceholder,
        requestBuilderTransform = { builder ->
            val tuned = requestBuilder(builder)
            if (fallbackOnError) tuned.error(secondaryUrl) else tuned
        },
    )
}
