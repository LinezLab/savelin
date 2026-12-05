package com.pinfold.app.laptop

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.pinfold.app.MainActivity
import com.pinfold.app.R
import com.pinfold.app.PinfoldApplication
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
import java.net.Inet4Address
import java.net.NetworkInterface

class LaptopAccessService : Service() {
    private val job = SupervisorJob()
    private val scope = CoroutineScope(Dispatchers.IO + job)
    private var server: LanServer? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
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
        try {
            val repo = SettingsRepository(applicationContext)
            val settings = runBlocking { repo.settings.first() }
            if (settings.biometricLock && !LaptopAccessState.running.value) {
                // Unlock is enforced by the entry UI before this service is started.
            }
            val db = PinfoldDatabase.get(applicationContext)
            val bookmarks = BookmarkRepository(db.bookmarkDao(), db.tagDao())
            val imageStore = ImageStore(applicationContext, okhttp3.OkHttpClient())
            LaptopAccessState.newPin()
            val addresses = localAddresses()
            LaptopAccessState.setAddresses(addresses)
            val cert = LaptopCert.material(this, listOf("savelin.local", *addresses.map { it.removePrefix("https://").substringBefore(':') }.toTypedArray()), addresses.map { it.removePrefix("https://").substringBefore(':') })
            LaptopAccessState.setFingerprint(cert.fingerprint)
            LaptopAccessState.setRunning(true)
            val api = LaptopApi(
                context = applicationContext,
                repository = bookmarks,
                settingsProvider = { runBlocking { repo.settings.first() } },
                imageStore = imageStore,
                store = SessionStore(settings.maxSessions.coerceIn(1, 3)),
                pinProvider = { LaptopAccessState.currentPin },
                approval = { ip, ua, _ ->
                    val deferred = LaptopAccessState.requestApproval(ip, ua) ?: return@LaptopApi false
                    runBlocking { deferred.await() }
                },
                fingerprintProvider = { LaptopAccessState.fingerprint.value },
                portProvider = { server?.boundPort ?: settings.laptopPort },
                onAction = { action, ip -> LaptopAccessState.log(action, ip) },
            )
            server = LanServer(this, cert.sslContext, api) { status ->
                scope.launch { updateNotification(status) }
            }
            val port = server!!.start(settings.laptopPort)
            LaptopAccessState.setAddresses(localAddresses().map { "$it:$port" })
            updateNotification("Running")
            monitorNetwork()
        } catch (e: Exception) {
            LaptopAccessState.log("start_failed", e.javaClass.simpleName)
            stopSelf()
        }
    }

    private fun monitorNetwork() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch {
                    val port = server?.boundPort ?: 8443
                    LaptopAccessState.setAddresses(localAddresses().map { "$it:$port" })
                }
            }
            override fun onLost(network: Network) { stopSelf() }
        })
        val wm = applicationContext.getSystemService(WIFI_SERVICE) as? WifiManager
        wifiLock = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            wm?.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "sonil-lan")
        } else {
            @Suppress("DEPRECATION")
            wm?.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "sonil-lan")
        }
    }

    private fun localAddresses(): List<String> = NetworkInterface.getNetworkInterfaces().asSequence()
        .flatMap { it.inetAddresses.asSequence() }
        .filterIsInstance<Inet4Address>()
        .filter { !it.isLoopbackAddress && (it.isSiteLocalAddress || it.isLinkLocalAddress) }
        .map { "https://${it.hostAddress}" }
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

    override fun onDestroy() {
        server?.stop()
        wifiLock?.release()
        LaptopAccessState.clear()
        job.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.pinfold.app.laptop.STOP"
        private const val CHANNEL = "laptop_access"
        private const val NOTIFICATION_ID = 4101
    }
}
