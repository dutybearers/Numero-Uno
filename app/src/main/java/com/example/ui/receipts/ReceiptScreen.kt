package com.example.ui.receipts

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.dao.SaleWithDetails
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.repository.AuthAndSystemRepository
import com.example.data.repository.SalesRepository
import com.example.ui.components.ShopScanTopBar
import com.example.ui.theme.JetBrainsMono
import com.example.utils.BluetoothThermalPrinter
import com.example.utils.CurrencyFormatter
import com.example.utils.DateTimeFormatterUtil
import com.example.utils.PairedPrinterDevice
import com.example.utils.PdfAndCsvExportUtil
import com.example.utils.ShopConstants
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ReceiptViewModel @Inject constructor(
    private val salesRepo: SalesRepository,
    private val authRepo: AuthAndSystemRepository
) : ViewModel() {
    val settings: Flow<BusinessSettingsEntity> = authRepo.settings
    fun observeSale(saleId: Long): Flow<SaleWithDetails?> = salesRepo.observeSale(saleId)
}

@Composable
fun ReceiptScreen(
    saleId: Long,
    onBack: () -> Unit,
    viewModel: ReceiptViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val saleDetails by viewModel.observeSale(saleId).collectAsStateWithLifecycle(initialValue = null)
    val settings by viewModel.settings.collectAsStateWithLifecycle(initialValue = BusinessSettingsEntity())

    var paperSizeOverride by remember(settings.defaultReceiptSize) { mutableStateOf(settings.defaultReceiptSize) }
    var showBtDialog by remember { mutableStateOf(false) }
    var pairedDevices by remember { mutableStateOf<List<PairedPrinterDevice>>(emptyList()) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val details = saleDetails ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                runCatching {
                    PdfAndCsvExportUtil.writeReceiptPdfToUri(
                        context,
                        uri,
                        details,
                        settings.copy(defaultReceiptSize = paperSizeOverride)
                    )
                }.onSuccess {
                    snackbarHostState.showSnackbar("Receipt PDF saved")
                }.onFailure {
                    snackbarHostState.showSnackbar(it.message ?: "Failed to save PDF")
                }
            }
        }
    }

    fun loadAndOpenBtDialog() {
        pairedDevices = BluetoothThermalPrinter.getPairedPrinters(context)
        showBtDialog = true
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            loadAndOpenBtDialog()
        } else {
            scope.launch { snackbarHostState.showSnackbar("Bluetooth permission is required for thermal printing") }
        }
    }

    fun triggerBluetoothPrint() {
        val details = saleDetails ?: return
        val hasPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true

        if (!hasPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            btPermissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN))
            return
        }

        if (settings.printerAddress.isNotBlank()) {
            scope.launch {
                BluetoothThermalPrinter.printReceiptEscPos(
                    context,
                    settings.printerAddress,
                    details,
                    settings.copy(defaultReceiptSize = paperSizeOverride)
                ).onSuccess {
                    snackbarHostState.showSnackbar("Sent to ${settings.printerName.ifBlank { "Bluetooth printer" }}")
                }.onFailure {
                    loadAndOpenBtDialog()
                }
            }
        } else {
            loadAndOpenBtDialog()
        }
    }

    Scaffold(
        topBar = {
            ShopScanTopBar(
                title = "Digital Receipt",
                subtitle = saleDetails?.sale?.receiptNumber,
                onBack = onBack
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        val details = saleDetails
        if (details == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Loading receipt...")
            }
        } else {
            val sale = details.sale
            val sym = settings.currencySymbol
            val effectiveSettings = settings.copy(defaultReceiptSize = paperSizeOverride)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = paperSizeOverride == "58mm",
                        onClick = { paperSizeOverride = "58mm" },
                        label = { Text("58mm Thermal") }
                    )
                    FilterChip(
                        selected = paperSizeOverride == "80mm",
                        onClick = { paperSizeOverride = "80mm" },
                        label = { Text("80mm Thermal") }
                    )
                }

                // Crisp Paper Receipt Preview Card
                Card(
                    modifier = Modifier.widthIn(max = if (paperSizeOverride == "58mm") 320.dp else 440.dp).fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White, contentColor = Color(0xFF0F172A)),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            settings.businessName,
                            style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (settings.businessAddress.isNotBlank()) {
                            Text(
                                settings.businessAddress,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (settings.phoneNumber.isNotBlank()) {
                            Text(
                                "Tel: ${settings.phoneNumber}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (settings.receiptHeader.isNotBlank()) {
                            Text(
                                settings.receiptHeader,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        HorizontalDivider(color = Color(0xFFCBD5E1))
                        ReceiptMetaLine("Receipt #", sale.receiptNumber)
                        ReceiptMetaLine(
                            "Date",
                            DateTimeFormatterUtil.formatDateTime(sale.createdAt, settings.dateFormat, settings.timeFormat)
                        )
                        ReceiptMetaLine("Cashier", sale.cashierName)
                        ReceiptMetaLine("Customer", sale.customerName)
                        if (sale.status != "COMPLETED") {
                            ReceiptMetaLine("Status", sale.status)
                        }
                        HorizontalDivider(color = Color(0xFFCBD5E1))

                        details.items.forEach { item ->
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    item.productName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "${CurrencyFormatter.formatQuantity(item.quantity)} ${item.unitName} x ${CurrencyFormatter.format(item.unitPrice, sym)}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                        color = Color(0xFF475569)
                                    )
                                    Text(
                                        CurrencyFormatter.format(item.lineTotal, sym),
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = Color(0xFFCBD5E1))
                        ReceiptMetaLine("Subtotal", CurrencyFormatter.format(sale.subtotal, sym))
                        if (sale.discountTotal > 0.0) {
                            ReceiptMetaLine("Discount", "-${CurrencyFormatter.format(sale.discountTotal, sym)}")
                        }
                        if (sale.taxAmount > 0.0) {
                            ReceiptMetaLine(
                                if (sale.taxIncluded) "Tax (Included)" else "Tax",
                                CurrencyFormatter.format(sale.taxAmount, sym)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "TOTAL PAYABLE",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                CurrencyFormatter.format(sale.totalAmount, sym),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold
                            )
                        }

                        details.payments.forEach { pay ->
                            ReceiptMetaLine(
                                "Paid (${ShopConstants.paymentMethodLabel(pay.method)})",
                                CurrencyFormatter.format(pay.amount, sym)
                            )
                        }
                        if (sale.changeDue > 0.0) {
                            ReceiptMetaLine("Change Due", CurrencyFormatter.format(sale.changeDue, sym))
                        }
                        if (sale.outstandingBalance > 0.0) {
                            ReceiptMetaLine("Outstanding Debt", CurrencyFormatter.format(sale.outstandingBalance, sym))
                        }

                        HorizontalDivider(color = Color(0xFFCBD5E1))
                        Text(
                            settings.receiptFooter,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        )
                    }
                }

                // Export & Printing Actions
                Column(
                    modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { triggerBluetoothPrint() },
                            modifier = Modifier.weight(1f).testTag("print_bt_button")
                        ) {
                            Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Thermal Print")
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    BluetoothThermalPrinter.printViaAndroidPrintService(context, details, effectiveSettings)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("System Print")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val pdf = PdfAndCsvExportUtil.generateReceiptPdfFile(context, details, effectiveSettings)
                                    PdfAndCsvExportUtil.shareFile(context, pdf, "application/pdf", "Share Receipt PDF")
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("share_receipt_pdf_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share PDF")
                        }
                        OutlinedButton(
                            onClick = { savePdfLauncher.launch("${sale.receiptNumber}.pdf") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save PDF")
                        }
                    }
                }
            }
        }
    }

    if (showBtDialog) {
        AlertDialog(
            onDismissRequest = { showBtDialog = false },
            title = { Text("Select Paired Bluetooth Printer") },
            text = {
                if (pairedDevices.isEmpty()) {
                    Text("No paired Bluetooth printers found. Pair your 58mm or 80mm thermal printer in Android Bluetooth settings, or use System Print / Share PDF.")
                } else {
                    LazyColumn(modifier = Modifier.height(220.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(pairedDevices) { dev ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    showBtDialog = false
                                    val details = saleDetails ?: return@clickable
                                    scope.launch {
                                        BluetoothThermalPrinter.printReceiptEscPos(
                                            context,
                                            dev.address,
                                            details,
                                            settings.copy(defaultReceiptSize = paperSizeOverride)
                                        ).onSuccess {
                                            snackbarHostState.showSnackbar("Printed to ${dev.name}")
                                        }.onFailure { err ->
                                            snackbarHostState.showSnackbar(err.message ?: "Bluetooth print failed")
                                        }
                                    }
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
            confirmButton = {
                TextButton(onClick = { showBtDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun ReceiptMetaLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono), color = Color(0xFF475569))
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Medium)
    }
}
