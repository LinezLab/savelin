package com.pinfold.app.laptop

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

internal object LaptopSecurity {
    private val random = SecureRandom()

    fun pin(): String = (random.nextInt(1_000_000)).toString().padStart(6, '0')

    fun token(bytes: Int = 32): String {
        val buf = ByteArray(bytes)
        random.nextBytes(buf)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buf)
    }

    fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    fun sessionCookie(token: String): String =
        "SID=$token; Path=/; Secure; HttpOnly; SameSite=Strict"

    fun parseCookies(header: String?): Map<String, String> =
        header.orEmpty().split(';').mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null else part.substring(0, idx).trim() to part.substring(idx + 1).trim()
        }.toMap()
}

data class LaptopSession(
    val token: String,
    val csrf: String,
    val clientIp: String,
    val userAgent: String,
    val createdAt: Long = System.currentTimeMillis(),
    var lastSeenAt: Long = createdAt,
    var serveVault: Boolean = false,
)

class SessionStore(private val maxSessions: Int = 1) {
    private val sessions = ConcurrentHashMap<String, LaptopSession>()
    private val attempts = ConcurrentHashMap<String, Pair<Int, Long>>()

    fun create(ip: String, ua: String): LaptopSession {
        if (sessions.size >= maxSessions) {
            sessions.entries.minByOrNull { it.value.lastSeenAt }?.let { sessions.remove(it.key) }
        }
        val s = LaptopSession(LaptopSecurity.token(), LaptopSecurity.token(), ip, ua)
        sessions[s.token] = s
        return s
    }

    fun get(token: String?): LaptopSession? {
        if (token == null) return null
        val s = sessions[token] ?: return null
        val now = System.currentTimeMillis()
        if (now - s.lastSeenAt > 30 * 60_000 || now - s.createdAt > 8 * 60 * 60_000) {
            sessions.remove(token)
            return null
        }
        s.lastSeenAt = now
        return s
    }

    fun remove(token: String) { sessions.remove(token) }
    fun all(): List<LaptopSession> = sessions.values.toList()
    fun clear() { sessions.clear() }

    /** Returns true when a PIN attempt is allowed; locks for 60s after 5 failures. */
    fun allowPinAttempt(ip: String): Boolean {
        val (count, lockedUntil) = attempts[ip] ?: (0 to 0L)
        if (lockedUntil > System.currentTimeMillis()) return false
        if (lockedUntil in 1..System.currentTimeMillis()) attempts.remove(ip)
        return true
    }

    fun recordPinFailure(ip: String): Boolean {
        val (count, _) = attempts[ip] ?: (0 to 0L)
        val next = count + 1
        val locked = next >= 5
        attempts[ip] = next to if (locked) System.currentTimeMillis() + 60_000 else 0L
        return locked
    }

    fun clearPinFailures(ip: String) { attempts.remove(ip) }
}
