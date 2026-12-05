package com.pinfold.app.laptop

import android.content.Context
import com.pinfold.app.data.BookmarkRepository
import com.pinfold.app.data.model.BookmarkWithTags
import com.pinfold.app.data.settings.AppSettings
import com.pinfold.app.network.image.FaviconPaths
import com.pinfold.app.network.image.ImageStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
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
@Serializable data class InfoDto(val fingerprint: String, val port: Int, val status: String)
@Serializable data class SessionDto(val token: String, val csrf: String)

@Serializable
data class SettingsDto(
    val themeMode: String,
    val backgroundType: String,
    val reduceMotion: Boolean,
    val reduceTransparency: Boolean,
    val glassPreset: String,
)

class LaptopApi(
    private val context: Context,
    private val repository: BookmarkRepository,
    private val settingsProvider: () -> AppSettings,
    private val imageStore: ImageStore,
    private val store: SessionStore,
    private val pinProvider: () -> String,
    private val approval: (String, String, String) -> Boolean,
    private val fingerprintProvider: () -> String,
    private val portProvider: () -> Int,
    private val onAction: (String, String) -> Unit = { _, _ -> },
) : ApiHandler {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override fun handle(request: HttpRequest, clientIp: String): HttpResponse? {
        val path = request.target.substringBefore('?')
        val query = request.target.substringAfter('?', "")

        if (path == "/api/v1/info" && request.method == "GET") {
            return json(200, json.encodeToString(InfoDto(fingerprintProvider(), portProvider(), "running")))
        }

        val session = store.get(LaptopSecurity.parseCookies(request.headers["cookie"])["SID"])
            ?: return json(401, "{\"error\":\"unauthorized\"}")

        return when {
            path == "/auth/logout" && request.method == "POST" -> {
                store.remove(session.token)
                json(200, "{\"ok\":true}")
            }
            path == "/auth/csrf" && request.method == "GET" ->
                json(200, "{\"csrf\":\"${session.csrf}\"}")
            path == "/auth/pin" && request.method == "POST" -> handlePin(request, clientIp)
            path == "/bookmarks" && request.method == "GET" -> listBookmarks(query, session)
            path.startsWith("/bookmarks/") && request.method == "GET" ->
                path.removePrefix("/bookmarks/").toLongOrNull()?.let { getBookmark(it, session) }
                    ?: json(404, "{\"error\":\"not_found\"}")
            path.startsWith("/images/") && request.method == "GET" ->
                path.removePrefix("/images/").toLongOrNull()?.let { serveImage(it) }
                    ?: json(404, "{\"error\":\"not_found\"}")
            path.startsWith("/favicons/") && request.method == "GET" -> serveFavicon(path.removePrefix("/favicons/"))
            path == "/settings/appearance" && request.method == "GET" -> settings()
            path == "/events" && request.method == "GET" -> LanHttp.bytes(
                200, "text/event-stream",
                "retry: 3000\n\nevent: hello\ndata: {}\n\n".toByteArray(),
                mapOf("Cache-Control" to "no-cache", "Connection" to "keep-alive"),
            )
            else -> json(404, "{\"error\":\"not_found\"}")
        }
    }

    private fun handlePin(request: HttpRequest, clientIp: String): HttpResponse {
        if (!store.allowPinAttempt(clientIp)) return json(429, "{\"error\":\"locked\"}")
        val body = String(request.body, Charsets.UTF_8)
        val supplied = runCatching { json.decodeFromString<PinRequest>(body).pin }.getOrDefault("")
        if (!LaptopSecurity.constantTimeEquals(supplied, pinProvider())) {
            val locked = store.recordPinFailure(clientIp)
            return json(if (locked) 429 else 401, "{\"error\":\"invalid_pin\"}")
        }
        val ua = request.headers["user-agent"] ?: "browser"
        if (!approval(clientIp, ua, supplied)) return json(403, "{\"error\":\"denied\"}")
        store.clearPinFailures(clientIp)
        val session = store.create(clientIp, ua)
        onAction("pair", clientIp)
        return LanHttp.bytes(
            200, "application/json",
            json.encodeToString(SessionDto(session.token, session.csrf)).toByteArray(),
            mapOf("Set-Cookie" to LaptopSecurity.sessionCookie(session.token)),
        )
    }

    private fun listBookmarks(query: String, session: LaptopSession): HttpResponse {
        val params = query.split('&').mapNotNull { p ->
            val i = p.indexOf('=')
            if (i <= 0) null else p.substring(0, i) to runCatching { URLDecoder.decode(p.substring(i + 1), "UTF-8") }.getOrDefault("")
        }.toMap()
        var items = runBlocking { repository.observeAll().first() }.filter { !it.bookmark.isArchived }
        if (session.serveVault) {
            items = (items + runBlocking { repository.observePrivate().first() })
                .distinctBy { it.bookmark.id }
        }
        params["important"]?.toBooleanStrictOrNull()?.let { v -> items = items.filter { it.bookmark.isImportant == v } }
        params["tag"]?.let { t -> items = items.filter { b -> b.tags.any { it.name.equals(t, true) } } }
        params["platform"]?.let { p -> items = items.filter { it.bookmark.platform.equals(p, true) } }
        params["q"]?.takeIf { it.isNotBlank() }?.let { q ->
            items = items.filter { b ->
                listOf(b.bookmark.url, b.bookmark.title, b.bookmark.description, b.bookmark.caption,
                    b.bookmark.notes, b.bookmark.siteName).any { it.contains(q, true) }
            }
        }
        val cursor = params["cursor"]?.toLongOrNull() ?: 0L
        val limit = params["limit"]?.toIntOrNull()?.coerceIn(1, 200) ?: 60
        val page = items.filter { it.bookmark.id > cursor }.sortedBy { it.bookmark.id }.take(limit)
        return json(200, json.encodeToString(page.map { it.toDto() }))
    }

    private fun getBookmark(id: Long, session: LaptopSession): HttpResponse {
        val item = runBlocking { repository.findById(id) }
            ?: return json(404, "{\"error\":\"not_found\"}")
        val tags = runBlocking { repository.observeAll().first() }
            .firstOrNull { it.bookmark.id == id }?.tags ?: emptyList()
        val b = BookmarkWithTags(item, tags)
        if (b.bookmark.isPrivate && !session.serveVault) return json(403, "{\"error\":\"private\"}")
        return json(200, json.encodeToString(b.toDto()))
    }

    private fun serveImage(id: Long): HttpResponse {
        val f = File(imageStore.pathFor(id))
        if (!f.exists()) return json(404, "{\"error\":\"not_found\"}")
        return LanHttp.bytes(200, "image/webp", f.readBytes(), mapOf("Cache-Control" to "private, max-age=3600"))
    }

    private fun serveFavicon(rawHost: String): HttpResponse {
        val host = rawHost.replace(Regex("[^a-zA-Z0-9.-]"), "")
        val f = File(FaviconPaths.pathFor(context, host))
        if (!f.exists()) return json(404, "{\"error\":\"not_found\"}")
        return LanHttp.bytes(200, "image/webp", f.readBytes(), mapOf("Cache-Control" to "public, max-age=86400"))
    }

    private fun settings(): HttpResponse {
        val s = settingsProvider()
        return json(200, json.encodeToString(SettingsDto(s.themeMode, s.backgroundType, s.reduceMotion, s.reduceTransparency, s.glassPreset)))
    }

    private fun json(status: Int, body: String) = LanHttp.json(status, body)

    private fun BookmarkWithTags.toDto() = BookmarkDto(
        bookmark.id, bookmark.url, bookmark.displayTitle.ifBlank { bookmark.title }, bookmark.description,
        bookmark.siteName, bookmark.platform, bookmark.author, bookmark.caption, bookmark.notes,
        tags.map { it.name }, bookmark.isImportant, bookmark.isArchived,
        bookmark.imageWidth, bookmark.imageHeight, bookmark.likesText, bookmark.commentsText,
        bookmark.postedAt, bookmark.createdAt,
    )
}
