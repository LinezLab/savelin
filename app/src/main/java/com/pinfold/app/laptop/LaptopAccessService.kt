package com.pinfold.app.laptop

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.pinfold.app.MainActivity
import com.pinfold.app.R
import com.pinfold.app.data.BookmarkRepository
import com.pinfold.app.data.db.PinfoldDatabase
import com.pinfold.app.data.settings.SettingsRepository
import com.pinfold.app.network.image.ImageStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.NetworkInterface

class LaptopAccessService : Service() {
    private val job = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.IO + job)
    private var server: LanServer? = null
    private var sessions: SessionStore? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        // Foreground must be entered before any slow work: the system kills a
        // startForegroundService() caller that has not called startForeground() in time.
        startForeground(NOTIFICATION_ID, buildNotification("Starting…"))
        scope.launch { startServer() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification("Starting…"))
        return START_STICKY
    }

    private fun startServer() {
        LaptopAccessState.setError("")
        try {
            val repo = SettingsRepository(applicationContext)
            val settings = runBlocking { repo.settings.first() }
            val db = PinfoldDatabase.get(applicationContext)
            val bookmarks = BookmarkRepository(db.bookmarkDao(), db.tagDao())
            val imageStore = ImageStore(applicationContext, okhttp3.OkHttpClient())
            LaptopAccessState.newPin()
            val ips = localIps()
            LaptopAccessState.setAddresses(ips.map { "https://$it" })
            val cert = LaptopCert.material(this, listOf("savelin.local") + ips, ips)
            LaptopAccessState.setFingerprint(cert.fingerprint)
            val store = SessionStore(settings.maxSessions.coerceIn(1, 3))
            sessions = store
            val library = object : LaptopLibrary {
                override fun active() = bookmarks.observeAll()
                override fun archived() = bookmarks.observeArchived()
                override fun privateItems() = bookmarks.observePrivate()
                override suspend fun findById(id: Long) = bookmarks.findById(id)
                override suspend fun save(bookmark: com.pinfold.app.data.model.Bookmark, tagNames: List<String>) =
                    bookmarks.save(bookmark, tagNames)
                override suspend fun setArchived(id: Long, value: Boolean) = bookmarks.setArchived(id, value)
            }
            val api = LaptopApi(
                library = library,
                settingsProvider = { runBlocking { repo.settings.first() } },
                store = store,
                pinProvider = { LaptopAccessState.currentPin },
                approval = approval@ { ip, ua ->
                    val deferred = LaptopAccessState.requestApproval(ip, ua) ?: return@approval false
                    runBlocking {
                        val allowed = withTimeoutOrNull(60_000L) { deferred.await() } ?: false
                        if (!allowed) LaptopAccessState.timeoutApproval()
                        allowed
                    }
                },
                fingerprintProvider = { LaptopAccessState.fingerprint.value },
                portProvider = { server?.boundPort ?: settings.laptopPort },
                imagePath = { id -> java.io.File(imageStore.pathFor(id)) },
                faviconPath = { host -> java.io.File(com.pinfold.app.network.image.FaviconPaths.pathFor(applicationContext, host)) },
                enqueueAdd = { url, isPrivate ->
                    val work = androidx.work.OneTimeWorkRequestBuilder<com.pinfold.app.work.LinkFetchWorker>()
                        .setConstraints(
                            androidx.work.Constraints.Builder()
                                .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                                .build(),
                        )
                        .setInputData(androidx.work.workDataOf(
                            com.pinfold.app.work.LinkFetchWorker.KEY_URL to url,
                            com.pinfold.app.work.LinkFetchWorker.KEY_IS_PRIVATE to isPrivate,
                        ))
                        .build()
                    androidx.work.WorkManager.getInstance(applicationContext).enqueue(work)
                },
                onAction = { action, ip -> LaptopAccessState.log(action, ip) },
            )
            server = LanServer(this, cert.sslContext, api, onStatus = { status ->
                scope.launch { updateNotification(status) }
            }, onLog = { line -> LaptopAccessState.log(line, "") })
            // Keep the configured port stable; only a transient TIME_WAIT gets one retry.
            val port = runCatching { server!!.start(settings.laptopPort) }.getOrElse {
                Thread.sleep(500)
                server!!.start(settings.laptopPort)
            }
            LaptopAccessState.setRunning(true)
            LaptopAccessState.setAddresses(localIps().map { "https://$it:$port" })
            updateNotification("Running")
            LaptopAccessTile.requestUpdate(this)
            monitorNetwork()
        } catch (e: Exception) {
            val message = "${e.javaClass.simpleName}: ${e.message.orEmpty().take(180)}"
            LaptopAccessState.log("start_failed", "")
            cleanup()
            LaptopAccessState.setError(message)
            updateNotification("Failed to start")
            stopSelf()
        }
    }

    private fun monitorNetwork() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch { refreshAddresses() }
            }
            override fun onLost(network: Network) {
                scope.launch {
                    if (localIps().isEmpty()) stopSelf() else refreshAddresses()
                }
            }
        }
        networkCallback = callback
        runCatching { cm.registerNetworkCallback(request, callback) }
        val wm = applicationContext.getSystemService(WIFI_SERVICE) as? WifiManager
        wifiLock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            wm?.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "sonil-lan")
        } else {
            @Suppress("DEPRECATION")
            wm?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "sonil-lan")
        }
        runCatching { wifiLock?.acquire() }
    }

    private fun refreshAddresses() {
        val port = server?.boundPort ?: return
        LaptopAccessState.setAddresses(localIps().map { "https://$it:$port" })
        updateNotification("Running")
    }

    private fun localIps(): List<String> = NetworkInterface.getNetworkInterfaces().asSequence()
        .flatMap { it.inetAddresses.asSequence() }
        .filterIsInstance<Inet4Address>()
        .filter { !it.isLoopbackAddress && (it.isSiteLocalAddress || it.isLinkLocalAddress) }
        .mapNotNull { it.hostAddress }
        .distinct()
        .toList()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Laptop access", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun buildNotification(status: String): Notification {
        val stop = PendingIntent.getService(
            this, 1, Intent(this, LaptopAccessService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(
            this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_savelin)
            .setContentTitle("Laptop access is on")
            .setContentText("$status · ${LaptopAccessState.addresses.value.firstOrNull().orEmpty()}")
            .setContentIntent(open)
            .addAction(android.R.drawable.ic_delete, "Stop", stop)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(status: String) {
        try {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(status))
        } catch (_: Exception) {}
    }

    private fun cleanup() {
        server?.stop()
        server = null
        sessions?.clear()
        sessions = null
        wifiLock?.release()
        wifiLock = null
        networkCallback?.let { cb ->
            runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) }
        }
        networkCallback = null
        LaptopAccessState.clear()
    }

    override fun onDestroy() {
        cleanup()
        LaptopAccessTile.requestUpdate(this)
        job.cancel()
        try { getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID) } catch (_: Exception) {}
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.pinfold.app.laptop.STOP"
        private const val CHANNEL = "laptop_access"
        private const val NOTIFICATION_ID = 4101
    }
}
