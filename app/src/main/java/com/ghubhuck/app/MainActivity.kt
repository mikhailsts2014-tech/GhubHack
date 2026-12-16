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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

private val Ink = Color(0xFF080D19)
private val Panel = Color(0xFF111A2B)
private val PanelRaised = Color(0xFF18243A)
private val Accent = Color(0xFF8B7CFF)
private val AccentSoft = Color(0xFFB7ADFF)
private val Muted = Color(0xFF9BA9C2)
private val Good = Color(0xFF54D6A0)
private val Border = Color(0xFF26334B)

class MainActivity : ComponentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val devices = mutableStateListOf<String>()
    private val tags = mutableStateListOf<String>()
    private var scanning by mutableStateOf(false)
    private var bleStatus by mutableStateOf("Готов к сканированию")
    private var networkStatus by mutableStateOf("Проверка не выполнялась")
    private var nfcStatus by mutableStateOf("Ожидание метки")
    private var activeCallback: ScanCallback? = null

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (result.values.all { it }) startBleScan()
            else bleStatus = "Не выданы разрешения Bluetooth"
        }
    private val stopScanTask = Runnable { stopBleScan("Сканирование завершено") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Accent,
                secondary = AccentSoft,
                background = Ink,
                surface = Panel,
                onBackground = Color.White,
                onSurface = Color.White
            )) {
                GhubHome(
                    devices = devices.toList(),
                    tags = tags.toList(),
                    scanning = scanning,
                    bleStatus = bleStatus,
                    networkStatus = networkStatus,
                    nfcStatus = nfcStatus,
                    onScan = { requestBlePermissions() },
                    onStopScan = { stopBleScan("Сканирование остановлено") },
                    onNetwork = { checkNetwork() },
                    nfcAvailable = NfcAdapter.getDefaultAdapter(this) != null,
                    irAvailable = (getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager)
                        ?.hasIrEmitter() == true
                )
            }
        }
        checkNetwork()
    }

    override fun onResume() {
        super.onResume()
        NfcAdapter.getDefaultAdapter(this)?.let { adapter ->
            try {
                adapter.enableReaderMode(
                    this,
                    { tag -> readNfcTag(tag) },
                    NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or
                        NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V,
                    null
                )
            } catch (_: Exception) {
                nfcStatus = "Не удалось запустить NFC"
            }
        }
    }

    override fun onPause() {
        try { NfcAdapter.getDefaultAdapter(this)?.disableReaderMode(this) } catch (_: Exception) { }
        super.onPause()
    }

    override fun onDestroy() {
        stopBleScan("Сканирование остановлено")
        super.onDestroy()
    }

    private fun readNfcTag(tag: Tag) {
        val result = try {
            val ndef = Ndef.get(tag)
            if (ndef == null) "Метка обнаружена • нет NDEF-данных" else {
                ndef.connect()
                val message = ndef.ndefMessage
                ndef.close()
                val text = message?.records?.joinToString(" | ") {
                    String(it.payload, Charsets.UTF_8).trim('\u0000', '\u0002')
                }?.takeIf { it.isNotBlank() } ?: "Нет читаемых NDEF-записей"
                "NDEF • $text"
            }
        } catch (_: Exception) {
            "Метка обнаружена • не удалось прочитать данные"
        }
        runOnUiThread {
            nfcStatus = result
            if (result !in tags) tags.add(0, result)
        }
    }

    private fun requestBlePermissions() {
        val needed = if (Build.VERSION.SDK_INT >= 31) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
        else startBleScan()
    }

    @Suppress("MissingPermission")
    private fun startBleScan() {
        val manager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter: BluetoothAdapter? = manager.adapter
        if (adapter == null || !adapter.isEnabled) {
            bleStatus = "Bluetooth недоступен или выключен"
            return
        }
        val scanner = adapter.bluetoothLeScanner ?: run {
            bleStatus = "BLE-сканер недоступен"
            return
        }
        devices.clear()
        scanning = true
        bleStatus = "Поиск BLE-устройств поблизости • 12 секунд"
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val name = try {
                    result.device.name ?: "Устройство без имени"
                } catch (_: SecurityException) {
                    "BLE-устройство"
                }
                val address = try {
                    result.device.address
                } catch (_: SecurityException) {
                    "адрес скрыт"
                }
                val line = "$name • $address • ${result.rssi} dBm"
                if (line !in devices) devices.add(line)
            }

            override fun onScanFailed(errorCode: Int) {
                scanning = false
                bleStatus = "Ошибка сканирования • код $errorCode"
            }
        }
        activeCallback = callback
        try {
            scanner.startScan(callback)
            handler.removeCallbacks(stopScanTask)
            handler.postDelayed(stopScanTask, 12_000)
        } catch (_: SecurityException) {
            scanning = false
            bleStatus = "Требуется разрешение Bluetooth"
        }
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
        if (bleStatus.startsWith("Поиск")) bleStatus = message
    }

    private fun checkNetwork() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        networkStatus = when {
            caps == null -> "Нет активного подключения"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Подключено • Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Подключено • мобильная сеть"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Подключено • Ethernet"
            else -> "Подключена другая сеть"
        } + if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) {
            " • интернет подтверждён"
        } else {
            " • интернет не подтверждён"
        }
    }
}

@Composable
private fun GhubHome(
    devices: List<String>,
    tags: List<String>,
    scanning: Boolean,
    bleStatus: String,
    networkStatus: String,
    nfcStatus: String,
    onScan: () -> Unit,
    onStopScan: () -> Unit,
    onNetwork: () -> Unit,
    nfcAvailable: Boolean,
    irAvailable: Boolean
) {
    var query by remember { mutableStateOf("") }
    val filteredDevices = devices.filter { it.contains(query, ignoreCase = true) }

    Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(48.dp).background(Accent.copy(alpha = 0.16f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Hub, null, tint = AccentSoft, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("GhubHack", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
                        Text("HARDWARE COMPANION  •  2.1", color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    Box(
                        modifier = Modifier.background(Good.copy(alpha = 0.12f), CircleShape).padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("LOCAL", color = Good, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = PanelRaised),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("ПАНЕЛЬ УСТРОЙСТВА", color = AccentSoft, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text("Всё важное —\\nв одном месте.", color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("Проверяй доступные возможности телефона и запускай безопасную диагностику.", color = Muted, style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricPill("BLE", if (scanning) "Поиск" else "Готов")
                            MetricPill("NFC", if (nfcAvailable) "Есть" else "Нет")
                            MetricPill("IR", if (irAvailable) "Есть" else "Нет")
                        }
                    }
                }
            }

            item { SectionHeading("МОНИТОРИНГ", "Состояние компонентов") }
            item {
                StatusCard(
                    title = "Bluetooth Low Energy",
                    subtitle = bleStatus,
                    icon = Icons.Default.Bluetooth,
                    state = if (scanning) "АКТИВНО" else "BLE",
                    actionLabel = if (scanning) "Остановить" else "Сканировать",
                    onAction = if (scanning) onStopScan else onScan,
                    highlighted = scanning
                )
            }
            item {
                StatusCard(
                    title = "NFC-ридер",
                    subtitle = if (nfcAvailable) nfcStatus else "На этом телефоне нет NFC-модуля",
                    icon = Icons.Default.Nfc,
                    state = if (nfcAvailable) "ГОТОВ" else "НЕТ NFC"
                )
            }
            item {
                StatusCard(
                    title = "Диагностика сети",
                    subtitle = networkStatus,
                    icon = Icons.Default.Router,
                    state = "СЕТЬ",
                    actionLabel = "Обновить",
                    onAction = onNetwork
                )
            }
            item {
                StatusCard(
                    title = "Инфракрасный порт",
                    subtitle = if (irAvailable) "ИК-передатчик обнаружен; нужны проверенные коды устройства" else "ИК-передатчик не обнаружен",
                    icon = Icons.Default.Tv,
                    state = if (irAvailable) "ОБНАРУЖЕН" else "НЕТ IR"
                )
            }

            item { SectionHeading("ОБНАРУЖЕНИЕ", "Результаты сканирования") }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Найти BLE-устройство…", color = Muted) },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = Muted) },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Accent,
                        unfocusedBorderColor = Border,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = Accent
                    )
                )
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("BLE-устройства", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("${filteredDevices.size} найдено", color = Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
            if (filteredDevices.isEmpty()) {
                item {
                    EmptyState(
                        title = if (devices.isEmpty()) "Пока ничего не найдено" else "Совпадений нет",
                        subtitle = if (devices.isEmpty()) "Запусти сканирование, чтобы увидеть BLE-рекламу поблизости." else "Измени поисковый запрос."
                    )
                }
            } else {
                items(filteredDevices) { device ->
                    Text(
                        device,
                        color = Color.White,
                        modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(14.dp),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            item { SectionHeading("ИСТОРИЯ NFC", "Последние считанные метки") }
            item {
                if (tags.isEmpty()) {
                    EmptyState("Ожидание NFC-метки", "Поднеси совместимую метку к телефону, пока приложение открыто.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        tags.take(5).forEachIndexed { index, tag ->
                            Text(
                                text = "${index + 1}. $tag",
                                color = Muted,
                                modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(12.dp),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            item { SectionHeading("СОВМЕСТИМОСТЬ", "Что потребуется для управления") }
            item {
                InfoCard(Icons.Default.AcUnit, "Телевизоры и кондиционеры", "Нужны ИК-передатчик и проверенные коды конкретной модели.")
            }
            item {
                InfoCard(Icons.Default.ElectricScooter, "Электросамокаты", "Подключение возможно только через поддерживаемый производителем протокол и с разрешения владельца.")
            }
            item {
                InfoCard(Icons.Default.Devices, "Интерактивные панели", "Нужен официальный интерфейс производителя и разрешение администратора сети.")
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Shield, null, tint = Good, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Локальная диагностика • без root • без скрытого управления", color = Muted, style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.height(6.dp))
                Text("GhubHack 2.1 • Возможности зависят от оборудования телефона", color = Muted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = AccentSoft, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun MetricPill(label: String, value: String) {
    Row(
        modifier = Modifier.background(Ink.copy(alpha = 0.72f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = AccentSoft, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        Text(value, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun StatusCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    state: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    highlighted: Boolean = false
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (highlighted) Accent.copy(alpha = 0.65f) else Border),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(42.dp).background(Accent.copy(alpha = 0.14f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, null, tint = AccentSoft, modifier = Modifier.size(23.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                Text(state, color = if (highlighted) Good else AccentSoft, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
            if (onAction != null && actionLabel != null) {
                TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)) {
                    Text(actionLabel, color = AccentSoft, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String) {
    Column(
        modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun InfoCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(icon, null, tint = AccentSoft, modifier = Modifier.size(23.dp))
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}
