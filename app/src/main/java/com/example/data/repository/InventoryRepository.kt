package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.database.ShopScanDatabase
import com.example.data.database.dao.AuditLogDao
import com.example.data.database.dao.CategoryDao
import com.example.data.database.dao.ProductDao
import com.example.data.database.dao.StockMovementDao
import com.example.data.database.entities.AuditLogEntity
import com.example.data.database.entities.CategoryEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.database.entities.StockMovementEntity
import com.example.data.database.entities.UserEntity
import com.example.utils.BarcodeGenerator
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class InventoryRepository @Inject constructor(
    private val database: ShopScanDatabase,
    private val productDao: ProductDao,
    private val categoryDao: CategoryDao,
    private val stockMovementDao: StockMovementDao,
    private val auditLogDao: AuditLogDao
) {
    val activeProducts: Flow<List<ProductEntity>> = productDao.observeActiveProducts()
    val allProducts: Flow<List<ProductEntity>> = productDao.observeAllProducts()
    val lowStockProducts: Flow<List<ProductEntity>> = productDao.observeLowStockProducts()
    val outOfStockProducts: Flow<List<ProductEntity>> = productDao.observeOutOfStockProducts()
    val allCategories: Flow<List<CategoryEntity>> = categoryDao.observeAllCategories()
    val allStockMovements: Flow<List<StockMovementEntity>> = stockMovementDao.observeAllMovements()

    fun observeProduct(id: Long): Flow<ProductEntity?> = productDao.observeProductById(id)

    fun observeMovementsForProduct(productId: Long): Flow<List<StockMovementEntity>> =
        stockMovementDao.observeMovementsForProduct(productId)

    suspend fun findByBarcode(barcode: String): ProductEntity? =
        productDao.findByBarcode(barcode.trim())

    suspend fun getProductById(id: Long): ProductEntity? = productDao.getProductById(id)

    suspend fun ensureCategory(name: String, colorHex: String = "#059669"): CategoryEntity {
        val trimmed = name.trim().ifEmpty { "General" }
        val existing = categoryDao.findByName(trimmed)
        if (existing != null) return existing
        val newCat = CategoryEntity(name = trimmed, colorHex = colorHex)
        val id = categoryDao.insertCategory(newCat)
        return if (id > 0) newCat.copy(id = id) else categoryDao.findByName(trimmed) ?: newCat
    }

    suspend fun saveProduct(
        product: ProductEntity,
        actor: UserEntity?
    ): Result<Long> = runCatching {
        require(product.name.isNotBlank()) { "Product name is required" }
        require(product.purchasePrice >= 0.0) { "Purchase price cannot be negative" }
        require(product.sellingPrice >= 0.0) { "Selling price cannot be negative" }
        require(product.minStock >= 0.0) { "Minimum stock cannot be negative" }

        database.withTransaction {
            val category = ensureCategory(product.categoryName)
            val resolvedBarcode = product.barcode.trim().ifEmpty {
                var code = BarcodeGenerator.generateInternalCode()
                while (productDao.findByBarcode(code) != null) {
                    code = BarcodeGenerator.generateInternalCode()
                }
                code
            }
            val resolvedSku = product.sku.trim().ifEmpty {
                var sku = BarcodeGenerator.generateSku(product.name)
                while (productDao.findBySku(sku) != null) {
                    sku = BarcodeGenerator.generateSku(product.name)
                }
                sku
            }
            val now = System.currentTimeMillis()
            val normalized = product.copy(
                name = product.name.trim(),
                barcode = resolvedBarcode,
                sku = resolvedSku,
                categoryId = category.id,
                categoryName = category.name,
                updatedAt = now
            )

            if (normalized.id == 0L) {
                val duplicateBarcode = productDao.findByBarcode(normalized.barcode)
                require(duplicateBarcode == null) {
                    "Barcode ${normalized.barcode} is already assigned to ${duplicateBarcode?.name}"
                }
                val newId = productDao.insertProduct(normalized.copy(createdAt = now))
                if (normalized.currentStock != 0.0) {
                    stockMovementDao.insertMovement(
                        StockMovementEntity(
                            productId = newId,
                            productName = normalized.name,
                            movementType = "INITIAL",
                            previousQty = 0.0,
                            quantityDelta = normalized.currentStock,
                            newQty = normalized.currentStock,
                            reason = "Initial opening stock",
                            referenceId = normalized.sku,
                            userId = actor?.id,
                            userName = actor?.fullName ?: "System",
                            createdAt = now
                        )
                    )
                }
                auditLogDao.insertLog(
                    AuditLogEntity(
                        userId = actor?.id,
                        userName = actor?.fullName ?: "System",
                        userRole = actor?.role ?: "ADMIN",
                        action = "CREATE_PRODUCT",
                        module = "INVENTORY",
                        details = "Created ${normalized.name} (${normalized.barcode}) stock=${normalized.currentStock}"
                    )
                )
                newId
            } else {
                val existing = productDao.getProductById(normalized.id)
                    ?: throw IllegalArgumentException("Product not found")
                val duplicateBarcode = productDao.findByBarcode(normalized.barcode)
                require(duplicateBarcode == null || duplicateBarcode.id == normalized.id) {
                    "Barcode ${normalized.barcode} belongs to ${duplicateBarcode?.name}"
                }
                productDao.updateProduct(normalized.copy(createdAt = existing.createdAt))
                if (existing.currentStock != normalized.currentStock) {
                    val delta = normalized.currentStock - existing.currentStock
                    stockMovementDao.insertMovement(
                        StockMovementEntity(
                            productId = normalized.id,
                            productName = normalized.name,
                            movementType = "ADJUSTMENT_COUNT",
                            previousQty = existing.currentStock,
                            quantityDelta = delta,
                            newQty = normalized.currentStock,
                            reason = "Stock updated during product edit",
                            referenceId = normalized.sku,
                            userId = actor?.id,
                            userName = actor?.fullName ?: "System",
                            createdAt = now
                        )
                    )
                }
                auditLogDao.insertLog(
                    AuditLogEntity(
                        userId = actor?.id,
                        userName = actor?.fullName ?: "System",
                        userRole = actor?.role ?: "ADMIN",
                        action = "UPDATE_PRODUCT",
                        module = "INVENTORY",
                        details = "Updated ${normalized.name} (price=${normalized.sellingPrice}, stock=${normalized.currentStock})"
                    )
                )
                normalized.id
            }
        }
    }

    suspend fun deleteProduct(product: ProductEntity, actor: UserEntity?): Result<Unit> = runCatching {
        database.withTransaction {
            productDao.deleteProductById(product.id)
            auditLogDao.insertLog(
                AuditLogEntity(
                    userId = actor?.id,
                    userName = actor?.fullName ?: "System",
                    userRole = actor?.role ?: "ADMIN",
                    action = "DELETE_PRODUCT",
                    module = "INVENTORY",
                    details = "Deleted product ${product.name} (${product.barcode})"
                )
            )
        }
    }

    suspend fun adjustStock(
        productId: Long,
        adjustmentType: String,
        quantityInput: Double,
        reason: String,
        actor: UserEntity?
    ): Result<Double> = runCatching {
        require(reason.isNotBlank()) { "Adjustment reason is required" }
        require(quantityInput >= 0.0) { "Quantity cannot be negative" }

        database.withTransaction {
            val product = productDao.getProductById(productId)
                ?: throw IllegalArgumentException("Product not found")
            val prevQty = product.currentStock
            val newQty: Double
            val delta: Double
            when (adjustmentType) {
                "ADJUSTMENT_ADD" -> {
                    require(quantityInput > 0.0) { "Quantity to add must be greater than 0" }
                    delta = quantityInput
                    newQty = prevQty + quantityInput
                }
                "ADJUSTMENT_COUNT" -> {
                    newQty = quantityInput
                    delta = newQty - prevQty
                }
                "ADJUSTMENT_DAMAGE", "ADJUSTMENT_EXPIRED", "ADJUSTMENT_MISSING" -> {
                    require(quantityInput > 0.0) { "Quantity to remove must be greater than 0" }
                    require(prevQty >= quantityInput) {
                        "Cannot remove $quantityInput from available stock ($prevQty)"
                    }
                    delta = -quantityInput
                    newQty = prevQty - quantityInput
                }
                else -> throw IllegalArgumentException("Unknown adjustment type: $adjustmentType")
            }

            val now = System.currentTimeMillis()
            productDao.updateStock(productId, newQty, now)
            stockMovementDao.insertMovement(
                StockMovementEntity(
                    productId = productId,
                    productName = product.name,
                    movementType = adjustmentType,
                    previousQty = prevQty,
                    quantityDelta = delta,
                    newQty = newQty,
                    reason = reason.trim(),
                    referenceId = product.sku,
                    userId = actor?.id,
                    userName = actor?.fullName ?: "System",
                    createdAt = now
                )
            )
            auditLogDao.insertLog(
                AuditLogEntity(
                    userId = actor?.id,
                    userName = actor?.fullName ?: "System",
                    userRole = actor?.role ?: "ADMIN",
                    action = "STOCK_ADJUSTMENT",
                    module = "INVENTORY",
                    details = "${product.name}: $prevQty -> $newQty ($adjustmentType: $reason)"
                )
            )
            newQty
        }
    }
}
