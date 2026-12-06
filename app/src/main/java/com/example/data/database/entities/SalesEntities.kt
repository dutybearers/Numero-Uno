package com.example.data.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "sales",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["cashierId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["receiptNumber"], unique = true),
        Index(value = ["customerId"]),
        Index(value = ["cashierId"]),
        Index(value = ["createdAt"])
    ]
)
data class SaleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val receiptNumber: String,
    val customerId: Long? = null,
    val customerName: String = "Walk-in Customer",
    val cashierId: Long? = null,
    val cashierName: String = "Cashier",
    val subtotal: Double,
    val discountTotal: Double = 0.0,
    val taxAmount: Double = 0.0,
    val taxIncluded: Boolean = true,
    val totalAmount: Double,
    val amountPaid: Double,
    val changeDue: Double = 0.0,
    val outstandingBalance: Double = 0.0,
    val estimatedCostTotal: Double = 0.0,
    val estimatedGrossProfit: Double = 0.0,
    val paymentMethod: String, // CASH, BANK_TRANSFER, POS_TERMINAL, CARD, MIXED, CREDIT
    val status: String = "COMPLETED", // COMPLETED, PARTIAL_REFUND, REFUNDED, VOIDED
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "sale_items",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["saleId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index(value = ["saleId"]), Index(value = ["productId"])]
)
data class SaleItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val saleId: Long,
    val productId: Long? = null,
    val productName: String,
    val barcode: String = "",
    val unitName: String = "Pieces",
    val unitMultiplier: Double = 1.0,
    val quantity: Double,
    val baseQuantityDeducted: Double,
    val unitPrice: Double,
    val originalUnitPrice: Double,
    val costPriceAtSale: Double,
    val discountAmount: Double = 0.0,
    val lineTotal: Double,
    val lineProfit: Double
)

@Serializable
@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["saleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["saleId"]), Index(value = ["method"]), Index(value = ["createdAt"])]
)
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val saleId: Long,
    val method: String, // CASH, BANK_TRANSFER, POS_TERMINAL, CARD, CREDIT
    val amount: Double,
    val reference: String = "",
    val transferConfirmed: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "customer_payments",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["saleId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index(value = ["customerId"]), Index(value = ["saleId"]), Index(value = ["createdAt"])]
)
data class CustomerPaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val saleId: Long? = null,
    val amount: Double,
    val paymentMethod: String,
    val reference: String = "",
    val recordedBy: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "refunds",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["saleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["saleId"]), Index(value = ["createdAt"])]
)
data class RefundEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val saleId: Long,
    val receiptNumber: String,
    val refundAmount: Double,
    val refundMethod: String,
    val reason: String,
    val approvedBy: String,
    val processedBy: String,
    val restockItems: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "refund_items",
    foreignKeys = [
        ForeignKey(
            entity = RefundEntity::class,
            parentColumns = ["id"],
            childColumns = ["refundId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index(value = ["refundId"]), Index(value = ["productId"])]
)
data class RefundItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val refundId: Long,
    val saleItemId: Long,
    val productId: Long? = null,
    val productName: String,
    val quantityReturned: Double,
    val baseQuantityRestocked: Double,
    val refundAmount: Double
)
