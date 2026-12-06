package com.example.di

import android.content.Context
import androidx.room.Room
import com.example.data.database.ShopScanDatabase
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
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideShopScanDatabase(@ApplicationContext context: Context): ShopScanDatabase {
        return Room.databaseBuilder(
            context,
            ShopScanDatabase::class.java,
            ShopScanDatabase.DATABASE_NAME
        )
            .fallbackToDestructiveMigration(false)
            .build()
    }

    @Provides fun provideCategoryDao(db: ShopScanDatabase): CategoryDao = db.categoryDao()
    @Provides fun provideProductDao(db: ShopScanDatabase): ProductDao = db.productDao()
    @Provides fun provideStockMovementDao(db: ShopScanDatabase): StockMovementDao = db.stockMovementDao()
    @Provides fun provideSalesDao(db: ShopScanDatabase): SalesDao = db.salesDao()
    @Provides fun provideRefundDao(db: ShopScanDatabase): RefundDao = db.refundDao()
    @Provides fun provideCustomerDao(db: ShopScanDatabase): CustomerDao = db.customerDao()
    @Provides fun provideSupplierDao(db: ShopScanDatabase): SupplierDao = db.supplierDao()
    @Provides fun providePurchaseDao(db: ShopScanDatabase): PurchaseDao = db.purchaseDao()
    @Provides fun provideExpenseDao(db: ShopScanDatabase): ExpenseDao = db.expenseDao()
    @Provides fun provideRoleDao(db: ShopScanDatabase): RoleDao = db.roleDao()
    @Provides fun provideUserDao(db: ShopScanDatabase): UserDao = db.userDao()
    @Provides fun provideBusinessSettingsDao(db: ShopScanDatabase): BusinessSettingsDao = db.businessSettingsDao()
    @Provides fun provideAuditLogDao(db: ShopScanDatabase): AuditLogDao = db.auditLogDao()
}
