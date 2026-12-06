package com.example.ui.reports

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.data.database.dao.PurchaseWithItems
import com.example.data.database.dao.RefundWithItems
import com.example.data.database.dao.SaleWithDetails
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.CustomerEntity
import com.example.data.database.entities.ExpenseEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.database.entities.SupplierEntity
import com.example.data.repository.AuthAndSystemRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.LedgerRepository
import com.example.data.repository.SalesRepository
import com.example.ui.components.ChartBarPoint
import com.example.ui.components.DualBarChartCard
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ReportPeriodPreset(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    ANNUAL("Annual"),
    CUSTOM("Custom")
}

enum class ReportTab(val label: String) {
    SALES_PNL("Sales & P&L"),
    PRODUCTS("Products"),
    INVENTORY("Inventory"),
    PURCHASES_EXPENSES("Purchases & Expenses"),
    DEBTS_BALANCES("Debts & Balances"),
    PAYMENTS_STAFF("Payments & Staff")
}

data class ProductPerfRow(
    val productName: String,
    val qtySold: Double,
    val revenue: Double,
    val profit: Double
)

data class CashierPerfRow(
    val cashierName: String,
    val txCount: Int,
    val revenue: Double,
    val profit: Double
)

data class ReportsUiState(
    val settings: BusinessSettingsEntity = BusinessSettingsEntity(),
    val preset: ReportPeriodPreset = ReportPeriodPreset.MONTHLY,
    val startMillis: Long = DateTimeFormatterUtil.startOfMonthMillis(),
    val endMillis: Long = DateTimeFormatterUtil.endOfTodayMillis(),
    val salesCount: Int = 0,
    val grossSalesRevenue: Double = 0.0,
    val refundsTotal: Double = 0.0,
    val netSalesRevenue: Double = 0.0,
    val costOfGoodsSold: Double = 0.0,
    val grossProfit: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val netOperatingProfit: Double = 0.0,
    val totalPurchases: Double = 0.0,
    val bestSelling: List<ProductPerfRow> = emptyList(),
    val slowMoving: List<ProductEntity> = emptyList(),
    val inventoryCostValuation: Double = 0.0,
    val inventoryRetailValuation: Double = 0.0,
    val lowStockProducts: List<ProductEntity> = emptyList(),
    val outOfStockProducts: List<ProductEntity> = emptyList(),
    val debtors: List<CustomerEntity> = emptyList(),
    val totalCustomerDebts: Double = 0.0,
    val payableSuppliers: List<SupplierEntity> = emptyList(),
    val totalSupplierBalances: Double = 0.0,
    val paymentBreakdown: List<Pair<String, Double>> = emptyList(),
    val cashierPerformance: List<CashierPerfRow> = emptyList(),
    val expensesByCategory: List<Pair<String, Double>> = emptyList(),
    val chartPoints: List<ChartBarPoint> = emptyList()
)

@HiltViewModel
class ReportsViewModel @Inject constructor(
    salesRepo: SalesRepository,
    inventoryRepo: InventoryRepository,
    ledgerRepo: LedgerRepository,
    authRepo: AuthAndSystemRepository
) : ViewModel() {

    private val _preset = MutableStateFlow(ReportPeriodPreset.MONTHLY)
    private val _customStart = MutableStateFlow(DateTimeFormatterUtil.startOfMonthMillis())
    private val _customEnd = MutableStateFlow(DateTimeFormatterUtil.endOfTodayMillis())

    fun selectPreset(preset: ReportPeriodPreset) {
        _preset.value = preset
        val end = DateTimeFormatterUtil.endOfTodayMillis()
        val start = when (preset) {
            ReportPeriodPreset.DAILY -> DateTimeFormatterUtil.startOfTodayMillis()
            ReportPeriodPreset.WEEKLY -> DateTimeFormatterUtil.startOfDaysAgoMillis(6)
            ReportPeriodPreset.MONTHLY -> DateTimeFormatterUtil.startOfMonthMillis()
            ReportPeriodPreset.ANNUAL -> DateTimeFormatterUtil.startOfYearMillis()
            ReportPeriodPreset.CUSTOM -> _customStart.value
        }
        if (preset != ReportPeriodPreset.CUSTOM) {
            _customStart.value = start
            _customEnd.value = end
        }
    }

    fun setCustomRange(startMillis: Long, endMillis: Long) {
        _preset.value = ReportPeriodPreset.CUSTOM
        _customStart.value = startMillis
        _customEnd.value = endMillis
    }

    private val data1 = combine(
        salesRepo.allSales,
        salesRepo.allRefunds,
        inventoryRepo.activeProducts,
        ledgerRepo.allExpenses,
        ledgerRepo.allPurchases
    ) { sales, refunds, products, expenses, purchases ->
        Part1(sales, refunds, products, expenses, purchases)
    }

    private val data2 = combine(
        ledgerRepo.allCustomers,
        ledgerRepo.allSuppliers,
        authRepo.settings,
        _preset,
        combine(_customStart, _customEnd) { s, e -> s to e }
    ) { customers, suppliers, settings, preset, range ->
        Part2(customers, suppliers, settings, preset, range.first, range.second)
    }

    val uiState: StateFlow<ReportsUiState> = combine(data1, data2) { d1, d2 ->
        val start = d2.start
        val end = d2.end

        val salesInPeriod = d1.sales.filter { it.sale.status != "VOIDED" && it.sale.createdAt in start..end }
        val refundsInPeriod = d1.refunds.filter { it.refund.createdAt in start..end }
        val expensesInPeriod = d1.expenses.filter { it.expenseDate in start..end }
        val purchasesInPeriod = d1.purchases.filter { it.purchase.purchaseDate in start..end }

        val grossRevenue = salesInPeriod.sumOf { it.sale.totalAmount }
        val refundsTotal = refundsInPeriod.sumOf { it.refund.refundAmount }
        val netRevenue = (grossRevenue - refundsTotal).coerceAtLeast(0.0)
        val cogs = salesInPeriod.sumOf { it.sale.estimatedCostTotal }
        val grossProfit = salesInPeriod.sumOf { it.sale.estimatedGrossProfit }
        val expensesSum = expensesInPeriod.sumOf { it.amount }
        val netOperatingProfit = grossProfit - expensesSum
        val purchasesSum = purchasesInPeriod.sumOf { it.purchase.totalCost }

        // Product performance
        val allSaleItems = salesInPeriod.flatMap { it.items }
        val perfByName = allSaleItems.groupBy { it.productName }.map { (name, items) ->
            ProductPerfRow(
                productName = name,
                qtySold = items.sumOf { it.quantity },
                revenue = items.sumOf { it.lineTotal },
                profit = items.sumOf { it.lineProfit }
            )
        }.sortedByDescending { it.revenue }

        val soldProductIds = allSaleItems.mapNotNull { it.productId }.toSet()
        val slowMoving = d1.products.filter { it.currentStock > 0 && it.id !in soldProductIds }
            .sortedByDescending { it.currentStock * it.purchasePrice }

        val invCost = d1.products.sumOf { it.currentStock.coerceAtLeast(0.0) * it.purchasePrice }
        val invRetail = d1.products.sumOf { it.currentStock.coerceAtLeast(0.0) * it.sellingPrice }
        val lowStock = d1.products.filter { it.currentStock > 0.0 && it.currentStock <= it.minStock }
        val outStock = d1.products.filter { it.currentStock <= 0.0 }

        val debtors = d2.customers.filter { it.outstandingBalance > 0.01 }.sortedByDescending { it.outstandingBalance }
        val payableSuppliers = d2.suppliers.filter { it.balanceOwed > 0.01 }.sortedByDescending { it.balanceOwed }

        val paymentTotals = salesInPeriod.flatMap { it.payments }
            .groupBy { it.method }
            .map { (m, list) -> ShopConstants.paymentMethodLabel(m) to list.sumOf { it.amount } }
            .sortedByDescending { it.second }

        val cashierRows = salesInPeriod.groupBy { it.sale.cashierName }.map { (name, list) ->
            CashierPerfRow(
                cashierName = name,
                txCount = list.size,
                revenue = list.sumOf { it.sale.totalAmount },
                profit = list.sumOf { it.sale.estimatedGrossProfit }
            )
        }.sortedByDescending { it.revenue }

        val expByCat = expensesInPeriod.groupBy { it.category }
            .map { (cat, list) -> cat to list.sumOf { it.amount } }
            .sortedByDescending { it.second }

        val chartPoints = listOf(
            ChartBarPoint("Revenue", netRevenue, grossProfit.coerceAtLeast(0.0)),
            ChartBarPoint("COGS", cogs),
            ChartBarPoint("Expenses", expensesSum),
            ChartBarPoint("Net Profit", netOperatingProfit.coerceAtLeast(0.0))
        )

        ReportsUiState(
            settings = d2.settings,
            preset = d2.preset,
            startMillis = start,
            endMillis = end,
            salesCount = salesInPeriod.size,
            grossSalesRevenue = grossRevenue,
            refundsTotal = refundsTotal,
            netSalesRevenue = netRevenue,
            costOfGoodsSold = cogs,
            grossProfit = grossProfit,
            totalExpenses = expensesSum,
            netOperatingProfit = netOperatingProfit,
            totalPurchases = purchasesSum,
            bestSelling = perfByName,
            slowMoving = slowMoving,
            inventoryCostValuation = invCost,
            inventoryRetailValuation = invRetail,
            lowStockProducts = lowStock,
            outOfStockProducts = outStock,
            debtors = debtors,
            totalCustomerDebts = debtors.sumOf { it.outstandingBalance },
            payableSuppliers = payableSuppliers,
            totalSupplierBalances = payableSuppliers.sumOf { it.balanceOwed },
            paymentBreakdown = paymentTotals,
            cashierPerformance = cashierRows,
            expensesByCategory = expByCat,
            chartPoints = chartPoints
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportsUiState())

    private data class Part1(
        val sales: List<SaleWithDetails>,
        val refunds: List<RefundWithItems>,
        val products: List<ProductEntity>,
        val expenses: List<ExpenseEntity>,
        val purchases: List<PurchaseWithItems>
    )

    private data class Part2(
        val customers: List<CustomerEntity>,
        val suppliers: List<SupplierEntity>,
        val settings: BusinessSettingsEntity,
        val preset: ReportPeriodPreset,
        val start: Long,
        val end: Long
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    viewModel: ReportsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val sym = state.settings.currencySymbol
    val ext = LocalShopScanColors.current

    var activeTab by remember { mutableStateOf(ReportTab.SALES_PNL) }
    var showDatePicker by remember { mutableStateOf(false) }

    fun buildExportSpec(): Triple<List<Pair<String, String>>, List<String>, List<List<String>>> {
        val summary = listOf(
            "Period" to "${DateTimeFormatterUtil.formatDate(state.startMillis, state.settings.dateFormat)} - ${DateTimeFormatterUtil.formatDate(state.endMillis, state.settings.dateFormat)}",
            "Total Transactions" to state.salesCount.toString(),
            "Net Sales Revenue" to CurrencyFormatter.format(state.netSalesRevenue, sym),
            "Cost of Goods Sold" to CurrencyFormatter.format(state.costOfGoodsSold, sym),
            "Estimated Gross Profit" to CurrencyFormatter.format(state.grossProfit, sym),
            "Operating Expenses" to CurrencyFormatter.format(state.totalExpenses, sym),
            "Net Operating Profit" to CurrencyFormatter.format(state.netOperatingProfit, sym)
        )
        return when (activeTab) {
            ReportTab.SALES_PNL -> Triple(summary, listOf("Metric", "Value"), summary.map { listOf(it.first, it.second) })
            ReportTab.PRODUCTS -> Triple(
                summary,
                listOf("Product", "Qty Sold", "Revenue", "Est. Profit"),
                state.bestSelling.map { listOf(it.productName, CurrencyFormatter.formatQuantity(it.qtySold), CurrencyFormatter.format(it.revenue, sym), CurrencyFormatter.format(it.profit, sym)) }
            )
            ReportTab.INVENTORY -> Triple(
                listOf(
                    "Cost Valuation" to CurrencyFormatter.format(state.inventoryCostValuation, sym),
                    "Retail Valuation" to CurrencyFormatter.format(state.inventoryRetailValuation, sym),
                    "Low Stock Items" to state.lowStockProducts.size.toString(),
                    "Out of Stock Items" to state.outOfStockProducts.size.toString()
                ),
                listOf("Product", "Stock", "Min", "Cost Value"),
                (state.outOfStockProducts + state.lowStockProducts).map {
                    listOf(it.name, CurrencyFormatter.formatQuantity(it.currentStock), CurrencyFormatter.formatQuantity(it.minStock), CurrencyFormatter.format(it.currentStock * it.purchasePrice, sym))
                }
            )
            ReportTab.PURCHASES_EXPENSES -> Triple(
                listOf(
                    "Total Purchases" to CurrencyFormatter.format(state.totalPurchases, sym),
                    "Total Expenses" to CurrencyFormatter.format(state.totalExpenses, sym)
                ),
                listOf("Expense Category", "Amount"),
                state.expensesByCategory.map { listOf(it.first, CurrencyFormatter.format(it.second, sym)) }
            )
            ReportTab.DEBTS_BALANCES -> Triple(
                listOf(
                    "Customer Debts" to CurrencyFormatter.format(state.totalCustomerDebts, sym),
                    "Supplier Balances" to CurrencyFormatter.format(state.totalSupplierBalances, sym)
                ),
                listOf("Account", "Type", "Balance"),
                state.debtors.map { listOf(it.name, "Customer Debt", CurrencyFormatter.format(it.outstandingBalance, sym)) } +
                    state.payableSuppliers.map { listOf(it.supplierName, "Supplier Payable", CurrencyFormatter.format(it.balanceOwed, sym)) }
            )
            ReportTab.PAYMENTS_STAFF -> Triple(
                summary,
                listOf("Cashier", "Sales Count", "Revenue", "Gross Profit"),
                state.cashierPerformance.map { listOf(it.cashierName, it.txCount.toString(), CurrencyFormatter.format(it.revenue, sym), CurrencyFormatter.format(it.profit, sym)) }
            )
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            scope.launch {
                val (summary, headers, rows) = buildExportSpec()
                PdfAndCsvExportUtil.writeReportPdfToUri(
                    context, uri,
                    "ShopScan POS - ${activeTab.label} Report",
                    "${DateTimeFormatterUtil.formatDate(state.startMillis)} to ${DateTimeFormatterUtil.formatDate(state.endMillis)}",
                    summary, headers, rows, state.settings
                )
                snackbarHostState.showSnackbar("Report PDF saved")
            }
        }
    }

    val saveCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                val (_, headers, rows) = buildExportSpec()
                PdfAndCsvExportUtil.writeCsvToUri(context, uri, headers, rows)
                snackbarHostState.showSnackbar("Report CSV exported")
            }
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Reports & Analytics", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "${DateTimeFormatterUtil.formatDate(state.startMillis, state.settings.dateFormat)} – ${DateTimeFormatterUtil.formatDate(state.endMillis, state.settings.dateFormat)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { showDatePicker = true }) {
                        Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Range")
                    }
                }
            }

            item {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReportPeriodPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = state.preset == preset,
                            onClick = {
                                if (preset == ReportPeriodPreset.CUSTOM) showDatePicker = true
                                else viewModel.selectPreset(preset)
                            },
                            label = { Text(preset.label) }
                        )
                    }
                }
            }

            item {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReportTab.entries.forEach { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }

            // Export Actions
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { savePdfLauncher.launch("ShopScan_${activeTab.name}.pdf") }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save PDF")
                    }
                    OutlinedButton(onClick = { saveCsvLauncher.launch("ShopScan_${activeTab.name}.csv") }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save CSV")
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val (summary, headers, rows) = buildExportSpec()
                                val file = PdfAndCsvExportUtil.generateReportPdfFile(
                                    context,
                                    "ShopScan - ${activeTab.label}",
                                    "${DateTimeFormatterUtil.formatDate(state.startMillis)} to ${DateTimeFormatterUtil.formatDate(state.endMillis)}",
                                    summary, headers, rows, state.settings
                                )
                                PdfAndCsvExportUtil.shareFile(context, file, "application/pdf", "Share Report")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                }
            }

            when (activeTab) {
                ReportTab.SALES_PNL -> {
                    item {
                        DualBarChartCard(
                            title = "Financial Performance Breakdown",
                            points = state.chartPoints,
                            primaryLabel = "Amount",
                            secondaryLabel = "Gross Profit"
                        )
                    }
                    item {
                        ReportSectionCard("Profit & Loss Statement") {
                            ReportLine("Transactions Completed", state.salesCount.toString())
                            ReportLine("Gross Sales Revenue", CurrencyFormatter.format(state.grossSalesRevenue, sym))
                            ReportLine("Refunds Processed", "-${CurrencyFormatter.format(state.refundsTotal, sym)}")
                            ReportLine("Net Sales Revenue", CurrencyFormatter.format(state.netSalesRevenue, sym), bold = true)
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            ReportLine("Cost of Goods Sold (Cost Basis)", "-${CurrencyFormatter.format(state.costOfGoodsSold, sym)}")
                            ReportLine("Estimated Gross Profit", CurrencyFormatter.format(state.grossProfit, sym), bold = true)
                            ReportLine("Recorded Operating Expenses", "-${CurrencyFormatter.format(state.totalExpenses, sym)}")
                            HorizontalDivider(Modifier.padding(vertical = 4.dp))
                            ReportLine("Net Operating Profit", CurrencyFormatter.format(state.netOperatingProfit, sym), bold = true)
                        }
                    }
                }
                ReportTab.PRODUCTS -> {
                    item {
                        ReportSectionCard("Best-Selling Products (${state.bestSelling.size})") {
                            if (state.bestSelling.isEmpty()) Text("No sales in selected period.", style = MaterialTheme.typography.bodySmall)
                            state.bestSelling.take(15).forEach { row ->
                                ReportLine(
                                    "${row.productName} (${CurrencyFormatter.formatQuantity(row.qtySold)})",
                                    "${CurrencyFormatter.format(row.revenue, sym)} | P: ${CurrencyFormatter.formatCompact(row.profit, sym)}"
                                )
                            }
                        }
                    }
                    item {
                        ReportSectionCard("Slow-Moving Stock (0 sold in period)") {
                            if (state.slowMoving.isEmpty()) Text("All in-stock items have recorded sales.", style = MaterialTheme.typography.bodySmall)
                            state.slowMoving.take(15).forEach { p ->
                                ReportLine(p.name, "${CurrencyFormatter.formatQuantity(p.currentStock)} ${p.baseUnit}")
                            }
                        }
                    }
                }
                ReportTab.INVENTORY -> {
                    item {
                        ReportSectionCard("Inventory Valuation Report") {
                            ReportLine("Total Stock Value (at Cost)", CurrencyFormatter.format(state.inventoryCostValuation, sym), bold = true)
                            ReportLine("Total Stock Value (at Retail)", CurrencyFormatter.format(state.inventoryRetailValuation, sym), bold = true)
                            ReportLine("Potential Gross Margin", CurrencyFormatter.format(state.inventoryRetailValuation - state.inventoryCostValuation, sym))
                        }
                    }
                    item {
                        ReportSectionCard("Out-of-Stock Products (${state.outOfStockProducts.size})") {
                            if (state.outOfStockProducts.isEmpty()) Text("No out-of-stock products.", style = MaterialTheme.typography.bodySmall)
                            state.outOfStockProducts.forEach { p -> ReportLine(p.name, "0 ${p.baseUnit}") }
                        }
                    }
                    item {
                        ReportSectionCard("Low-Stock Products (${state.lowStockProducts.size})") {
                            if (state.lowStockProducts.isEmpty()) Text("No low-stock products.", style = MaterialTheme.typography.bodySmall)
                            state.lowStockProducts.forEach { p ->
                                ReportLine(p.name, "${CurrencyFormatter.formatQuantity(p.currentStock)} / min ${CurrencyFormatter.formatQuantity(p.minStock)}")
                            }
                        }
                    }
                }
                ReportTab.PURCHASES_EXPENSES -> {
                    item {
                        ReportSectionCard("Purchase & Expense Summary") {
                            ReportLine("Total Purchases in Period", CurrencyFormatter.format(state.totalPurchases, sym), bold = true)
                            ReportLine("Total Expenses in Period", CurrencyFormatter.format(state.totalExpenses, sym), bold = true)
                        }
                    }
                    item {
                        ReportSectionCard("Expenses by Category") {
                            if (state.expensesByCategory.isEmpty()) Text("No expenses in selected period.", style = MaterialTheme.typography.bodySmall)
                            state.expensesByCategory.forEach { (cat, amt) ->
                                ReportLine(cat, CurrencyFormatter.format(amt, sym))
                            }
                        }
                    }
                }
                ReportTab.DEBTS_BALANCES -> {
                    item {
                        ReportSectionCard("Customer Debt Report (${CurrencyFormatter.format(state.totalCustomerDebts, sym)})") {
                            if (state.debtors.isEmpty()) Text("No outstanding customer debts.", style = MaterialTheme.typography.bodySmall)
                            state.debtors.forEach { c -> ReportLine(c.name, CurrencyFormatter.format(c.outstandingBalance, sym)) }
                        }
                    }
                    item {
                        ReportSectionCard("Supplier Balance Report (${CurrencyFormatter.format(state.totalSupplierBalances, sym)})") {
                            if (state.payableSuppliers.isEmpty()) Text("No unpaid supplier balances.", style = MaterialTheme.typography.bodySmall)
                            state.payableSuppliers.forEach { s -> ReportLine(s.supplierName, CurrencyFormatter.format(s.balanceOwed, sym)) }
                        }
                    }
                }
                ReportTab.PAYMENTS_STAFF -> {
                    item {
                        ReportSectionCard("Payment Method Report") {
                            if (state.paymentBreakdown.isEmpty()) Text("No payments in selected period.", style = MaterialTheme.typography.bodySmall)
                            state.paymentBreakdown.forEach { (method, total) ->
                                ReportLine(method, CurrencyFormatter.format(total, sym))
                            }
                        }
                    }
                    item {
                        ReportSectionCard("Cashier Performance Report") {
                            if (state.cashierPerformance.isEmpty()) Text("No cashier sales in selected period.", style = MaterialTheme.typography.bodySmall)
                            state.cashierPerformance.forEach { row ->
                                ReportLine("${row.cashierName} (${row.txCount} sales)", CurrencyFormatter.format(row.revenue, sym))
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = state.startMillis,
            initialSelectedEndDateMillis = state.endMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val s = pickerState.selectedStartDateMillis ?: state.startMillis
                        val e = (pickerState.selectedEndDateMillis ?: s) + 86_399_999L
                        viewModel.setCustomRange(s, e)
                        showDatePicker = false
                    }
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DateRangePicker(state = pickerState, modifier = Modifier.height(420.dp))
        }
    }
}

@Composable
private fun ReportSectionCard(title: String, content: @Composable () -> Unit) {
    val ext = LocalShopScanColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun ReportLine(label: String, value: String, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Text(
            value,
            style = (if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium).copy(fontFamily = JetBrainsMono),
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
        )
    }
}
