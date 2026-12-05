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
    private var sessionStore: SessionStore? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onCreate() { super.onCreate(); createChannel(); scope.launch { startServer() } }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        startForeground(NOTIFICATION_ID, buildNotification("Starting…"))
        return START_STICKY
    }

    private fun startServer() {
        try {
            val repo = SettingsRepository(applicationContext)
            val settings = runBlocking { repo.settings.first() }
            val db = PinfoldDatabase.get(applicationContext)
            val bookmarks = BookmarkRepository(db.bookmarkDao(), db.tagDao())
            val imageStore = ImageStore(applicationContext, okhttp3.OkHttpClient())
            LaptopAccessState.newPin()
            val addresses = localAddresses()
            LaptopAccessState.setAddresses(addresses)
            val cert = LaptopCert.material(this, listOf("savelin.local", *addresses.map { it.removePrefix("https://").substringBefore(':') }.toTypedArray()), addresses.map { it.removePrefix("https://").substringBefore(':') })
            LaptopAccessState.setFingerprint(cert.fingerprint)
            LaptopAccessState.setRunning(true)
            LaptopAccessTile.requestRefresh(this)
            val sessions = SessionStore(settings.maxSessions.coerceIn(1, 3))
            sessionStore = sessions
            val api = LaptopApi(
                context = applicationContext,
                repository = bookmarks,
                settingsProvider = { runBlocking { repo.settings.first() } },
                imageStore = imageStore,
                store = sessions,
                pinProvider = { LaptopAccessState.currentPin },
                approval = { ip, ua, _ ->
                    val deferred = LaptopAccessState.requestApproval(ip, ua) ?: return@LaptopApi ApprovalResult.DENIED
                    val allowed = try {
                        runBlocking { withTimeoutOrNull(APPROVAL_TIMEOUT_MS) { deferred.await() } }
                    } catch (_: kotlinx.coroutines.CancellationException) { false }
                    when (allowed) {
                        true -> ApprovalResult.APPROVED
                        false -> ApprovalResult.DENIED
                        null -> { LaptopAccessState.cancelApproval(deferred); ApprovalResult.TIMED_OUT }
                    }
                },
                fingerprintProvider = { LaptopAccessState.fingerprint.value },
                portProvider = { server?.boundPort ?: settings.laptopPort },
                onAction = { action, ip -> LaptopAccessState.log(action, ip) },
            )
            server = LanServer(this, cert.sslContext, api) { status -> scope.launch { updateNotification(status) } }
            val port = server!!.start(settings.laptopPort)
            LaptopAccessState.setAddresses(localAddresses().map { "$it:$port" })
            updateNotification("Running")
            monitorNetwork()
        } catch (error: Exception) {
            LaptopAccessState.log("start_failed", error.javaClass.simpleName)
            server?.stop()
            server = null
            sessionStore?.clear()
            sessionStore = null
            LaptopAccessState.clear()
            LaptopAccessTile.requestRefresh(this)
            updateNotification("Stopped")
            stopSelf()
        }
    }

    private fun monitorNetwork() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch { val port = server?.boundPort ?: 8443; LaptopAccessState.setAddresses(localAddresses().map { "$it:$port" }) }
            }
            override fun onLost(network: Network) { stopSelf() }
        }
        networkCallback = callback
        runCatching { cm.registerNetworkCallback(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), callback) }
        val wm = applicationContext.getSystemService(WIFI_SERVICE) as? WifiManager
        wifiLock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) wm?.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "sonil-lan") else {
            @Suppress("DEPRECATION")
            wm?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "sonil-lan")
        }
        runCatching { wifiLock?.acquire() }
    }

    private fun localAddresses(): List<String> = NetworkInterface.getNetworkInterfaces().asSequence()
        .flatMap { it.inetAddresses.asSequence() }.filterIsInstance<Inet4Address>()
        .filter { !it.isLoopbackAddress && (it.isSiteLocalAddress || it.isLinkLocalAddress) }
        .map { "https://${it.hostAddress}" }.toList()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL) == null) manager.createNotificationChannel(NotificationChannel(CHANNEL, "Laptop access", NotificationManager.IMPORTANCE_LOW))
    }

    private fun buildNotification(status: String): Notification {
        val stop = PendingIntent.getService(this, 1, Intent(this, LaptopAccessService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat_savelin).setContentTitle("Laptop access is on")
            .setContentText("$status · ${LaptopAccessState.addresses.value.firstOrNull().orEmpty()}").setContentIntent(open)
            .addAction(android.R.drawable.ic_delete, "Stop", stop).setOngoing(true).build()
    }

    private fun updateNotification(status: String) { runCatching { getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(status)) } }

    override fun onDestroy() {
        server?.stop()
        sessionStore?.clear()
        sessionStore = null
        getSystemService(ConnectivityManager::class.java)?.let { cm -> networkCallback?.let { runCatching { cm.unregisterNetworkCallback(it) } } }
        networkCallback = null
        runCatching { wifiLock?.takeIf { it.isHeld }?.release() }
        wifiLock = null
        LaptopAccessState.clear()
        LaptopAccessTile.requestRefresh(this)
        job.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.pinfold.app.laptop.STOP"
        private const val CHANNEL = "laptop_access"
        private const val NOTIFICATION_ID = 4101
        private const val APPROVAL_TIMEOUT_MS = 60_000L
    }
}
