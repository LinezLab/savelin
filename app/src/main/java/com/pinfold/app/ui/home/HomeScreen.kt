package com.pinfold.app.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.pinfold.app.R
import com.pinfold.app.data.model.BookmarkWithTags
import com.pinfold.app.diagnostics.DiagnosticsLog
import com.pinfold.app.network.image.FaviconPaths
import com.pinfold.app.network.resolvers.FaviconHostPolicy
import com.pinfold.app.ui.components.AppIcons
import com.pinfold.app.ui.components.DiagnosticsToast
import com.pinfold.app.ui.components.ReminderPickerDialog
import com.pinfold.app.ui.components.SealedFile
import com.pinfold.app.ui.components.rememberIosFlingBehavior
import com.pinfold.app.ui.components.rememberIosOverscrollEffect
import com.pinfold.app.ui.glass.glassOverscrollLayer
import com.pinfold.app.ui.components.shareText
import com.pinfold.app.ui.glass.GlassChip
import com.pinfold.app.ui.glass.GlassCircle
import com.pinfold.app.ui.glass.GlassHost
import com.pinfold.app.ui.glass.GlassPill
import com.pinfold.app.ui.glass.GlassSheet
import com.pinfold.app.ui.glass.SheetRow
import com.pinfold.app.ui.glass.IosMotion
import com.pinfold.app.ui.glass.LightGlassChip
import com.pinfold.app.ui.glass.MotionSettings
import com.pinfold.app.ui.glass.SavelinGlassDialog
import com.pinfold.app.ui.glass.pressable
import com.pinfold.app.ui.glass.theme.Candy
import com.pinfold.app.ui.glass.theme.clear
import java.io.File

internal const val SONIL_LOGO_FONT_RES_NAME = "nikea"
internal const val SONIL_LOGO_TEXT = "Sonil"
private val SonilLogoFont = FontFamily(Font(R.font.nikea))

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    modifier: Modifier = Modifier,
    onOpen: (BookmarkWithTags) -> Unit = {},
    selectedIds: Set<Long> = emptySet(),
    onStartSelection: (Long) -> Unit = {},
    onToggleSelected: (Long) -> Unit = {},
    privateOnly: Boolean = false,
    immersiveTopPadding: Dp = 0.dp,
) {
    val allItems by viewModel.items.collectAsState()
    val vaultItems by viewModel.vaultItems.collectAsState()
    val settings by viewModel.settings.collectAsState()
    // Private vault items live only inside the vault: the home grid and its search results never show them.
    val items = if (privateOnly) vaultItems else allItems.filter { !it.bookmark.isPrivate }
    val distinctItems = remember(items) { items.distinctBy { it.bookmark.id } }
    val query by viewModel.searchQuery.collectAsState()
    val searchActive by viewModel.searchActive.collectAsState()
    val folderCards = remember(distinctItems) {
        if (privateOnly) emptyList() else groupBookmarksByFolder(distinctItems)
    }
    val reminderIds by viewModel.reminderIds.collectAsState()
    val context = LocalContext.current
    val vaultGridState = remember { LazyStaggeredGridState() }
    val gridState = if (privateOnly) vaultGridState else viewModel.gridState
    val scrolling = rememberGridScrolling(gridState)
    val selectionMode = selectedIds.isNotEmpty()
    val spacing = when (settings.cardSpacing) {
        "NORMAL" -> 8.dp
        "ROOMY" -> 12.dp
        else -> 5.dp
    }
    var quickMenu by remember { mutableStateOf<BookmarkWithTags?>(null) }
    var reminderTarget by remember { mutableStateOf<BookmarkWithTags?>(null) }
    var starToast by remember { mutableStateOf<String?>(null) }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
        if (searchActive && query.isNotBlank()) {
            Text(
                "${distinctItems.size} result${if (distinctItems.size == 1) "" else "s"}",
                style = MaterialTheme.typography.labelMedium,
                color = clear.onGlass,
                modifier = Modifier.padding(horizontal = 16.dp).padding(top = immersiveTopPadding),
            )
            if (query.trim().startsWith("http")) {
                GlassPill(
                    onClick = { viewModel.saveLink(query.trim()); viewModel.onQueryChange("") },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    toastSurface = true,
                ) { Text("Add this link", color = com.pinfold.app.ui.glass.theme.clear.ink) }
            }
            if (items.isEmpty()) {
                Text(
                    "No matches. Try a tag or a site name.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = clear.onGlass,
                    modifier = Modifier.padding(horizontal = 16.dp).padding(top = immersiveTopPadding),
                )
            }
        }
        if (privateOnly && distinctItems.isEmpty()) {
            Text(
                "No private bookmarks",
                style = MaterialTheme.typography.bodyMedium,
                color = clear.onGlass,
                modifier = Modifier.padding(horizontal = 16.dp).padding(top = immersiveTopPadding),
            )
        }
        val gridOverscroll = rememberIosOverscrollEffect()
        val refreshScope = rememberCoroutineScope()
        var refreshing by remember { mutableStateOf(false) }
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                if (!refreshing) {
                    refreshing = true
                    DiagnosticsLog.uiAction("Home", "Pull to refresh")
                    refreshScope.launch {
                        runCatching { viewModel.refreshMissingImages().join() }
                        refreshing = false
                    }
                }
            },
            state = rememberPullToRefreshState(),
            modifier = Modifier.fillMaxSize().weight(1f),
        ) {
        LazyVerticalStaggeredGrid(
            state = gridState,
            columns = StaggeredGridCells.Fixed(settings.cardColumns.coerceIn(1, 4)),
            modifier = Modifier.fillMaxSize().glassOverscrollLayer(gridOverscroll),
            contentPadding = PaddingValues(
                start = 4.dp,
                top = immersiveTopPadding,
                end = 4.dp,
                bottom = 88.dp + androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            ),
            verticalItemSpacing = spacing,
            horizontalArrangement = Arrangement.spacedBy(spacing),
            flingBehavior = rememberIosFlingBehavior(reduceMotion = settings.reduceMotion),
            overscrollEffect = gridOverscroll,
        ) {
            item(span = StaggeredGridItemSpan.FullLine) {
                Text(
                    text = SONIL_LOGO_TEXT,
                    fontFamily = SonilLogoFont,
                    fontSize = 64.sp,
                    color = clear.ink,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp),
                )
            }
            if (!searchActive && query.isBlank() && settings.showHomeFolderCards && folderCards.isNotEmpty()) {
                item(span = StaggeredGridItemSpan.FullLine, key = "folder-cards") {
                    FolderCardsRow(
                        folders = folderCards,
                        style = settings.homeFolderCardStyle,
                        reduceTransparency = settings.reduceTransparency,
                        onOpen = { folder ->
                            folder.bookmarks.firstOrNull()?.let { latest ->
                                DiagnosticsLog.uiAction("Home", "Open website card")
                                viewModel.recordOpen(latest.bookmark)
                                onOpen(latest)
                            }
                        },
                        onMore = { folder ->
                            folder.bookmarks.firstOrNull()?.let { latest -> quickMenu = latest }
                        },
                    )
                }
            }
            items(distinctItems, key = { "bookmark-${it.bookmark.id}" }, contentType = { "bookmark" }) { item ->
                BookmarkCard(
                    modifier = Modifier.animateItem(
                        placementSpec = IosMotion.Place,
                        fadeInSpec = IosMotion.Layout,
                        fadeOutSpec = IosMotion.Layout,
                    ),
                    item = item,
                    scrolling = scrolling,
                    selected = item.bookmark.id in selectedIds,
                    selectionMode = selectionMode,
                    onStartSelection = { onStartSelection(item.bookmark.id) },
                    onToggleSelected = { onToggleSelected(item.bookmark.id) },
                    hasReminder = item.bookmark.id in reminderIds,
                    titleLines = settings.cardTitleLines,
                    showAuthorLine = settings.cardShowAuthorLine,
                    captionStyle = settings.cardCaptionStyle,
                    limitTall = settings.limitTallImages,
                    onMore = { DiagnosticsLog.uiAction("Home", "More menu"); quickMenu = item },
                    onClick = {
                        DiagnosticsLog.uiAction("Home", "Open details")
                        viewModel.recordOpen(item.bookmark)
                        onOpen(item)
                    },
                    imageModel = {
                        item.bookmark.imagePath?.let { path ->
                            if (File(path).exists()) {
                                ImageRequest.Builder(context)
                                    .data(SealedFile(File(path)))
                                    // The file path is stable across refetches, so include the
                                    // row version to stop Coil serving the previous image.
                                    .memoryCacheKey(path + "#" + item.bookmark.updatedAt)
                                    .build()
                            } else null
                        }
                    },
                    hideBranding = settings.hidePosterBranding,
                )
            }
        }
        }
    }
        quickMenu?.let { chosen ->
            GlassSheet(
                onDismiss = { quickMenu = null },
                title = chosen.bookmark.displayTitle.ifBlank { chosen.bookmark.title },
            ) {
                SheetRow(label = "Open", iconRes = AppIcons.Open, onClick = {
                    quickMenu = null
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(chosen.bookmark.url)))
                })
                SheetRow(label = "Details", iconRes = AppIcons.Card, onClick = {
                    quickMenu = null
                    onOpen(chosen)
                })
                SheetRow(label = "Important", iconRes = AppIcons.Important, onClick = {
                    quickMenu = null
                    val next = !chosen.bookmark.isImportant
                    viewModel.setImportant(chosen.bookmark, next)
                    starToast = if (next) "Starred" else "Unstarred"
                })
                SheetRow(
                    label = if (chosen.bookmark.id in reminderIds) "Clear reminder" else "Reminder",
                    iconRes = if (chosen.bookmark.id in reminderIds) AppIcons.ReminderMuted else AppIcons.Reminder,
                    onClick = {
                        quickMenu = null
                        if (chosen.bookmark.id in reminderIds) viewModel.clearReminder(chosen.bookmark)
                        else reminderTarget = chosen
                    },
                )
                SheetRow(label = "Share", iconRes = AppIcons.Share, onClick = {
                    quickMenu = null
                    context.shareText(chosen.bookmark.url)
                })
                SheetRow(
                    label = "Delete",
                    iconRes = AppIcons.Delete,
                    destructive = true,
                    onClick = {
                        quickMenu = null
                        viewModel.delete(chosen.bookmark)
                    },
                )
            }
        }
        reminderTarget?.let { target ->
            ReminderPickerDialog(
                onDismiss = { reminderTarget = null },
                onPick = { trigger -> viewModel.setReminder(target.bookmark, trigger) },
            )
        }
        starToast?.let { DiagnosticsToast(it) { starToast = null } }
}
}

@Composable
internal fun BookmarkCard(
    modifier: Modifier = Modifier,
    item: BookmarkWithTags,
    scrolling: Boolean = false,
    selected: Boolean = false,
    selectionMode: Boolean = false,
    onStartSelection: () -> Unit = {},
    onToggleSelected: () -> Unit = {},
    hasReminder: Boolean = false,
    titleLines: Int = 1,
    showAuthorLine: Boolean = false,
    captionStyle: String = "BELOW",
    limitTall: Boolean = false,
    onMore: () -> Unit = {},
    onClick: () -> Unit = {},
    imageModel: () -> Any? = { null },
    hideBranding: Boolean = false,
) {
    val appear = remember { Animatable(if (scrolling) 1f else 0f) }
    LaunchedEffect(Unit) { if (!scrolling) appear.animateTo(1f, IosMotion.Layout) }
    val bookmark = item.bookmark
    val context = LocalContext.current
    val faviconPath = remember(bookmark.url) {
        val host = FaviconHostPolicy.normalizeHost(bookmark.url)
        if (host.isBlank()) "" else FaviconPaths.pathFor(context, host)
    }.takeIf { it.isNotBlank() && File(it).exists() }
    val model = remember(bookmark.imagePath) { imageModel() }
    val ratio = when {
        bookmark.imageWidth > 0 && bookmark.imageHeight > 0 -> {
            val raw = bookmark.imageWidth.toFloat() / bookmark.imageHeight.toFloat()
            if (limitTall && raw < 0.4f) 0.4f else if (limitTall && raw > 4f) 4f else raw
        }
        else -> 0.8f
    }
    Column(
        modifier.fillMaxWidth()
            .then(
                if (selected) Modifier
                    .background(clear.rim.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
                    .border(2.dp, clear.rim, RoundedCornerShape(20.dp))
                else Modifier
            )
            .graphicsLayer {
                val p = appear.value.coerceIn(0f, 1f)
                alpha = p
                if (!scrolling && !MotionSettings.reduceMotion) {
                    val s = 0.94f + 0.06f * p
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.5f, 0.2f)
                } else {
                    scaleX = 1f
                    scaleY = 1f
                }
            }
            .pressable(
                onClick = { if (selectionMode) onToggleSelected() else onClick() },
                onLongClick = onStartSelection,
                pressedRim = RoundedCornerShape(20.dp),
            ),
    ) {
        val cardRatio = if (model != null) ratio else 4f / 5f
        GlassHost(
            modifier = Modifier.fillMaxWidth().aspectRatio(cardRatio).clip(RoundedCornerShape(20.dp)),
            paint = {
                if (model != null) {
                    AsyncImage(
                        model = model,
                        contentDescription = bookmark.displayTitle.ifBlank { bookmark.title },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(ratio),
                    )
                } else {
                    FallbackTile(bookmark.platform.ifBlank { "Web" }, bookmark.displayTitle.ifBlank { bookmark.title })
                }
            },
            opaque = true,
            content = {
                if (!hideBranding) Row(
                    Modifier.fillMaxWidth().padding(6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val sourceName = bookmark.siteName.ifBlank { bookmark.platform.ifBlank { "Web" } }
                    LightGlassChip(
                        label = sourceName,
                        shape = RoundedCornerShape(10.dp),
                        toast = true,
                        icon = {
                            if (faviconPath != null) {
                                AsyncImage(
                                    model = SealedFile(File(faviconPath)),
                                    contentDescription = sourceName,
                                    modifier = Modifier.size(14.dp).clip(CircleShape),
                                )
                            } else {
                                Box(
                                    Modifier.size(14.dp).clip(CircleShape)
                                        .background(clear.onGlass.copy(alpha = 0.28f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        sourceName.take(1).uppercase(),
                                        color = clear.onGlass,
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (bookmark.platform.lowercase() in setOf("youtube", "tiktok", "vimeo")) {
                            LightGlassChip(
                                shape = CircleShape,
                                contentDescription = "Play video",
                                toast = true,
                            ) {
                                AppIcons.Icon(AppIcons.Open, "Play video", tint = clear.onGlass, size = 14.dp)
                            }
                        }
                        if (bookmark.isImportant || hasReminder) {
                            LightGlassChip(
                                shape = CircleShape,
                                contentDescription = "Bookmark status",
                                toast = true,
                            ) {
                                if (bookmark.isImportant) AppIcons.Icon(AppIcons.Important, "Important", tint = clear.onGlass, size = 14.dp)
                                if (hasReminder) AppIcons.Icon(AppIcons.Reminder, "Reminder", tint = clear.onGlass, size = 14.dp)
                            }
                        }
                    }
                }
            },
        )
        if (captionStyle != "IMAGE_ONLY") {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.fillMaxWidth(0.85f)) {
                    if (titleLines > 0 && !hideBranding) {
                        Text(
                            bookmark.displayTitle.ifBlank { bookmark.title.ifBlank { bookmark.url } },
                            color = clear.onGlass,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = titleLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (showAuthorLine) {
                        val subtitle = if (bookmark.authorHandle.isNotBlank()) "@${bookmark.authorHandle}" else bookmark.url.substringAfter("://").substringBefore('/')
                        Text(subtitle, color = clear.onGlassSoft, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
                GlassCircle(
                    onClick = onMore,
                    size = 40.dp,
                    label = "More options",
                    ink = clear.onGlass,
                    toastSurface = true,
                ) {
                    AppIcons.Icon(AppIcons.More, null, tint = clear.onGlass, size = 20.dp)
                }
            }
        }
    }
}

@Composable
private fun FallbackTile(platform: String, title: String) {
    val colors = remember(platform) {
        when (platform.lowercase()) {
            "instagram" -> listOf(androidx.compose.ui.graphics.Color(0xFFF9CE34), androidx.compose.ui.graphics.Color(0xFFEE2A7B), androidx.compose.ui.graphics.Color(0xFF6228D7))
            "youtube" -> listOf(androidx.compose.ui.graphics.Color(0xFFFF0000), androidx.compose.ui.graphics.Color(0xFF7F0000))
            "tiktok" -> listOf(androidx.compose.ui.graphics.Color(0xFF25F4EE), androidx.compose.ui.graphics.Color(0xFFFE2C55))
            else -> listOf(androidx.compose.ui.graphics.Color(0xFF5E5CE6), androidx.compose.ui.graphics.Color(0xFF0A84FF))
        }
    }
    val gradient = remember(colors) { androidx.compose.ui.graphics.Brush.verticalGradient(colors) }
    Box(
        Modifier.fillMaxWidth().aspectRatio(4f / 5f)
            .background(gradient),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(platform, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.55f), style = MaterialTheme.typography.headlineMedium)
            Text(
                title,
                color = androidx.compose.ui.graphics.Color.White,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            Text("No preview. Add image", color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** True while the grid's first visible row is moving, plus a short settle window after it stops. */
@Composable
private fun rememberGridScrolling(state: LazyStaggeredGridState): Boolean {
    var scrolling by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        var previous = state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset
        var settle: Job? = null
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .collect { current ->
                if (current != previous) {
                    previous = current
                    scrolling = true
                    settle?.cancel()
                    settle = launch {
                        delay(120)
                        scrolling = false
                    }
                }
            }
    }
    return scrolling
}
