package com.msfsgnss.virtualgps

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket

/**
 * Foreground service that binds a UDP socket on [port], parses incoming GNSS JSON
 * datagrams, and injects them as mock locations via [MockLocationProvider].
 */
class GpsService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var socket: DatagramSocket? = null
    @Volatile private var running = false
    private var mock: MockLocationProvider? = null
    private var port = 29900

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getIntExtra(EXTRA_PORT, port)?.let { port = it }
        startForeground(NOTIFICATION_ID, buildNotification("监听 UDP :$port"))
        startReceiving()
        return START_STICKY
    }

    private fun startReceiving() {
        if (running) return
        running = true
        mock = MockLocationProvider(applicationContext)
        GpsState.update { it.copy(running = true, port = port, error = null) }

        scope.launch {
            val mockOk = mock?.isMockLocationAllowed() == true
            GpsState.update {
                it.copy(
                    mockLocationOk = mockOk,
                    error = if (!mockOk) "未授予模拟位置权限:请在 设置→开发者选项→选择模拟位置应用 中选本应用" else null
                )
            }
            try {
                val sock = DatagramSocket(port)
                socket = sock
                val buf = ByteArray(4096)
                while (running) {
                    val packet = DatagramPacket(buf, buf.size)
                    sock.receive(packet)
                    val raw = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val data = GnssData.fromJson(raw) ?: continue
                    if (mockOk) mock?.setLocation(data)
                    GpsState.update {
                        it.copy(
                            packetCount = it.packetCount + 1,
                            lastGnss = data,
                            lastUpdateTime = System.currentTimeMillis()
                        )
                    }
                }
            } catch (e: Exception) {
                if (running) {
                    GpsState.update { it.copy(error = "接收错误: ${e.message}") }
                }
            } finally {
                socket?.close()
                socket = null
            }
        }
    }

    override fun onDestroy() {
        running = false
        socket?.close()
        mock?.shutdown()
        mock = null
        scope.cancel()
        GpsState.update { it.copy(running = false, mockLocationOk = false) }
        super.onDestroy()
    }

    private fun buildNotification(text: String): Notification {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            mgr.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "GNSS 服务", NotificationManager.IMPORTANCE_LOW)
            )
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("MSFS 虚拟 GPS")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val EXTRA_PORT = "port"
        private const val NOTIFICATION_ID = 1
        private const val CHANNEL_ID = "gps_service"
    }
}
