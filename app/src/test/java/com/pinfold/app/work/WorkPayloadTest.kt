package com.pinfold.app.work

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkPayloadTest {
    private val key = ByteArray(32) { (it * 3).toByte() }

    @Test
    fun roundTripsUrlAndPrivacy() {
        val sealed = WorkPayload.seal(key, "https://example.test/a?b=1", true)
        assertFalse(sealed.contains("example.test"))
        val opened = WorkPayload.open(key, sealed)
        assertEquals("https://example.test/a?b=1", opened?.url)
        assertEquals(true, opened?.isPrivate)
        assertTrue(opened?.hasPrivateFlag == true)
    }

    @Test
    fun noPrivacyFlagMeansUnknown() {
        val opened = WorkPayload.open(key, WorkPayload.seal(key, "https://example.test", null))
        assertNull(opened?.isPrivate)
        assertEquals(false, opened?.hasPrivateFlag)
    }

    @Test
    fun wrongKeyAndTamperingReturnNull() {
        val sealed = WorkPayload.seal(key, "https://example.test", false)
        assertNull(WorkPayload.open(ByteArray(32) { 9 }, sealed))
        val chars = sealed.toCharArray()
        val middle = chars.size / 2
        chars[middle] = if (chars[middle] == 'A') 'B' else 'A'
        assertNull(WorkPayload.open(key, String(chars)))
        assertNull(WorkPayload.open(key, "not a payload"))
    }
}
