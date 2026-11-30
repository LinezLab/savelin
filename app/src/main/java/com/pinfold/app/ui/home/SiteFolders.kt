package com.pinfold.app.ui.home

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.pinfold.app.data.model.BookmarkWithTags
import com.pinfold.app.network.resolvers.FaviconHostPolicy
import com.pinfold.app.ui.components.AppIcons
import com.pinfold.app.ui.glass.Capsule
import com.pinfold.app.ui.glass.GlassPill
import com.pinfold.app.ui.glass.glass
import com.pinfold.app.ui.glass.pressable
import com.pinfold.app.ui.glass.theme.Candy
import com.pinfold.app.ui.glass.theme.clear
import java.io.File

private val SiteAccents = listOf(
    Candy.Sky, Candy.Grape, Candy.Mint, Candy.Tangerine,
    Candy.Bubblegum, Candy.Lime, Candy.Lemon, Candy.Tomato,
)

internal fun siteHost(url: String): String = FaviconHostPolicy.normalizeHost(url).ifBlank { "web" }

internal fun siteTitle(host: String): String {
    val first = host.removePrefix("www.").substringBefore('.').ifBlank { "Web" }
    return first.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
}

private fun siteAccent(host: String): Color {
    val hash = host.hashCode().toLong() and Long.MAX_VALUE
    val index = (hash % SiteAccents.size).toInt()
    return SiteAccents[index]
}

private fun folderShape(): GenericShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val radius = h * 0.16f
    moveTo(0f, h * 0.24f)
    lineTo(w * 0.20f, h * 0.24f)
    lineTo(w * 0.30f, 0f)
    lineTo(w - radius, 0f)
    quadraticTo(w, 0f, w, radius)
    lineTo(w, h - radius)
    quadraticTo(w, h, w - radius, h)
    lineTo(radius, h)
    quadraticTo(0f, h, 0f, h - radius)
    close()
}

private fun frontShape(): GenericShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val radius = h * 0.30f
    moveTo(0f, h * 0.26f)
    lineTo(w * 0.20f, h * 0.26f)
    lineTo(w * 0.30f, 0f)
    lineTo(w - radius, 0f)
    quadraticTo(w, 0f, w, radius)
    lineTo(w, h)
    lineTo(0f, h)
    close()
}

@Composable
internal fun SiteFoldersView(
    items: List<BookmarkWithTags>,
    hideBranding: Boolean,
    context: Context,
    state: LazyListState,
    onOpen: (BookmarkWithTags) -> Unit,
) {
    val groups = remember(items) {
        items.groupBy { siteHost(it.bookmark.url) }
            .toList()
            .sortedByDescending { (_, list) -> list.maxOf { it.bookmark.createdAt } }
    }
    if (groups.isEmpty()) {
        Text(
            "No bookmarks yet",
            style = MaterialTheme.typography.bodyMedium,
            color = clear.onGlass,
            modifier = Modifier.padding(16.dp),
        )
        return
    }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(groups, key = { (host, _) -> host }) { (host, bookmarks) ->
            SiteFolderCard(host, bookmarks, hideBranding, context, onOpen)
        }
    }
}

@Composable
private fun SiteFolderCard(
    host: String,
    bookmarks: List<BookmarkWithTags>,
    hideBranding: Boolean,
    context: Context,
    onOpen: (BookmarkWithTags) -> Unit,
) {
    val expanded = remember(host) { androidx.compose.runtime.mutableStateOf(false) }
    val accent = remember(host) { siteAccent(host) }
    val newest = remember(bookmarks) { bookmarks.sortedByDescending { it.bookmark.createdAt } }
    val shape = remember { folderShape() }
    val front = remember { frontShape() }
    val lensShape = remember {
        RoundedCornerShape(
            topStart = 16.dp,
            topEnd = 40.dp,
            bottomStart = 20.dp,
            bottomEnd = 20.dp,
        )
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        Box(Modifier.fillMaxWidth().height(224.dp)) {
            Box(
                Modifier.fillMaxSize().clip(shape).drawBehind {
                    drawRoundRect(
                        color = accent.copy(alpha = 0.22f),
                        topLeft = Offset(0f, size.height * 0.18f),
                        size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.82f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height * 0.16f),
                    )
                },
            )
            val posterWidth = 92.dp
            val posterHeight = 128.dp
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 54.dp)) {
                val left = newest.getOrNull(1)
                val right = newest.getOrNull(2)
                val center = newest.getOrNull(0)
                MiniPoster(
                    item = left,
                    context = context,
                    accent = accent,
                    modifier = Modifier.align(Alignment.CenterStart).offset(x = (-38).dp, y = 10.dp)
                        .graphicsLayer { rotationZ = -8f }.size(posterWidth, posterHeight),
                )
                MiniPoster(
                    item = right,
                    context = context,
                    accent = accent,
                    modifier = Modifier.align(Alignment.CenterEnd).offset(x = 38.dp, y = 10.dp)
                        .graphicsLayer { rotationZ = 8f }.size(posterWidth, posterHeight),
                )
                Box(
                    Modifier.align(Alignment.Center).offset(y = (-14).dp)
                        .size(posterWidth + 18.dp, posterHeight + 18.dp)
                        .border(1.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(15.dp)),
                )
                MiniPoster(
                    item = center,
                    context = context,
                    accent = accent,
                    modifier = Modifier.align(Alignment.Center).offset(y = (-14).dp)
                        .size(posterWidth, posterHeight),
                )
            }
            Box(
                Modifier.matchParentSize().clip(front)
                    .glass(
                        shape = lensShape,
                        wash = accent.copy(alpha = 0.26f),
                        blur = 14.dp,
                        lensHeight = 12.dp,
                        lensAmount = 18.dp,
                    )
                    .drawBehind {
                        drawRect(
                            brush = Brush.verticalGradient(
                                listOf(accent.copy(alpha = 0.40f), accent.copy(alpha = 0.10f)),
                            ),
                        )
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.32f),
                            style = Stroke(width = 1.dp.toPx()),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height * 0.25f),
                        )
                    }
                    .pressable(onClick = { expanded.value = !expanded.value }, pressedRim = lensShape),
            ) {
                GlassPill(
                    onClick = { expanded.value = !expanded.value },
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 52.dp)
                        .border(1.dp, Color.White.copy(alpha = 0.48f), Capsule),
                    height = 36.dp,
                ) {
                    Text("Open Folder", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
                Text(
                    siteTitle(host),
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                )
                AppIcons.Icon(
                    AppIcons.Open,
                    null,
                    modifier = Modifier.align(Alignment.TopEnd).padding(14.dp)
                        .graphicsLayer { rotationZ = -45f },
                    tint = Color.White,
                    size = 16.dp,
                )
            }
        }
        if (expanded.value) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                newest.forEach { item ->
                    BookmarkCard(
                        item = item,
                        hideBranding = hideBranding,
                        onClick = { onOpen(item) },
                        imageModel = {
                            item.bookmark.imagePath?.let { path ->
                                if (File(path).exists()) {
                                    ImageRequest.Builder(context)
                                        .data(File(path))
                                        .memoryCacheKey(path + "#" + item.bookmark.updatedAt)
                                        .build()
                                } else null
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniPoster(
    item: BookmarkWithTags?,
    context: Context,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val path = item?.bookmark?.imagePath?.takeIf { !it.isNullOrBlank() && File(it).exists() }
    val model = remember(path) { path?.let { ImageRequest.Builder(context).data(File(it)).memoryCacheKey(it).build() } }
    Box(
        modifier.clip(RoundedCornerShape(12.dp))
            .background(clear.frost)
            .border(1.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AppIcons.Icon(AppIcons.Image, null, tint = clear.onGlassSoft, size = 20.dp)
        }
    }
}
