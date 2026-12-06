package com.example.ui.sales

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.data.database.dao.SaleWithDetails
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.UserEntity
import com.example.data.repository.AuthAndSystemRepository
import com.example.data.repository.RefundLineRequest
import com.example.data.repository.SalesRepository
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ManagerAuthorizationDialog
import com.example.ui.components.SearchAndScanBar
import com.example.ui.components.ShopScanTopBar
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalShopScanColors
import com.example.utils.CurrencyFormatter
import com.example.utils.DateTimeFormatterUtil
import com.example.utils.PdfAndCsvExportUtil
import com.example.utils.ShopConstants
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SalesHistoryUiState(
    val sales: List<SaleWithDetails> = emptyList(),
    val settings: BusinessSettingsEntity = BusinessSettingsEntity(),
    val currentUser: UserEntity? = null,
    val searchQuery: String = "",
    val paymentFilter: String = "ALL",
    val dateFilter: String = "ALL"
)

@HiltViewModel
class SalesHistoryViewModel @Inject constructor(
    private val salesRepo: SalesRepository,
    private val authRepo: AuthAndSystemRepository
) : ViewModel() {
    private val _search = MutableStateFlow("")
    private val _paymentFilter = MutableStateFlow("ALL")
    private val _dateFilter = MutableStateFlow("ALL")

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _managerAuthError = MutableStateFlow<String?>(null)
    val managerAuthError: StateFlow<String?> = _managerAuthError.asStateFlow()

    val uiState: StateFlow<SalesHistoryUiState> = combine(
        combine(salesRepo.allSales, authRepo.settings, authRepo.currentUser) { sales, settings, user ->
            Triple(sales, settings, user)
        },
        combine(_search, _paymentFilter, _dateFilter) { q, p, d -> Triple(q, p, d) }
    ) { (sales, settings, user), (q, pFilter, dFilter) ->
        val todayStart = DateTimeFormatterUtil.startOfTodayMillis()
        val weekStart = DateTimeFormatterUtil.startOfDaysAgoMillis(6)
        val monthStart = DateTimeFormatterUtil.startOfMonthMillis()

        val filtered = sales.filter { details ->
            val s = details.sale
            val matchQuery = q.isBlank() ||
                s.receiptNumber.contains(q, ignoreCase = true) ||
                s.customerName.contains(q, ignoreCase = true) ||
                s.cashierName.contains(q, ignoreCase = true) ||
                details.items.any { it.productName.contains(q, ignoreCase = true) }
            val matchMethod = pFilter == "ALL" || s.paymentMethod == pFilter
            val matchDate = when (dFilter) {
                "TODAY" -> s.createdAt >= todayStart
                "WEEK" -> s.createdAt >= weekStart
                "MONTH" -> s.createdAt >= monthStart
                else -> true
            }
            matchQuery && matchMethod && matchDate
        }
        SalesHistoryUiState(filtered, settings, user, q, pFilter, dFilter)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SalesHistoryUiState())

    fun setSearch(q: String) { _search.value = q }
    fun setPaymentFilter(m: String) { _paymentFilter.value = m }
    fun setDateFilter(d: String) { _dateFilter.value = d }
    fun clearMessage() { _message.value = null }
    fun clearManagerAuthError() { _managerAuthError.value = null }

    fun verifyManager(username: String, password: String, onSuccess: (String) -> Unit) {
        viewModelScope.launch {
            _managerAuthError.value = null
            authRepo.verifyManagerCredentials(username, password)
                .onSuccess { onSuccess(it.fullName) }
                .onFailure { _managerAuthError.value = it.message ?: "Invalid credentials" }
        }
    }

    fun processRefund(
        saleId: Long,
        lines: List<RefundLineRequest>,
        refundMethod: String,
        reason: String,
        restockItems: Boolean,
        approvedBy: String
    ) {
        viewModelScope.launch {
            salesRepo.processRefund(
                saleId = saleId,
                linesToReturn = lines,
                refundMethod = refundMethod,
                reason = reason,
                restockItems = restockItems,
                approvedBy = approvedBy,
                processedBy = uiState.value.currentUser
            ).onSuccess {
                _message.value = "Refund processed & audit logged"
            }.onFailure {
                _message.value = it.message ?: "Refund failed"
            }
        }
    }
}

@Composable
fun SalesHistoryScreen(
    onBack: () -> Unit,
    onOpenReceipt: (Long) -> Unit,
    viewModel: SalesHistoryViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val msg by viewModel.message.collectAsStateWithLifecycle()
    val authErr by viewModel.managerAuthError.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val sym = state.settings.currencySymbol
    val ext = LocalShopScanColors.current

    var refundTarget by remember { mutableStateOf<SaleWithDetails?>(null) }
    var refundApprovedBy by remember { mutableStateOf("") }
    var pendingRefundAuth by remember { mutableStateOf<SaleWithDetails?>(null) }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val headers = listOf("Receipt #", "Date", "Customer", "Cashier", "Method", "Total", "Gross Profit", "Status")
                val rows = state.sales.map { d ->
                    val s = d.sale
                    listOf(
                        s.receiptNumber,
                        DateTimeFormatterUtil.formatDateTime(s.createdAt, state.settings.dateFormat, state.settings.timeFormat),
                        s.customerName,
                        s.cashierName,
                        ShopConstants.paymentMethodLabel(s.paymentMethod),
                        s.totalAmount.toString(),
                        s.estimatedGrossProfit.toString(),
                        s.status
                    )
                }
                PdfAndCsvExportUtil.writeCsvToUri(context, uri, headers, rows)
                snackbarHostState.showSnackbar("Sales history CSV exported")
            }
        }
    }

    LaunchedEffect(msg) {
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg!!)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            ShopScanTopBar(
                title = "Sales History",
                subtitle = "${state.sales.size} transactions",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { exportCsvLauncher.launch("ShopScan_Sales_${System.currentTimeMillis()}.csv") }) {
                        Icon(Icons.Default.Download, contentDescription = "Export CSV")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            SearchAndScanBar(
                query = state.searchQuery,
                onQueryChange = viewModel::setSearch,
                placeholder = "Search receipt #, product or cashier..."
            )

            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "All Time", "TODAY" to "Today", "WEEK" to "7 Days", "MONTH" to "This Month").forEach { (k, label) ->
                    FilterChip(
                        selected = state.dateFilter == k,
                        onClick = { viewModel.setDateFilter(k) },
                        label = { Text(label) }
                    )
                }
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL", "CASH", "BANK_TRANSFER", "POS_TERMINAL", "CARD", "MIXED", "CREDIT").forEach { m ->
                    FilterChip(
                        selected = state.paymentFilter == m,
                        onClick = { viewModel.setPaymentFilter(m) },
                        label = { Text(if (m == "ALL") "All Payments" else ShopConstants.paymentMethodLabel(m)) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            if (state.sales.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.ReceiptLong,
                    title = "No Transactions Found",
                    message = "Completed POS sales appear here with full audit history and reprint options."
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(state.sales, key = { it.sale.id }) { details ->
                        val sale = details.sale
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenReceipt(sale.id) },
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        sale.receiptNumber,
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        CurrencyFormatter.format(sale.totalAmount, sym),
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    "${details.items.size} item(s) • ${sale.customerName} • ${ShopConstants.paymentMethodLabel(sale.paymentMethod)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${sale.cashierName} • ${DateTimeFormatterUtil.formatDateTime(sale.createdAt, state.settings.dateFormat, state.settings.timeFormat)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (sale.status != "COMPLETED") {
                                            Surface(shape = RoundedCornerShape(6.dp), color = ext.warningContainer) {
                                                Text(
                                                    sale.status,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ext.warningAmber,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (sale.status != "REFUNDED") {
                                            OutlinedButton(
                                                onClick = {
                                                    val user = state.currentUser
                                                    val allowed = user?.canRefund == true || user?.role == ShopConstants.ROLE_ADMIN || user?.role == ShopConstants.ROLE_MANAGER
                                                    if (allowed) {
                                                        refundApprovedBy = user?.fullName ?: "Manager"
                                                        refundTarget = details
                                                    } else {
                                                        pendingRefundAuth = details
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Refund", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingRefundAuth != null) {
        ManagerAuthorizationDialog(
            actionDescription = "Processing a refund requires Owner or Manager authorization.",
            errorMessage = authErr,
            onAuthorize = { u, p ->
                viewModel.verifyManager(u, p) { approver ->
                    refundApprovedBy = approver
                    refundTarget = pendingRefundAuth
                    pendingRefundAuth = null
                }
            },
            onDismiss = {
                viewModel.clearManagerAuthError()
                pendingRefundAuth = null
            }
        )
    }

    if (refundTarget != null) {
        RefundSaleDialog(
            details = refundTarget!!,
            currencySymbol = sym,
            onConfirm = { lines, method, reason, restock ->
                viewModel.processRefund(refundTarget!!.sale.id, lines, method, reason, restock, refundApprovedBy)
                refundTarget = null
            },
            onDismiss = { refundTarget = null }
        )
    }
}

@Composable
private fun RefundSaleDialog(
    details: SaleWithDetails,
    currencySymbol: String,
    onConfirm: (List<RefundLineRequest>, String, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val qtyMap = remember(details.sale.id) {
        mutableStateMapOf<Long, String>().apply {
            details.items.forEach { put(it.id, CurrencyFormatter.formatQuantity(it.quantity)) }
        }
    }
    var reason by remember { mutableStateOf("") }
    var refundMethod by remember { mutableStateOf("CASH") }
    var restock by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Refund ${details.sale.receiptNumber}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Enter quantities to return. Sale record is preserved for audit integrity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                details.items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(item.productName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Max ${CurrencyFormatter.formatQuantity(item.quantity)} (${CurrencyFormatter.format(item.lineTotal, currencySymbol)})",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        OutlinedTextField(
                            value = qtyMap[item.id] ?: "0",
                            onValueChange = { qtyMap[item.id] = it },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.width(84.dp)
                        )
                    }
                }

                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShopConstants.PAYMENT_METHODS.forEach { m ->
                        FilterChip(
                            selected = refundMethod == m,
                            onClick = { refundMethod = m },
                            label = { Text(ShopConstants.paymentMethodLabel(m)) }
                        )
                    }
                }

                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Refund Reason *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = restock, onCheckedChange = { restock = it })
                    Text("Return items back into inventory stock", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val reqs = details.items.mapNotNull { item ->
                        val q = qtyMap[item.id]?.toDoubleOrNull() ?: 0.0
                        if (q > 0.0) RefundLineRequest(item, q) else null
                    }
                    onConfirm(reqs, refundMethod, reason, restock)
                },
                enabled = reason.isNotBlank()
            ) {
                Text("Process Refund")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
