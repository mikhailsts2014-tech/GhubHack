package com.ghubhuck.app

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.ConsumerIrManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

private val Ink = Color(0xFF0B1020)
private val Panel = Color(0xFF171F33)
private val Accent = Color(0xFF8B7CFF)
private val Muted = Color(0xFFB7C0D4)

class MainActivity : ComponentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val devices = mutableStateListOf<String>()
    private val tags = mutableStateListOf<String>()
    private var scanning by mutableStateOf(false)
    private var bleStatus by mutableStateOf("Ready")
    private var networkStatus by mutableStateOf("Not checked")
    private var nfcStatus by mutableStateOf("Waiting for a tag")
    private var activeCallback: ScanCallback? = null
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) startBleScan() else bleStatus = "Bluetooth permissions denied"
    }
    private val stopScanTask = Runnable { stopBleScan("Scan finished") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Ink, surface = Panel)) {
                GhubHome(devices.toList(), tags.toList(), scanning, bleStatus, networkStatus, nfcStatus,
                    { requestBlePermissions() }, { stopBleScan("Scan stopped") }, { checkNetwork() },
                    NfcAdapter.getDefaultAdapter(this) != null,
                    (getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager)?.hasIrEmitter() == true)
            }
        }
        checkNetwork()
    }

    override fun onResume() {
        super.onResume()
        NfcAdapter.getDefaultAdapter(this)?.let { adapter ->
            try {
                adapter.enableReaderMode(this, { tag -> readNfcTag(tag) },
                    NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                    NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V, null)
            } catch (_: Exception) { nfcStatus = "NFC reader could not start" }
        }
    }

    override fun onPause() {
        try { NfcAdapter.getDefaultAdapter(this)?.disableReaderMode(this) } catch (_: Exception) { }
        super.onPause()
    }

    override fun onDestroy() {
        stopBleScan("Scan stopped")
        super.onDestroy()
    }

    private fun readNfcTag(tag: Tag) {
        val result = try {
            val ndef = Ndef.get(tag)
            if (ndef == null) "Tag detected • no NDEF data" else {
                ndef.connect()
                val message = ndef.ndefMessage
                ndef.close()
                val text = message?.records?.joinToString(" | ") { String(it.payload, Charsets.UTF_8).trim('\u0000', '\u0002') }
                    ?.takeIf { it.isNotBlank() } ?: "No readable NDEF records"
                "NDEF • " + text
            }
        } catch (_: Exception) { "Tag detected • unable to read NDEF data" }
        runOnUiThread {
            nfcStatus = result
            if (result !in tags) tags.add(0, result)
        }
    }

    private fun requestBlePermissions() {
        val needed = if (Build.VERSION.SDK_INT >= 31)
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        val missing = needed.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray()) else startBleScan()
    }

    @Suppress("MissingPermission")
    private fun startBleScan() {
        val manager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter? = manager.adapter
        if (adapter == null || !adapter.isEnabled) { bleStatus = "Bluetooth unavailable or switched off"; return }
        val scanner = adapter.bluetoothLeScanner ?: run { bleStatus = "BLE scanner unavailable"; return }
        devices.clear()
        scanning = true
        bleStatus = "Scanning nearby BLE advertisements (12 seconds)…"
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = try { result.device.name ?: "Unnamed BLE device" } catch (_: SecurityException) { "BLE device" }
                val address = try { result.device.address } catch (_: SecurityException) { "address hidden" }
                val line = name + " • " + address + " • " + result.rssi + " dBm"
                if (line !in devices) devices.add(line)
            }
            override fun onScanFailed(errorCode: Int) { scanning = false; bleStatus = "Scan failed (code " + errorCode + ")" }
        }
        activeCallback = callback
        try {
            scanner.startScan(callback)
            handler.removeCallbacks(stopScanTask)
            handler.postDelayed(stopScanTask, 12_000)
        } catch (_: SecurityException) { scanning = false; bleStatus = "Bluetooth permission required" }
    }

    @Suppress("MissingPermission")
    private fun stopBleScan(message: String) {
        handler.removeCallbacks(stopScanTask)
        val callback = activeCallback
        if (callback != null) {
            try {
                val manager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
                manager.adapter?.bluetoothLeScanner?.stopScan(callback)
            } catch (_: Exception) { }
        }
        activeCallback = null
        scanning = false
        if (bleStatus.startsWith("Scanning")) bleStatus = message
    }

    private fun checkNetwork() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        networkStatus = when {
            caps == null -> "Offline • no active network"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Connected • Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Connected • mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Connected • Ethernet"
            else -> "Connected • other network"
        } + if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) " • internet verified" else " • internet not verified"
    }
}

@Composable
private fun GhubHome(
    devices: List<String>, tags: List<String>, scanning: Boolean, bleStatus: String,
    networkStatus: String, nfcStatus: String, onScan: () -> Unit, onStopScan: () -> Unit,
    onNetwork: () -> Unit, nfcAvailable: Boolean, irAvailable: Boolean
) {
    Surface(Modifier.fillMaxSize(), color = Ink) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Hub, null, tint = Accent, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("GhubHuck", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                        Text("VERSION 2.0 • HARDWARE TOOLKIT", color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text("DEVICE STATUS", color = Accent, style = MaterialTheme.typography.labelMedium)
            }
            item { StatusCard("Bluetooth LE", bleStatus, Icons.Default.Bluetooth, if (scanning) "Scanning" else "Ready", onScan, if (scanning) onStopScan else null) }
            item { StatusCard("NFC reader", if (nfcAvailable) nfcStatus else "This phone has no NFC hardware", Icons.Default.Nfc, if (nfcAvailable) "Available" else "Unsupported", null) }
            item { StatusCard("Network diagnostics", networkStatus, Icons.Default.Router, "Refresh", onNetwork) }
            item { StatusCard("Infrared remote", if (irAvailable) "IR emitter detected; device-specific codes are required" else "No IR emitter detected on this phone", Icons.Default.Tv, if (irAvailable) "Hardware found" else "Unsupported", null) }
            item {
                Text("SMART DEVICE CONTROL", color = Accent, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
                Text("There is no universal power command. TV/AC control needs compatible IR hardware and verified codes; scooters and classroom boards need the maker's supported API and owner/school authorization.", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            item { StatusCard("TV & air conditioner", "Compatibility status only; no universal command", Icons.Default.AcUnit, "Needs setup", null) }
            item { StatusCard("Electric scooters", "Requires the scooter maker's supported API and authorized pairing", Icons.Default.ElectricScooter, "Needs pairing", null) }
            item { StatusCard("Interactive classroom boards", "Requires supported vendor control on an authorized school network", Icons.Default.Devices, "Needs setup", null) }
            item {
                Text("DISCOVERED BLE DEVICES (" + devices.size + ")", color = Accent, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
                if (devices.isEmpty()) Text("Start a scan to find nearby BLE advertisements.", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            items(devices) { Text(it, color = Color.White, modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(12.dp), style = MaterialTheme.typography.bodySmall) }
            item {
                Text("RECENT NFC TAGS (" + tags.size + ")", color = Accent, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
                Text(if (tags.isEmpty()) "Hold an NFC tag near the phone while this screen is open." else tags.joinToString("\n"), color = Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(20.dp))
                Text("GhubHuck 2.0 • no root • device capabilities vary", color = Muted, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun StatusCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
    state: String, onClick: (() -> Unit)?, secondary: (() -> Unit)? = null) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = Accent, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                Text(state, color = Accent, style = MaterialTheme.typography.labelSmall)
            }
            if (onClick != null || secondary != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                if (onClick != null) TextButton(onClick = onClick) { Text(if (title == "Bluetooth LE") "Scan" else "Refresh") }
                if (secondary != null) TextButton(onClick = secondary) { Text("Stop") }
            }
        }
    }
}
