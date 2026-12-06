package com.example.ui.navigation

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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.database.entities.UserEntity
import com.example.ui.theme.LocalShopScanColors

private data class MoreMenuItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
fun MoreMenuScreen(
    currentUser: UserEntity,
    businessName: String,
    onCustomers: () -> Unit,
    onSuppliers: () -> Unit,
    onPurchases: () -> Unit,
    onExpenses: () -> Unit,
    onSalesHistory: () -> Unit,
    onStaff: () -> Unit,
    onStockAdjustments: () -> Unit,
    onSettings: () -> Unit,
    onBackupRestore: () -> Unit,
    onLogout: () -> Unit
) {
    val ext = LocalShopScanColors.current
    val items = listOf(
        MoreMenuItem("Customers", "Profiles & credit ledger", Icons.Default.People, MaterialTheme.colorScheme.primary, "more_customers", onCustomers),
        MoreMenuItem("Suppliers", "Vendors & balances", Icons.Default.LocalShipping, ext.brandNavy, "more_suppliers", onSuppliers),
        MoreMenuItem("Purchases", "Receive stock deliveries", Icons.Default.Inventory, MaterialTheme.colorScheme.primary, "more_purchases", onPurchases),
        MoreMenuItem("Expenses", "Operating cost logs", Icons.Default.Payments, ext.warningAmber, "more_expenses", onExpenses),
        MoreMenuItem("Sales History", "Receipts & refunds", Icons.Default.History, ext.brandNavy, "more_sales_history", onSalesHistory),
        MoreMenuItem("Stock Adjustments", "Damage, expiry & counts", Icons.Default.Tune, ext.warningAmber, "more_stock_adjustments", onStockAdjustments),
        MoreMenuItem("Staff & Audit", "Accounts & permissions", Icons.Default.AdminPanelSettings, ext.brandNavy, "more_staff", onStaff),
        MoreMenuItem("Settings", "Store, tax & printer", Icons.Default.Settings, MaterialTheme.colorScheme.primary, "more_settings", onSettings),
        MoreMenuItem("Backup & Restore", "Encrypted local archive", Icons.Default.Backup, MaterialTheme.colorScheme.primary, "more_backup", onBackupRestore)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, ext.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(businessName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "${currentUser.fullName} (@${currentUser.username}) • ${currentUser.role}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = onLogout, modifier = Modifier.testTag("logout_button")) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sign Out")
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("Store Operations & Tools", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 152.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 84.dp)
        ) {
            items(items) { item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = item.onClick)
                        .testTag(item.testTag),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(item.tint.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(item.icon, contentDescription = item.title, tint = item.tint, modifier = Modifier.size(22.dp))
                        }
                        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
