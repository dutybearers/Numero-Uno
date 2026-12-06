package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.database.entities.PaymentEntity
import com.example.data.database.entities.RefundEntity
import com.example.data.database.entities.RefundItemEntity
import com.example.data.database.entities.SaleEntity
import com.example.data.database.entities.SaleItemEntity
import kotlinx.coroutines.flow.Flow

data class SaleWithDetails(
    @Embedded val sale: SaleEntity,
    @Relation(parentColumn = "id", entityColumn = "saleId")
    val items: List<SaleItemEntity>,
    @Relation(parentColumn = "id", entityColumn = "saleId")
    val payments: List<PaymentEntity>,
    @Relation(parentColumn = "id", entityColumn = "saleId")
    val refunds: List<RefundEntity>
)

data class RefundWithItems(
    @Embedded val refund: RefundEntity,
    @Relation(parentColumn = "id", entityColumn = "refundId")
    val items: List<RefundItemEntity>
)

@Dao
interface SalesDao {
    @Transaction
    @Query("SELECT * FROM sales ORDER BY createdAt DESC")
    fun observeAllSalesWithDetails(): Flow<List<SaleWithDetails>>

    @Transaction
    @Query("SELECT * FROM sales WHERE id = :saleId LIMIT 1")
    fun observeSaleWithDetails(saleId: Long): Flow<SaleWithDetails?>

    @Transaction
    @Query("SELECT * FROM sales WHERE id = :saleId LIMIT 1")
    suspend fun getSaleWithDetails(saleId: Long): SaleWithDetails?

    @Transaction
    @Query("SELECT * FROM sales WHERE receiptNumber = :receiptNumber LIMIT 1")
    suspend fun findSaleByReceiptNumber(receiptNumber: String): SaleWithDetails?

    @Query("SELECT * FROM sales ORDER BY createdAt DESC LIMIT 10")
    fun observeRecentSales(): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales ORDER BY id ASC")
    suspend fun getAllSalesOnce(): List<SaleEntity>

    @Query("SELECT * FROM sale_items ORDER BY id ASC")
    suspend fun getAllSaleItemsOnce(): List<SaleItemEntity>

    @Query("SELECT * FROM payments ORDER BY id ASC")
    suspend fun getAllPaymentsOnce(): List<PaymentEntity>

    @Query("SELECT * FROM sales WHERE createdAt BETWEEN :startMillis AND :endMillis ORDER BY createdAt DESC")
    fun observeSalesInRange(startMillis: Long, endMillis: Long): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sale_items WHERE saleId IN (SELECT id FROM sales WHERE createdAt BETWEEN :startMillis AND :endMillis AND status != 'VOIDED')")
    fun observeSaleItemsInRange(startMillis: Long, endMillis: Long): Flow<List<SaleItemEntity>>

    @Query("SELECT * FROM payments WHERE createdAt BETWEEN :startMillis AND :endMillis")
    fun observePaymentsInRange(startMillis: Long, endMillis: Long): Flow<List<PaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSale(sale: SaleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllSales(sales: List<SaleEntity>)

    @Update
    suspend fun updateSale(sale: SaleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSaleItems(items: List<SaleItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayments(payments: List<PaymentEntity>)

    @Query("DELETE FROM payments")
    suspend fun clearAllPayments()

    @Query("DELETE FROM sale_items")
    suspend fun clearAllSaleItems()

    @Query("DELETE FROM sales")
    suspend fun clearAllSales()
}

@Dao
interface RefundDao {
    @Transaction
    @Query("SELECT * FROM refunds ORDER BY createdAt DESC")
    fun observeAllRefunds(): Flow<List<RefundWithItems>>

    @Query("SELECT * FROM refunds WHERE saleId = :saleId ORDER BY createdAt DESC")
    suspend fun getRefundsForSale(saleId: Long): List<RefundEntity>

    @Query("SELECT * FROM refunds ORDER BY id ASC")
    suspend fun getAllRefundsOnce(): List<RefundEntity>

    @Query("SELECT * FROM refund_items ORDER BY id ASC")
    suspend fun getAllRefundItemsOnce(): List<RefundItemEntity>

    @Query("SELECT * FROM refunds WHERE createdAt BETWEEN :startMillis AND :endMillis")
    fun observeRefundsInRange(startMillis: Long, endMillis: Long): Flow<List<RefundEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRefund(refund: RefundEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRefundItems(items: List<RefundItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllRefunds(refunds: List<RefundEntity>)

    @Query("DELETE FROM refund_items")
    suspend fun clearAllRefundItems()

    @Query("DELETE FROM refunds")
    suspend fun clearAllRefunds()
}
