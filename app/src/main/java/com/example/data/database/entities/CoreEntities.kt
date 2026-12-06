package com.example.data.database.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "categories",
    indices = [Index(value = ["name"], unique = true)]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val colorHex: String = "#059669",
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "suppliers",
    indices = [Index(value = ["supplierName"])]
)
data class SupplierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val supplierName: String,
    val contactPerson: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val businessName: String = "",
    val notes: String = "",
    val balanceOwed: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "products",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = SupplierEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplierId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["barcode"], unique = true),
        Index(value = ["sku"], unique = true),
        Index(value = ["categoryId"]),
        Index(value = ["supplierId"]),
        Index(value = ["name"])
    ]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val barcode: String,
    val sku: String,
    val categoryId: Long? = null,
    val categoryName: String = "General",
    val brand: String = "",
    val purchasePrice: Double,
    val sellingPrice: Double,
    val currentStock: Double,
    val minStock: Double = 5.0,
    val baseUnit: String = "Pieces",
    val altUnit: String? = null,
    val altUnitMultiplier: Double = 1.0,
    val altUnitSellingPrice: Double? = null,
    val supplierId: Long? = null,
    val imageUri: String? = null,
    val description: String = "",
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "customers",
    indices = [Index(value = ["name"]), Index(value = ["phone"])]
)
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val customerType: String = "Retail", // Retail, Wholesale, VIP
    val openingBalance: Double = 0.0,
    val totalPurchases: Double = 0.0,
    val outstandingBalance: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(
    tableName = "roles"
)
data class RoleEntity(
    @PrimaryKey val roleName: String, // ADMIN, MANAGER, CASHIER
    val displayName: String,
    val permissionsSummary: String
)

@Serializable
@Entity(
    tableName = "users",
    foreignKeys = [
        ForeignKey(
            entity = RoleEntity::class,
            parentColumns = ["roleName"],
            childColumns = ["role"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["username"], unique = true), Index(value = ["role"])]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fullName: String,
    val username: String,
    val passwordHash: String,
    val passwordSalt: String,
    val role: String, // ADMIN, MANAGER, CASHIER
    val isActive: Boolean = true,
    val canDiscount: Boolean = true,
    val canPriceOverride: Boolean = false,
    val canRefund: Boolean = false,
    val canCreditSale: Boolean = false,
    val canAdjustStock: Boolean = false,
    val canViewReports: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
