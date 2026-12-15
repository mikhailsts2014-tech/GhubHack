package com.ghubhuck.app

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Router
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

private val Ink = Color(0xFF10131B)
private val Panel = Color(0xFF1B2130)
private val Accent = Color(0xFF8B7CFF)

class MainActivity : ComponentActivity() {
    private val devices = mutableStateListOf<String>()
    private var scanning by mutableStateOf(false)
    private var status by mutableStateOf("Ready")
    private var activeCallback: ScanCallback? = null
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) startBleScan() else status = "Bluetooth permissions denied"
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Ink, surface = Panel)) {
                GhubHome(devices.toList(), scanning, status, { requestBlePermissions() }, NfcAdapter.getDefaultAdapter(this) != null, { status = "Open Android Settings for detailed network diagnostics." })
            }
        }
    }
    private fun requestBlePermissions() {
        val needed = if (Build.VERSION.SDK_INT >= 31) arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT) else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        val missing = needed.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray()) else startBleScan()
    }
    @Suppress("MissingPermission")
    private fun startBleScan() {
        val manager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter? = manager.adapter
        if (adapter == null || !adapter.isEnabled) { status = "Bluetooth is unavailable or turned off"; return }
        devices.clear()
        val scanner = adapter.bluetoothLeScanner ?: run { status = "BLE scanner unavailable"; return }
        scanning = true
        status = "Scanning nearby BLE advertisements…"
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = try { result.device.name ?: "Unknown device" } catch (_: SecurityException) { "BLE device" }
                val address = try { result.device.address } catch (_: SecurityException) { "address hidden" }
                val line = "$name • $address • RSSI ${result.rssi} dBm"
                if (line !in devices) devices.add(line)
            }
            override fun onScanFailed(errorCode: Int) { scanning = false; status = "Scan failed: $errorCode" }
        }
        activeCallback = callback
        try { scanner.startScan(callback) } catch (_: SecurityException) { scanning = false; status = "Bluetooth permission required"; return }
        window.decorView.postDelayed({
            try { scanner.stopScan(callback) } catch (_: Exception) { }
            scanning = false
            if (status.startsWith("Scanning")) status = "Scan finished"
        }, 12_000)
    }
}

@Composable
private fun GhubHome(devices: List<String>, scanning: Boolean, status: String, onScan: () -> Unit, nfcAvailable: Boolean, onNetwork: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = Ink) {
        Column(Modifier.fillMaxSize().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Hub, null, tint = Accent, modifier = Modifier.size(32.dp)); Spacer(Modifier.width(10.dp))
                Column { Text("GhubHuck", style = MaterialTheme.typography.headlineSmall, color = Color.White); Text("Pocket hardware toolkit", color = Color.LightGray, style = MaterialTheme.typography.labelMedium) }
            }
            Spacer(Modifier.height(24.dp)); Text("CONTROL CENTER", color = Accent, style = MaterialTheme.typography.labelMedium); Spacer(Modifier.height(10.dp))
            ToolCard("Bluetooth LE", "Discover nearby BLE advertisements", Icons.Default.Bluetooth, onScan)
            ToolCard("NFC reader", if (nfcAvailable) "NFC hardware detected • tap a tag" else "NFC hardware not detected", Icons.Default.Nfc) { }
            ToolCard("Network", "Basic connectivity diagnostics", Icons.Default.Router, onNetwork)
            Spacer(Modifier.height(18.dp)); Text(status, color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
            if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            Spacer(Modifier.height(12.dp)); Text("DISCOVERED DEVICES", color = Accent, style = MaterialTheme.typography.labelMedium)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                if (devices.isEmpty()) item { Text("No devices yet. Start a BLE scan.", color = Color.Gray, modifier = Modifier.padding(vertical = 16.dp)) }
                items(devices) { Text(it, color = Color.White, modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(12.dp), style = MaterialTheme.typography.bodySmall) }
            }
            Text("GhubHuck • local tools • no root required", color = Color.Gray, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun ToolCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = Accent, modifier = Modifier.size(28.dp)); Spacer(Modifier.width(14.dp))
            Column { Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium); Text(subtitle, color = Color.LightGray, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
