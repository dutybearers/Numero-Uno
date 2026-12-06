package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.UserEntity
import com.example.ui.backup.BackupRestoreScreen
import com.example.ui.barcode.BarcodeScannerScreen
import com.example.ui.barcode.ScannerMode
import com.example.ui.components.EmptyStateCard
import com.example.ui.customers.CustomerDetailScreen
import com.example.ui.customers.CustomersScreen
import com.example.ui.customers.SupplierDetailScreen
import com.example.ui.customers.SuppliersScreen
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.expenses.ExpensesScreen
import com.example.ui.inventory.AddEditProductScreen
import com.example.ui.inventory.InventoryListScreen
import com.example.ui.inventory.ProductDetailScreen
import com.example.ui.inventory.StockAdjustmentsScreen
import com.example.ui.pos.PosScreen
import com.example.ui.purchases.PurchasesScreen
import com.example.ui.receipts.ReceiptScreen
import com.example.ui.reports.ReportsScreen
import com.example.ui.sales.SalesHistoryScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.staff.StaffManagementScreen
import com.example.utils.ShopConstants
import kotlinx.serialization.Serializable

@Serializable data object DashboardRoute
@Serializable data object PosRoute
@Serializable data object InventoryRoute
@Serializable data object ReportsRoute
@Serializable data object MoreRoute

@Serializable data class BarcodeScannerRoute(val target: String = "LOOKUP") // LOOKUP, POS, FORM
@Serializable data class AddEditProductRoute(val productId: Long = 0L, val initialBarcode: String = "")
@Serializable data class ProductDetailRoute(val productId: Long)
@Serializable data class ReceiptRoute(val saleId: Long)
@Serializable data object SalesHistoryRoute
@Serializable data object CustomersRoute
@Serializable data class CustomerDetailRoute(val customerId: Long)
@Serializable data object SuppliersRoute
@Serializable data class SupplierDetailRoute(val supplierId: Long)
@Serializable data object PurchasesRoute
@Serializable data class StockAdjustmentsRoute(val productId: Long = 0L)
@Serializable data object ExpensesRoute
@Serializable data object StaffRoute
@Serializable data object SettingsRoute
@Serializable data object BackupRestoreRoute

private data class BottomNavTab(
    val label: String,
    val route: Any,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun ShopScanMainScaffold(
    currentUser: UserEntity,
    settings: BusinessSettingsEntity,
    onLogout: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination

    var scannedProductForPos by remember { mutableStateOf<Long?>(null) }
    var scannedBarcodeForForm by remember { mutableStateOf<String?>(null) }

    val bottomTabs = remember {
        listOf(
            BottomNavTab("Dashboard", DashboardRoute, Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
            BottomNavTab("POS", PosRoute, Icons.Filled.PointOfSale, Icons.Outlined.PointOfSale, "nav_pos"),
            BottomNavTab("Inventory", InventoryRoute, Icons.Filled.Inventory2, Icons.Outlined.Inventory2, "nav_inventory"),
            BottomNavTab("Reports", ReportsRoute, Icons.Filled.Assessment, Icons.Outlined.Assessment, "nav_reports"),
            BottomNavTab("More", MoreRoute, Icons.Filled.MoreHoriz, Icons.Outlined.MoreHoriz, "nav_more")
        )
    }

    val isTopLevel = destination?.hasRoute<DashboardRoute>() == true ||
        destination?.hasRoute<PosRoute>() == true ||
        destination?.hasRoute<InventoryRoute>() == true ||
        destination?.hasRoute<ReportsRoute>() == true ||
        destination?.hasRoute<MoreRoute>() == true

    val showGlobalScanFab = destination?.hasRoute<DashboardRoute>() == true ||
        destination?.hasRoute<ReportsRoute>() == true ||
        destination?.hasRoute<MoreRoute>() == true

    fun navigateTopTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (isTopLevel) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    bottomTabs.forEach { tab ->
                        val selected = when (tab.route) {
                            DashboardRoute -> destination?.hasRoute<DashboardRoute>() == true
                            PosRoute -> destination?.hasRoute<PosRoute>() == true
                            InventoryRoute -> destination?.hasRoute<InventoryRoute>() == true
                            ReportsRoute -> destination?.hasRoute<ReportsRoute>() == true
                            MoreRoute -> destination?.hasRoute<MoreRoute>() == true
                            else -> false
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTopTab(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (showGlobalScanFab) {
                FloatingActionButton(
                    onClick = { navController.navigate(BarcodeScannerRoute("LOOKUP")) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("global_scan_fab")
                ) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan Barcode")
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            NavHost(navController = navController, startDestination = DashboardRoute) {
                composable<DashboardRoute> {
                    DashboardScreen(
                        onNewSale = { navigateTopTab(PosRoute) },
                        onAddProduct = { navController.navigate(AddEditProductRoute()) },
                        onScanBarcode = { navController.navigate(BarcodeScannerRoute("LOOKUP")) },
                        onViewInventory = { navigateTopTab(InventoryRoute) },
                        onRecordExpense = { navController.navigate(ExpensesRoute) },
                        onViewReports = { navigateTopTab(ReportsRoute) },
                        onOpenReceipt = { saleId -> navController.navigate(ReceiptRoute(saleId)) },
                        onOpenProduct = { prodId -> navController.navigate(ProductDetailRoute(prodId)) }
                    )
                }

                composable<PosRoute> {
                    PosScreen(
                        scannedProductIdToAdd = scannedProductForPos,
                        onConsumeScannedProduct = { scannedProductForPos = null },
                        onScanBarcode = { navController.navigate(BarcodeScannerRoute("POS")) },
                        onSaleCompleted = { saleId -> navController.navigate(ReceiptRoute(saleId)) }
                    )
                }

                composable<InventoryRoute> {
                    InventoryListScreen(
                        onScanBarcode = { navController.navigate(BarcodeScannerRoute("LOOKUP")) },
                        onAddProduct = { navController.navigate(AddEditProductRoute()) },
                        onProductClick = { id -> navController.navigate(ProductDetailRoute(id)) },
                        onStockAdjustClick = { navController.navigate(StockAdjustmentsRoute()) }
                    )
                }

                composable<ReportsRoute> {
                    val canView = currentUser.canViewReports ||
                        currentUser.role == ShopConstants.ROLE_ADMIN ||
                        currentUser.role == ShopConstants.ROLE_MANAGER
                    if (canView) {
                        ReportsScreen()
                    } else {
                        Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                            EmptyStateCard(
                                icon = Icons.Default.Assessment,
                                title = "Reports Restricted",
                                message = "Ask the Store Owner or Manager to enable 'View Financial Reports' for your staff account."
                            )
                        }
                    }
                }

                composable<MoreRoute> {
                    MoreMenuScreen(
                        currentUser = currentUser,
                        businessName = settings.businessName,
                        onCustomers = { navController.navigate(CustomersRoute) },
                        onSuppliers = { navController.navigate(SuppliersRoute) },
                        onPurchases = { navController.navigate(PurchasesRoute) },
                        onExpenses = { navController.navigate(ExpensesRoute) },
                        onSalesHistory = { navController.navigate(SalesHistoryRoute) },
                        onStaff = { navController.navigate(StaffRoute) },
                        onStockAdjustments = { navController.navigate(StockAdjustmentsRoute()) },
                        onSettings = { navController.navigate(SettingsRoute) },
                        onBackupRestore = { navController.navigate(BackupRestoreRoute) },
                        onLogout = onLogout
                    )
                }

                composable<BarcodeScannerRoute> { entry ->
                    val route = entry.toRoute<BarcodeScannerRoute>()
                    val mode = if (route.target == "FORM") ScannerMode.CAPTURE_FOR_FORM else ScannerMode.LOOKUP_OR_POS
                    BarcodeScannerScreen(
                        mode = mode,
                        onBarcodeCapturedForForm = { code ->
                            scannedBarcodeForForm = code
                            navController.popBackStack()
                        },
                        onExistingProductFound = { product ->
                            if (route.target == "POS") {
                                scannedProductForPos = product.id
                                navController.popBackStack()
                            } else {
                                navController.popBackStack()
                                navController.navigate(ProductDetailRoute(product.id))
                            }
                        },
                        onAddNewProductWithBarcode = { code ->
                            navController.popBackStack()
                            navController.navigate(AddEditProductRoute(productId = 0L, initialBarcode = code))
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AddEditProductRoute> { entry ->
                    val route = entry.toRoute<AddEditProductRoute>()
                    AddEditProductScreen(
                        productId = route.productId.takeIf { it > 0L },
                        initialBarcode = route.initialBarcode.takeIf { it.isNotBlank() },
                        onScanBarcodeForField = { navController.navigate(BarcodeScannerRoute("FORM")) },
                        scannedBarcodeResult = scannedBarcodeForForm,
                        onConsumeScannedBarcode = { scannedBarcodeForForm = null },
                        onSaved = { navController.popBackStack() },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<ProductDetailRoute> { entry ->
                    val route = entry.toRoute<ProductDetailRoute>()
                    ProductDetailScreen(
                        productId = route.productId,
                        onBack = { navController.popBackStack() },
                        onEdit = { id -> navController.navigate(AddEditProductRoute(productId = id)) },
                        onAdjustStock = { id -> navController.navigate(StockAdjustmentsRoute(productId = id)) }
                    )
                }

                composable<ReceiptRoute> { entry ->
                    val route = entry.toRoute<ReceiptRoute>()
                    ReceiptScreen(
                        saleId = route.saleId,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<SalesHistoryRoute> {
                    SalesHistoryScreen(
                        onBack = { navController.popBackStack() },
                        onOpenReceipt = { id -> navController.navigate(ReceiptRoute(id)) }
                    )
                }

                composable<CustomersRoute> {
                    CustomersScreen(
                        onBack = { navController.popBackStack() },
                        onOpenCustomerDetail = { id -> navController.navigate(CustomerDetailRoute(id)) }
                    )
                }

                composable<CustomerDetailRoute> { entry ->
                    val route = entry.toRoute<CustomerDetailRoute>()
                    CustomerDetailScreen(
                        customerId = route.customerId,
                        onBack = { navController.popBackStack() },
                        onOpenReceipt = { id -> navController.navigate(ReceiptRoute(id)) }
                    )
                }

                composable<SuppliersRoute> {
                    SuppliersScreen(
                        onBack = { navController.popBackStack() },
                        onOpenSupplierDetail = { id -> navController.navigate(SupplierDetailRoute(id)) }
                    )
                }

                composable<SupplierDetailRoute> { entry ->
                    val route = entry.toRoute<SupplierDetailRoute>()
                    SupplierDetailScreen(
                        supplierId = route.supplierId,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<PurchasesRoute> {
                    PurchasesScreen(onBack = { navController.popBackStack() })
                }

                composable<StockAdjustmentsRoute> { entry ->
                    val route = entry.toRoute<StockAdjustmentsRoute>()
                    StockAdjustmentsScreen(
                        preselectedProductId = route.productId.takeIf { it > 0L },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<ExpensesRoute> {
                    ExpensesScreen(onBack = { navController.popBackStack() })
                }

                composable<StaffRoute> {
                    StaffManagementScreen(onBack = { navController.popBackStack() })
                }

                composable<SettingsRoute> {
                    SettingsScreen(onBack = { navController.popBackStack() })
                }

                composable<BackupRestoreRoute> {
                    BackupRestoreScreen(onBack = { navController.popBackStack() })
                }
            }
        }
    }
}
