package com.example.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.CategoryEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.database.entities.StockMovementEntity
import com.example.data.database.entities.SupplierEntity
import com.example.data.database.entities.UserEntity
import com.example.data.repository.AuthAndSystemRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.LedgerRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class StockFilter { ALL, LOW_STOCK, OUT_OF_STOCK }

data class InventoryUiState(
    val products: List<ProductEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val suppliers: List<SupplierEntity> = emptyList(),
    val settings: BusinessSettingsEntity = BusinessSettingsEntity(),
    val currentUser: UserEntity? = null,
    val searchQuery: String = "",
    val selectedCategory: String = "All",
    val stockFilter: StockFilter = StockFilter.ALL
)

@HiltViewModel
class InventoryViewModel @Inject constructor(
    private val inventoryRepo: InventoryRepository,
    ledgerRepo: LedgerRepository,
    private val authRepo: AuthAndSystemRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedCategory = MutableStateFlow("All")
    private val _stockFilter = MutableStateFlow(StockFilter.ALL)

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val uiState: StateFlow<InventoryUiState> = combine(
        combine(
            inventoryRepo.activeProducts,
            inventoryRepo.allCategories,
            ledgerRepo.allSuppliers,
            authRepo.settings,
            authRepo.currentUser
        ) { products, categories, suppliers, settings, user ->
            InventoryBase(products, categories, suppliers, settings, user)
        },
        combine(_searchQuery, _selectedCategory, _stockFilter) { q, cat, filter ->
            Triple(q, cat, filter)
        }
    ) { base, filters ->
        val (query, cat, stockFilter) = filters
        val filtered = base.products.filter { prod ->
            val matchesSearch = query.isBlank() ||
                prod.name.contains(query, ignoreCase = true) ||
                prod.barcode.contains(query, ignoreCase = true) ||
                prod.sku.contains(query, ignoreCase = true) ||
                prod.brand.contains(query, ignoreCase = true)
            val matchesCat = cat == "All" || prod.categoryName.equals(cat, ignoreCase = true)
            val matchesStock = when (stockFilter) {
                StockFilter.ALL -> true
                StockFilter.LOW_STOCK -> prod.currentStock > 0.0 && prod.currentStock <= prod.minStock
                StockFilter.OUT_OF_STOCK -> prod.currentStock <= 0.0
            }
            matchesSearch && matchesCat && matchesStock
        }
        InventoryUiState(
            products = filtered,
            categories = base.categories,
            suppliers = base.suppliers,
            settings = base.settings,
            currentUser = base.user,
            searchQuery = query,
            selectedCategory = cat,
            stockFilter = stockFilter
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InventoryUiState())

    fun setSearchQuery(q: String) { _searchQuery.value = q }
    fun setCategory(cat: String) { _selectedCategory.value = cat }
    fun setStockFilter(f: StockFilter) { _stockFilter.value = f }
    fun clearMessage() { _statusMessage.value = null }

    fun observeProduct(id: Long): Flow<ProductEntity?> = inventoryRepo.observeProduct(id)
    fun observeMovements(productId: Long): Flow<List<StockMovementEntity>> =
        inventoryRepo.observeMovementsForProduct(productId)

    suspend fun findByBarcode(barcode: String): ProductEntity? = inventoryRepo.findByBarcode(barcode)

    fun saveProduct(
        product: ProductEntity,
        actor: UserEntity?,
        onSuccess: (Long) -> Unit
    ) {
        viewModelScope.launch {
            val res = inventoryRepo.saveProduct(product, actor)
            res.onSuccess { id ->
                _statusMessage.value = "Product saved"
                onSuccess(id)
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Failed to save product"
            }
        }
    }

    fun deleteProduct(product: ProductEntity, actor: UserEntity?, onDeleted: () -> Unit) {
        viewModelScope.launch {
            inventoryRepo.deleteProduct(product, actor)
                .onSuccess {
                    _statusMessage.value = "Product deleted"
                    onDeleted()
                }
                .onFailure { _statusMessage.value = it.message ?: "Delete failed" }
        }
    }

    private data class InventoryBase(
        val products: List<ProductEntity>,
        val categories: List<CategoryEntity>,
        val suppliers: List<SupplierEntity>,
        val settings: BusinessSettingsEntity,
        val user: UserEntity?
    )
}
