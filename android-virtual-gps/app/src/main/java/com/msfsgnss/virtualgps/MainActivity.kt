package com.msfsgnss.virtualgps

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {

    private val notifPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private val locPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermissionIfNeeded()
        requestLocationPermissionIfNeeded()
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Screen()
                }
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun requestLocationPermissionIfNeeded() {
        val needed = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isNotEmpty()) {
            locPermLauncher.launch(needed.toTypedArray())
        }
    }

    @Composable
    private fun Screen() {
        val state by GpsState.state.collectAsState()
        var portText by remember { mutableStateOf(state.port.toString()) }

        Column(
            modifier = Modifier.padding(16.dp).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("MSFS 虚拟 GPS", style = MaterialTheme.typography.headlineSmall)
            Text(
                "接收 Python 端推送的 GNSS JSON 并注入为模拟位置",
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(Modifier.width(1.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("监听端口")
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { c -> c.isDigit() }.take(5) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(120.dp),
                    singleLine = true,
                    enabled = !state.running
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = state.running,
                    onCheckedChange = { on ->
                        val port = portText.toIntOrNull()?.takeIf { it in 1..65535 } ?: 29900
                        if (on) startGpsService(port) else stopGpsService()
                    }
                )
                Spacer(Modifier.width(8.dp))
                Text(if (state.running) "运行中" else "已停止")
            }

            if (!state.mockLocationOk) {
                Text(
                    "⚠ 未授予模拟位置权限。请到 设置 → 开发者选项 → 选择模拟位置应用 中选本应用",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                }) {
                    Text("打开开发者选项")
                }
            }

            Spacer(Modifier.width(1.dp))
            Text("状态", style = MaterialTheme.typography.titleMedium)
            Text("收到包数: ${state.packetCount}")
            Text("模拟位置: ${if (state.mockLocationOk) "已注入" else "未启用"}")
            state.error?.let {
                Text("错误: $it", color = MaterialTheme.colorScheme.error)
            }

            state.lastGnss?.let { g ->
                Text("最近位置", style = MaterialTheme.typography.titleMedium)
                Text("纬度 %.6f  经度 %.6f".format(g.latitude, g.longitude))
                Text("高度 %.1f m".format(g.altitudeM))
                Text("地速 %.1f km/h".format(g.groundSpeedKmph))
                Text("真航向 %.1f°  磁航向 %.1f°".format(g.trueTrackDeg, g.magTrackDeg))
            }

            Spacer(Modifier.width(1.dp))
            Text(
                "提示:在 PC 上运行 python gnss_udp_sender.py --host <本机IP> --port ${portText}",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    private fun startGpsService(port: Int) {
        val intent = Intent(this, GpsService::class.java).apply {
            putExtra(GpsService.EXTRA_PORT, port)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun stopGpsService() {
        stopService(Intent(this, GpsService::class.java))
    }
}
