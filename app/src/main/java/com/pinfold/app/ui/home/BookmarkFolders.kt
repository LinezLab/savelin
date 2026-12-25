package com.pinfold.app.ui.home

import com.pinfold.app.data.model.BookmarkWithTags
import com.pinfold.app.network.PlatformDetector

/**
 * A website/folder of bookmarks. Folders are derived from the saved URL hosts; there is no
 * separate folder table to keep in sync.
 */
data class BookmarkFolder(
    val host: String,
    val name: String,
    val bookmarks: List<BookmarkWithTags>,
    val latestAddedAt: Long,
    val latestUpdatedAt: Long,
) {
    val count: Int get() = bookmarks.size
}

/**
 * Groups bookmarks by host and orders folders by the newest change, so a freshly added or edited
 * bookmark brings its website card to the front.
 */
fun groupBookmarksByFolder(items: List<BookmarkWithTags>): List<BookmarkFolder> {
    val unique = items.distinctBy { it.bookmark.id }
    return unique
        .groupBy { folderHost(it) }
        .map { (host, bookmarks) ->
            val ordered = bookmarks.sortedByDescending { it.bookmark.createdAt }
            BookmarkFolder(
                host = host,
                name = folderName(host, ordered),
                bookmarks = ordered,
                latestAddedAt = ordered.maxOfOrNull { it.bookmark.createdAt } ?: 0L,
                latestUpdatedAt = ordered.maxOfOrNull { it.bookmark.updatedAt } ?: 0L,
            )
        }
        .sortedWith(compareByDescending<BookmarkFolder> { it.latestUpdatedAt }.thenByDescending { it.latestAddedAt })
}

/** IDs of bookmarks that belong to a folder whose name or host matches the search text. */
fun matchingFolderBookmarkIds(items: List<BookmarkWithTags>, query: String): Set<Long> {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return emptySet()
    return groupBookmarksByFolder(items)
        .filter { it.host.lowercase().contains(needle) || it.name.lowercase().contains(needle) }
        .flatMap { folder -> folder.bookmarks.map { it.bookmark.id } }
        .toSet()
}

private fun folderHost(item: BookmarkWithTags): String {
    val bookmark = item.bookmark
    return PlatformDetector.domain(bookmark.url.ifBlank { bookmark.normalizedUrl })
        .ifBlank { PlatformDetector.domain(bookmark.normalizedUrl) }
        .ifBlank { "other" }
}

private fun folderName(host: String, bookmarks: List<BookmarkWithTags>): String {
    // Prefer the site name the preview fetcher found, but only when it is more useful than the
    // bare host (many sites simply echo their domain).
    val siteName = bookmarks
        .map { it.bookmark.siteName.trim() }
        .filter { it.isNotBlank() && !it.equals(host, ignoreCase = true) }
        .groupingBy { it }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key
    if (!siteName.isNullOrBlank()) return siteName
    if (host != "other") return host
    return bookmarks.firstOrNull()?.bookmark?.title?.trim().orEmpty().ifBlank { "Untitled" }
}
