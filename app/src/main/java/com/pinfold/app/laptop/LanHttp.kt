package com.pinfold.app.laptop

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

data class HttpRequest(
    val method: String,
    val target: String,
    val headers: Map<String, String>,
    val body: ByteArray,
)

data class HttpResponse(
    val status: Int,
    val headers: Map<String, String>,
    val body: ByteArray,
)

internal object LanHttp {
    private const val MAX_HEADERS = 64
    private const val MAX_LINE = 8192

    /** Parses one HTTP/1.1 request. Body is limited to [maxBody]. Returns null on malformed input. */
    fun parse(input: InputStream, maxBody: Int = 1024 * 1024): HttpRequest? {
        val line = readLine(input) ?: return null
        val parts = line.split(' ')
        if (parts.size != 3 || !parts[2].startsWith("HTTP/1.")) return null
        val method = parts[0].uppercase()
        if (method !in setOf("GET", "POST", "PATCH", "DELETE", "HEAD", "OPTIONS")) return null
        val target = parts[1]

        val headers = LinkedHashMap<String, String>()
        var terminated = false
        headers@ for (ignored in 0 until MAX_HEADERS) {
            val h = readLine(input) ?: return null
            if (h.isEmpty()) { terminated = true; break@headers }
            if (h.length > MAX_LINE) return null
            val idx = h.indexOf(':')
            if (idx <= 0) return null
            val name = h.substring(0, idx).trim().lowercase()
            val value = h.substring(idx + 1).trim()
            val previous = headers[name]
            if (previous != null && previous != value) return null // conflicting duplicate header
            headers[name] = value
        }
        if (!terminated) return null // too many headers without a terminating blank line

        if (headers.containsKey("transfer-encoding")) return null

        val length = headers["content-length"]?.toIntOrNull() ?: 0
        if (length < 0 || length > maxBody) return null
        val body = if (length > 0) readFully(input, length) else ByteArray(0)
        return HttpRequest(method, target, headers, body)
    }

    private fun readFully(input: InputStream, count: Int): ByteArray {
        val out = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = input.read(out, offset, count - offset)
            if (read < 0) break
            offset += read
        }
        return if (offset == count) out else out.copyOf(offset)
    }

    private fun readLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        var b: Int
        while (input.read().also { b = it } != -1) {
            if (b == '\n'.code) break
            if (b != '\r'.code) out.write(b)
            if (out.size() > MAX_LINE) return null
        }
        if (b == -1 && out.size() == 0) return null
        return String(out.toByteArray(), StandardCharsets.ISO_8859_1)
    }

    /** Path of a static asset, or null for traversal / unsafe targets. */
    fun assetPath(target: String): String? {
        val noQuery = target.substringBefore('?').substringBefore('#')
        if (noQuery.contains("..") || noQuery.contains('\u0000')) return null
        val decoded = runCatching { java.net.URLDecoder.decode(noQuery, "UTF-8") }.getOrNull() ?: return null
        if (decoded.contains("..")) return null
        val clean = decoded.trimStart('/').ifEmpty { "index.html" }
        return clean.replace('\\', '/')
    }

    fun mime(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "html" -> "text/html; charset=utf-8"
        "js", "mjs" -> "text/javascript; charset=utf-8"
        "css" -> "text/css; charset=utf-8"
        "json" -> "application/json; charset=utf-8"
        "svg" -> "image/svg+xml"
        "webp" -> "image/webp"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "ico" -> "image/x-icon"
        "woff2" -> "font/woff2"
        else -> "application/octet-stream"
    }

    fun json(status: Int, body: String, extra: Map<String, String> = emptyMap()) = HttpResponse(
        status,
        mapOf("Content-Type" to "application/json; charset=utf-8", "Content-Length" to body.toByteArray().size.toString()) + extra,
        body.toByteArray(),
    )

    fun bytes(status: Int, type: String, body: ByteArray, extra: Map<String, String> = emptyMap()) = HttpResponse(
        status,
        mapOf("Content-Type" to type, "Content-Length" to body.size.toString()) + extra,
        body,
    )

    fun write(output: java.io.OutputStream, response: HttpResponse, headOnly: Boolean = false) {
        val reason = when (response.status) {
            200 -> "OK"; 201 -> "Created"; 204 -> "No Content"; 400 -> "Bad Request"
            401 -> "Unauthorized"; 403 -> "Forbidden"; 404 -> "Not Found"
            405 -> "Method Not Allowed"; 413 -> "Payload Too Large"; 429 -> "Too Many Requests"
            500 -> "Internal Server Error"; else -> "Status"
        }
        val head = StringBuilder("HTTP/1.1 ${response.status} $reason\r\n")
        response.headers.forEach { (k, v) -> head.append(k).append(": ").append(v).append("\r\n") }
        head.append("Connection: close\r\n\r\n")
        output.write(head.toString().toByteArray(StandardCharsets.ISO_8859_1))
        if (!headOnly) output.write(response.body)
        output.flush()
    }
}
