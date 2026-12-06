package com.example.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.dao.SaleWithDetails
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.database.entities.SaleEntity
import com.example.data.database.entities.UserEntity
import com.example.data.repository.AuthAndSystemRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.LedgerRepository
import com.example.data.repository.SalesRepository
import com.example.ui.components.ChartBarPoint
import com.example.utils.DateTimeFormatterUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

enum class DashboardChartPeriod { DAILY, WEEKLY, MONTHLY }

data class DashboardUiState(
    val currentUser: UserEntity? = null,
    val settings: BusinessSettingsEntity = BusinessSettingsEntity(),
    val todaySalesRevenue: Double = 0.0,
    val todayGrossProfit: Double = 0.0,
    val todayExpenses: Double = 0.0,
    val todayNetProfit: Double = 0.0,
    val todayTransactionCount: Int = 0,
    val totalProductsCount: Int = 0,
    val inventoryCostValue: Double = 0.0,
    val inventoryRetailValue: Double = 0.0,
    val lowStockProducts: List<ProductEntity> = emptyList(),
    val outOfStockProducts: List<ProductEntity> = emptyList(),
    val outstandingCustomerDebts: Double = 0.0,
    val cashAvailable: Double = 0.0,
    val recentSales: List<SaleEntity> = emptyList(),
    val chartPeriod: DashboardChartPeriod = DashboardChartPeriod.WEEKLY,
    val chartPoints: List<ChartBarPoint> = emptyList()
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    authRepo: AuthAndSystemRepository,
    inventoryRepo: InventoryRepository,
    salesRepo: SalesRepository,
    ledgerRepo: LedgerRepository
) : ViewModel() {

    private val _chartPeriod = MutableStateFlow(DashboardChartPeriod.WEEKLY)
    val chartPeriod: StateFlow<DashboardChartPeriod> = _chartPeriod.asStateFlow()

    fun selectChartPeriod(period: DashboardChartPeriod) {
        _chartPeriod.value = period
    }

    private val baseDataFlow = combine(
        authRepo.currentUser,
        authRepo.settings,
        inventoryRepo.activeProducts,
        salesRepo.allSales,
        ledgerRepo.allExpenses
    ) { user, settings, products, allSales, allExpenses ->
        BaseData(user, settings, products, allSales, allExpenses)
    }

    private val ledgerDataFlow = combine(
        ledgerRepo.totalOutstandingDebts,
        ledgerRepo.allPurchases,
        salesRepo.allRefunds,
        _chartPeriod
    ) { debts, purchases, refunds, period ->
        LedgerMeta(debts, purchases, refunds, period)
    }

    val uiState: StateFlow<DashboardUiState> = combine(baseDataFlow, ledgerDataFlow) { base, meta ->
        val todayStart = DateTimeFormatterUtil.startOfTodayMillis()
        val todayEnd = DateTimeFormatterUtil.endOfTodayMillis()

        val validSales = base.sales.filter { it.sale.status != "VOIDED" }
        val todaySales = validSales.filter { it.sale.createdAt in todayStart..todayEnd }
        val todayRefundTotal = meta.refunds
            .filter { it.refund.createdAt in todayStart..todayEnd }
            .sumOf { it.refund.refundAmount }

        val todayRevenue = (todaySales.sumOf { it.sale.totalAmount } - todayRefundTotal).coerceAtLeast(0.0)
        val todayGrossProfit = todaySales.sumOf { it.sale.estimatedGrossProfit }
        val todayExpenses = base.expenses
            .filter { it.expenseDate in todayStart..todayEnd }
            .sumOf { it.amount }
        val todayNetProfit = todayGrossProfit - todayExpenses

        val lowStock = base.products.filter { it.currentStock > 0.0 && it.currentStock <= it.minStock }
        val outOfStock = base.products.filter { it.currentStock <= 0.0 }

        val invCost = base.products.sumOf { (it.currentStock.coerceAtLeast(0.0)) * it.purchasePrice }
        val invRetail = base.products.sumOf { (it.currentStock.coerceAtLeast(0.0)) * it.sellingPrice }

        // Cash available from recorded CASH transactions across sales, expenses, refunds, and purchases
        val cashSalesIn = validSales.sumOf { detail ->
            val cashPaid = detail.payments.filter { it.method == "CASH" }.sumOf { it.amount }
            (cashPaid - detail.sale.changeDue).coerceAtLeast(0.0)
        }
        val cashExpensesOut = base.expenses.filter { it.paymentMethod == "CASH" }.sumOf { it.amount }
        val cashRefundsOut = meta.refunds.filter { it.refund.refundMethod == "CASH" }.sumOf { it.refund.refundAmount }
        val cashPurchasesOut = meta.purchases.filter { it.purchase.paymentMethod == "CASH" }.sumOf { it.purchase.amountPaid }
        val cashAvailable = cashSalesIn - cashExpensesOut - cashRefundsOut - cashPurchasesOut

        val chartPoints = buildChartPoints(validSales, meta.period)

        DashboardUiState(
            currentUser = base.user,
            settings = base.settings,
            todaySalesRevenue = todayRevenue,
            todayGrossProfit = todayGrossProfit,
            todayExpenses = todayExpenses,
            todayNetProfit = todayNetProfit,
            todayTransactionCount = todaySales.size,
            totalProductsCount = base.products.size,
            inventoryCostValue = invCost,
            inventoryRetailValue = invRetail,
            lowStockProducts = lowStock.sortedBy { it.currentStock },
            outOfStockProducts = outOfStock,
            outstandingCustomerDebts = meta.debts,
            cashAvailable = cashAvailable,
            recentSales = validSales.take(6).map { it.sale },
            chartPeriod = meta.period,
            chartPoints = chartPoints
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    private fun buildChartPoints(
        sales: List<SaleWithDetails>,
        period: DashboardChartPeriod
    ): List<ChartBarPoint> {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        return when (period) {
            DashboardChartPeriod.DAILY -> {
                // Today split into 4 six-hour windows
                val blocks = listOf(0..5, 6..11, 12..17, 18..23)
                val labels = listOf("12a-6a", "6a-12p", "12p-6p", "6p-12a")
                val todaySales = sales.filter {
                    Instant.ofEpochMilli(it.sale.createdAt).atZone(zone).toLocalDate() == today
                }
                blocks.mapIndexed { idx, range ->
                    val matching = todaySales.filter {
                        Instant.ofEpochMilli(it.sale.createdAt).atZone(zone).hour in range
                    }
                    ChartBarPoint(
                        label = labels[idx],
                        primaryValue = matching.sumOf { it.sale.totalAmount },
                        secondaryValue = matching.sumOf { it.sale.estimatedGrossProfit.coerceAtLeast(0.0) }
                    )
                }
            }
            DashboardChartPeriod.WEEKLY -> {
                val fmt = DateTimeFormatter.ofPattern("EEE", Locale.US)
                (6L downTo 0L).map { daysAgo ->
                    val date = today.minusDays(daysAgo)
                    val matching = sales.filter {
                        Instant.ofEpochMilli(it.sale.createdAt).atZone(zone).toLocalDate() == date
                    }
                    ChartBarPoint(
                        label = fmt.format(date),
                        primaryValue = matching.sumOf { it.sale.totalAmount },
                        secondaryValue = matching.sumOf { it.sale.estimatedGrossProfit.coerceAtLeast(0.0) }
                    )
                }
            }
            DashboardChartPeriod.MONTHLY -> {
                val fmt = DateTimeFormatter.ofPattern("MMM", Locale.US)
                (5L downTo 0L).map { monthsAgo ->
                    val targetMonth = today.minusMonths(monthsAgo)
                    val matching = sales.filter {
                        val d = Instant.ofEpochMilli(it.sale.createdAt).atZone(zone).toLocalDate()
                        d.year == targetMonth.year && d.month == targetMonth.month
                    }
                    ChartBarPoint(
                        label = fmt.format(targetMonth),
                        primaryValue = matching.sumOf { it.sale.totalAmount },
                        secondaryValue = matching.sumOf { it.sale.estimatedGrossProfit.coerceAtLeast(0.0) }
                    )
                }
            }
        }
    }

    private data class BaseData(
        val user: UserEntity?,
        val settings: BusinessSettingsEntity,
        val products: List<ProductEntity>,
        val sales: List<SaleWithDetails>,
        val expenses: List<com.example.data.database.entities.ExpenseEntity>
    )

    private data class LedgerMeta(
        val debts: Double,
        val purchases: List<com.example.data.database.dao.PurchaseWithItems>,
        val refunds: List<com.example.data.database.dao.RefundWithItems>,
        val period: DashboardChartPeriod
    )
}
