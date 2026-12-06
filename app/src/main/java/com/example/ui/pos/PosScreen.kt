package com.example.ui.pos

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Discount
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.entities.CustomerEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.repository.PaymentSplitRequest
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ManagerAuthorizationDialog
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.SearchAndScanBar
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalShopScanColors
import com.example.utils.CurrencyFormatter
import com.example.utils.ShopConstants
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    scannedProductIdToAdd: Long?,
    onConsumeScannedProduct: () -> Unit,
    onScanBarcode: () -> Unit,
    onSaleCompleted: (Long) -> Unit,
    viewModel: PosViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val errorMsg by viewModel.errorMessage.collectAsStateWithLifecycle()
    val isCompleting by viewModel.isCompletingSale.collectAsStateWithLifecycle()
    val managerAuthError by viewModel.managerAuthError.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val sym = state.settings.currencySymbol
    val ext = LocalShopScanColors.current

    var showCartSheet by remember { mutableStateOf(false) }
    var showCheckoutDialog by remember { mutableStateOf(false) }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var editingQtyItem by remember { mutableStateOf<PosCartItem?>(null) }
    var editingDiscountItem by remember { mutableStateOf<PosCartItem?>(null) }
    var editingPriceItem by remember { mutableStateOf<PosCartItem?>(null) }
    var pendingPriceOverrideAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showCartDiscountDialog by remember { mutableStateOf(false) }

    LaunchedEffect(scannedProductIdToAdd) {
        if (scannedProductIdToAdd != null && scannedProductIdToAdd > 0L) {
            viewModel.addProductById(scannedProductIdToAdd)
            onConsumeScannedProduct()
        }
    }

    LaunchedEffect(errorMsg) {
        if (!errorMsg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(errorMsg!!)
            viewModel.clearError()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (state.cartItems.isNotEmpty()) {
                Surface(
                    color = ext.brandNavy,
                    contentColor = ext.onBrandNavy,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).clickable { showCartSheet = true }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                BadgedBox(badge = { Badge { Text("${state.cartItems.sumOf { it.quantity }.toInt()}") } }) {
                                    Icon(Icons.Default.ShoppingCart, contentDescription = "Cart")
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    CurrencyFormatter.format(state.totals.finalPayable, sym),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                "Tap to review cart • ${state.selectedCustomer?.name ?: "Walk-in"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.onBrandNavy.copy(alpha = 0.75f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showCartSheet = true },
                                border = BorderStroke(1.dp, ext.onBrandNavy.copy(alpha = 0.4f))
                            ) {
                                Text("Cart", color = ext.onBrandNavy)
                            }
                            Button(
                                onClick = { showCheckoutDialog = true },
                                modifier = Modifier.testTag("pos_checkout_button")
                            ) {
                                Text("Pay")
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Point of Sale", style = MaterialTheme.typography.headlineSmall)
                OutlinedButton(onClick = { showCustomerPicker = true }) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        state.selectedCustomer?.name ?: "Walk-in",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            SearchAndScanBar(
                query = state.searchQuery,
                onQueryChange = viewModel::setSearchQuery,
                placeholder = "Search product or scan barcode...",
                onScanClick = onScanBarcode
            )

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (listOf("All") + state.categories.map { it.name }).forEach { cat ->
                    FilterChip(
                        selected = state.selectedCategory == cat,
                        onClick = { viewModel.setCategory(cat) },
                        label = { Text(cat) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            if (state.products.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Default.PointOfSale,
                    title = "No Products Found",
                    message = "Add products in Inventory or adjust your search filter."
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(state.products, key = { it.id }) { prod ->
                        PosProductCard(
                            product = prod,
                            currencySymbol = sym,
                            onAddBaseUnit = { viewModel.addProductToCart(prod, useAltUnit = false) },
                            onAddAltUnit = { viewModel.addProductToCart(prod, useAltUnit = true) }
                        )
                    }
                }
            }
        }
    }

    if (showCartSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCartSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Shopping Cart", style = MaterialTheme.typography.titleLarge)
                    Row {
                        TextButton(onClick = { showCartDiscountDialog = true }) {
                            Icon(Icons.Default.Discount, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Cart Disc.")
                        }
                        TextButton(onClick = { viewModel.clearCart(); showCartSheet = false }) {
                            Text("Clear", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.cartItems, key = { it.lineId }) { item ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.product.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${CurrencyFormatter.format(item.unitPrice, sym)} / ${item.unitName}" +
                                                if (item.discountAmount > 0) " (-${CurrencyFormatter.format(item.discountAmount, sym)})" else "",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        CurrencyFormatter.format(item.lineTotal, sym),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { viewModel.updateItemQuantity(item.lineId, item.quantity - 1.0) }) {
                                            Icon(Icons.Default.Remove, contentDescription = "Decrease")
                                        }
                                        TextButton(onClick = { editingQtyItem = item }) {
                                            Text(
                                                CurrencyFormatter.formatQuantity(item.quantity),
                                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono)
                                            )
                                        }
                                        IconButton(onClick = { viewModel.updateItemQuantity(item.lineId, item.quantity + 1.0) }) {
                                            Icon(Icons.Default.Add, contentDescription = "Increase")
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            val canOverride = state.currentUser?.canPriceOverride == true || state.currentUser?.role == ShopConstants.ROLE_ADMIN
                                            if (canOverride) {
                                                editingPriceItem = item
                                            } else {
                                                pendingPriceOverrideAction = { editingPriceItem = item }
                                            }
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Override Price", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { editingDiscountItem = item }) {
                                            Icon(Icons.Default.Discount, contentDescription = "Item Discount", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { viewModel.removeItem(item.lineId) }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                CartSummaryRow("Subtotal", CurrencyFormatter.format(state.totals.subtotal, sym))
                if (state.totals.totalDiscount > 0.0) {
                    CartSummaryRow("Total Discount", "-${CurrencyFormatter.format(state.totals.totalDiscount, sym)}")
                }
                if (state.totals.taxAmount > 0.0) {
                    CartSummaryRow(
                        if (state.totals.taxIncluded) "Tax (Included)" else "Tax (${state.settings.taxPercentage}%)",
                        CurrencyFormatter.format(state.totals.taxAmount, sym)
                    )
                }
                CartSummaryRow("Total Payable", CurrencyFormatter.format(state.totals.finalPayable, sym), bold = true)

                Button(
                    onClick = {
                        showCartSheet = false
                        showCheckoutDialog = true
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Proceed to Payment")
                }
            }
        }
    }

    if (showCheckoutDialog) {
        CheckoutPaymentDialog(
            totalPayable = state.totals.finalPayable,
            currencySymbol = sym,
            selectedCustomer = state.selectedCustomer,
            canCreditSale = state.currentUser?.canCreditSale == true || state.currentUser?.role == ShopConstants.ROLE_ADMIN,
            isCompleting = isCompleting,
            onDismiss = { showCheckoutDialog = false },
            onConfirmSale = { splits, notes ->
                viewModel.completeSale(
                    payments = splits,
                    allowNegativeOverride = false,
                    notes = notes,
                    onCompleted = { saleId ->
                        showCheckoutDialog = false
                        onSaleCompleted(saleId)
                    }
                )
            }
        )
    }

    if (showCustomerPicker) {
        CustomerPickerDialog(
            customers = state.customers,
            currencySymbol = sym,
            onSelect = {
                viewModel.selectCustomer(it)
                showCustomerPicker = false
            },
            onDismiss = { showCustomerPicker = false }
        )
    }

    if (editingQtyItem != null) {
        val target = editingQtyItem!!
        NumberEntryDialog(
            title = "Quantity for ${target.product.name}",
            initialValue = CurrencyFormatter.formatQuantity(target.quantity),
            label = "Quantity (${target.unitName})",
            onConfirm = { qty ->
                viewModel.updateItemQuantity(target.lineId, qty)
                editingQtyItem = null
            },
            onDismiss = { editingQtyItem = null }
        )
    }

    if (editingDiscountItem != null) {
        val target = editingDiscountItem!!
        NumberEntryDialog(
            title = "Item Discount (${target.product.name})",
            initialValue = target.discountAmount.toString(),
            label = "Discount ($sym)",
            onConfirm = { disc ->
                viewModel.updateItemDiscount(target.lineId, disc)
                editingDiscountItem = null
            },
            onDismiss = { editingDiscountItem = null }
        )
    }

    if (showCartDiscountDialog) {
        NumberEntryDialog(
            title = "Cart-Wide Discount",
            initialValue = state.cartDiscount.toString(),
            label = "Discount ($sym)",
            onConfirm = { disc ->
                viewModel.setCartDiscount(disc)
                showCartDiscountDialog = false
            },
            onDismiss = { showCartDiscountDialog = false }
        )
    }

    if (editingPriceItem != null) {
        val target = editingPriceItem!!
        NumberEntryDialog(
            title = "Override Unit Price (${target.product.name})",
            initialValue = target.unitPrice.toString(),
            label = "New Price per ${target.unitName} ($sym)",
            onConfirm = { price ->
                viewModel.updateItemPriceOverride(target.lineId, price)
                editingPriceItem = null
            },
            onDismiss = { editingPriceItem = null }
        )
    }

    if (pendingPriceOverrideAction != null) {
        ManagerAuthorizationDialog(
            actionDescription = "Price overrides require Owner or Manager approval.",
            errorMessage = managerAuthError,
            onAuthorize = { u, p ->
                viewModel.verifyManager(u, p) {
                    val action = pendingPriceOverrideAction
                    pendingPriceOverrideAction = null
                    action?.invoke()
                }
            },
            onDismiss = {
                viewModel.clearManagerAuthError()
                pendingPriceOverrideAction = null
            }
        )
    }
}

@Composable
private fun PosProductCard(
    product: ProductEntity,
    currencySymbol: String,
    onAddBaseUnit: () -> Unit,
    onAddAltUnit: () -> Unit
) {
    val ext = LocalShopScanColors.current
    val outOfStock = product.currentStock <= 0.0
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onAddBaseUnit)
            .testTag("pos_product_${product.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, ext.cardBorder)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProductThumbnail(name = product.name, imageUri = product.imageUri, sizeDp = 40)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        product.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                CurrencyFormatter.format(product.sellingPrice, currencySymbol),
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (outOfStock) "Out of stock" else "${CurrencyFormatter.formatQuantity(product.currentStock)} ${product.baseUnit}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (outOfStock) ext.dangerRed else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!product.altUnit.isNullOrBlank() && product.altUnitSellingPrice != null) {
                    TextButton(
                        onClick = onAddAltUnit,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text("+ ${product.altUnit}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun CartSummaryRow(label: String, value: String, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            value,
            style = (if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium).copy(fontFamily = JetBrainsMono),
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun CheckoutPaymentDialog(
    totalPayable: Double,
    currencySymbol: String,
    selectedCustomer: CustomerEntity?,
    canCreditSale: Boolean,
    isCompleting: Boolean,
    onDismiss: () -> Unit,
    onConfirmSale: (List<PaymentSplitRequest>, String) -> Unit
) {
    var selectedMode by remember { mutableStateOf("CASH") }
    var singleAmount by remember(totalPayable) { mutableStateOf(String.format(java.util.Locale.US, "%.2f", totalPayable)) }
    var transferConfirmed by remember { mutableStateOf(false) }
    var reference by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    // Mixed payment state
    val mixedSplits = remember {
        mutableStateListOf(
            PaymentSplitRequest("CASH", totalPayable, "", true)
        )
    }
    var newSplitMethod by remember { mutableStateOf("BANK_TRANSFER") }
    var newSplitAmount by remember { mutableStateOf("") }
    var newSplitConfirmed by remember { mutableStateOf(false) }

    val totalPaid = if (selectedMode == "MIXED") {
        mixedSplits.filter { it.method != "CREDIT" }.sumOf { it.amount }
    } else if (selectedMode == "CREDIT") {
        0.0
    } else {
        singleAmount.toDoubleOrNull() ?: 0.0
    }
    val changeDue = max(0.0, totalPaid - totalPayable)
    val outstanding = max(0.0, totalPayable - totalPaid)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Checkout Payment")
                Text(
                    "Total Due: ${CurrencyFormatter.format(totalPayable, currencySymbol)}",
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val methods = buildList {
                    add("CASH")
                    add("BANK_TRANSFER")
                    add("POS_TERMINAL")
                    add("CARD")
                    add("MIXED")
                    if (selectedCustomer != null && canCreditSale) add("CREDIT")
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    methods.forEach { m ->
                        FilterChip(
                            selected = selectedMode == m,
                            onClick = { selectedMode = m },
                            label = { Text(ShopConstants.paymentMethodLabel(m)) }
                        )
                    }
                }

                if (selectedMode == "MIXED") {
                    Text("Payment Breakdown", style = MaterialTheme.typography.titleSmall)
                    mixedSplits.forEachIndexed { idx, split ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${ShopConstants.paymentMethodLabel(split.method)}: ${CurrencyFormatter.format(split.amount, currencySymbol)}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono)
                            )
                            IconButton(onClick = { mixedSplits.removeAt(idx) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Remove split", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        ShopConstants.PAYMENT_METHODS.forEach { m ->
                            FilterChip(
                                selected = newSplitMethod == m,
                                onClick = { newSplitMethod = m },
                                label = { Text(ShopConstants.paymentMethodLabel(m)) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newSplitAmount,
                            onValueChange = { newSplitAmount = it },
                            label = { Text("Amount") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val amt = newSplitAmount.toDoubleOrNull() ?: 0.0
                                if (amt > 0.0) {
                                    mixedSplits.add(
                                        PaymentSplitRequest(
                                            method = newSplitMethod,
                                            amount = amt,
                                            transferConfirmed = newSplitMethod != "BANK_TRANSFER" || newSplitConfirmed
                                        )
                                    )
                                    newSplitAmount = ""
                                    newSplitConfirmed = false
                                }
                            }
                        ) {
                            Text("Add")
                        }
                    }
                    if (newSplitMethod == "BANK_TRANSFER") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = newSplitConfirmed, onCheckedChange = { newSplitConfirmed = it })
                            Text("Transfer verified manually by cashier", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                } else if (selectedMode != "CREDIT") {
                    OutlinedTextField(
                        value = singleAmount,
                        onValueChange = { singleAmount = it },
                        label = { Text("Amount Tendered ($currencySymbol)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("checkout_amount_input")
                    )
                    if (selectedMode == "BANK_TRANSFER") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = transferConfirmed, onCheckedChange = { transferConfirmed = it })
                            Text(
                                "I confirm the bank transfer was received",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    OutlinedTextField(
                        value = reference,
                        onValueChange = { reference = it },
                        label = { Text("Reference / POS Slip # (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        "Full bill will be posted to ${selectedCustomer?.name}'s credit balance.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                HorizontalDivider()
                CartSummaryRow("Total Paid", CurrencyFormatter.format(totalPaid, currencySymbol))
                if (changeDue > 0.01) {
                    CartSummaryRow("Change Due", CurrencyFormatter.format(changeDue, currencySymbol), bold = true)
                }
                if (outstanding > 0.01) {
                    CartSummaryRow(
                        if (selectedCustomer != null) "Credit Balance (${selectedCustomer.name})" else "Outstanding (Select Customer!)",
                        CurrencyFormatter.format(outstanding, currencySymbol),
                        bold = true
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Sale Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val canComplete = !isCompleting &&
                (selectedMode != "BANK_TRANSFER" || transferConfirmed) &&
                (selectedMode != "MIXED" || mixedSplits.isNotEmpty()) &&
                (outstanding <= 0.01 || selectedCustomer != null)

            Button(
                onClick = {
                    val splits = when (selectedMode) {
                        "MIXED" -> mixedSplits.toList()
                        "CREDIT" -> listOf(PaymentSplitRequest("CREDIT", totalPayable, "", true))
                        else -> listOf(
                            PaymentSplitRequest(
                                method = selectedMode,
                                amount = singleAmount.toDoubleOrNull() ?: 0.0,
                                reference = reference,
                                transferConfirmed = selectedMode != "BANK_TRANSFER" || transferConfirmed
                            )
                        )
                    }
                    onConfirmSale(splits, notes)
                },
                enabled = canComplete,
                modifier = Modifier.testTag("confirm_sale_button")
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isCompleting) "Saving..." else "Complete Sale")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CustomerPickerDialog(
    customers: List<CustomerEntity>,
    currencySymbol: String,
    onSelect: (CustomerEntity?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Customer") },
        text = {
            LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    OutlinedButton(onClick = { onSelect(null) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Walk-in Customer (No Account)")
                    }
                }
                items(customers, key = { it.id }) { cust ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onSelect(cust) },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(cust.name, style = MaterialTheme.typography.titleSmall)
                                Text(cust.phone.ifBlank { cust.customerType }, style = MaterialTheme.typography.bodySmall)
                            }
                            if (cust.outstandingBalance > 0) {
                                Text(
                                    "Debt: ${CurrencyFormatter.format(cust.outstandingBalance, currencySymbol)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun NumberEntryDialog(
    title: String,
    initialValue: String,
    label: String,
    onConfirm: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val v = text.toDoubleOrNull()
                    if (v != null && v >= 0.0) onConfirm(v)
                }
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
