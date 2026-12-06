package com.example.data.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "purchases",
    foreignKeys = [
        ForeignKey(
            entity = SupplierEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplierId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["invoiceNumber"], unique = true),
        Index(value = ["supplierId"]),
        Index(value = ["purchaseDate"])
    ]
)
data class PurchaseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val invoiceNumber: String,
    val supplierId: Long? = null,
    val supplierName: String,
    val totalCost: Double,
    val amountPaid: Double,
    val outstandingBalance: Double,
    val paymentMethod: String,
    val recordedBy: String,
    val notes: String = "",
    val purchaseDate: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "purchase_items",
    foreignKeys = [
        ForeignKey(
            entity = PurchaseEntity::class,
            parentColumns = ["id"],
            childColumns = ["purchaseId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index(value = ["purchaseId"]), Index(value = ["productId"])]
)
data class PurchaseItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val purchaseId: Long,
    val productId: Long? = null,
    val productName: String,
    val quantity: Double,
    val unitCost: Double,
    val lineTotal: Double
)

@Serializable
@Entity(
    tableName = "supplier_payments",
    foreignKeys = [
        ForeignKey(
            entity = SupplierEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplierId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PurchaseEntity::class,
            parentColumns = ["id"],
            childColumns = ["purchaseId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index(value = ["supplierId"]), Index(value = ["purchaseId"]), Index(value = ["createdAt"])]
)
data class SupplierPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val supplierId: Long,
    val purchaseId: Long? = null,
    val amount: Double,
    val paymentMethod: String,
    val reference: String = "",
    val recordedBy: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "stock_movements",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["productId"]), Index(value = ["movementType"]), Index(value = ["createdAt"])]
)
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val productName: String,
    val movementType: String, // SALE, PURCHASE, REFUND, ADJUSTMENT_ADD, ADJUSTMENT_DAMAGE, ADJUSTMENT_EXPIRED, ADJUSTMENT_MISSING, ADJUSTMENT_COUNT, INITIAL
    val previousQty: Double,
    val quantityDelta: Double,
    val newQty: Double,
    val reason: String,
    val referenceId: String = "",
    val userId: Long? = null,
    val userName: String = "System",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "expenses",
    indices = [Index(value = ["category"]), Index(value = ["expenseDate"])]
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val category: String,
    val amount: Double,
    val paymentMethod: String,
    val description: String = "",
    val expenseDate: Long = System.currentTimeMillis(),
    val recordedBy: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "business_settings")
data class BusinessSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val businessName: String = "ShopScan Retail Store",
    val businessTagline: String = "Smart Selling. Simple Management.",
    val businessAddress: String = "",
    val phoneNumber: String = "",
    val email: String = "",
    val logoUri: String? = null,
    val currencyCode: String = "NGN",
    val currencySymbol: String = "₦",
    val taxPercentage: Double = 0.0,
    val taxIncludedInPrice: Boolean = true,
    val receiptHeader: String = "OFFICIAL SALES RECEIPT",
    val receiptFooter: String = "Thank you for shopping with us!",
    val defaultReceiptSize: String = "58mm", // 58mm or 80mm
    val defaultLowStockThreshold: Double = 5.0,
    val allowNegativeStock: Boolean = false,
    val themeMode: String = "SYSTEM", // SYSTEM, LIGHT, DARK
    val dateFormat: String = "dd MMM yyyy",
    val timeFormat: String = "hh:mm a",
    val backupReminderDays: Int = 7,
    val lastBackupTimestamp: Long = 0L,
    val printerAddress: String = "",
    val printerName: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "audit_logs",
    indices = [Index(value = ["createdAt"]), Index(value = ["module"])]
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long? = null,
    val userName: String,
    val userRole: String,
    val action: String,
    val module: String,
    val details: String,
    val createdAt: Long = System.currentTimeMillis()
)
