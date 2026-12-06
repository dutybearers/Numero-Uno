package com.example.ui.purchases

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.data.database.dao.PurchaseWithItems
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.database.entities.SupplierEntity
import com.example.data.database.entities.UserEntity
import com.example.data.repository.AuthAndSystemRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PurchaseLineRequest
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ShopScanTopBar
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalShopScanColors
import com.example.utils.BarcodeGenerator
import com.example.utils.CurrencyFormatter
import com.example.utils.DateTimeFormatterUtil
import com.example.utils.ShopConstants
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PurchasesViewModel @Inject constructor(
    private val ledgerRepo: LedgerRepository,
    inventoryRepo: InventoryRepository,
    authRepo: AuthAndSystemRepository
) : ViewModel() {
    val purchases: StateFlow<List<PurchaseWithItems>> = ledgerRepo.allPurchases
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val suppliers: StateFlow<List<SupplierEntity>> = ledgerRepo.allSuppliers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val products: StateFlow<List<ProductEntity>> = inventoryRepo.activeProducts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val settings: StateFlow<BusinessSettingsEntity> = authRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BusinessSettingsEntity())
    val currentUser: StateFlow<UserEntity?> = authRepo.currentUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun clearMessage() { _message.value = null }

    fun receiveStockPurchase(
        supplierId: Long?,
        supplierNameFallback: String,
        invoiceNumber: String,
        items: List<PurchaseLineRequest>,
        paymentMethod: String,
        amountPaid: Double,
        notes: String,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            ledgerRepo.recordPurchase(
                supplierId = supplierId,
                supplierNameFallback = supplierNameFallback,
                invoiceNumberInput = invoiceNumber,
                purchaseDate = System.currentTimeMillis(),
                items = items,
                paymentMethod = paymentMethod,
                amountPaid = amountPaid,
                notes = notes,
                actor = currentUser.value
            ).onSuccess {
                _message.value = "Stock purchase received & inventory updated"
                onDone()
            }.onFailure {
                _message.value = it.message ?: "Failed to record purchase"
            }
        }
    }
}

@Composable
fun PurchasesScreen(
    onBack: () -> Unit,
    viewModel: PurchasesViewModel = hiltViewModel()
) {
    val purchases by viewModel.purchases.collectAsStateWithLifecycle()
    val suppliers by viewModel.suppliers.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val msg by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val sym = settings.currencySymbol
    val ext = LocalShopScanColors.current

    var showReceiveDialog by remember { mutableStateOf(false) }

    LaunchedEffect(msg) {
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg!!)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = { ShopScanTopBar(title = "Purchases & Stock Receiving", onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showReceiveDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "Receive Stock")
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding).padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            if (purchases.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.Inventory,
                    title = "No Purchases Recorded",
                    message = "Record supplier deliveries to automatically increase stock levels and track supplier payables.",
                    actionLabel = "Receive New Stock",
                    onAction = { showReceiveDialog = true }
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                    items(purchases, key = { it.purchase.id }) { pw ->
                        val p = pw.purchase
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(p.invoiceNumber, style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold)
                                    Text(CurrencyFormatter.format(p.totalCost, sym), style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold)
                                }
                                Text("${p.supplierName} • ${pw.items.size} line(s)", style = MaterialTheme.typography.bodyMedium)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        DateTimeFormatterUtil.formatDate(p.purchaseDate, settings.dateFormat),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        if (p.outstandingBalance > 0.01) "Unpaid: ${CurrencyFormatter.format(p.outstandingBalance, sym)}" else "Paid in Full",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = if (p.outstandingBalance > 0.01) ext.warningAmber else ext.profitGreen,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReceiveDialog) {
        ReceivePurchaseDialog(
            suppliers = suppliers,
            products = products,
            currencySymbol = sym,
            onConfirm = { supId, supName, inv, lines, method, paid, notes ->
                viewModel.receiveStockPurchase(supId, supName, inv, lines, method, paid, notes) {
                    showReceiveDialog = false
                }
            },
            onDismiss = { showReceiveDialog = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReceivePurchaseDialog(
    suppliers: List<SupplierEntity>,
    products: List<ProductEntity>,
    currencySymbol: String,
    onConfirm: (Long?, String, String, List<PurchaseLineRequest>, String, Double, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedSupplier by remember { mutableStateOf<SupplierEntity?>(suppliers.firstOrNull()) }
    var supplierExpanded by remember { mutableStateOf(false) }
    var invoiceNo by remember { mutableStateOf(BarcodeGenerator.generatePurchaseInvoice()) }
    var selectedProduct by remember { mutableStateOf<ProductEntity?>(products.firstOrNull()) }
    var productExpanded by remember { mutableStateOf(false) }
    var qtyText by remember { mutableStateOf("1") }
    var costText by remember { mutableStateOf(products.firstOrNull()?.purchasePrice?.toString() ?: "0") }
    val lines = remember { mutableStateListOf<PurchaseLineRequest>() }

    var paymentMethod by remember { mutableStateOf("CASH") }
    var amountPaidText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val totalCost = lines.sumOf { it.lineTotal }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Receive Stock Purchase") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = supplierExpanded, onExpandedChange = { supplierExpanded = !supplierExpanded }) {
                    OutlinedTextField(
                        value = selectedSupplier?.supplierName ?: "Walk-in / Direct Supplier",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Supplier") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(supplierExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = supplierExpanded, onDismissRequest = { supplierExpanded = false }) {
                        DropdownMenuItem(text = { Text("Walk-in / Direct Supplier") }, onClick = { selectedSupplier = null; supplierExpanded = false })
                        suppliers.forEach { s ->
                            DropdownMenuItem(text = { Text(s.supplierName) }, onClick = { selectedSupplier = s; supplierExpanded = false })
                        }
                    }
                }

                OutlinedTextField(value = invoiceNo, onValueChange = { invoiceNo = it }, label = { Text("Invoice Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                if (products.isNotEmpty()) {
                    ExposedDropdownMenuBox(expanded = productExpanded, onExpandedChange = { productExpanded = !productExpanded }) {
                        OutlinedTextField(
                            value = selectedProduct?.name ?: "Select product",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Add Product Line") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(productExpanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = productExpanded, onDismissRequest = { productExpanded = false }) {
                            products.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text("${p.name} (Stock: ${CurrencyFormatter.formatQuantity(p.currentStock)})") },
                                    onClick = {
                                        selectedProduct = p
                                        costText = p.purchasePrice.toString()
                                        productExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = costText,
                            onValueChange = { costText = it },
                            label = { Text("Unit Cost") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val p = selectedProduct ?: return@OutlinedButton
                                val q = qtyText.toDoubleOrNull() ?: 0.0
                                val c = costText.toDoubleOrNull() ?: 0.0
                                if (q > 0.0 && c >= 0.0) {
                                    lines.add(PurchaseLineRequest(p, q, c))
                                    val sum = lines.sumOf { it.lineTotal }
                                    amountPaidText = sum.toString()
                                }
                            }
                        ) { Text("Add") }
                    }
                }

                lines.forEachIndexed { idx, line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${line.product.name} x${CurrencyFormatter.formatQuantity(line.quantity)}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text(CurrencyFormatter.format(line.lineTotal, currencySymbol), style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono))
                        IconButton(onClick = { lines.removeAt(idx) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                        }
                    }
                }

                Text("Total Purchase: ${CurrencyFormatter.format(totalCost, currencySymbol)}", style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold)

                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShopConstants.PAYMENT_METHODS.forEach { m ->
                        FilterChip(selected = paymentMethod == m, onClick = { paymentMethod = m }, label = { Text(ShopConstants.paymentMethodLabel(m)) })
                    }
                }
                OutlinedTextField(
                    value = amountPaidText,
                    onValueChange = { amountPaidText = it },
                    label = { Text("Amount Paid ($currencySymbol) - partial allowed") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val paid = amountPaidText.toDoubleOrNull() ?: 0.0
                    onConfirm(selectedSupplier?.id, selectedSupplier?.supplierName ?: "Direct Supplier", invoiceNo, lines.toList(), paymentMethod, paid, notes)
                },
                enabled = lines.isNotEmpty()
            ) { Text("Confirm Receiving") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
