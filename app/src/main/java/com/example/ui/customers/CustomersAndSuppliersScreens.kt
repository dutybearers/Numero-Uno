package com.example.ui.customers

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.data.database.dao.SaleWithDetails
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.CustomerEntity
import com.example.data.database.entities.CustomerPaymentEntity
import com.example.data.database.entities.SupplierEntity
import com.example.data.database.entities.SupplierPaymentEntity
import com.example.data.database.entities.UserEntity
import com.example.data.repository.AuthAndSystemRepository
import com.example.data.repository.LedgerRepository
import com.example.data.repository.SalesRepository
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SearchAndScanBar
import com.example.ui.components.ShopScanTopBar
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalShopScanColors
import com.example.utils.CurrencyFormatter
import com.example.utils.DateTimeFormatterUtil
import com.example.utils.ShopConstants
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CustomersSuppliersViewModel @Inject constructor(
    private val ledgerRepo: LedgerRepository,
    private val salesRepo: SalesRepository,
    authRepo: AuthAndSystemRepository
) : ViewModel() {
    val customers: StateFlow<List<CustomerEntity>> = ledgerRepo.allCustomers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val suppliers: StateFlow<List<SupplierEntity>> = ledgerRepo.allSuppliers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val settings: StateFlow<BusinessSettingsEntity> = authRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BusinessSettingsEntity())
    val currentUser: StateFlow<UserEntity?> = authRepo.currentUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun clearMessage() { _message.value = null }

    fun observeCustomer(id: Long): Flow<CustomerEntity?> = ledgerRepo.observeCustomer(id)
    fun observeCustomerPayments(id: Long): Flow<List<CustomerPaymentEntity>> = ledgerRepo.observeCustomerPayments(id)
    fun observeCustomerSales(customerId: Long): Flow<List<SaleWithDetails>> =
        salesRepo.allSales.map { list -> list.filter { it.sale.customerId == customerId } }

    fun observeSupplier(id: Long): Flow<SupplierEntity?> = ledgerRepo.observeSupplier(id)
    fun observeSupplierPurchases(id: Long): Flow<List<PurchaseWithItems>> = ledgerRepo.observeSupplierPurchases(id)
    fun observeSupplierPayments(id: Long): Flow<List<SupplierPaymentEntity>> = ledgerRepo.observeSupplierPayments(id)

    fun saveCustomer(c: CustomerEntity, onDone: () -> Unit) {
        viewModelScope.launch {
            ledgerRepo.saveCustomer(c, currentUser.value)
                .onSuccess { _message.value = "Customer saved"; onDone() }
                .onFailure { _message.value = it.message ?: "Failed to save customer" }
        }
    }

    fun recordCustomerPayment(customerId: Long, amount: Double, method: String, ref: String, notes: String) {
        viewModelScope.launch {
            ledgerRepo.recordCustomerPayment(customerId, amount, method, ref, notes, currentUser.value)
                .onSuccess { _message.value = "Customer payment recorded" }
                .onFailure { _message.value = it.message ?: "Payment failed" }
        }
    }

    fun saveSupplier(s: SupplierEntity, onDone: () -> Unit) {
        viewModelScope.launch {
            ledgerRepo.saveSupplier(s, currentUser.value)
                .onSuccess { _message.value = "Supplier saved"; onDone() }
                .onFailure { _message.value = it.message ?: "Failed to save supplier" }
        }
    }

    fun recordSupplierPayment(supplierId: Long, amount: Double, method: String, ref: String, notes: String) {
        viewModelScope.launch {
            ledgerRepo.recordSupplierPayment(supplierId, amount, method, ref, notes, currentUser.value)
                .onSuccess { _message.value = "Supplier payment recorded" }
                .onFailure { _message.value = it.message ?: "Payment failed" }
        }
    }
}

@Composable
fun CustomersScreen(
    onBack: () -> Unit,
    onOpenCustomerDetail: (Long) -> Unit,
    viewModel: CustomersSuppliersViewModel = hiltViewModel()
) {
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val msg by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val ext = LocalShopScanColors.current
    val sym = settings.currencySymbol

    var search by remember { mutableStateOf("") }
    var debtorsOnly by remember { mutableStateOf(false) }
    var editingCustomer by remember { mutableStateOf<CustomerEntity?>(null) }

    LaunchedEffect(msg) {
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg!!)
            viewModel.clearMessage()
        }
    }

    val filtered = customers.filter {
        val matchQ = search.isBlank() || it.name.contains(search, true) || it.phone.contains(search, true)
        val matchDebt = !debtorsOnly || it.outstandingBalance > 0.01
        matchQ && matchDebt
    }

    Scaffold(
        topBar = { ShopScanTopBar(title = "Customers & Credit Ledger", onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(onClick = { editingCustomer = CustomerEntity(name = "") }) {
                Icon(Icons.Default.Add, contentDescription = "Add Customer")
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding).padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            SearchAndScanBar(query = search, onQueryChange = { search = it }, placeholder = "Search customer name or phone...")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !debtorsOnly, onClick = { debtorsOnly = false }, label = { Text("All Customers (${customers.size})") })
                FilterChip(selected = debtorsOnly, onClick = { debtorsOnly = true }, label = { Text("Debtors (${customers.count { it.outstandingBalance > 0.01 }})") })
            }
            Spacer(Modifier.height(8.dp))
            if (filtered.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.People,
                    title = "No Customers Found",
                    message = "Register customers to track purchase history and manage credit balances.",
                    actionLabel = "Add Customer",
                    onAction = { editingCustomer = CustomerEntity(name = "") }
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                    items(filtered, key = { it.id }) { c ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenCustomerDetail(c.id) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(c.name, style = MaterialTheme.typography.titleMedium)
                                    Text("${c.customerType}${if (c.phone.isNotBlank()) " • ${c.phone}" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Purchases: ${CurrencyFormatter.format(c.totalPurchases, sym)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono))
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Balance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        CurrencyFormatter.format(c.outstandingBalance, sym),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                        color = if (c.outstandingBalance > 0.01) ext.dangerRed else ext.profitGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingCustomer != null) {
        CustomerEditDialog(
            initial = editingCustomer!!,
            onSave = { viewModel.saveCustomer(it) { editingCustomer = null } },
            onDismiss = { editingCustomer = null }
        )
    }
}

@Composable
fun CustomerDetailScreen(
    customerId: Long,
    onBack: () -> Unit,
    onOpenReceipt: (Long) -> Unit,
    viewModel: CustomersSuppliersViewModel = hiltViewModel()
) {
    val customer by viewModel.observeCustomer(customerId).collectAsStateWithLifecycle(initialValue = null)
    val payments by viewModel.observeCustomerPayments(customerId).collectAsStateWithLifecycle(initialValue = emptyList())
    val sales by viewModel.observeCustomerSales(customerId).collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val sym = settings.currencySymbol
    val ext = LocalShopScanColors.current

    var showPayDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { ShopScanTopBar(title = customer?.name ?: "Customer Statement", onBack = onBack) }
    ) { padding ->
        val c = customer ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(c.name, style = MaterialTheme.typography.titleLarge)
                        Text("${c.customerType} • ${c.phone.ifBlank { "No phone" }}", style = MaterialTheme.typography.bodyMedium)
                        if (c.address.isNotBlank()) Text(c.address, style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("Total Purchases", style = MaterialTheme.typography.labelSmall)
                                Text(CurrencyFormatter.format(c.totalPurchases, sym), style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Outstanding Debt", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    CurrencyFormatter.format(c.outstandingBalance, sym),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                    color = if (c.outstandingBalance > 0.01) ext.dangerRed else ext.profitGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { showPayDialog = true }, modifier = Modifier.weight(1f)) {
                                Text("Record Payment")
                            }
                            OutlinedButton(onClick = { showEditDialog = true }, modifier = Modifier.weight(1f)) {
                                Text("Edit Profile")
                            }
                        }
                    }
                }
            }

            item { Text("Payments Recorded (${payments.size})", style = MaterialTheme.typography.titleMedium) }
            items(payments, key = { "pay_${it.id}" }) { p ->
                Card(shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, ext.cardBorder)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(ShopConstants.paymentMethodLabel(p.paymentMethod), style = MaterialTheme.typography.titleSmall)
                            Text(DateTimeFormatterUtil.formatDateTime(p.createdAt, settings.dateFormat, settings.timeFormat), style = MaterialTheme.typography.labelSmall)
                        }
                        Text(
                            CurrencyFormatter.format(p.amount, sym),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                            color = ext.profitGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            item { Text("Purchase History (${sales.size})", style = MaterialTheme.typography.titleMedium) }
            items(sales, key = { "sale_${it.sale.id}" }) { d ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenReceipt(d.sale.id) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(d.sale.receiptNumber, style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono))
                            Text(DateTimeFormatterUtil.formatDateTime(d.sale.createdAt, settings.dateFormat, settings.timeFormat), style = MaterialTheme.typography.labelSmall)
                        }
                        Text(CurrencyFormatter.format(d.sale.totalAmount, sym), style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono))
                    }
                }
            }
        }
    }

    if (showPayDialog && customer != null) {
        RecordLedgerPaymentDialog(
            title = "Receive Payment from ${customer!!.name}",
            currencySymbol = sym,
            onConfirm = { amt, method, ref, notes ->
                viewModel.recordCustomerPayment(customerId, amt, method, ref, notes)
                showPayDialog = false
            },
            onDismiss = { showPayDialog = false }
        )
    }

    if (showEditDialog && customer != null) {
        CustomerEditDialog(
            initial = customer!!,
            onSave = { viewModel.saveCustomer(it) { showEditDialog = false } },
            onDismiss = { showEditDialog = false }
        )
    }
}

@Composable
fun SuppliersScreen(
    onBack: () -> Unit,
    onOpenSupplierDetail: (Long) -> Unit,
    viewModel: CustomersSuppliersViewModel = hiltViewModel()
) {
    val suppliers by viewModel.suppliers.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val msg by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val ext = LocalShopScanColors.current
    val sym = settings.currencySymbol
    var search by remember { mutableStateOf("") }
    var editingSupplier by remember { mutableStateOf<SupplierEntity?>(null) }

    LaunchedEffect(msg) {
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg!!)
            viewModel.clearMessage()
        }
    }

    val filtered = suppliers.filter {
        search.isBlank() || it.supplierName.contains(search, true) || it.businessName.contains(search, true)
    }

    Scaffold(
        topBar = { ShopScanTopBar(title = "Suppliers", onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(onClick = { editingSupplier = SupplierEntity(supplierName = "") }) {
                Icon(Icons.Default.Add, contentDescription = "Add Supplier")
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding).padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            SearchAndScanBar(query = search, onQueryChange = { search = it }, placeholder = "Search supplier or business name...")
            Spacer(Modifier.height(10.dp))
            if (filtered.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.LocalShipping,
                    title = "No Suppliers Added",
                    message = "Add your wholesale suppliers to track purchases, invoices, and payable balances.",
                    actionLabel = "Add Supplier",
                    onAction = { editingSupplier = SupplierEntity(supplierName = "") }
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                    items(filtered, key = { it.id }) { s ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenSupplierDetail(s.id) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(s.supplierName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        listOf(s.businessName, s.contactPerson, s.phone).filter { it.isNotBlank() }.joinToString(" • ").ifEmpty { "Tap for details" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Payable", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        CurrencyFormatter.format(s.balanceOwed, sym),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                        color = if (s.balanceOwed > 0.01) ext.warningAmber else ext.profitGreen,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (editingSupplier != null) {
        SupplierEditDialog(
            initial = editingSupplier!!,
            onSave = { viewModel.saveSupplier(it) { editingSupplier = null } },
            onDismiss = { editingSupplier = null }
        )
    }
}

@Composable
fun SupplierDetailScreen(
    supplierId: Long,
    onBack: () -> Unit,
    viewModel: CustomersSuppliersViewModel = hiltViewModel()
) {
    val supplier by viewModel.observeSupplier(supplierId).collectAsStateWithLifecycle(initialValue = null)
    val purchases by viewModel.observeSupplierPurchases(supplierId).collectAsStateWithLifecycle(initialValue = emptyList())
    val payments by viewModel.observeSupplierPayments(supplierId).collectAsStateWithLifecycle(initialValue = emptyList())
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val sym = settings.currencySymbol
    val ext = LocalShopScanColors.current

    var showPayDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }

    Scaffold(topBar = { ShopScanTopBar(title = supplier?.supplierName ?: "Supplier Details", onBack = onBack) }) { padding ->
        val s = supplier ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, ext.cardBorder)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.supplierName, style = MaterialTheme.typography.titleLarge)
                        if (s.businessName.isNotBlank()) Text(s.businessName, style = MaterialTheme.typography.bodyMedium)
                        Text("Contact: ${s.contactPerson.ifBlank { "N/A" }} • ${s.phone.ifBlank { "No phone" }}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Balance Owed: ${CurrencyFormatter.format(s.balanceOwed, sym)}",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                            color = if (s.balanceOwed > 0.01) ext.warningAmber else ext.profitGreen,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { showPayDialog = true }, modifier = Modifier.weight(1f)) { Text("Pay Supplier") }
                            OutlinedButton(onClick = { showEditDialog = true }, modifier = Modifier.weight(1f)) { Text("Edit") }
                        }
                    }
                }
            }
            item { Text("Purchase Invoices (${purchases.size})", style = MaterialTheme.typography.titleMedium) }
            items(purchases, key = { "pur_${it.purchase.id}" }) { pw ->
                Card(shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, ext.cardBorder)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(pw.purchase.invoiceNumber, style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono))
                            Text("${pw.items.size} items • ${DateTimeFormatterUtil.formatDate(pw.purchase.purchaseDate, settings.dateFormat)}", style = MaterialTheme.typography.labelSmall)
                        }
                        Text(CurrencyFormatter.format(pw.purchase.totalCost, sym), style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono))
                    }
                }
            }
            item { Text("Payments Made (${payments.size})", style = MaterialTheme.typography.titleMedium) }
            items(payments, key = { "sp_${it.id}" }) { p ->
                Card(shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, ext.cardBorder)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(ShopConstants.paymentMethodLabel(p.paymentMethod), style = MaterialTheme.typography.titleSmall)
                        Text(CurrencyFormatter.format(p.amount, sym), style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono), color = ext.profitGreen)
                    }
                }
            }
        }
    }

    if (showPayDialog && supplier != null) {
        RecordLedgerPaymentDialog(
            title = "Pay ${supplier!!.supplierName}",
            currencySymbol = sym,
            onConfirm = { amt, method, ref, notes ->
                viewModel.recordSupplierPayment(supplierId, amt, method, ref, notes)
                showPayDialog = false
            },
            onDismiss = { showPayDialog = false }
        )
    }
    if (showEditDialog && supplier != null) {
        SupplierEditDialog(
            initial = supplier!!,
            onSave = { viewModel.saveSupplier(it) { showEditDialog = false } },
            onDismiss = { showEditDialog = false }
        )
    }
}

@Composable
private fun CustomerEditDialog(
    initial: CustomerEntity,
    onSave: (CustomerEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var phone by remember { mutableStateOf(initial.phone) }
    var email by remember { mutableStateOf(initial.email) }
    var address by remember { mutableStateOf(initial.address) }
    var type by remember { mutableStateOf(initial.customerType) }
    var openingBal by remember { mutableStateOf(initial.openingBalance.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "New Customer" else "Edit Customer") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Retail", "Wholesale", "VIP").forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) })
                    }
                }
                if (initial.id == 0L) {
                    OutlinedTextField(
                        value = openingBal,
                        onValueChange = { openingBal = it },
                        label = { Text("Opening Balance") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name,
                            phone = phone,
                            email = email,
                            address = address,
                            customerType = type,
                            openingBalance = openingBal.toDoubleOrNull() ?: 0.0
                        )
                    )
                },
                enabled = name.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SupplierEditDialog(
    initial: SupplierEntity,
    onSave: (SupplierEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial.supplierName) }
    var contact by remember { mutableStateOf(initial.contactPerson) }
    var phone by remember { mutableStateOf(initial.phone) }
    var email by remember { mutableStateOf(initial.email) }
    var address by remember { mutableStateOf(initial.address) }
    var business by remember { mutableStateOf(initial.businessName) }
    var notes by remember { mutableStateOf(initial.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "New Supplier" else "Edit Supplier") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Supplier Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = business, onValueChange = { business = it }, label = { Text("Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text("Contact Person") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            supplierName = name,
                            businessName = business,
                            contactPerson = contact,
                            phone = phone,
                            email = email,
                            address = address,
                            notes = notes
                        )
                    )
                },
                enabled = name.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RecordLedgerPaymentDialog(
    title: String,
    currencySymbol: String,
    onConfirm: (Double, String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var amount by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("CASH") }
    var ref by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Amount ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShopConstants.PAYMENT_METHODS.forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(ShopConstants.paymentMethodLabel(m)) })
                    }
                }
                OutlinedTextField(value = ref, onValueChange = { ref = it }, label = { Text("Reference (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val v = amount.toDoubleOrNull() ?: 0.0
                    if (v > 0.0) onConfirm(v, method, ref, notes)
                },
                enabled = (amount.toDoubleOrNull() ?: 0.0) > 0.0
            ) { Text("Record") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
