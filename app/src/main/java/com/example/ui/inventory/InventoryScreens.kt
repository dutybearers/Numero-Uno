package com.example.ui.inventory

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.entities.ProductEntity
import com.example.ui.components.ConfirmDangerDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.SearchAndScanBar
import com.example.ui.components.ShopScanTopBar
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalShopScanColors
import com.example.utils.BarcodeGenerator
import com.example.utils.CurrencyFormatter
import com.example.utils.DateTimeFormatterUtil
import com.example.utils.ShopConstants

@Composable
fun InventoryListScreen(
    onScanBarcode: () -> Unit,
    onAddProduct: () -> Unit,
    onProductClick: (Long) -> Unit,
    onStockAdjustClick: () -> Unit,
    viewModel: InventoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sym = state.settings.currencySymbol
    val ext = LocalShopScanColors.current

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddProduct,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_add_product")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Product")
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
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Inventory", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${state.products.size} products shown",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = onStockAdjustClick) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Adjust Stock")
                }
            }

            Spacer(Modifier.height(12.dp))
            SearchAndScanBar(
                query = state.searchQuery,
                onQueryChange = viewModel::setSearchQuery,
                placeholder = "Search product, barcode or SKU...",
                onScanClick = onScanBarcode
            )

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.stockFilter == StockFilter.ALL,
                    onClick = { viewModel.setStockFilter(StockFilter.ALL) },
                    label = { Text("All Stock") }
                )
                FilterChip(
                    selected = state.stockFilter == StockFilter.LOW_STOCK,
                    onClick = { viewModel.setStockFilter(StockFilter.LOW_STOCK) },
                    label = { Text("Low Stock") }
                )
                FilterChip(
                    selected = state.stockFilter == StockFilter.OUT_OF_STOCK,
                    onClick = { viewModel.setStockFilter(StockFilter.OUT_OF_STOCK) },
                    label = { Text("Out of Stock") }
                )
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val cats = listOf("All") + state.categories.map { it.name }
                cats.forEach { cat ->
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
                    icon = Icons.Default.Inventory2,
                    title = "No Matching Products",
                    message = "Add new items manually or scan a product barcode to register it offline.",
                    actionLabel = "Add New Product",
                    onAction = onAddProduct
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(state.products, key = { it.id }) { prod ->
                        val isOut = prod.currentStock <= 0.0
                        val isLow = !isOut && prod.currentStock <= prod.minStock
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onProductClick(prod.id) }
                                .testTag("product_card_${prod.id}"),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ProductThumbnail(name = prod.name, imageUri = prod.imageUri, sizeDp = 50)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        prod.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${prod.categoryName} • ${prod.barcode}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            "Sell: ${CurrencyFormatter.format(prod.sellingPrice, sym)}",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "Cost: ${CurrencyFormatter.format(prod.purchasePrice, sym)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = when {
                                        isOut -> ext.dangerContainer
                                        isLow -> ext.warningContainer
                                        else -> ext.profitContainer
                                    }
                                ) {
                                    Text(
                                        text = "${CurrencyFormatter.formatQuantity(prod.currentStock)} ${prod.baseUnit}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            isOut -> ext.dangerRed
                                            isLow -> ext.warningAmber
                                            else -> ext.profitGreen
                                        },
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProductDetailScreen(
    productId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onAdjustStock: (Long) -> Unit,
    viewModel: InventoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val product by viewModel.observeProduct(productId).collectAsStateWithLifecycle(initialValue = null)
    val movements by viewModel.observeMovements(productId).collectAsStateWithLifecycle(initialValue = emptyList())
    val sym = state.settings.currencySymbol
    val ext = LocalShopScanColors.current
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            ShopScanTopBar(
                title = product?.name ?: "Product Details",
                onBack = onBack,
                actions = {
                    if (product != null) {
                        IconButton(onClick = { onEdit(productId) }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Product")
                        }
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Product")
                        }
                    }
                }
            )
        }
    ) { padding ->
        val prod = product
        if (prod == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Loading product...")
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, ext.cardBorder)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ProductThumbnail(name = prod.name, imageUri = prod.imageUri, sizeDp = 64)
                                Spacer(Modifier.width(14.dp))
                                Column {
                                    Text(prod.name, style = MaterialTheme.typography.titleLarge)
                                    Text(
                                        "${prod.categoryName}${if (prod.brand.isNotBlank()) " • ${prod.brand}" else ""}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "Barcode: ${prod.barcode} | SKU: ${prod.sku}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                DetailCell("Purchase Cost", CurrencyFormatter.format(prod.purchasePrice, sym))
                                DetailCell("Selling Price", CurrencyFormatter.format(prod.sellingPrice, sym))
                                DetailCell("In Stock", "${CurrencyFormatter.formatQuantity(prod.currentStock)} ${prod.baseUnit}")
                            }
                            if (!prod.altUnit.isNullOrBlank() && prod.altUnitSellingPrice != null) {
                                Text(
                                    "Secondary Unit: 1 ${prod.altUnit} = ${CurrencyFormatter.formatQuantity(prod.altUnitMultiplier)} ${prod.baseUnit} (${CurrencyFormatter.format(prod.altUnitSellingPrice, sym)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (prod.description.isNotBlank()) {
                                Text(prod.description, style = MaterialTheme.typography.bodyMedium)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { onAdjustStock(prod.id) }, modifier = Modifier.weight(1f)) {
                                    Text("Adjust Stock")
                                }
                                OutlinedButton(onClick = { onEdit(prod.id) }, modifier = Modifier.weight(1f)) {
                                    Text("Edit Product")
                                }
                            }
                        }
                    }
                }

                item {
                    Text("Stock Movement History", style = MaterialTheme.typography.titleMedium)
                }

                if (movements.isEmpty()) {
                    item {
                        Text(
                            "No stock movements recorded yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mv.movementType.replace("_", " "), style = MaterialTheme.typography.titleSmall)
                                    Text(mv.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        "${mv.userName} • ${DateTimeFormatterUtil.formatDateTime(mv.createdAt, state.settings.dateFormat, state.settings.timeFormat)}",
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
                                        "Bal: ${CurrencyFormatter.formatQuantity(mv.newQty)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm && product != null) {
        ConfirmDangerDialog(
            title = "Delete Product",
            message = "Delete ${product!!.name}? Past sales records will preserve the product name for historical accuracy.",
            confirmText = "Delete",
            onConfirm = {
                showDeleteConfirm = false
                viewModel.deleteProduct(product!!, state.currentUser, onDeleted = onBack)
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
private fun DetailCell(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono), fontWeight = FontWeight.Bold)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditProductScreen(
    productId: Long?,
    initialBarcode: String?,
    onScanBarcodeForField: () -> Unit,
    scannedBarcodeResult: String?,
    onConsumeScannedBarcode: () -> Unit,
    onSaved: () -> Unit,
    onBack: () -> Unit,
    viewModel: InventoryViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val existingProduct by if (productId != null && productId > 0L) {
        viewModel.observeProduct(productId).collectAsStateWithLifecycle(initialValue = null)
    } else {
        remember { mutableStateOf(null) }
    }

    var initialized by remember(productId) { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf(initialBarcode ?: "") }
    var sku by remember { mutableStateOf("") }
    var categoryName by remember { mutableStateOf("General") }
    var brand by remember { mutableStateOf("") }
    var purchasePrice by remember { mutableStateOf("") }
    var sellingPrice by remember { mutableStateOf("") }
    var currentStock by remember { mutableStateOf("0") }
    var minStock by remember { mutableStateOf(state.settings.defaultLowStockThreshold.toInt().toString()) }
    var baseUnit by remember { mutableStateOf("Pieces") }
    var enableAltUnit by remember { mutableStateOf(false) }
    var altUnit by remember { mutableStateOf("Packs") }
    var altUnitMultiplier by remember { mutableStateOf("12") }
    var altUnitPrice by remember { mutableStateOf("") }
    var selectedSupplierId by remember { mutableStateOf<Long?>(null) }
    var imageUri by remember { mutableStateOf<String?>(null) }
    var description by remember { mutableStateOf("") }

    var unitExpanded by remember { mutableStateOf(false) }
    var altUnitExpanded by remember { mutableStateOf(false) }
    var supplierExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(existingProduct) {
        val p = existingProduct
        if (p != null && !initialized) {
            initialized = true
            name = p.name
            barcode = p.barcode
            sku = p.sku
            categoryName = p.categoryName
            brand = p.brand
            purchasePrice = p.purchasePrice.toString()
            sellingPrice = p.sellingPrice.toString()
            currentStock = CurrencyFormatter.formatQuantity(p.currentStock)
            minStock = CurrencyFormatter.formatQuantity(p.minStock)
            baseUnit = p.baseUnit
            enableAltUnit = !p.altUnit.isNullOrBlank() && p.altUnitSellingPrice != null
            altUnit = p.altUnit ?: "Packs"
            altUnitMultiplier = CurrencyFormatter.formatQuantity(p.altUnitMultiplier)
            altUnitPrice = p.altUnitSellingPrice?.toString() ?: ""
            selectedSupplierId = p.supplierId
            imageUri = p.imageUri
            description = p.description
        }
    }

    LaunchedEffect(scannedBarcodeResult) {
        if (!scannedBarcodeResult.isNullOrBlank()) {
            barcode = scannedBarcodeResult
            onConsumeScannedBarcode()
        }
    }

    LaunchedEffect(statusMsg) {
        if (!statusMsg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(statusMsg!!)
            viewModel.clearMessage()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri: Uri? ->
            uri?.let {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        it,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) { }
                imageUri = it.toString()
            }
        }
    )

    Scaffold(
        topBar = {
            ShopScanTopBar(
                title = if (productId != null && productId > 0L) "Edit Product" else "Add Product",
                onBack = onBack
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Product Image Picker (Zero-Permission Android Photo Picker)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ProductThumbnail(name = name.ifBlank { "New" }, imageUri = imageUri, sizeDp = 64)
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (imageUri == null) "Choose Product Photo" else "Change Photo")
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Product Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("product_name_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it },
                    label = { Text("Barcode (blank = auto)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("product_barcode_input")
                )
                IconButton(onClick = onScanBarcodeForField) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan barcode")
                }
                IconButton(onClick = { barcode = BarcodeGenerator.generateInternalCode() }) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = "Generate internal barcode")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = sku,
                    onValueChange = { sku = it },
                    label = { Text("SKU / Code") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = categoryName,
                    onValueChange = { categoryName = it },
                    label = { Text("Category") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = brand,
                onValueChange = { brand = it },
                label = { Text("Brand (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = purchasePrice,
                    onValueChange = { purchasePrice = it },
                    label = { Text("Purchase Cost (${state.settings.currencySymbol}) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("product_cost_input")
                )
                OutlinedTextField(
                    value = sellingPrice,
                    onValueChange = { sellingPrice = it },
                    label = { Text("Selling Price (${state.settings.currencySymbol}) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("product_price_input")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = currentStock,
                    onValueChange = { currentStock = it },
                    label = { Text("Current Stock") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("product_stock_input")
                )
                OutlinedTextField(
                    value = minStock,
                    onValueChange = { minStock = it },
                    label = { Text("Min Alert Level") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            ExposedDropdownMenuBox(expanded = unitExpanded, onExpandedChange = { unitExpanded = !unitExpanded }) {
                OutlinedTextField(
                    value = baseUnit,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Base Unit of Measurement") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(unitExpanded) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = unitExpanded, onDismissRequest = { unitExpanded = false }) {
                    ShopConstants.PRODUCT_UNITS.forEach { u ->
                        DropdownMenuItem(text = { Text(u) }, onClick = { baseUnit = u; unitExpanded = false })
                    }
                }
            }

            // Optional Secondary Selling Unit (e.g., Cartons / Dozens / Packs)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Enable Secondary Selling Unit", style = MaterialTheme.typography.titleSmall)
                            Text("Sell by pack/carton/dozen with automatic base stock conversion", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = enableAltUnit, onCheckedChange = { enableAltUnit = it })
                    }
                    if (enableAltUnit) {
                        ExposedDropdownMenuBox(expanded = altUnitExpanded, onExpandedChange = { altUnitExpanded = !altUnitExpanded }) {
                            OutlinedTextField(
                                value = altUnit,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Secondary Unit") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(altUnitExpanded) },
                                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                            )
                            ExposedDropdownMenu(expanded = altUnitExpanded, onDismissRequest = { altUnitExpanded = false }) {
                                ShopConstants.PRODUCT_UNITS.forEach { u ->
                                    DropdownMenuItem(text = { Text(u) }, onClick = { altUnit = u; altUnitExpanded = false })
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = altUnitMultiplier,
                                onValueChange = { altUnitMultiplier = it },
                                label = { Text("$baseUnit per $altUnit") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = altUnitPrice,
                                onValueChange = { altUnitPrice = it },
                                label = { Text("$altUnit Price") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Supplier selector
            val selectedSupName = state.suppliers.firstOrNull { it.id == selectedSupplierId }?.supplierName ?: "None"
            ExposedDropdownMenuBox(expanded = supplierExpanded, onExpandedChange = { supplierExpanded = !supplierExpanded }) {
                OutlinedTextField(
                    value = selectedSupName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Preferred Supplier") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(supplierExpanded) },
                    modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = supplierExpanded, onDismissRequest = { supplierExpanded = false }) {
                    DropdownMenuItem(text = { Text("None") }, onClick = { selectedSupplierId = null; supplierExpanded = false })
                    state.suppliers.forEach { sup ->
                        DropdownMenuItem(
                            text = { Text(sup.supplierName) },
                            onClick = { selectedSupplierId = sup.id; supplierExpanded = false }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description / Notes") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val cost = purchasePrice.toDoubleOrNull() ?: 0.0
                    val price = sellingPrice.toDoubleOrNull() ?: 0.0
                    val stock = currentStock.toDoubleOrNull() ?: 0.0
                    val min = minStock.toDoubleOrNull() ?: 5.0
                    val mult = altUnitMultiplier.toDoubleOrNull() ?: 1.0
                    val altP = altUnitPrice.toDoubleOrNull()
                    val entity = ProductEntity(
                        id = existingProduct?.id ?: 0L,
                        name = name,
                        barcode = barcode,
                        sku = sku,
                        categoryName = categoryName.ifBlank { "General" },
                        brand = brand,
                        purchasePrice = cost,
                        sellingPrice = price,
                        currentStock = stock,
                        minStock = min,
                        baseUnit = baseUnit,
                        altUnit = if (enableAltUnit) altUnit else null,
                        altUnitMultiplier = if (enableAltUnit && mult > 0) mult else 1.0,
                        altUnitSellingPrice = if (enableAltUnit) altP else null,
                        supplierId = selectedSupplierId,
                        imageUri = imageUri,
                        description = description
                    )
                    viewModel.saveProduct(entity, state.currentUser) { onSaved() }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_product_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(if (productId != null && productId > 0L) "Update Product" else "Save Product")
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
