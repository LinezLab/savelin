package com.pinfold.app.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveErrorMessageTest {
    @Test
    fun forbiddenNamesTheApiAndScope() {
        val message = driveHttpMessage("list", 403)
        assertTrue(message.contains("403"))
        assertTrue(message.contains("Drive API"))
        assertTrue(message.contains("drive.appdata"))
    }

    @Test
    fun unauthorizedAsksToSignInAgain() {
        assertTrue(driveHttpMessage("upload", 401).contains("sign in again"))
    }

    @Test
    fun otherCodesKeepTheActionAndCode() {
        assertEquals("Drive download failed: HTTP 500", driveHttpMessage("download", 500))
        assertEquals("Drive delete failed: HTTP 404 - the file no longer exists", driveHttpMessage("delete", 404))
    }
}
