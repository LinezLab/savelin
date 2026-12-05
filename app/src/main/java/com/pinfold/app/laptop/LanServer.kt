package com.pinfold.app.laptop

import android.content.Context
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket

/** Returns true for RFC1918 / link-local IPv4 addresses. */
internal fun isPrivateIPv4(host: String): Boolean {
    val parts = host.split('.')
    if (parts.size != 4) return false
    val a = parts[0].toIntOrNull() ?: return false
    val b = parts[1].toIntOrNull() ?: return false
    if (a !in 10..223 || b !in 0..255) return false
    return when {
        a == 10 -> true
        a == 172 && b in 16..31 -> true
        a == 192 && b == 168 -> true
        a == 169 && b == 254 -> true
        else -> false
    }
}

fun interface ApiHandler {
    /** Return null to let the server handle the request (static files / 404). */
    fun handle(request: HttpRequest, clientIp: String): HttpResponse?
}

class LanServer(
    private val context: Context,
    private val sslContext: SSLContext,
    private val api: ApiHandler,
    private val onStatus: (String) -> Unit = {},
) {
    private val running = AtomicBoolean(false)
    private val requestPool = Executors.newFixedThreadPool(8)
    private val ssePool = Executors.newFixedThreadPool(2)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null

    val isRunning: Boolean get() = running.get()

    fun start(port: Int = 8443): Int {
        if (!running.compareAndSet(false, true)) return boundPort
        val factory = sslContext.serverSocketFactory
        val socket = factory.createServerSocket(port, 16, InetAddress.getByName("0.0.0.0")) as SSLServerSocket
        socket.enabledProtocols = arrayOf("TLSv1.3", "TLSv1.2").filter { it in socket.supportedProtocols }.toTypedArray()
        socket.soTimeout = 0
        serverSocket = socket
        boundPort = socket.localPort
        onStatus("running")
        acceptThread = Thread {
            try {
                while (running.get()) {
                    val client = try { socket.accept() } catch (e: Exception) {
                        if (running.get()) onStatus("accept failed: ${e.javaClass.simpleName}")
                        break
                    }
                    dispatch(client)
                }
            } finally {
                onStatus("stopped")
            }
        }.apply { isDaemon = true; name = "sonil-lan-accept"; start() }
        return socket.localPort
    }

    @Volatile
    var boundPort: Int = 0
        private set

    private fun dispatch(client: Socket) {
        val local = client.localAddress.hostAddress.orEmpty()
        val remote = client.inetAddress.hostAddress.orEmpty()
        if (!isPrivateIPv4(local) || !isPrivateIPv4(remote)) {
            client.close()
            return
        }
        val pool = if (client is javax.net.ssl.SSLSocket && false) ssePool else requestPool
        pool.execute {
            try {
                client.soTimeout = 15_000
                val request = LanHttp.parse(client.getInputStream()) ?: run {
                    LanHttp.write(client.getOutputStream(), LanHttp.json(400, "{\"error\":\"bad_request\"}"))
                    return@execute
                }
                if (request.target.startsWith("/api/v1/events")) {
                    // SSE is handled by a dedicated long-lived connection; use the SSE pool.
                    ssePool.execute { handleSse(client, request, remote) }
                    return@execute
                }
                val response = api.handle(request, remote)?.let { secure(it) } ?: staticResponse(request)
                LanHttp.write(client.getOutputStream(), response)
            } catch (e: Exception) {
                try { LanHttp.write(client.getOutputStream(), LanHttp.json(500, "{\"error\":\"internal\"}")) } catch (_: Exception) {}
            } finally {
                try { client.close() } catch (_: Exception) {}
            }
        }
    }

    private fun handleSse(client: Socket, request: HttpRequest, remote: String) {
        try {
            val response = api.handle(request, remote) ?: LanHttp.json(404, "{\"error\":\"not_found\"}")
            LanHttp.write(client.getOutputStream(), response)
        } catch (_: Exception) {
        } finally {
            try { client.close() } catch (_: Exception) {}
        }
    }

    private fun secure(response: HttpResponse): HttpResponse {
        val csp = "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'"
        return response.copy(headers = response.headers + mapOf(
            "Content-Security-Policy" to csp,
            "Referrer-Policy" to "no-referrer",
            "X-Content-Type-Options" to "nosniff",
            "X-Frame-Options" to "DENY",
            "Cache-Control" to "no-store",
        ))
    }

    private fun staticResponse(request: HttpRequest): HttpResponse {
        if (request.method != "GET" && request.method != "HEAD") {
            return LanHttp.json(405, "{\"error\":\"method_not_allowed\"}")
        }
        val path = LanHttp.assetPath(request.target) ?: return LanHttp.json(403, "{\"error\":\"forbidden\"}")
        val assetName = "web/$path"
        val data = try {
            context.assets.open(assetName).use { it.readBytes() }
        } catch (_: Exception) {
            return LanHttp.json(404, "{\"error\":\"not_found\"}")
        }
        val cache = if (path == "index.html") "no-store" else "public, max-age=86400"
        val csp = "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'"
        return LanHttp.bytes(
            200,
            LanHttp.mime(path),
            if (request.method == "HEAD") ByteArray(0) else data,
            mapOf(
                "Cache-Control" to cache,
                "Content-Security-Policy" to csp,
                "Referrer-Policy" to "no-referrer",
                "X-Content-Type-Options" to "nosniff",
                "X-Frame-Options" to "DENY",
            ),
        )
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        try { serverSocket?.close() } catch (_: Exception) {}
        try { acceptThread?.join(2_000) } catch (_: Exception) {}
        requestPool.shutdownNow()
        ssePool.shutdownNow()
        onStatus("stopped")
    }
}
