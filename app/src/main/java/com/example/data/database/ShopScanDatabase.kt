package com.example.data.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.data.database.dao.AuditLogDao
import com.example.data.database.dao.BusinessSettingsDao
import com.example.data.database.dao.CategoryDao
import com.example.data.database.dao.CustomerDao
import com.example.data.database.dao.ExpenseDao
import com.example.data.database.dao.ProductDao
import com.example.data.database.dao.PurchaseDao
import com.example.data.database.dao.RefundDao
import com.example.data.database.dao.RoleDao
import com.example.data.database.dao.SalesDao
import com.example.data.database.dao.StockMovementDao
import com.example.data.database.dao.SupplierDao
import com.example.data.database.dao.UserDao
import com.example.data.database.entities.AuditLogEntity
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.CategoryEntity
import com.example.data.database.entities.CustomerEntity
import com.example.data.database.entities.CustomerPaymentEntity
import com.example.data.database.entities.ExpenseEntity
import com.example.data.database.entities.PaymentEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.database.entities.PurchaseEntity
import com.example.data.database.entities.PurchaseItemEntity
import com.example.data.database.entities.RefundEntity
import com.example.data.database.entities.RefundItemEntity
import com.example.data.database.entities.RoleEntity
import com.example.data.database.entities.SaleEntity
import com.example.data.database.entities.SaleItemEntity
import com.example.data.database.entities.StockMovementEntity
import com.example.data.database.entities.SupplierEntity
import com.example.data.database.entities.SupplierPaymentEntity
import com.example.data.database.entities.UserEntity

@Database(
    entities = [
        CategoryEntity::class,
        SupplierEntity::class,
        ProductEntity::class,
        CustomerEntity::class,
        RoleEntity::class,
        UserEntity::class,
        SaleEntity::class,
        SaleItemEntity::class,
        PaymentEntity::class,
        CustomerPaymentEntity::class,
        RefundEntity::class,
        RefundItemEntity::class,
        PurchaseEntity::class,
        PurchaseItemEntity::class,
        SupplierPaymentEntity::class,
        StockMovementEntity::class,
        ExpenseEntity::class,
        BusinessSettingsEntity::class,
        AuditLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ShopScanDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun productDao(): ProductDao
    abstract fun stockMovementDao(): StockMovementDao
    abstract fun salesDao(): SalesDao
    abstract fun refundDao(): RefundDao
    abstract fun customerDao(): CustomerDao
    abstract fun supplierDao(): SupplierDao
    abstract fun purchaseDao(): PurchaseDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun roleDao(): RoleDao
    abstract fun userDao(): UserDao
    abstract fun businessSettingsDao(): BusinessSettingsDao
    abstract fun auditLogDao(): AuditLogDao

    companion object {
        const val DATABASE_NAME = "shopscan_pos.db"
    }
}
