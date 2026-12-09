package com.pinfold.app.laptop

import android.content.Context
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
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
    private val onLog: (String) -> Unit = {},
) {
    private val running = AtomicBoolean(false)
    private val requestPool = Executors.newFixedThreadPool(8)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null

    @Volatile
    var boundPort: Int = 0
        private set

    val isRunning: Boolean get() = running.get()

    fun start(port: Int = 8443): Int {
        if (running.get()) return boundPort
        val factory = sslContext.serverSocketFactory
        // Bind manually so SO_REUSEADDR is set first: this keeps the same port across
        // restarts (TIME_WAIT would otherwise force a new port) without weakening TLS.
        val socket = factory.createServerSocket() as SSLServerSocket
        socket.reuseAddress = true
        socket.bind(java.net.InetSocketAddress(InetAddress.getByName("0.0.0.0"), port), 16)
        socket.enabledProtocols = arrayOf("TLSv1.3", "TLSv1.2").filter { it in socket.supportedProtocols }.toTypedArray()
        socket.soTimeout = 0
        serverSocket = socket
        boundPort = socket.localPort
        if (!running.compareAndSet(false, true)) {
            try { socket.close() } catch (_: Exception) {}
            return boundPort
        }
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

    private fun dispatch(client: Socket) {
        val local = client.localAddress.hostAddress.orEmpty()
        val remote = client.inetAddress.hostAddress.orEmpty()
        if (!isPrivateIPv4(local) || !isPrivateIPv4(remote)) {
            client.close()
            return
        }
        requestPool.execute {
            var headOnly = false
            try {
                client.soTimeout = 15_000
                val request = LanHttp.parse(client.getInputStream())
                if (request == null) {
                    LanHttp.write(client.getOutputStream(), LanHttp.json(400, "{\"error\":\"bad_request\"}"))
                    return@execute
                }
                headOnly = request.method == "HEAD"
                val response = api.handle(request, remote)?.let { secure(it) } ?: staticResponse(request)
                // Log page requests (not every static asset) so the phone shows what the browser asked for.
                if (!request.target.startsWith("/assets/")) {
                    onLog("${request.method} ${request.target} -> ${response.status}")
                }
                LanHttp.write(client.getOutputStream(), response, headOnly)
            } catch (e: Exception) {
                try {
                    LanHttp.write(client.getOutputStream(), LanHttp.json(500, "{\"error\":\"internal\"}"), headOnly)
                } catch (_: Exception) {}
            } finally {
                try { client.close() } catch (_: Exception) {}
            }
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
            return LanHttp.json(405, "{\"error\":\"method_not_allowed\"}", mapOf("Allow" to "GET, HEAD"))
        }
        val path = LanHttp.assetPath(request.target) ?: return LanHttp.json(403, "{\"error\":\"forbidden\"}")
        if (path == "pair") return pairPage(request)
        // The bundle may be packaged either directly in assets/web or one level deeper;
        // try both before giving up.
        val data = readAsset(path) ?: readAsset("dist/$path")
        if (data == null) {
            // Unknown page paths still belong to the single-page app.
            val shell = readAsset("index.html")
            if (shell != null && request.headers["accept"]?.contains("text/html", true) == true) {
                return shellResponse(shell, request)
            }
            return LanHttp.json(404, "{\"error\":\"not_found\"}")
        }
        val cache = if (path == "index.html") "no-store" else "public, max-age=86400"
        val csp = "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'"
        return LanHttp.bytes(
            200,
            LanHttp.mime(path),
            data,
            mapOf(
                "Cache-Control" to cache,
                "Content-Security-Policy" to csp,
                "Referrer-Policy" to "no-referrer",
                "X-Content-Type-Options" to "nosniff",
                "X-Frame-Options" to "DENY",
            ),
        )
    }

    /** Script-free pairing page: a plain form that posts the PIN, for when the bundle cannot boot. */
    private fun pairPage(request: HttpRequest): HttpResponse {
        val html = """
            <!DOCTYPE html><html lang="en"><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>Sonil — pair</title></head><body>
            <h1>Sonil</h1>
            <p>Approve this browser on your phone to continue.</p>
            <form method="post" action="/auth/pair">
            <button type="submit">Request access</button>
            </form>
            <p><a href="/">Open the library</a></p>
            </body></html>
        """.trimIndent().toByteArray()
        return LanHttp.bytes(
            200,
            "text/html; charset=utf-8",
            if (request.method == "HEAD") ByteArray(0) else html,
            mapOf(
                "Cache-Control" to "no-store",
                "Content-Security-Policy" to "default-src 'self'; form-action 'self'; frame-ancestors 'none'; base-uri 'none'",
                "Referrer-Policy" to "no-referrer",
                "X-Content-Type-Options" to "nosniff",
                "X-Frame-Options" to "DENY",
            ),
        )
    }

    private fun readAsset(path: String): ByteArray? = try {
        context.assets.open("web/$path").use { it.readBytes() }
    } catch (_: Exception) {
        null
    }

    /** The shell is always served with a permissive script policy so the app bundle can boot. */
    private fun shellResponse(data: ByteArray, request: HttpRequest): HttpResponse {
        val csp = "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'"
        return LanHttp.bytes(
            200,
            "text/html; charset=utf-8",
            if (request.method == "HEAD") ByteArray(0) else data,
            mapOf(
                "Cache-Control" to "no-store",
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
        try { requestPool.awaitTermination(1, TimeUnit.SECONDS) } catch (_: Exception) {}
        serverSocket = null
        acceptThread = null
        boundPort = 0
        onStatus("stopped")
    }
}
