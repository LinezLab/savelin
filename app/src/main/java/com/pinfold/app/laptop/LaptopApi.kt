package com.pinfold.app.laptop

import com.pinfold.app.data.model.Bookmark
import com.pinfold.app.data.model.BookmarkWithTags
import com.pinfold.app.data.settings.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.net.URLDecoder

/** The slice of the bookmark store the LAN API needs, so it can be tested without Room/Android. */
interface LaptopLibrary {
    fun active(): Flow<List<BookmarkWithTags>>
    fun archived(): Flow<List<BookmarkWithTags>>
    fun privateItems(): Flow<List<BookmarkWithTags>>
    suspend fun findById(id: Long): Bookmark?
    suspend fun save(bookmark: Bookmark, tagNames: List<String>): Long
    suspend fun setArchived(id: Long, value: Boolean)
}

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
@Serializable data class SessionDto(val csrf: String)
@Serializable data class AddRequest(val url: String = "", val private: Boolean = false)
@Serializable data class PatchRequest(
    val title: String? = null,
    val notes: String? = null,
    val important: Boolean? = null,
    val tags: List<String>? = null,
)

@Serializable
data class SettingsDto(
    val themeMode: String,
    val backgroundType: String,
    val reduceMotion: Boolean,
    val reduceTransparency: Boolean,
    val glassPreset: String,
)

class LaptopApi(
    private val library: LaptopLibrary,
    private val settingsProvider: () -> AppSettings,
    private val store: SessionStore,
    private val pinProvider: () -> String,
    private val approval: (String, String) -> Boolean,
    private val fingerprintProvider: () -> String,
    private val portProvider: () -> Int,
    private val imagePath: (Long) -> File,
    private val faviconPath: (String) -> File,
    private val enqueueAdd: (String, Boolean) -> Unit,
    private val onAction: (String, String) -> Unit = { _, _ -> },
) : ApiHandler {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override fun handle(request: HttpRequest, clientIp: String): HttpResponse? {
        val path = request.target.substringBefore('?')
        val query = request.target.substringAfter('?', "")

        // Public routes: pairing must be reachable before any session exists.
        if (path == "/api/v1/info" && request.method == "GET") {
            return json(200, json.encodeToString(InfoDto(fingerprintProvider(), portProvider(), "running")))
        }
        if (path == "/health" && request.method == "GET") {
            return LanHttp.bytes(200, "text/plain; charset=utf-8", "ok".toByteArray())
        }
        if (path == "/pair") {
            // Served by the static handler as a script-free pairing form.
            return null
        }
        if (request.method == "OPTIONS") {
            return LanHttp.bytes(204, "text/plain", ByteArray(0), mapOf("Allow" to "GET, POST, PATCH, DELETE, HEAD, OPTIONS"))
        }
        if (path == "/auth/pin" && request.method == "POST") {
            return handlePin(request, clientIp)
        }
        if (path == "/auth/pair" && request.method == "POST") {
            return handlePair(request, clientIp)
        }

        // Only API and auth routes live behind the session. The app shell and its assets are
        // served by the static handler, so they must not be answered with 401 before the
        // browser can even load the page.
        if (isStaticPath(path)) return null

        val session = store.get(LaptopSecurity.parseCookies(request.headers["cookie"])["SID"])
            ?: return json(401, "{\"error\":\"unauthorized\"}")

        if (request.method in setOf("POST", "PATCH", "DELETE") &&
            request.headers["x-csrf-token"] != session.csrf
        ) {
            return json(403, "{\"error\":\"csrf\"}")
        }

        val id = path.removePrefix("/bookmarks/").substringBefore('/').toLongOrNull()
        val sub = path.removePrefix("/bookmarks/$id").trim('/')
        return when {
            path == "/auth/logout" && request.method == "POST" -> {
                store.remove(session.token)
                json(200, "{\"ok\":true}")
            }
            path == "/auth/csrf" && request.method == "GET" -> json(200, "{\"csrf\":\"${session.csrf}\"}")
            path == "/bookmarks" && request.method == "GET" -> listBookmarks(query, session)
            path == "/bookmarks" && request.method == "POST" -> addBookmark(request, clientIp)
            id != null && sub == "restore" && request.method == "POST" -> setArchived(id, false, session, clientIp)
            id != null && sub.isNotEmpty() -> json(404, "{\"error\":\"not_found\"}")
            id != null && request.method == "GET" -> getBookmark(id, session)
            id != null && request.method == "PATCH" -> patchBookmark(id, request, session, clientIp)
            id != null && request.method == "DELETE" -> setArchived(id, true, session, clientIp)
            path.startsWith("/images/") && request.method == "GET" ->
                path.removePrefix("/images/").toLongOrNull()?.let { serveImage(it) }
                    ?: json(404, "{\"error\":\"not_found\"}")
            path.startsWith("/favicons/") && request.method == "GET" -> serveFavicon(path.removePrefix("/favicons/"))
            path == "/settings/appearance" && request.method == "GET" -> settings()
            else -> json(404, "{\"error\":\"not_found\"}")
        }
    }

    private fun handlePin(request: HttpRequest, clientIp: String): HttpResponse {
        if (!store.allowPinAttempt(clientIp)) return json(429, "{\"error\":\"locked\"}")
        val body = String(request.body, Charsets.UTF_8)
        // Accept both the JSON used by the web app and a plain form post from the fallback page.
        val supplied = if (body.trimStart().startsWith("{")) {
            runCatching { json.decodeFromString<PinRequest>(body).pin }.getOrDefault("")
        } else {
            body.split('&').firstOrNull { it.startsWith("pin=") }
                ?.substringAfter('=')
                ?.let { java.net.URLDecoder.decode(it, "UTF-8") }
                .orEmpty()
        }
        if (!LaptopSecurity.constantTimeEquals(supplied, pinProvider())) {
            val locked = store.recordPinFailure(clientIp)
            return json(if (locked) 429 else 401, "{\"error\":\"invalid_pin\"}")
        }
        return completePairing(request, clientIp)
    }

    /**
     * Device-unlock pairing: the browser asks to connect and the phone user approves with the
     * device's own biometric/credential prompt, so no PIN has to be read and retyped.
     */
    private fun handlePair(request: HttpRequest, clientIp: String): HttpResponse {
        if (!store.allowPinAttempt(clientIp)) return json(429, "{\"error\":\"locked\"}")
        return completePairing(request, clientIp)
    }

    private fun completePairing(request: HttpRequest, clientIp: String): HttpResponse {
        val ua = request.headers["user-agent"] ?: "browser"
        if (!approval(clientIp, ua)) return json(403, "{\"error\":\"denied\"}")
        store.clearPinFailures(clientIp)
        val session = store.create(clientIp, ua)
        onAction("pair", clientIp)
        if (isFormPost(request)) {
            return LanHttp.bytes(
                200, "text/html; charset=utf-8",
                ("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"utf-8\"><title>Sonil</title></head>" +
                    "<body><h1>Paired</h1><p>Open <a href=\"/\">your library</a>.</p></body></html>").toByteArray(),
                mapOf("Set-Cookie" to LaptopSecurity.sessionCookie(session.token)),
            )
        }
        return LanHttp.bytes(
            200, "application/json",
            json.encodeToString(SessionDto(session.csrf)).toByteArray(),
            mapOf("Set-Cookie" to LaptopSecurity.sessionCookie(session.token)),
        )
    }

    private fun isFormPost(request: HttpRequest): Boolean =
        request.headers["content-type"]?.contains("application/x-www-form-urlencoded", true) == true

    /** The app shell and its bundled files, which the static handler serves without a session. */
    internal fun isStaticPath(path: String): Boolean {
        if (path == "/" || path == "/index.html" || path == "/pair" || path == "/favicon.ico") return true
        if (path.startsWith("/assets/")) return true
        val ext = path.substringAfterLast('.', "").lowercase()
        return ext in setOf("js", "mjs", "css", "svg", "png", "jpg", "jpeg", "webp", "gif", "ico", "woff", "woff2", "ttf", "otf", "map", "json")
    }

    private fun addBookmark(request: HttpRequest, clientIp: String): HttpResponse {
        val body = String(request.body, Charsets.UTF_8)
        val parsed = runCatching { json.decodeFromString<AddRequest>(body) }.getOrNull()
            ?: return json(400, "{\"error\":\"bad_json\"}")
        val url = Regex("https?://\\S+").find(parsed.url.trim())?.value
            ?: return json(400, "{\"error\":\"invalid_url\"}")
        if (url.length > 2048) return json(413, "{\"error\":\"url_too_long\"}")
        enqueueAdd(url, parsed.private)
        onAction("add", clientIp)
        return json(202, "{\"queued\":true}")
    }

    private fun patchBookmark(id: Long, request: HttpRequest, session: LaptopSession, clientIp: String): HttpResponse {
        val bookmark = runBlocking { library.findById(id) }
            ?: return json(404, "{\"error\":\"not_found\"}")
        if (bookmark.isPrivate && !session.serveVault) return json(403, "{\"error\":\"private\"}")
        val patch = runCatching { json.decodeFromString<PatchRequest>(String(request.body, Charsets.UTF_8)) }.getOrNull()
            ?: return json(400, "{\"error\":\"bad_json\"}")
        patch.title?.let { if (it.length > 500) return json(413, "{\"error\":\"title_too_long\"}") }
        patch.notes?.let { if (it.length > 20_000) return json(413, "{\"error\":\"notes_too_long\"}") }
        patch.tags?.let { if (it.size > 32) return json(413, "{\"error\":\"too_many_tags\"}") }
        val updated = bookmark.copy(
            title = patch.title ?: bookmark.title,
            notes = patch.notes ?: bookmark.notes,
            isImportant = patch.important ?: bookmark.isImportant,
            updatedAt = System.currentTimeMillis(),
        )
        val tags = patch.tags ?: currentTagNames(id)
        runBlocking { library.save(updated, tags) }
        onAction("edit", clientIp)
        return getBookmark(id, session)
    }

    private fun setArchived(id: Long, archived: Boolean, session: LaptopSession, clientIp: String): HttpResponse {
        val bookmark = runBlocking { library.findById(id) }
            ?: return json(404, "{\"error\":\"not_found\"}")
        if (bookmark.isPrivate && !session.serveVault) return json(403, "{\"error\":\"private\"}")
        runBlocking { library.setArchived(id, archived) }
        onAction(if (archived) "archive" else "restore", clientIp)
        return json(200, "{\"ok\":true}")
    }

    private fun listBookmarks(query: String, session: LaptopSession): HttpResponse {
        val params = parseQuery(query)
        val archived = params["archived"]?.toBooleanStrictOrNull() ?: false
        var items = runBlocking { if (archived) library.archived().first() else library.active().first() }
        if (session.serveVault && !archived) {
            items = (items + runBlocking { library.privateItems().first() }).distinctBy { it.bookmark.id }
        }
        params["important"]?.toBooleanStrictOrNull()?.let { v -> items = items.filter { it.bookmark.isImportant == v } }
        params["tag"]?.let { t -> items = items.filter { b -> b.tags.any { it.name.equals(t, true) } } }
        params["platform"]?.let { p -> items = items.filter { it.bookmark.platform.equals(p, true) } }
        params["q"]?.takeIf { it.isNotBlank() }?.let { q ->
            items = items.filter { b ->
                val hay = listOf(b.bookmark.url, b.bookmark.title, b.bookmark.description, b.bookmark.caption,
                    b.bookmark.notes, b.bookmark.siteName) + b.tags.map { it.name }
                hay.any { it.contains(q, true) }
            }
        }
        val cursor = params["cursor"]?.toLongOrNull() ?: 0L
        val limit = params["limit"]?.toIntOrNull()?.coerceIn(1, 200) ?: 60
        val page = items.filter { it.bookmark.id > cursor }.sortedBy { it.bookmark.id }.take(limit)
        return json(200, json.encodeToString(page.map { it.toDto() }))
    }

    private fun getBookmark(id: Long, session: LaptopSession): HttpResponse {
        val item = runBlocking { library.findById(id) }
            ?: return json(404, "{\"error\":\"not_found\"}")
        if (item.isPrivate && !session.serveVault) return json(403, "{\"error\":\"private\"}")
        return json(200, json.encodeToString(BookmarkWithTags(item, currentTags(id)).toDto()))
    }

    private fun currentTags(id: Long): List<com.pinfold.app.data.model.Tag> =
        allLists().firstOrNull { it.bookmark.id == id }?.tags ?: emptyList()

    private fun currentTagNames(id: Long): List<String> = currentTags(id).map { it.name }

    private fun allLists(): List<BookmarkWithTags> = runBlocking {
        library.active().first() + library.archived().first() + library.privateItems().first()
    }.distinctBy { it.bookmark.id }

    private fun serveImage(id: Long): HttpResponse {
        val f = imagePath(id)
        if (!f.exists()) return json(404, "{\"error\":\"not_found\"}")
        val bytes = runCatching { com.pinfold.app.network.image.EncryptedMedia.readOrThrow(f) }
            .getOrElse { return json(404, "{\"error\":\"not_found\"}") }
        return LanHttp.bytes(200, "image/webp", bytes, mapOf("Cache-Control" to "private, max-age=3600"))
    }

    private fun serveFavicon(rawHost: String): HttpResponse {
        val host = rawHost.replace(Regex("[^a-zA-Z0-9.-]"), "")
        val f = faviconPath(host)
        if (!f.exists()) return json(404, "{\"error\":\"not_found\"}")
        val bytes = runCatching { com.pinfold.app.network.image.EncryptedMedia.readOrThrow(f) }
            .getOrElse { return json(404, "{\"error\":\"not_found\"}") }
        return LanHttp.bytes(200, "image/webp", bytes, mapOf("Cache-Control" to "public, max-age=86400"))
    }

    private fun settings(): HttpResponse {
        val s = settingsProvider()
        return json(200, json.encodeToString(SettingsDto(s.themeMode, s.backgroundType, s.reduceMotion, s.reduceTransparency, s.glassPreset)))
    }

    private fun parseQuery(query: String): Map<String, String> = query.split('&').mapNotNull { p ->
        val i = p.indexOf('=')
        if (i <= 0) null else p.substring(0, i) to runCatching { URLDecoder.decode(p.substring(i + 1), "UTF-8") }.getOrDefault("")
    }.toMap()

    private fun json(status: Int, body: String) = LanHttp.json(status, body)

    private fun BookmarkWithTags.toDto() = BookmarkDto(
        bookmark.id, bookmark.url, bookmark.displayTitle.ifBlank { bookmark.title }, bookmark.description,
        bookmark.siteName, bookmark.platform, bookmark.author, bookmark.caption, bookmark.notes,
        tags.map { it.name }, bookmark.isImportant, bookmark.isArchived,
        bookmark.imageWidth, bookmark.imageHeight, bookmark.likesText, bookmark.commentsText,
        bookmark.postedAt, bookmark.createdAt,
    )
}
