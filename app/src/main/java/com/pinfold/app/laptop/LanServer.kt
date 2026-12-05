package com.pinfold.app.laptop

import android.content.Context
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket

internal fun isPrivateIPv4(host: String): Boolean {
    val parts = host.split('.')
    if (parts.size != 4) return false
    val a = parts[0].toIntOrNull() ?: return false
    val b = parts[1].toIntOrNull() ?: return false
    if (a !in 10..223 || b !in 0..255) return false
    return when { a == 10 -> true; a == 172 && b in 16..31 -> true; a == 192 && b == 168 -> true; a == 169 && b == 254 -> true; else -> false }
}

fun interface ApiHandler { fun handle(request: HttpRequest, clientIp: String): HttpResponse? }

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
    @Volatile var boundPort: Int = 0
        private set
    val isRunning: Boolean get() = running.get()

    fun start(port: Int = 8443): Int {
        if (!running.compareAndSet(false, true)) return boundPort
        try {
            val socket = sslContext.serverSocketFactory.createServerSocket(port, 16, InetAddress.getByName("0.0.0.0")) as SSLServerSocket
            socket.enabledProtocols = arrayOf("TLSv1.3", "TLSv1.2").filter { it in socket.supportedProtocols }.toTypedArray()
            serverSocket = socket
            boundPort = socket.localPort
            onStatus("running")
            acceptThread = Thread {
                try {
                    while (running.get()) {
                        val client = try { socket.accept() } catch (_: Exception) { if (running.get()) onStatus("accept_failed"); break }
                        dispatch(client)
                    }
                } finally { onStatus("stopped") }
            }.apply { isDaemon = true; name = "sonil-lan-accept"; start() }
            return socket.localPort
        } catch (error: Exception) {
            running.set(false)
            try { serverSocket?.close() } catch (_: Exception) {}
            serverSocket = null
            throw error
        }
    }

    private fun dispatch(client: Socket) {
        val local = client.localAddress.hostAddress.orEmpty()
        val remote = client.inetAddress.hostAddress.orEmpty()
        if (!isPrivateIPv4(local) || !isPrivateIPv4(remote)) { client.close(); return }
        requestPool.execute {
            try {
                client.soTimeout = 15_000
                val request = LanHttp.parse(client.getInputStream()) ?: run {
                    LanHttp.write(client.getOutputStream(), LanHttp.json(400, "{\"error\":\"bad_request\"}")); return@execute
                }
                val result = api.handle(request, remote) ?: staticResponse(request)
                val response = secure(result)
                LanHttp.write(client.getOutputStream(), if (request.method == "HEAD") response.copy(body = ByteArray(0)) else response)
            } catch (_: Exception) {
                try { LanHttp.write(client.getOutputStream(), LanHttp.json(500, "{\"error\":\"internal\"}")) } catch (_: Exception) {}
            } finally { try { client.close() } catch (_: Exception) {} }
        }
    }

    private fun secure(response: HttpResponse) = response.copy(headers = response.headers + mapOf(
        "Content-Security-Policy" to "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'",
        "Referrer-Policy" to "no-referrer", "X-Content-Type-Options" to "nosniff", "X-Frame-Options" to "DENY",
        "Cache-Control" to "no-store",
    ))

    private fun staticResponse(request: HttpRequest): HttpResponse {
        if (request.method != "GET" && request.method != "HEAD") return LanHttp.json(405, "{\"error\":\"method_not_allowed\"}", mapOf("Allow" to "GET, HEAD"))
        val path = LanHttp.assetPath(request.target) ?: return LanHttp.json(403, "{\"error\":\"forbidden\"}")
        val data = try { context.assets.open("web/$path").use { it.readBytes() } }
        catch (_: Exception) { return LanHttp.json(404, "{\"error\":\"not_found\"}") }
        val cache = if (path == "index.html") "no-store" else "public, max-age=86400"
        return LanHttp.bytes(200, LanHttp.mime(path), if (request.method == "HEAD") ByteArray(0) else data, mapOf("Cache-Control" to cache))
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
