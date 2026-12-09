package com.pinfold.app.laptop

import com.pinfold.app.data.model.Bookmark
import com.pinfold.app.data.model.BookmarkWithTags
import com.pinfold.app.data.model.Tag
import com.pinfold.app.data.settings.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LaptopApiTest {
    private val active = MutableStateFlow<List<BookmarkWithTags>>(emptyList())
    private val archived = MutableStateFlow<List<BookmarkWithTags>>(emptyList())
    private val privateItems = MutableStateFlow<List<BookmarkWithTags>>(emptyList())
    private var saved: Bookmark? = null
    private var archivedId: Long? = null
    private var addedUrl: String? = null
    private var addedPrivate: Boolean? = null

    private val library = object : LaptopLibrary {
        override fun active(): Flow<List<BookmarkWithTags>> = active
        override fun archived(): Flow<List<BookmarkWithTags>> = archived
        override fun privateItems(): Flow<List<BookmarkWithTags>> = privateItems
        override suspend fun findById(id: Long): Bookmark? =
            (active.value + archived.value + privateItems.value).firstOrNull { it.bookmark.id == id }?.bookmark
        override suspend fun save(bookmark: Bookmark, tagNames: List<String>): Long {
            saved = bookmark
            return bookmark.id
        }
        override suspend fun setArchived(id: Long, value: Boolean) { archivedId = if (value) id else null }
    }

    private val store = SessionStore(3)
    private val api = LaptopApi(
        library = library,
        settingsProvider = { AppSettings() },
        store = store,
        pinProvider = { "123456" },
        approval = { _, _ -> approved },
        fingerprintProvider = { "ABCD" },
        portProvider = { 8443 },
        imagePath = { File("missing-$it.webp") },
        faviconPath = { File("missing-$it.webp") },
        enqueueAdd = { url, priv -> addedUrl = url; addedPrivate = priv },
    )

    private var approved = true

    private fun get(path: String, cookie: String? = null, csrf: String? = null) = api.handle(
        HttpRequest("GET", path, headers(cookie, csrf), ByteArray(0)), "192.168.1.9",
    )

    private fun mutate(method: String, path: String, body: String, cookie: String? = null, csrf: String? = null) = api.handle(
        HttpRequest(method, path, headers(cookie, csrf), body.toByteArray()), "192.168.1.9",
    )

    private fun headers(cookie: String?, csrf: String?): Map<String, String> = buildMap {
        cookie?.let { put("cookie", "SID=$it") }
        csrf?.let { put("x-csrf-token", it) }
        put("user-agent", "TestBrowser/1.0")
    }

    private fun session(): LaptopSession = store.create("192.168.1.9", "TestBrowser/1.0")

    @Test
    fun infoIsPublic() {
        val r = get("/api/v1/info")
        assertNotNull(r)
        assertEquals(200, r!!.status)
        assertTrue(String(r.body).contains("ABCD"))
    }

    @Test
    fun pairingWorksWithoutSession() {
        val r = mutate("POST", "/auth/pin", "{\"pin\":\"123456\"}")
        assertNotNull(r)
        assertEquals(200, r!!.status)
        assertTrue(r.headers["Set-Cookie"].orEmpty().startsWith("SID="))
        assertEquals(1, store.all().size)
    }

    @Test
    fun deviceUnlockPairingNeedsNoPin() {
        val r = mutate("POST", "/auth/pair", "")
        assertNotNull(r)
        assertEquals(200, r!!.status)
        assertTrue(r.headers["Set-Cookie"].orEmpty().startsWith("SID="))
    }

    @Test
    fun deviceUnlockDenialCreatesNoSession() {
        approved = false
        val r = mutate("POST", "/auth/pair", "")
        assertEquals(403, r!!.status)
        assertEquals(0, store.all().size)
    }

    @Test
    fun wrongPinDoesNotCreateSession() {
        val r = mutate("POST", "/auth/pin", "{\"pin\":\"000000\"}")
        assertEquals(401, r!!.status)
        assertEquals(0, store.all().size)
    }

    @Test
    fun denialDoesNotCreateSession() {
        approved = false
        val r = mutate("POST", "/auth/pin", "{\"pin\":\"123456\"}")
        assertEquals(403, r!!.status)
        assertEquals(0, store.all().size)
    }

    @Test
    fun protectedRoutesRequireSession() {
        assertEquals(401, get("/bookmarks")!!.status)
        assertEquals(401, get("/auth/csrf")!!.status)
        assertEquals(401, mutate("POST", "/bookmarks", "{\"url\":\"https://a.b\"}")!!.status)
    }

    @Test
    fun webPagesAreNotBlockedByTheSessionGuard() {
        // The browser asks for "/" first: the API must stay out of the way so the static
        // handler can serve the app shell instead of returning 401 JSON.
        assertNull(api.handle(HttpRequest("GET", "/", emptyMap(), ByteArray(0)), "192.168.1.9"))
        assertNull(api.handle(HttpRequest("GET", "/assets/index.js", emptyMap(), ByteArray(0)), "192.168.1.9"))
        assertNull(api.handle(HttpRequest("GET", "/pair", emptyMap(), ByteArray(0)), "192.168.1.9"))
    }

    @Test
    fun mutationsRequireCsrf() {
        val s = session()
        assertEquals(403, mutate("POST", "/bookmarks", "{\"url\":\"https://a.b\"}", s.token)!!.status)
        assertEquals(403, mutate("DELETE", "/bookmarks/1", "{}", s.token)!!.status)
        assertEquals(403, mutate("PATCH", "/bookmarks/1", "{\"title\":\"x\"}", s.token)!!.status)
        assertNull(addedUrl)
    }

    @Test
    fun addQueuesThroughExistingPipeline() {
        val s = session()
        val r = mutate("POST", "/bookmarks", "{\"url\":\"https://example.com/x\",\"private\":true}", s.token, s.csrf)
        assertEquals(202, r!!.status)
        assertEquals("https://example.com/x", addedUrl)
        assertEquals(true, addedPrivate)
    }

    @Test
    fun patchEditsTitleAndImportant() {
        active.value = listOf(item(1, "Old", important = false))
        val s = session()
        val r = mutate("PATCH", "/bookmarks/1", "{\"title\":\"New\",\"important\":true}", s.token, s.csrf)
        assertEquals(200, r!!.status)
        assertEquals("New", saved?.title)
        assertEquals(true, saved?.isImportant)
    }

    @Test
    fun archiveAndRestore() {
        active.value = listOf(item(1, "A"))
        val s = session()
        assertEquals(200, mutate("DELETE", "/bookmarks/1", "{}", s.token, s.csrf)!!.status)
        assertEquals(1L, archivedId)
        assertEquals(200, mutate("POST", "/bookmarks/1/restore", "{}", s.token, s.csrf)!!.status)
        assertNull(archivedId)
    }

    @Test
    fun archivedParameterSelectsTrash() {
        val s = session()
        active.value = listOf(item(1, "Active"))
        archived.value = listOf(item(2, "Trash"))
        val lib = String(get("/bookmarks?archived=false", s.token)!!.body)
        val trash = String(get("/bookmarks?archived=true", s.token)!!.body)
        assertTrue(lib.contains("Active") && !lib.contains("Trash"))
        assertTrue(trash.contains("Trash") && !trash.contains("Active"))
    }

    @Test
    fun privateItemHiddenWithoutVault() {
        privateItems.value = listOf(item(7, "Secret", private = true))
        val s = session()
        assertEquals(403, get("/bookmarks/7", s.token)!!.status)
    }

    @Test
    fun oversizedTitleRejected() {
        active.value = listOf(item(1, "A"))
        val s = session()
        val big = "x".repeat(501)
        assertEquals(413, mutate("PATCH", "/bookmarks/1", "{\"title\":\"$big\"}", s.token, s.csrf)!!.status)
    }

    private fun item(id: Long, title: String, important: Boolean = false, private: Boolean = false) =
        BookmarkWithTags(
            Bookmark(
                id = id,
                url = "https://example.com/$id",
                originalUrl = "https://example.com/$id",
                normalizedUrl = "https://example.com/$id",
                title = title,
                isImportant = important,
                isPrivate = private,
            ),
            listOf(Tag(id = 1, name = "tag")),
        )
}
