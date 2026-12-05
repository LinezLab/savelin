package com.pinfold.app.laptop

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets

 data class HttpRequest(val method: String, val target: String, val headers: Map<String, String>, val body: ByteArray)
data class HttpResponse(val status: Int, val headers: Map<String, String>, val body: ByteArray)

internal object LanHttp {
    private const val MAX_HEADERS = 64
    private const val MAX_LINE = 8192

    fun parse(input: InputStream, maxBody: Int = 1024 * 1024): HttpRequest? {
        val line = readLine(input) ?: return null
        val parts = line.split(' ')
        if (parts.size != 3 || parts.any { it.isEmpty() } || !parts[2].matches(Regex("HTTP/1\\.[01]"))) return null
        val method = parts[0].uppercase()
        if (method !in setOf("GET", "POST", "PATCH", "DELETE", "HEAD", "OPTIONS")) return null
        val target = parts[1]
        if (!target.startsWith('/') || target.any { it.code < 0x21 || it.code == 0x7f }) return null

        val headers = LinkedHashMap<String, String>()
        var terminated = false
        var count = 0
        while (count <= MAX_HEADERS) {
            val header = readLine(input) ?: return null
            if (header.isEmpty()) { terminated = true; break }
            if (count == MAX_HEADERS || header.length > MAX_LINE) return null
            val index = header.indexOf(':')
            if (index <= 0) return null
            val name = header.substring(0, index).trim().lowercase()
            if (!name.matches(Regex("[!#$%&'*+.^_`|~0-9a-z-]+")) || headers.containsKey(name)) return null
            headers[name] = header.substring(index + 1).trim()
            count++
        }
        if (!terminated || headers.containsKey("transfer-encoding")) return null
        val rawLength = headers["content-length"]
        val length = if (rawLength == null) 0 else rawLength.toIntOrNull() ?: return null
        if (length < 0 || length > maxBody) return null
        val body = if (length == 0) ByteArray(0) else readFully(input, length) ?: return null
        return HttpRequest(method, target, headers, body)
    }

    private fun readFully(input: InputStream, count: Int): ByteArray? {
        val out = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = input.read(out, offset, count - offset)
            if (read < 0) return null
            offset += read
        }
        return out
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

    fun assetPath(target: String): String? {
        val rawPath = target.substringBefore('?').substringBefore('#')
        if (rawPath.contains("..") || rawPath.contains('\\') || rawPath.contains('\u0000')) return null
        val decoded = runCatching { java.net.URLDecoder.decode(rawPath, "UTF-8") }.getOrNull() ?: return null
        if (decoded.contains("..") || decoded.contains('\\') || decoded.contains('\u0000')) return null
        val clean = decoded.trimStart('/').ifEmpty { "index.html" }
        return clean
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
        status, mapOf("Content-Type" to type, "Content-Length" to body.size.toString()) + extra, body,
    )

    fun write(output: java.io.OutputStream, response: HttpResponse) {
        val reason = when (response.status) {
            200 -> "OK"; 201 -> "Created"; 202 -> "Accepted"; 204 -> "No Content"; 400 -> "Bad Request"
            401 -> "Unauthorized"; 403 -> "Forbidden"; 404 -> "Not Found"; 405 -> "Method Not Allowed"
            408 -> "Request Timeout"; 410 -> "Gone"; 413 -> "Payload Too Large"; 429 -> "Too Many Requests"
            500 -> "Internal Server Error"; else -> "Status"
        }
        val head = StringBuilder("HTTP/1.1 ${response.status} $reason\r\n")
        response.headers.forEach { (key, value) -> head.append(key).append(": ").append(value).append("\r\n") }
        head.append("Connection: close\r\n\r\n")
        output.write(head.toString().toByteArray(StandardCharsets.ISO_8859_1))
        output.write(response.body)
        output.flush()
    }
}
