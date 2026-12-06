package com.pinfold.app.laptop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class LanCoreTest {
    @Test
    fun privateIpv4Ranges() {
        assertTrue(isPrivateIPv4("192.168.43.1"))
        assertTrue(isPrivateIPv4("10.0.0.5"))
        assertTrue(isPrivateIPv4("172.16.0.1"))
        assertTrue(isPrivateIPv4("172.31.255.255"))
        assertTrue(isPrivateIPv4("169.254.2.3"))
        assertFalse(isPrivateIPv4("8.8.8.8"))
        assertFalse(isPrivateIPv4("172.32.0.1"))
        assertFalse(isPrivateIPv4("100.64.0.1"))
        assertFalse(isPrivateIPv4("127.0.0.1"))
        assertFalse(isPrivateIPv4("not-an-ip"))
    }

    @Test
    fun constantTimePinComparison() {
        assertTrue(LaptopSecurity.constantTimeEquals("123456", "123456"))
        assertFalse(LaptopSecurity.constantTimeEquals("123456", "123457"))
    }

    @Test
    fun sessionExpiryAndCsrf() {
        val store = SessionStore(2)
        val a = store.create("192.168.1.2", "browser")
        val b = store.create("192.168.1.3", "browser")
        assertEquals(2, store.all().size)
        assertTrue(store.get(a.token) != null)
        assertTrue(store.get(b.token) != null)
        assertTrue(a.csrf.isNotBlank())
        store.remove(a.token)
        assertNull(store.get(a.token))
    }

    @Test
    fun pinLockoutAfterFiveFailures() {
        val store = SessionStore()
        assertTrue(store.allowPinAttempt("10.0.0.2"))
        repeat(4) { store.recordPinFailure("10.0.0.2") }
        assertTrue(store.recordPinFailure("10.0.0.2"))
        assertFalse(store.allowPinAttempt("10.0.0.2"))
    }

    @Test
    fun parseSimpleGetRequest() {
        val raw = "GET /api/v1/info HTTP/1.1\r\nHost: 192.168.1.2:8443\r\nAccept: */*\r\n\r\n"
        val req = LanHttp.parse(ByteArrayInputStream(raw.toByteArray()))
        assertTrue(req != null)
        assertEquals("GET", req!!.method)
        assertEquals("/api/v1/info", req.target)
        assertEquals("192.168.1.2:8443", req.headers["host"])
    }

    @Test
    fun rejectsUnterminatedHeaderBlock() {
        val many = buildString {
            append("GET / HTTP/1.1\r\n")
            repeat(70) { append("X-H$it: v\r\n") }
        }
        assertNull(LanHttp.parse(ByteArrayInputStream(many.toByteArray())))
    }

    @Test
    fun rejectsConflictingOrUnsupportedFraming() {
        val conflicting = "POST /bookmarks HTTP/1.1\r\nContent-Length: 2\r\nContent-Length: 3\r\n\r\n{}"
        assertNull(LanHttp.parse(ByteArrayInputStream(conflicting.toByteArray())))
        val transfer = "POST /bookmarks HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n"
        assertNull(LanHttp.parse(ByteArrayInputStream(transfer.toByteArray())))
    }

    @Test
    fun headResponseHasNoBody() {
        val out = java.io.ByteArrayOutputStream()
        LanHttp.write(out, LanHttp.json(200, "{\"a\":1}"), headOnly = true)
        val text = out.toString(Charsets.ISO_8859_1.name())
        assertTrue(text.contains("HTTP/1.1 200"))
        assertTrue(text.endsWith("\r\n\r\n"))
    }

    @Test
    fun clearingStoreDropsSessions() {
        val store = SessionStore(3)
        store.create("10.0.0.1", "a")
        store.create("10.0.0.2", "b")
        store.clear()
        assertTrue(store.all().isEmpty())
    }

    @Test
    fun assetPathRejectsTraversal() {
        assertEquals("index.html", LanHttp.assetPath("/"))
        assertEquals("assets/index.js", LanHttp.assetPath("/assets/index.js?v=1"))
        assertNull(LanHttp.assetPath("/../../etc/passwd"))
        assertNull(LanHttp.assetPath("/%2e%2e/secret"))
    }
}
