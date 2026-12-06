package com.example.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.UserEntity
import com.example.data.repository.AuthAndSystemRepository
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.ShopScanTopBar
import com.example.ui.theme.LocalShopScanColors
import com.example.utils.BluetoothThermalPrinter
import com.example.utils.CurrencyFormatter
import com.example.utils.PairedPrinterDevice
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val authRepo: AuthAndSystemRepository
) : ViewModel() {
    val settings: StateFlow<BusinessSettingsEntity> = authRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BusinessSettingsEntity())
    val currentUser: StateFlow<UserEntity?> = authRepo.currentUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun clearMessage() { _message.value = null }

    fun saveSettings(updated: BusinessSettingsEntity) {
        viewModelScope.launch {
            authRepo.updateSettings(updated, currentUser.value)
            _message.value = "Settings saved"
        }
    }

    fun seedDemoData() {
        viewModelScope.launch {
            authRepo.seedOptionalDemoStoreData(currentUser.value)
            _message.value = "Sample retail catalog loaded (if inventory was empty)"
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val msg by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val ext = LocalShopScanColors.current

    var initialized by remember { mutableStateOf(false) }
    var businessName by remember { mutableStateOf("") }
    var tagline by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var logoUri by remember { mutableStateOf<String?>(null) }
    var currencyCode by remember { mutableStateOf("NGN") }
    var currencySymbol by remember { mutableStateOf("₦") }
    var taxPercent by remember { mutableStateOf("0") }
    var taxIncluded by remember { mutableStateOf(true) }
    var receiptHeader by remember { mutableStateOf("") }
    var receiptFooter by remember { mutableStateOf("") }
    var receiptSize by remember { mutableStateOf("58mm") }
    var lowStockThreshold by remember { mutableStateOf("5") }
    var allowNegativeStock by remember { mutableStateOf(false) }
    var themeMode by remember { mutableStateOf("SYSTEM") }
    var dateFormat by remember { mutableStateOf("dd MMM yyyy") }
    var timeFormat by remember { mutableStateOf("hh:mm a") }
    var backupReminderDays by remember { mutableStateOf("7") }
    var printerAddress by remember { mutableStateOf("") }
    var printerName by remember { mutableStateOf("") }

    var currencyExpanded by remember { mutableStateOf(false) }
    var showBtDialog by remember { mutableStateOf(false) }
    var pairedDevices by remember { mutableStateOf<List<PairedPrinterDevice>>(emptyList()) }

    LaunchedEffect(settings) {
        if (!initialized) {
            initialized = true
            businessName = settings.businessName
            tagline = settings.businessTagline
            address = settings.businessAddress
            phone = settings.phoneNumber
            email = settings.email
            logoUri = settings.logoUri
            currencyCode = settings.currencyCode
            currencySymbol = settings.currencySymbol
            taxPercent = settings.taxPercentage.toString()
            taxIncluded = settings.taxIncludedInPrice
            receiptHeader = settings.receiptHeader
            receiptFooter = settings.receiptFooter
            receiptSize = settings.defaultReceiptSize
            lowStockThreshold = settings.defaultLowStockThreshold.toInt().toString()
            allowNegativeStock = settings.allowNegativeStock
            themeMode = settings.themeMode
            dateFormat = settings.dateFormat
            timeFormat = settings.timeFormat
            backupReminderDays = settings.backupReminderDays.toString()
            printerAddress = settings.printerAddress
            printerName = settings.printerName
        }
    }

    LaunchedEffect(msg) {
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg!!)
            viewModel.clearMessage()
        }
    }

    val logoPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        uri?.let {
            try { context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            logoUri = it.toString()
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) "Local stock & backup alerts enabled" else "Notification permission denied"
            )
        }
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.values.all { it }) {
            pairedDevices = BluetoothThermalPrinter.getPairedPrinters(context)
            showBtDialog = true
        }
    }

    Scaffold(
        topBar = { ShopScanTopBar(title = "Business Settings", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ProductThumbnail(name = businessName.ifBlank { "Shop" }, imageUri = logoUri, sizeDp = 58)
                OutlinedButton(onClick = { logoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Choose Business Logo")
                }
            }

            OutlinedTextField(value = businessName, onValueChange = { businessName = it }, label = { Text("Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = tagline, onValueChange = { tagline = it }, label = { Text("Tagline") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Business Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.weight(1f))
            }

            ExposedDropdownMenuBox(expanded = currencyExpanded, onExpandedChange = { currencyExpanded = !currencyExpanded }) {
                OutlinedTextField(
                    value = "$currencyCode ($currencySymbol)",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Currency") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(currencyExpanded) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = currencyExpanded, onDismissRequest = { currencyExpanded = false }) {
                    CurrencyFormatter.supportedCurrencies.forEach { opt ->
                        DropdownMenuItem(
                            text = { Text(opt.label) },
                            onClick = {
                                currencyCode = opt.code
                                currencySymbol = opt.symbol
                                currencyExpanded = false
                            }
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = taxPercent,
                    onValueChange = { taxPercent = it },
                    label = { Text("Tax Rate (%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = lowStockThreshold,
                    onValueChange = { lowStockThreshold = it },
                    label = { Text("Default Min Stock") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Prices Include Tax", style = MaterialTheme.typography.titleSmall)
                    Text("Toggle off to add tax on top of item prices at checkout", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = taxIncluded, onCheckedChange = { taxIncluded = it })
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Allow Negative Stock Sales", style = MaterialTheme.typography.titleSmall)
                    Text("Allow selling items even when stock reaches 0", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = allowNegativeStock, onCheckedChange = { allowNegativeStock = it })
            }

            OutlinedTextField(value = receiptHeader, onValueChange = { receiptHeader = it }, label = { Text("Receipt Header") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = receiptFooter, onValueChange = { receiptFooter = it }, label = { Text("Receipt Footer") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Text("Default Receipt Size", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = receiptSize == "58mm", onClick = { receiptSize = "58mm" }, label = { Text("58mm Thermal") })
                FilterChip(selected = receiptSize == "80mm", onClick = { receiptSize = "80mm" }, label = { Text("80mm Thermal") })
            }

            Text("App Theme", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("SYSTEM" to "System", "LIGHT" to "Light", "DARK" to "Dark").forEach { (k, label) ->
                    FilterChip(selected = themeMode == k, onClick = { themeMode = k }, label = { Text(label) })
                }
            }

            Text("Date & Time Format", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = dateFormat == "dd MMM yyyy", onClick = { dateFormat = "dd MMM yyyy" }, label = { Text("06 Dec 2026") })
                FilterChip(selected = dateFormat == "dd/MM/yyyy", onClick = { dateFormat = "dd/MM/yyyy" }, label = { Text("06/12/2026") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = timeFormat == "hh:mm a", onClick = { timeFormat = "hh:mm a" }, label = { Text("12-hour") })
                FilterChip(selected = timeFormat == "HH:mm", onClick = { timeFormat = "HH:mm" }, label = { Text("24-hour") })
            }

            OutlinedTextField(
                value = backupReminderDays,
                onValueChange = { backupReminderDays = it },
                label = { Text("Backup Reminder Interval (days, 0 = off)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Bluetooth Printer Card
            Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, ext.cardBorder)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Bluetooth Thermal Printer", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (printerAddress.isBlank()) "No default printer configured" else "$printerName ($printerAddress)",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val hasPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                                } else true
                                if (!hasPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    btPermissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN))
                                } else {
                                    pairedDevices = BluetoothThermalPrinter.getPairedPrinters(context)
                                    showBtDialog = true
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Bluetooth, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Select Printer")
                        }
                        if (printerAddress.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        BluetoothThermalPrinter.printTestPage(context, printerAddress, settings)
                                            .onSuccess { snackbarHostState.showSnackbar("Test page sent") }
                                            .onFailure { snackbarHostState.showSnackbar(it.message ?: "Print failed") }
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Test Print") }
                        }
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                OutlinedButton(
                    onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Notifications, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Enable Local Stock & Backup Notifications")
                }
            }

            OutlinedButton(
                onClick = { viewModel.seedDemoData() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Initialize Optional Sample Catalog (if empty)")
            }

            Button(
                onClick = {
                    viewModel.saveSettings(
                        settings.copy(
                            businessName = businessName.ifBlank { "ShopScan Retail Store" },
                            businessTagline = tagline,
                            businessAddress = address,
                            phoneNumber = phone,
                            email = email,
                            logoUri = logoUri,
                            currencyCode = currencyCode,
                            currencySymbol = currencySymbol,
                            taxPercentage = taxPercent.toDoubleOrNull() ?: 0.0,
                            taxIncludedInPrice = taxIncluded,
                            receiptHeader = receiptHeader,
                            receiptFooter = receiptFooter,
                            defaultReceiptSize = receiptSize,
                            defaultLowStockThreshold = lowStockThreshold.toDoubleOrNull() ?: 5.0,
                            allowNegativeStock = allowNegativeStock,
                            themeMode = themeMode,
                            dateFormat = dateFormat,
                            timeFormat = timeFormat,
                            backupReminderDays = backupReminderDays.toIntOrNull() ?: 7,
                            printerAddress = printerAddress,
                            printerName = printerName
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Save Business Settings")
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showBtDialog) {
        AlertDialog(
            onDismissRequest = { showBtDialog = false },
            title = { Text("Select Paired Printer") },
            text = {
                if (pairedDevices.isEmpty()) {
                    Text("No paired Bluetooth devices found. Pair your thermal printer in Android Bluetooth settings first.")
                } else {
                    LazyColumn(modifier = Modifier.height(200.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(pairedDevices) { dev ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    printerAddress = dev.address
                                    printerName = dev.name
                                    showBtDialog = false
                                }
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Text(dev.name, style = MaterialTheme.typography.titleSmall)
                                    Text(dev.address, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBtDialog = false }) { Text("Close") } }
        )
    }
}
