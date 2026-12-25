package com.pinfold.app.ui.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.pinfold.app.network.image.FaviconPaths
import com.pinfold.app.ui.components.SealedFile
import kotlinx.coroutines.delay
import java.io.File

private const val IMAGE_COUNT = 5
private const val IMAGE_ROTATE_MILLIS = 5_000L

internal fun folderImagePaths(folder: BookmarkFolder): List<String> =
    folder.bookmarks.asSequence()
        .mapNotNull { it.bookmark.imagePath }
        .filter { it.isNotBlank() && File(it).isFile }
        .take(IMAGE_COUNT)
        .toList()

internal fun relativeAge(addedAt: Long, now: Long = System.currentTimeMillis()): String {
    val elapsed = (now - addedAt).coerceAtLeast(0L)
    val minutes = elapsed / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 1L -> "Just now"
        hours < 1L -> "$minutes min ago"
        hours < 24L -> if (hours == 1L) "1 hour ago" else "$hours hours ago"
        days == 1L -> "1 day ago"
        else -> "$days days ago"
    }
}

/**
 * The website cards that sit under the Sonil wordmark. A card's photo rotates through the five
 * newest bookmark images from that website every five seconds.
 */
@Composable
internal fun FolderCardsRow(
    folders: List<BookmarkFolder>,
    style: String,
    onOpen: (BookmarkFolder) -> Unit,
    onMore: (BookmarkFolder) -> Unit,
) {
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val cardWidth = minOf(screenWidth - 40.dp, 356.dp)
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        rowItems(folders, key = { it.host }) { folder ->
            FolderCard(
                folder = folder,
                style = style,
                width = cardWidth,
                onOpen = { onOpen(folder) },
                onMore = { onMore(folder) },
            )
        }
    }
}

@Composable
private fun FolderCard(
    folder: BookmarkFolder,
    style: String,
    width: Dp,
    onOpen: () -> Unit,
    onMore: () -> Unit,
) {
    val context = LocalContext.current
    val height = width * 1.066f
    val scale = width.value / 396f
    val shape = RoundedCornerShape(34.dp * scale.coerceAtLeast(0.82f))
    val overlay = style == "OVERLAY"
    val images = remember(folder.bookmarks) { folderImagePaths(folder) }
    val imagesKey = images.joinToString("|")
    var imageIndex by remember(folder.host, imagesKey) { mutableStateOf(0) }
    LaunchedEffect(folder.host, imagesKey) {
        if (images.size > 1) {
            while (true) {
                delay(IMAGE_ROTATE_MILLIS)
                imageIndex = (imageIndex + 1) % images.size
            }
        }
    }
    val imagePath = images.getOrNull(imageIndex % images.size.coerceAtLeast(1))
    val faviconPath = remember(folder.host) {
        val host = folder.host
        if (host.isBlank() || host == "other") null
        else FaviconPaths.pathFor(context, host).takeIf { File(it).isFile }
    }
    val now = remember(folder.latestAddedAt) { System.currentTimeMillis() }
    val meta = "${relativeAge(folder.latestAddedAt, now)}  •  ${folder.count} active"
    val bodyStart = 0.52f
    val bodyHeight = height * (1f - bodyStart)
    val pad = 24.dp * scale
    val moreHeight = 36.dp * scale.coerceAtLeast(0.82f)
    val moreWidth = 52.dp * scale.coerceAtLeast(0.82f)

    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(shape)
            .clickable(onClick = onOpen),
    ) {
        if (imagePath != null) {
            Crossfade(
                targetState = imagePath,
                animationSpec = tween(900),
                label = "folder-card-image",
            ) { path ->
                AsyncImage(
                    model = ImageRequest.Builder(context).data(SealedFile(File(path))).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            if (overlay) listOf(Color(0xFF343A45), Color(0xFF101216))
                            else listOf(Color(0xFFD9DCE4), Color(0xFFECEFF5)),
                        ),
                    ),
            )
        }

        if (overlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.02f),
                            0.34f to Color.Black.copy(alpha = 0.12f),
                            0.64f to Color.Black.copy(alpha = 0.56f),
                            1.0f to Color.Black.copy(alpha = 0.86f),
                        ),
                    ),
            )
        } else {
            // Light card: a clean white plate holds the metadata and title while the image stays
            // full-bleed behind the rounded top edge.
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(bodyHeight)
                    .background(Color(0xFFFCFCFD)),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(bodyHeight)
                .padding(start = pad, end = pad, bottom = 20.dp * scale),
        ) {
            Spacer(Modifier.height(8.dp * scale))
            Text(
                text = meta,
                color = if (overlay) Color(0xFFE7EBF2) else Color(0xFF6B6D75),
                fontSize = (17.4f * scale.coerceAtLeast(0.86f)).sp,
                lineHeight = (22f * scale.coerceAtLeast(0.86f)).sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp * scale))
            Text(
                text = folder.name,
                color = if (overlay) Color.White else Color(0xFF101114),
                fontSize = (25f * scale.coerceAtLeast(0.88f)).sp,
                lineHeight = (30f * scale.coerceAtLeast(0.88f)).sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp * scale))
            HorizontalDivider(
                thickness = 1.dp,
                color = if (overlay) Color.White.copy(alpha = 0.28f) else Color(0xFFE6E7EB),
            )
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier.fillMaxWidth().height(44.dp * scale.coerceAtLeast(0.82f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (faviconPath != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(SealedFile(File(faviconPath))).build(),
                        contentDescription = folder.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(42.dp * scale.coerceAtLeast(0.82f))
                            .clip(CircleShape)
                            .border(2.dp, if (overlay) Color.White.copy(alpha = 0.35f) else Color(0xFFEDEEF2), CircleShape),
                    )
                }
            }
        }

        // The little pill from the reference sits on the seam between the photo and the plate.
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = height * 0.485f, end = 14.dp * scale)
                .size(moreWidth, moreHeight)
                .shadow(10.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(
                    if (overlay) Color.White.copy(alpha = 0.15f) else Color.White,
                )
                .border(
                    1.dp,
                    if (overlay) Color.White.copy(alpha = 0.22f) else Color.White,
                    CircleShape,
                )
                .clickable(onClick = onMore),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "•••",
                color = if (overlay) Color.White else Color(0xFF55565C),
                fontSize = (18f * scale.coerceAtLeast(0.82f)).sp,
                lineHeight = (18f * scale.coerceAtLeast(0.82f)).sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            )
        }
    }
}
