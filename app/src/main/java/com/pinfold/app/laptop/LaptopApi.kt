package com.pinfold.app.laptop

import android.content.Context
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.pinfold.app.data.BookmarkRepository
import com.pinfold.app.data.model.Bookmark
import com.pinfold.app.data.model.BookmarkWithTags
import com.pinfold.app.data.settings.AppSettings
import com.pinfold.app.network.image.FaviconPaths
import com.pinfold.app.network.image.ImageStore
import com.pinfold.app.network.UrlNormalizer
import com.pinfold.app.work.LinkFetchWorker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.net.URLDecoder

@Serializable
data class BookmarkDto(
    val id: Long,
    val url: String,
    val title: String,
    val description: String,
    val siteName: String,
    val platform: String,
    val author: String,
    val caption: String,
    val notes: String,
    val tags: List<String>,
    val important: Boolean,
    val archived: Boolean,
    val imageWidth: Int,
    val imageHeight: Int,
    val likesText: String,
    val commentsText: String,
    val postedAt: String,
    val createdAt: Long,
)

@Serializable data class PinRequest(val pin: String = "")
@Serializable data class AddBookmarkRequest(val url: String = "")
@Serializable data class BookmarkPatch(
    val title: String? = null,
    val notes: String? = null,
    val tags: List<String>? = null,
    val important: Boolean? = null,
)
@Serializable data class InfoDto(val fingerprint: String, val port: Int, val status: String)
@Serializable data class SettingsDto(
    val themeMode: String,
    val backgroundType: String,
    val reduceMotion: Boolean,
    val reduceTransparency: Boolean,
    val glassPreset: String,
)

enum class ApprovalResult { APPROVED, DENIED, TIMED_OUT }

class LaptopApi(
    private val context: Context,
    private val repository: BookmarkRepository,
    private val settingsProvider: () -> AppSettings,
    private val imageStore: ImageStore,
    private val store: SessionStore,
    private val pinProvider: () -> String,
    private val approval: (String, String, String) -> ApprovalResult,
    private val fingerprintProvider: () -> String,
    private val portProvider: () -> Int,
    private val onAction: (String, String) -> Unit = { _, _ -> },
) : ApiHandler {

    private val json = Json { ignoreUnknownKeys = false; encodeDefaults = true }
    private val maxMutationBytes = 64 * 1024

    override fun handle(request: HttpRequest, clientIp: String): HttpResponse? {
        val path = request.target.substringBefore('?')
        val query = request.target.substringAfter('?', "")

        // The first browser request has no SID. Keep only the pairing bootstrap and the
        // static files required to display it outside the authenticated section.
        if (path == "/api/v1/info" && request.method == "GET") {
            return json(200, json.encodeToString(InfoDto(fingerprintProvider(), portProvider(), "running")))
        }
        if (path == "/auth/pin" && request.method == "POST") return handlePin(request, clientIp)
        if ((path == "/" || path.startsWith("/assets/")) && request.method in setOf("GET", "HEAD") && LanHttp.assetPath(request.target) != null) {
            return null // LanServer serves the verified bundled asset.
        }

        val session = store.get(LaptopSecurity.parseCookies(request.headers["cookie"])["SID"])
            ?: return json(401, "{\"error\":\"unauthorized\"}")

        if (request.method in MUTATING_METHODS && !validCsrf(request, session)) {
            return json(403, "{\"error\":\"csrf\"}")
        }

        return when {
            path == "/auth/logout" && request.method == "POST" -> {
                store.remove(session.token)
                onAction("logout", clientIp)
                json(200, "{\"ok\":true}", mapOf("Set-Cookie" to LaptopSecurity.expiredSessionCookie()))
            }
            path == "/auth/csrf" && request.method == "GET" -> json(200, json.encodeToString(CsrfDto(session.csrf)))
            path == "/bookmarks" && request.method == "GET" -> listBookmarks(query, session)
            path == "/bookmarks" && request.method == "POST" -> addBookmark(request, session, clientIp)
            path.startsWith("/bookmarks/") -> bookmarkRoute(path, request, session, clientIp)
            path.startsWith("/images/") && request.method == "GET" ->
                path.removePrefix("/images/").toLongOrNull()?.let { serveImage(it, session) } ?: notFound()
            path.startsWith("/favicons/") && request.method == "GET" -> serveFavicon(path.removePrefix("/favicons/"))
            path == "/settings/appearance" && request.method == "GET" -> settings()
            // Live updates are deliberately handled by bounded, visibility-aware client polling.
            path == "/events" && request.method == "GET" -> json(410, "{\"error\":\"polling_only\"}")
            else -> notFound()
        }
    }

    private fun bookmarkRoute(path: String, request: HttpRequest, session: LaptopSession, clientIp: String): HttpResponse {
        val suffix = path.removePrefix("/bookmarks/")
        val restore = suffix.endsWith("/restore")
        val idText = if (restore) suffix.removeSuffix("/restore") else suffix
        val id = idText.toLongOrNull() ?: return notFound()
        return when {
            restore && request.method == "POST" -> setArchived(id, false, session, clientIp)
            !restore && request.method == "GET" -> getBookmark(id, session)
            !restore && request.method == "PATCH" -> updateBookmark(id, request, session, clientIp)
            !restore && request.method == "DELETE" -> setArchived(id, true, session, clientIp)
            else -> notFound()
        }
    }

    private fun handlePin(request: HttpRequest, clientIp: String): HttpResponse {
        if (request.body.size > 4096) return json(413, "{\"error\":\"too_large\"}")
        if (!store.allowPinAttempt(clientIp)) return json(429, "{\"error\":\"locked\"}")
        val supplied = runCatching { json.decodeFromString<PinRequest>(String(request.body, Charsets.UTF_8)).pin }.getOrNull()
            ?: return json(400, "{\"error\":\"bad_request\"}")
        if (!LaptopSecurity.constantTimeEquals(supplied, pinProvider())) {
            val locked = store.recordPinFailure(clientIp)
            return json(if (locked) 429 else 401, "{\"error\":\"invalid_pin\"}")
        }
        val ua = request.headers["user-agent"]?.take(256) ?: "browser"
        when (approval(clientIp, ua, supplied)) {
            ApprovalResult.DENIED -> return json(403, "{\"error\":\"denied\"}")
            ApprovalResult.TIMED_OUT -> return json(408, "{\"error\":\"approval_timeout\"}")
            ApprovalResult.APPROVED -> Unit
        }
        store.clearPinFailures(clientIp)
        val session = store.create(clientIp, ua)
        onAction("pair", clientIp)
        // SID is HttpOnly; only fetch /auth/csrf after the browser stores the cookie.
        return json(200, "{\"ok\":true}", mapOf("Set-Cookie" to LaptopSecurity.sessionCookie(session.token)))
    }

    private fun listBookmarks(query: String, session: LaptopSession): HttpResponse {
        val params = parseQuery(query)
        val archived = params["archived"]?.let { it.toBooleanStrictOrNull() ?: return json(400, "{\"error\":\"invalid_archived\"}") } ?: false
        var items = if (archived) {
            runBlocking { repository.observeArchived().first() }
                .filter { session.serveVault || !it.bookmark.isPrivate }
        } else {
            val publicItems = runBlocking { repository.observeAll().first() }
            if (session.serveVault) (publicItems + runBlocking { repository.observePrivate().first() }).distinctBy { it.bookmark.id }
            else publicItems
        }
        params["important"]?.let { raw ->
            val value = raw.toBooleanStrictOrNull() ?: return json(400, "{\"error\":\"invalid_important\"}")
            items = items.filter { it.bookmark.isImportant == value }
        }
        params["tag"]?.let { tag -> items = items.filter { b -> b.tags.any { it.name.equals(tag, true) } } }
        params["platform"]?.let { platform -> items = items.filter { it.bookmark.platform.equals(platform, true) } }
        params["q"]?.takeIf { it.isNotBlank() }?.let { q ->
            items = items.filter { b ->
                (listOf(b.bookmark.url, b.bookmark.title, b.bookmark.description, b.bookmark.caption, b.bookmark.notes,
                    b.bookmark.siteName, b.bookmark.displayTitle) + b.tags.map { it.name }).any { it.contains(q, true) }
            }
        }
        val cursor = params["cursor"]?.toLongOrNull() ?: 0L
        val limit = params["limit"]?.toIntOrNull()?.coerceIn(1, 200) ?: 60
        val page = items.filter { it.bookmark.id > cursor }.sortedBy { it.bookmark.id }.take(limit)
        return json(200, json.encodeToString(page.map { it.toDto() }))
    }

    private fun getBookmark(id: Long, session: LaptopSession): HttpResponse {
        val item = runBlocking { repository.findById(id) } ?: return notFound()
        if (item.isPrivate && !session.serveVault) return privateDenied()
        val tags = allVisibleItems(session).firstOrNull { it.bookmark.id == id }?.tags ?: emptyList()
        return json(200, json.encodeToString(BookmarkWithTags(item, tags).toDto()))
    }

    private fun addBookmark(request: HttpRequest, session: LaptopSession, clientIp: String): HttpResponse {
        if (request.body.size > maxMutationBytes) return json(413, "{\"error\":\"too_large\"}")
        val body = runCatching { json.decodeFromString<AddBookmarkRequest>(String(request.body, Charsets.UTF_8)) }.getOrNull()
            ?: return badRequest()
        val raw = extractUrl(body.url)?.take(2048) ?: return badRequest()
        val normalized = runCatching { UrlNormalizer.normalize(raw) }.getOrNull()?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: return badRequest()
        val existing = runBlocking { repository.findByNormalizedUrl(normalized) }
        if (existing != null) {
            if (existing.isPrivate && !session.serveVault) return privateDenied()
            return json(200, "{\"ok\":true,\"duplicate\":true}")
        }
        val privateByDefault = settingsProvider().saveLinksPrivateByDefault
        if (privateByDefault && !session.serveVault) {
            // Do not let a laptop session silently create data it cannot subsequently access.
            return json(403, "{\"error\":\"private_default\"}")
        }
        val work = OneTimeWorkRequestBuilder<LinkFetchWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(androidx.work.workDataOf(LinkFetchWorker.KEY_URL to raw, LinkFetchWorker.KEY_IS_PRIVATE to privateByDefault))
            .build()
        WorkManager.getInstance(context).enqueue(work)
        onAction("bookmark_add", clientIp)
        return json(202, "{\"ok\":true}")
    }

    private fun updateBookmark(id: Long, request: HttpRequest, session: LaptopSession, clientIp: String): HttpResponse {
        if (request.body.size > maxMutationBytes) return json(413, "{\"error\":\"too_large\"}")
        val element = runCatching { json.parseToJsonElement(String(request.body, Charsets.UTF_8)).jsonObject }.getOrNull() ?: return badRequest()
        if (element.keys.any { it !in PATCH_FIELDS }) return badRequest()
        val patch = runCatching { json.decodeFromString<BookmarkPatch>(element.toString()) }.getOrNull() ?: return badRequest()
        val current = runBlocking { repository.findById(id) } ?: return notFound()
        if (!canMutate(current, session)) return privateDenied()
        val title = patch.title?.trim()?.takeIf { it.length <= 500 } ?: if (patch.title == null) current.title else return badRequest()
        val notes = patch.notes?.takeIf { it.length <= 10_000 } ?: if (patch.notes == null) current.notes else return badRequest()
        val tags = patch.tags?.let { values ->
            if (values.size > 30 || values.any { it.length > 80 }) return badRequest()
            values.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        }
        val updated = current.copy(title = title, displayTitle = title, notes = notes, isImportant = patch.important ?: current.isImportant, updatedAt = System.currentTimeMillis())
        runBlocking {
            repository.save(updated, tags ?: repository.observeAll().first().firstOrNull { it.bookmark.id == id }?.tags?.map { it.name }.orEmpty())
        }
        onAction("bookmark_edit", clientIp)
        return json(200, "{\"ok\":true}")
    }

    private fun setArchived(id: Long, archived: Boolean, session: LaptopSession, clientIp: String): HttpResponse {
        val item = runBlocking { repository.findById(id) } ?: return notFound()
        if (!canMutate(item, session)) return privateDenied()
        runBlocking { repository.setArchived(id, archived) }
        onAction(if (archived) "bookmark_trash" else "bookmark_restore", clientIp)
        return json(200, "{\"ok\":true}")
    }

    private fun canMutate(bookmark: Bookmark, session: LaptopSession) = !bookmark.isPrivate || session.serveVault

    private fun allVisibleItems(session: LaptopSession): List<BookmarkWithTags> {
        val archived = runBlocking { repository.observeArchived().first() }
        val active = runBlocking { repository.observeAll().first() }
        val private = if (session.serveVault) runBlocking { repository.observePrivate().first() } else emptyList()
        return (active + private + archived).filter { session.serveVault || !it.bookmark.isPrivate }
    }

    private fun serveImage(id: Long, session: LaptopSession): HttpResponse {
        val bookmark = runBlocking { repository.findById(id) } ?: return notFound()
        if (bookmark.isPrivate && !session.serveVault) return privateDenied()
        val file = File(imageStore.pathFor(id))
        if (!file.exists()) return notFound()
        return LanHttp.bytes(200, "image/webp", file.readBytes(), mapOf("Cache-Control" to "private, max-age=3600"))
    }

    private fun serveFavicon(rawHost: String): HttpResponse {
        val host = rawHost.replace(Regex("[^a-zA-Z0-9.-]"), "")
        val file = File(FaviconPaths.pathFor(context, host))
        if (!file.exists()) return notFound()
        return LanHttp.bytes(200, "image/webp", file.readBytes(), mapOf("Cache-Control" to "private, max-age=86400"))
    }

    private fun settings(): HttpResponse {
        val s = settingsProvider()
        return json(200, json.encodeToString(SettingsDto(s.themeMode, s.backgroundType, s.reduceMotion, s.reduceTransparency, s.glassPreset)))
    }

    private fun validCsrf(request: HttpRequest, session: LaptopSession) =
        LaptopSecurity.constantTimeEquals(request.headers["x-csrf-token"].orEmpty(), session.csrf)

    private fun parseQuery(query: String): Map<String, String> = query.split('&').mapNotNull { part ->
        val index = part.indexOf('=')
        if (index < 0) null else runCatching {
            URLDecoder.decode(part.substring(0, index), "UTF-8") to URLDecoder.decode(part.substring(index + 1), "UTF-8")
        }.getOrNull()
    }.toMap()

    private fun extractUrl(text: String): String? {
        val trimmed = text.trim()
        val candidate = Regex("https?://\\S+", RegexOption.IGNORE_CASE).find(trimmed)?.value ?: return null
        return candidate.trimEnd('.', ',', ';', ')', ']', '}', '>', '"', '\'').takeIf {
            runCatching { java.net.URI(it).host?.isNotBlank() == true && java.net.URI(it).scheme in setOf("http", "https") }.getOrDefault(false)
        }
    }

    private fun BookmarkWithTags.toDto() = BookmarkDto(
        bookmark.id, bookmark.url, bookmark.displayTitle.ifBlank { bookmark.title }, bookmark.description,
        bookmark.siteName, bookmark.platform, bookmark.author, bookmark.caption, bookmark.notes,
        tags.map { it.name }, bookmark.isImportant, bookmark.isArchived, bookmark.imageWidth,
        bookmark.imageHeight, bookmark.likesText, bookmark.commentsText, bookmark.postedAt, bookmark.createdAt,
    )

    private fun json(status: Int, body: String, extra: Map<String, String> = emptyMap()) = LanHttp.json(status, body, extra)
    private fun notFound() = json(404, "{\"error\":\"not_found\"}")
    private fun privateDenied() = json(403, "{\"error\":\"private\"}")
    private fun badRequest() = json(400, "{\"error\":\"bad_request\"}")

    @Serializable private data class CsrfDto(val csrf: String)

    private companion object {
        val MUTATING_METHODS = setOf("POST", "PATCH", "DELETE")
        val PATCH_FIELDS = setOf("title", "notes", "tags", "important")
    }
}
