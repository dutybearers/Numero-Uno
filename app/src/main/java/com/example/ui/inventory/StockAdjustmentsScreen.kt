package com.example.ui.inventory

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.database.entities.StockMovementEntity
import com.example.data.database.entities.UserEntity
import com.example.data.repository.AuthAndSystemRepository
import com.example.data.repository.InventoryRepository
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ManagerAuthorizationDialog
import com.example.ui.components.ShopScanTopBar
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalShopScanColors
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
class StockAdjustmentsViewModel @Inject constructor(
    private val inventoryRepo: InventoryRepository,
    private val authRepo: AuthAndSystemRepository
) : ViewModel() {
    val products: StateFlow<List<ProductEntity>> = inventoryRepo.activeProducts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val movements: StateFlow<List<StockMovementEntity>> = inventoryRepo.allStockMovements
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val settings: StateFlow<BusinessSettingsEntity> = authRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BusinessSettingsEntity())
    val currentUser: StateFlow<UserEntity?> = authRepo.currentUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    fun clearMessage() { _message.value = null }
    fun clearAuthError() { _authError.value = null }

    fun verifyManager(username: String, password: String, onApproved: (UserEntity) -> Unit) {
        viewModelScope.launch {
            _authError.value = null
            authRepo.verifyManagerCredentials(username, password)
                .onSuccess { onApproved(it) }
                .onFailure { _authError.value = it.message ?: "Authorization failed" }
        }
    }

    fun applyAdjustment(
        productId: Long,
        type: String,
        qty: Double,
        reason: String,
        approver: UserEntity?
    ) {
        viewModelScope.launch {
            inventoryRepo.adjustStock(productId, type, qty, reason, approver ?: currentUser.value)
                .onSuccess { _message.value = "Stock adjusted. New balance: ${CurrencyFormatter.formatQuantity(it)}" }
                .onFailure { _message.value = it.message ?: "Adjustment failed" }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockAdjustmentsScreen(
    preselectedProductId: Long?,
    onBack: () -> Unit,
    viewModel: StockAdjustmentsViewModel = hiltViewModel()
) {
    val products by viewModel.products.collectAsStateWithLifecycle()
    val movements by viewModel.movements.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val msg by viewModel.message.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val ext = LocalShopScanColors.current

    var selectedProduct by remember(products, preselectedProductId) {
        mutableStateOf(
            products.firstOrNull { it.id == preselectedProductId } ?: products.firstOrNull()
        )
    }
    var productExpanded by remember { mutableStateOf(false) }
    var adjustmentType by remember { mutableStateOf("ADJUSTMENT_ADD") }
    var qtyInput by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var pendingAuthAction by remember { mutableStateOf<((UserEntity) -> Unit)?>(null) }

    LaunchedEffect(msg) {
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg!!)
            viewModel.clearMessage()
        }
    }

    val adjustmentTypes = listOf(
        "ADJUSTMENT_ADD" to "Add Stock",
        "ADJUSTMENT_DAMAGE" to "Damaged",
        "ADJUSTMENT_EXPIRED" to "Expired",
        "ADJUSTMENT_MISSING" to "Missing",
        "ADJUSTMENT_COUNT" to "Stock Count"
    )

    Scaffold(
        topBar = { ShopScanTopBar(title = "Stock Adjustments & Movements", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, ext.cardBorder)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("New Stock Adjustment", style = MaterialTheme.typography.titleMedium)

                        if (products.isEmpty()) {
                            Text("Add products to Inventory first before adjusting stock.", style = MaterialTheme.typography.bodyMedium)
                        } else {
                            ExposedDropdownMenuBox(expanded = productExpanded, onExpandedChange = { productExpanded = !productExpanded }) {
                                OutlinedTextField(
                                    value = selectedProduct?.let { "${it.name} (${CurrencyFormatter.formatQuantity(it.currentStock)} ${it.baseUnit})" } ?: "Select Product",
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Product") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(productExpanded) },
                                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                                )
                                ExposedDropdownMenu(expanded = productExpanded, onDismissRequest = { productExpanded = false }) {
                                    products.forEach { p ->
                                        DropdownMenuItem(
                                            text = { Text("${p.name} (${CurrencyFormatter.formatQuantity(p.currentStock)} ${p.baseUnit})") },
                                            onClick = { selectedProduct = p; productExpanded = false }
                                        )
                                    }
                                }
                            }

                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                adjustmentTypes.forEach { (key, label) ->
                                    FilterChip(
                                        selected = adjustmentType == key,
                                        onClick = { adjustmentType = key },
                                        label = { Text(label) }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = qtyInput,
                                onValueChange = { qtyInput = it },
                                label = {
                                    Text(if (adjustmentType == "ADJUSTMENT_COUNT") "New Counted Total Quantity" else "Quantity")
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = reason,
                                onValueChange = { reason = it },
                                label = { Text("Mandatory Reason (e.g., Damaged in transit, Audit count)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Button(
                                onClick = {
                                    val prod = selectedProduct ?: return@Button
                                    val q = qtyInput.toDoubleOrNull() ?: -1.0
                                    if (q < 0.0 || reason.isBlank()) return@Button

                                    val authorized = currentUser?.canAdjustStock == true ||
                                        currentUser?.role == ShopConstants.ROLE_ADMIN ||
                                        currentUser?.role == ShopConstants.ROLE_MANAGER
                                    if (authorized) {
                                        viewModel.applyAdjustment(prod.id, adjustmentType, q, reason, currentUser)
                                        qtyInput = ""
                                        reason = ""
                                    } else {
                                        pendingAuthAction = { approver ->
                                            viewModel.applyAdjustment(prod.id, adjustmentType, q, reason, approver)
                                            qtyInput = ""
                                            reason = ""
                                        }
                                    }
                                },
                                enabled = selectedProduct != null && (qtyInput.toDoubleOrNull() ?: -1.0) >= 0.0 && reason.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Apply Stock Adjustment")
                            }
                        }
                    }
                }
            }

            item {
                Text("Complete Stock Movement Audit (${movements.size})", style = MaterialTheme.typography.titleMedium)
            }

            if (movements.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.Tune,
                        title = "No Stock Movements",
                        message = "Every sale, purchase, refund, and manual adjustment is recorded here."
                    )
                }
            } else {
                items(movements, key = { it.id }) { mv ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(mv.productName, style = MaterialTheme.typography.titleSmall)
                                Text("${mv.movementType.replace("_", " ")} • ${mv.reason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${mv.userName} • ${DateTimeFormatterUtil.formatDateTime(mv.createdAt, settings.dateFormat, settings.timeFormat)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                val sign = if (mv.quantityDelta >= 0) "+" else ""
                                Text(
                                    "$sign${CurrencyFormatter.formatQuantity(mv.quantityDelta)}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                    color = if (mv.quantityDelta >= 0) ext.profitGreen else ext.dangerRed,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Prev ${CurrencyFormatter.formatQuantity(mv.previousQty)} -> ${CurrencyFormatter.formatQuantity(mv.newQty)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingAuthAction != null) {
        ManagerAuthorizationDialog(
            actionDescription = "Stock adjustments require Owner or Manager approval.",
            errorMessage = authError,
            onAuthorize = { u, p ->
                viewModel.verifyManager(u, p) { approver ->
                    val action = pendingAuthAction
                    pendingAuthAction = null
                    action?.invoke(approver)
                }
            },
            onDismiss = {
                viewModel.clearAuthError()
                pendingAuthAction = null
            }
        )
    }
}
