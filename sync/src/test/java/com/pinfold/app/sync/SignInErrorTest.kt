package com.pinfold.app.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignInErrorTest {
    @Test
    fun developerErrorPointsAtTheOAuthClient() {
        val message = signInFailureMessage(10, "10: Developer console is not set up correctly.")
        assertTrue(message.contains("code 10"))
        assertTrue(message.contains("SHA-1"))
    }

    @Test
    fun networkErrorIsNotReportedAsCancellation() {
        val message = signInFailureMessage(7, null)
        assertTrue(message.contains("code 7"))
        assertFalse(message.contains("cancelled", ignoreCase = true))
    }

    @Test
    fun forbiddenPointsAtTheDriveApi() {
        val message = signInFailureMessage(403, null)
        assertTrue(message.contains("403"))
        assertTrue(message.contains("Drive API"))
    }

    @Test
    fun cancellationIsDetectedFromTheRealStatus() {
        assertTrue(isSignInCancellation(12501))
        assertTrue(isSignInCancellation(16))
        assertFalse(isSignInCancellation(10))
        assertFalse(isSignInCancellation(403))
    }

    @Test
    fun unknownCodeKeepsTheCodeAndDetail() {
        assertEquals("Google sign-in failed (code 9999): boom", signInFailureMessage(9999, "boom"))
        assertEquals("Google sign-in failed (code -1)", signInFailureMessage(-1, null))
    }
}
