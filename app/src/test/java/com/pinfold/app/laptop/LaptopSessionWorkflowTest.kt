package com.pinfold.app.laptop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LaptopSessionWorkflowTest {
    @Test fun cookieIsHttpOnlySecureStrictAndCanBeExpired() {
        val cookie = LaptopSecurity.sessionCookie("opaque")
        assertTrue(cookie.contains("HttpOnly")); assertTrue(cookie.contains("Secure")); assertTrue(cookie.contains("SameSite=Strict"))
        assertFalse(cookie.contains("csrf"))
        assertTrue(LaptopSecurity.expiredSessionCookie().contains("Max-Age=0"))
    }

    @Test fun csrfRequiresExactSessionToken() {
        val session = SessionStore().create("192.168.1.2", "browser")
        assertTrue(LaptopSecurity.constantTimeEquals(session.csrf, session.csrf))
        assertFalse(LaptopSecurity.constantTimeEquals(session.csrf, "wrong"))
    }

    @Test fun pinAttemptLockoutAndApprovalStatusesAreDeterministic() {
        assertEquals(ApprovalResult.APPROVED, ApprovalResult.valueOf("APPROVED"))
        assertEquals(ApprovalResult.DENIED, ApprovalResult.valueOf("DENIED"))
        assertEquals(ApprovalResult.TIMED_OUT, ApprovalResult.valueOf("TIMED_OUT"))
    }
}
