package com.pinfold.app.ui.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
private const val LIGHT_CARD_WIDTH = 416f
private const val LIGHT_CARD_HEIGHT = 442f
private const val OVERLAY_CARD_WIDTH = 395f
private const val OVERLAY_CARD_HEIGHT = 422f
private const val INNER_CARD_WIDTH = 396f

private val LightArtworkFallback = Brush.verticalGradient(
    listOf(Color(0xFFD9DCE4), Color(0xFFECEFF5)),
)
private val OverlayArtworkFallback = Brush.verticalGradient(
    listOf(Color(0xFF343A45), Color(0xFF101216)),
)

/** The frosted image is fully visible below 56%; above 38% the original stays sharp. */
private val OverlayArtworkMask = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.36f to Color.Transparent,
    0.56f to Color.Black,
    1.0f to Color.Black,
)

/** Transparent through the middle of the card, then deepening to #062030. */
private val OverlayShade = Brush.verticalGradient(
    0.0f to Color.Transparent,
    0.45f to Color.Transparent,
    0.58f to Color(0x57062030),
    0.74f to Color(0xAD062030),
    1.0f to Color(0xC2062030),
)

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
    val overlay = style == "OVERLAY"
    val scale = width.value / (if (overlay) OVERLAY_CARD_WIDTH else LIGHT_CARD_WIDTH)
    val height = ((if (overlay) OVERLAY_CARD_HEIGHT else LIGHT_CARD_HEIGHT) * scale).dp
    val fontScale = scale.coerceAtLeast(0.86f)
    val pillScale = scale.coerceAtLeast(0.86f)
    val outerRadius = (if (overlay) 36f else 46f) * scale
    val outerShape = RoundedCornerShape(outerRadius.dp)
    val imageShape = RoundedCornerShape((36f * scale).dp)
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
    val artwork = if (overlay) OverlayArtworkFallback else LightArtworkFallback

    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .then(
                if (overlay) Modifier
                else Modifier.shadow(
                    elevation = (16f * scale).dp,
                    shape = outerShape,
                    clip = false,
                    ambientColor = Color(0x17202F49),
                    spotColor = Color(0x17202F49),
                ),
            )
            .clip(outerShape)
            .then(if (overlay) Modifier else Modifier.background(Color.White))
            .clickable(onClick = onOpen),
    ) {
        if (overlay) {
            FolderArtwork(imagePath, artwork, Modifier.fillMaxSize())
            if (imagePath != null) {
                // Sharp at the top, progressively blurred through the lower half. The gradient
                // mask is what makes the transition seamless rather than a visible blur line.
                FolderArtwork(
                    imagePath = imagePath,
                    fallback = artwork,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur((8f * scale).dp)
                        .drawWithContent {
                            drawContent()
                            drawRect(brush = OverlayArtworkMask, blendMode = BlendMode.DstIn)
                        },
                )
            }
            Box(Modifier.fillMaxSize().background(OverlayShade))
            FolderCardText(
                meta = meta,
                title = folder.name,
                overlay = true,
                fontScale = fontScale,
                scale = scale,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = (26f * scale).dp, top = (237f * scale).dp, end = (26f * scale).dp),
            )
            FolderPeople(
                faviconPath = faviconPath,
                count = folder.count,
                overlay = true,
                fontScale = fontScale,
                scale = scale,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = (24f * scale).dp, bottom = (34f * scale).dp),
            )
            FolderMenuPill(
                overlay = true,
                pillScale = pillScale,
                onMore = onMore,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = (16f * scale).dp, end = (15f * scale).dp),
            )
        } else {
            // Light card: the white outer plate frames an inset image. The content plate rises
            // from the bottom and notches down around the pill at the right edge.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding((10f * scale).dp)
                    .clip(imageShape),
            ) {
                FolderArtwork(imagePath, artwork, Modifier.fillMaxSize())
                Canvas(Modifier.matchParentSize()) {
                    val unit = size.width / INNER_CARD_WIDTH
                    val plate = Path().apply {
                        moveTo(0f, 232f * unit)
                        cubicTo(0f, 217f * unit, 10f * unit, 209f * unit, 24f * unit, 209f * unit)
                        lineTo(302f * unit, 209f * unit)
                        cubicTo(324f * unit, 209f * unit, 318f * unit, 242f * unit, 342f * unit, 242f * unit)
                        lineTo(378f * unit, 242f * unit)
                        cubicTo(390f * unit, 242f * unit, 396f * unit, 250f * unit, 396f * unit, 262f * unit)
                        lineTo(396f * unit, 422f * unit)
                        lineTo(0f, 422f * unit)
                        close()
                    }
                    drawPath(plate, Color.White)
                }
                FolderCardText(
                    meta = meta,
                    title = folder.name,
                    overlay = false,
                    fontScale = fontScale,
                    scale = scale,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = (26f * scale).dp, top = (237f * scale).dp, end = (26f * scale).dp),
                )
                FolderPeople(
                    faviconPath = faviconPath,
                    count = folder.count,
                    overlay = false,
                    fontScale = fontScale,
                    scale = scale,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = (24f * scale).dp, bottom = (34f * scale).dp),
                )
            }
            FolderMenuPill(
                overlay = false,
                pillScale = pillScale,
                onMore = onMore,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = (205f * scale).dp, end = (21f * scale).dp),
            )
        }
    }
}

@Composable
private fun FolderArtwork(
    imagePath: String?,
    fallback: Brush,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    if (imagePath == null) {
        Box(modifier.background(fallback))
        return
    }
    Crossfade(
        targetState = imagePath,
        animationSpec = tween(900),
        label = "folder-card-image",
        modifier = modifier,
    ) { path ->
        AsyncImage(
            model = ImageRequest.Builder(context).data(SealedFile(File(path))).build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun FolderCardText(
    meta: String,
    title: String,
    overlay: Boolean,
    fontScale: Float,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(
            text = meta,
            color = if (overlay) Color(0xFFEEF2F8) else Color(0xFF6C6E75),
            fontSize = (18f * fontScale).sp,
            lineHeight = (24f * fontScale).sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height((10f * scale).dp))
        Text(
            text = title,
            color = if (overlay) Color.White else Color(0xFF111216),
            fontSize = (25f * fontScale).sp,
            lineHeight = (32f * fontScale).sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height((23f * scale).dp))
        HorizontalDivider(
            thickness = 1.dp,
            color = if (overlay) Color.White.copy(alpha = 0.18f) else Color(0xFFE4E4E8),
        )
    }
}

@Composable
private fun FolderPeople(
    faviconPath: String?,
    count: Int,
    overlay: Boolean,
    fontScale: Float,
    scale: Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val avatarSize = (42f * fontScale).dp
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy((-12f * scale).dp),
    ) {
        if (faviconPath != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(SealedFile(File(faviconPath))).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(avatarSize)
                    .clip(CircleShape)
                    .border(
                        width = 2.dp,
                        color = if (overlay) Color.White.copy(alpha = 0.34f) else Color(0xFFEEF0F4),
                        shape = CircleShape,
                    ),
            )
        }
        if (count > 1) {
            Box(
                modifier = Modifier
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(if (overlay) Color.White.copy(alpha = 0.18f) else Color(0xFFF0F1F4))
                    .border(
                        width = 2.dp,
                        color = if (overlay) Color.White.copy(alpha = 0.22f) else Color(0xFFEEF0F4),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "+${(count - 1).coerceAtMost(99)}",
                    color = if (overlay) Color.White else Color(0xFF575960),
                    fontSize = (15f * fontScale).sp,
                    lineHeight = (18f * fontScale).sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun FolderMenuPill(
    overlay: Boolean,
    pillScale: Float,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape((19f * pillScale).dp)
    Box(
        modifier = modifier
            .size(width = (53f * pillScale).dp, height = (37f * pillScale).dp)
            .then(
                if (overlay) Modifier
                else Modifier.shadow(
                    elevation = (9f * pillScale).dp,
                    shape = shape,
                    clip = false,
                    ambientColor = Color(0x1F202F49),
                    spotColor = Color(0x1F202F49),
                ),
            )
            .clip(shape)
            .background(if (overlay) Color.White.copy(alpha = 0.14f) else Color.White)
            .border(
                width = 1.dp,
                color = if (overlay) Color.White.copy(alpha = 0.20f) else Color.White,
                shape = shape,
            )
            .clickable(onClick = onMore),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy((4f * pillScale).dp),
        ) {
            repeat(2) {
                Box(
                    modifier = Modifier
                        .size((3.2f * pillScale).dp)
                        .clip(CircleShape)
                        .background(if (overlay) Color.White else Color(0xFF55565C)),
                )
            }
        }
    }
}
