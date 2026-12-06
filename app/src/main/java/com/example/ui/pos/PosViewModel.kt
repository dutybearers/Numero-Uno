package com.example.ui.pos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.CategoryEntity
import com.example.data.database.entities.CustomerEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.database.entities.UserEntity
import com.example.data.repository.AuthAndSystemRepository
import com.example.data.repository.CartLineRequest
import com.example.data.repository.CheckoutTotals
import com.example.data.repository.InventoryRepository
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PaymentSplitRequest
import com.example.data.repository.SalesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PosCartItem(
    val lineId: String,
    val product: ProductEntity,
    val quantity: Double,
    val unitName: String,
    val unitMultiplier: Double,
    val unitPrice: Double,
    val originalUnitPrice: Double,
    val discountAmount: Double = 0.0
) {
    val lineSubtotal: Double get() = quantity * unitPrice
    val lineTotal: Double get() = (lineSubtotal - discountAmount).coerceAtLeast(0.0)
    val baseQuantity: Double get() = quantity * unitMultiplier
}

data class PosUiState(
    val products: List<ProductEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val settings: BusinessSettingsEntity = BusinessSettingsEntity(),
    val currentUser: UserEntity? = null,
    val searchQuery: String = "",
    val selectedCategory: String = "All",
    val cartItems: List<PosCartItem> = emptyList(),
    val cartDiscount: Double = 0.0,
    val selectedCustomer: CustomerEntity? = null,
    val totals: CheckoutTotals = CheckoutTotals(0.0, 0.0, 0.0, 0.0, 0.0, true, 0.0),
    val totalItemCount: Int = 0
)

@HiltViewModel
class PosViewModel @Inject constructor(
    private val inventoryRepo: InventoryRepository,
    private val salesRepo: SalesRepository,
    ledgerRepo: LedgerRepository,
    private val authRepo: AuthAndSystemRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedCategory = MutableStateFlow("All")
    private val _cartItems = MutableStateFlow<List<PosCartItem>>(emptyList())
    private val _cartDiscount = MutableStateFlow(0.0)
    private val _selectedCustomer = MutableStateFlow<CustomerEntity?>(null)

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isCompletingSale = MutableStateFlow(false)
    val isCompletingSale: StateFlow<Boolean> = _isCompletingSale.asStateFlow()

    private val _managerAuthError = MutableStateFlow<String?>(null)
    val managerAuthError: StateFlow<String?> = _managerAuthError.asStateFlow()

    private val catalogFlow = combine(
        inventoryRepo.activeProducts,
        inventoryRepo.allCategories,
        ledgerRepo.allCustomers,
        authRepo.settings,
        authRepo.currentUser
    ) { products, categories, customers, settings, user ->
        CatalogBase(products, categories, customers, settings, user)
    }

    private val cartMetaFlow = combine(
        _searchQuery,
        _selectedCategory,
        _cartItems,
        _cartDiscount,
        _selectedCustomer
    ) { q, cat, items, disc, cust ->
        CartMeta(q, cat, items, disc, cust)
    }

    val uiState: StateFlow<PosUiState> = combine(catalogFlow, cartMetaFlow) { base, meta ->
        val filtered = base.products.filter { p ->
            val matchSearch = meta.query.isBlank() ||
                p.name.contains(meta.query, ignoreCase = true) ||
                p.barcode.contains(meta.query, ignoreCase = true) ||
                p.sku.contains(meta.query, ignoreCase = true)
            val matchCat = meta.category == "All" || p.categoryName.equals(meta.category, ignoreCase = true)
            matchSearch && matchCat
        }
        val requests = meta.items.map {
            CartLineRequest(
                product = it.product,
                quantity = it.quantity,
                unitName = it.unitName,
                unitMultiplier = it.unitMultiplier,
                unitPrice = it.unitPrice,
                originalUnitPrice = it.originalUnitPrice,
                discountAmount = it.discountAmount
            )
        }
        val totals = salesRepo.calculateCheckoutTotals(
            items = requests,
            cartDiscount = meta.cartDiscount,
            taxPercentage = base.settings.taxPercentage,
            taxIncludedInPrice = base.settings.taxIncludedInPrice
        )
        PosUiState(
            products = filtered,
            categories = base.categories,
            customers = base.customers,
            settings = base.settings,
            currentUser = base.user,
            searchQuery = meta.query,
            selectedCategory = meta.category,
            cartItems = meta.items,
            cartDiscount = meta.cartDiscount,
            selectedCustomer = meta.customer,
            totals = totals,
            totalItemCount = meta.items.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PosUiState())

    fun setSearchQuery(q: String) { _searchQuery.value = q }
    fun setCategory(cat: String) { _selectedCategory.value = cat }
    fun selectCustomer(customer: CustomerEntity?) { _selectedCustomer.value = customer }
    fun setCartDiscount(discount: Double) { _cartDiscount.value = discount.coerceAtLeast(0.0) }
    fun clearError() { _errorMessage.value = null }
    fun clearManagerAuthError() { _managerAuthError.value = null }

    fun addProductToCart(product: ProductEntity, useAltUnit: Boolean = false) {
        val unitName = if (useAltUnit && !product.altUnit.isNullOrBlank()) product.altUnit else product.baseUnit
        val multiplier = if (useAltUnit && !product.altUnit.isNullOrBlank()) product.altUnitMultiplier else 1.0
        val unitPrice = if (useAltUnit && product.altUnitSellingPrice != null) product.altUnitSellingPrice else product.sellingPrice
        val lineId = "${product.id}_$unitName"

        val current = _cartItems.value.toMutableList()
        val idx = current.indexOfFirst { it.lineId == lineId }
        val allowNeg = uiState.value.settings.allowNegativeStock

        val existingBaseQtyForProduct = current.filter { it.product.id == product.id }.sumOf { it.baseQuantity }
        if (!allowNeg && existingBaseQtyForProduct + multiplier > product.currentStock + 1e-6) {
            _errorMessage.value = "Only ${product.currentStock} ${product.baseUnit} of ${product.name} in stock"
            return
        }

        if (idx >= 0) {
            val item = current[idx]
            current[idx] = item.copy(quantity = item.quantity + 1.0)
        } else {
            current.add(
                PosCartItem(
                    lineId = lineId,
                    product = product,
                    quantity = 1.0,
                    unitName = unitName,
                    unitMultiplier = multiplier,
                    unitPrice = unitPrice,
                    originalUnitPrice = unitPrice
                )
            )
        }
        _cartItems.value = current
    }

    fun addProductById(productId: Long) {
        viewModelScope.launch {
            val prod = inventoryRepo.getProductById(productId)
            if (prod != null) addProductToCart(prod)
        }
    }

    fun updateItemQuantity(lineId: String, newQuantity: Double) {
        if (newQuantity <= 0.0) {
            removeItem(lineId)
            return
        }
        val current = _cartItems.value.toMutableList()
        val idx = current.indexOfFirst { it.lineId == lineId }
        if (idx < 0) return
        val target = current[idx]
        val otherBaseQty = current.filter { it.product.id == target.product.id && it.lineId != lineId }.sumOf { it.baseQuantity }
        val newBaseQty = otherBaseQty + (newQuantity * target.unitMultiplier)
        val allowNeg = uiState.value.settings.allowNegativeStock
        if (!allowNeg && newBaseQty > target.product.currentStock + 1e-6) {
            _errorMessage.value = "Insufficient stock for ${target.product.name} (Available: ${target.product.currentStock})"
            return
        }
        current[idx] = target.copy(quantity = newQuantity)
        _cartItems.value = current
    }

    fun updateItemDiscount(lineId: String, discount: Double) {
        _cartItems.value = _cartItems.value.map {
            if (it.lineId == lineId) it.copy(discountAmount = discount.coerceIn(0.0, it.lineSubtotal)) else it
        }
    }

    fun updateItemPriceOverride(lineId: String, newUnitPrice: Double) {
        if (newUnitPrice < 0.0) return
        _cartItems.value = _cartItems.value.map {
            if (it.lineId == lineId) it.copy(unitPrice = newUnitPrice) else it
        }
    }

    fun removeItem(lineId: String) {
        _cartItems.value = _cartItems.value.filterNot { it.lineId == lineId }
    }

    fun clearCart() {
        _cartItems.value = emptyList()
        _cartDiscount.value = 0.0
        _selectedCustomer.value = null
    }

    fun verifyManager(username: String, password: String, onApproved: () -> Unit) {
        viewModelScope.launch {
            _managerAuthError.value = null
            authRepo.verifyManagerCredentials(username, password)
                .onSuccess { onApproved() }
                .onFailure { _managerAuthError.value = it.message ?: "Authorization failed" }
        }
    }

    fun completeSale(
        payments: List<PaymentSplitRequest>,
        allowNegativeOverride: Boolean,
        notes: String,
        onCompleted: (Long) -> Unit
    ) {
        val state = uiState.value
        val requests = state.cartItems.map {
            CartLineRequest(
                product = it.product,
                quantity = it.quantity,
                unitName = it.unitName,
                unitMultiplier = it.unitMultiplier,
                unitPrice = it.unitPrice,
                originalUnitPrice = it.originalUnitPrice,
                discountAmount = it.discountAmount
            )
        }
        viewModelScope.launch {
            _isCompletingSale.value = true
            val res = salesRepo.completeSale(
                items = requests,
                cartDiscount = state.cartDiscount,
                payments = payments,
                customerId = state.selectedCustomer?.id,
                cashier = state.currentUser,
                allowNegativeStockOverride = allowNegativeOverride,
                notes = notes
            )
            _isCompletingSale.value = false
            res.onSuccess { completed ->
                clearCart()
                onCompleted(completed.sale.id)
            }.onFailure { err ->
                _errorMessage.value = err.message ?: "Checkout failed"
            }
        }
    }

    private data class CatalogBase(
        val products: List<ProductEntity>,
        val categories: List<CategoryEntity>,
        val customers: List<CustomerEntity>,
        val settings: BusinessSettingsEntity,
        val user: UserEntity?
    )

    private data class CartMeta(
        val query: String,
        val category: String,
        val items: List<PosCartItem>,
        val cartDiscount: Double,
        val customer: CustomerEntity?
    )
}
