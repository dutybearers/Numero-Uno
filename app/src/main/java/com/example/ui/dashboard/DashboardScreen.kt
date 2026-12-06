package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CreditScore
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.DualBarChartCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KpiMetricCard
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalShopScanColors
import com.example.utils.CurrencyFormatter
import com.example.utils.DateTimeFormatterUtil
import com.example.utils.ShopConstants

@Composable
fun DashboardScreen(
    onNewSale: () -> Unit,
    onAddProduct: () -> Unit,
    onScanBarcode: () -> Unit,
    onViewInventory: () -> Unit,
    onRecordExpense: () -> Unit,
    onViewReports: () -> Unit,
    onOpenReceipt: (Long) -> Unit,
    onOpenProduct: (Long) -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sym = state.settings.currencySymbol
    val ext = LocalShopScanColors.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Branded Store Overview Hero Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = ext.brandNavy)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_pos_hero_banner_1796562886398),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.22f,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xE60D1931), Color(0xAA064E3B))
                                )
                            )
                    )
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.settings.businessName,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${state.currentUser?.fullName ?: "Staff"} • ${state.currentUser?.role ?: "USER"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color(0x3310B981)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.CloudOff,
                                        contentDescription = "Offline Active",
                                        tint = Color(0xFF6EE7B7),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "OFFLINE READY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF6EE7B7)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Today's Total Sales",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFCBD5E1)
                        )
                        Text(
                            text = CurrencyFormatter.format(state.todaySalesRevenue, sym),
                            style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMono),
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            HeroSubStat(
                                label = "Gross Profit",
                                value = CurrencyFormatter.formatCompact(state.todayGrossProfit, sym),
                                valueColor = Color(0xFF6EE7B7),
                                modifier = Modifier.weight(1f)
                            )
                            HeroSubStat(
                                label = "Expenses",
                                value = CurrencyFormatter.formatCompact(state.todayExpenses, sym),
                                valueColor = Color(0xFFFCD34D),
                                modifier = Modifier.weight(1f)
                            )
                            HeroSubStat(
                                label = "Net Profit",
                                value = CurrencyFormatter.formatCompact(state.todayNetProfit, sym),
                                valueColor = if (state.todayNetProfit >= 0) Color(0xFF34D399) else Color(0xFFFCA5A5),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Quick Actions (All 6 requested)
        item {
            Text("Quick Actions", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile("New Sale", Icons.Default.PointOfSale, MaterialTheme.colorScheme.primary, onNewSale, Modifier.weight(1f).testTag("qa_new_sale"))
                    QuickActionTile("Add Product", Icons.Default.AddBox, ext.brandNavy, onAddProduct, Modifier.weight(1f).testTag("qa_add_product"))
                    QuickActionTile("Scan Barcode", Icons.Default.QrCodeScanner, MaterialTheme.colorScheme.primary, onScanBarcode, Modifier.weight(1f).testTag("qa_scan_barcode"))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile("Inventory", Icons.Default.Inventory2, ext.brandNavy, onViewInventory, Modifier.weight(1f).testTag("qa_inventory"))
                    QuickActionTile("Expense", Icons.Default.Payments, ext.warningAmber, onRecordExpense, Modifier.weight(1f).testTag("qa_expense"))
                    QuickActionTile("Reports", Icons.Default.Assessment, MaterialTheme.colorScheme.primary, onViewReports, Modifier.weight(1f).testTag("qa_reports"))
                }
            }
        }

        // Business Metrics Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        label = "Transactions Today",
                        value = state.todayTransactionCount.toString(),
                        icon = Icons.Default.ReceiptLong,
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = "Cash Available",
                        value = CurrencyFormatter.formatCompact(state.cashAvailable, sym),
                        icon = Icons.Default.AccountBalanceWallet,
                        accentColor = ext.profitGreen,
                        subtitle = "From cash ledger",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        label = "Inventory Value",
                        value = CurrencyFormatter.formatCompact(state.inventoryCostValue, sym),
                        icon = Icons.Default.Inventory2,
                        accentColor = ext.brandNavy,
                        subtitle = "${state.totalProductsCount} products",
                        onClick = onViewInventory,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = "Customer Debts",
                        value = CurrencyFormatter.formatCompact(state.outstandingCustomerDebts, sym),
                        icon = Icons.Default.CreditScore,
                        accentColor = if (state.outstandingCustomerDebts > 0) ext.warningAmber else ext.profitGreen,
                        subtitle = "Outstanding receivables",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        label = "Low Stock Items",
                        value = state.lowStockProducts.size.toString(),
                        icon = Icons.Default.WarningAmber,
                        accentColor = ext.warningAmber,
                        onClick = onViewInventory,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = "Out of Stock",
                        value = state.outOfStockProducts.size.toString(),
                        icon = Icons.Default.TrendingUp,
                        accentColor = ext.dangerRed,
                        onClick = onViewInventory,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Sales Overview / Weekly / Monthly Chart
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.chartPeriod == DashboardChartPeriod.DAILY,
                        onClick = { viewModel.selectChartPeriod(DashboardChartPeriod.DAILY) },
                        label = { Text("Today") }
                    )
                    FilterChip(
                        selected = state.chartPeriod == DashboardChartPeriod.WEEKLY,
                        onClick = { viewModel.selectChartPeriod(DashboardChartPeriod.WEEKLY) },
                        label = { Text("Weekly") }
                    )
                    FilterChip(
                        selected = state.chartPeriod == DashboardChartPeriod.MONTHLY,
                        onClick = { viewModel.selectChartPeriod(DashboardChartPeriod.MONTHLY) },
                        label = { Text("Monthly") }
                    )
                }
                DualBarChartCard(
                    title = when (state.chartPeriod) {
                        DashboardChartPeriod.DAILY -> "Today's Sales vs Est. Profit"
                        DashboardChartPeriod.WEEKLY -> "7-Day Sales vs Est. Profit"
                        DashboardChartPeriod.MONTHLY -> "6-Month Sales vs Est. Profit"
                    },
                    points = state.chartPoints,
                    primaryLabel = "Sales",
                    secondaryLabel = "Gross Profit"
                )
            }
        }

        // Low Stock & Out-of-Stock Alerts
        if (state.outOfStockProducts.isNotEmpty() || state.lowStockProducts.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Stock Alerts", style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = onViewInventory) { Text("Manage") }
                        }
                        (state.outOfStockProducts + state.lowStockProducts).take(5).forEach { prod ->
                            val isOut = prod.currentStock <= 0.0
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOpenProduct(prod.id) }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prod.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "Min level: ${CurrencyFormatter.formatQuantity(prod.minStock)} ${prod.baseUnit}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isOut) ext.dangerContainer else ext.warningContainer
                                ) {
                                    Text(
                                        text = if (isOut) "OUT OF STOCK" else "${CurrencyFormatter.formatQuantity(prod.currentStock)} left",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isOut) ext.dangerRed else ext.warningAmber,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Transactions
        item {
            Text("Recent Transactions", style = MaterialTheme.typography.titleMedium)
        }

        if (state.recentSales.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.ReceiptLong,
                    title = "No Sales Recorded Yet",
                    message = "Tap New Sale to process your first offline POS checkout and generate a digital receipt.",
                    actionLabel = "Start New Sale",
                    onAction = onNewSale
                )
            }
        } else {
            items(state.recentSales.size) { index ->
                val sale = state.recentSales[index]
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenReceipt(sale.id) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                sale.receiptNumber,
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono)
                            )
                            Text(
                                "${sale.customerName} • ${ShopConstants.paymentMethodLabel(sale.paymentMethod)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                DateTimeFormatterUtil.formatDateTime(sale.createdAt, state.settings.dateFormat, state.settings.timeFormat),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                CurrencyFormatter.format(sale.totalAmount, sym),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (sale.status != "COMPLETED") {
                                Text(
                                    sale.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.warningAmber
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun HeroSubStat(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF94A3B8), maxLines = 1)
        Text(
            value,
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
            color = valueColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalShopScanColors.current
    Surface(
        onClick = onClick,
        modifier = modifier.minimumInteractiveComponentSize(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.cardBorder),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
            }
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
