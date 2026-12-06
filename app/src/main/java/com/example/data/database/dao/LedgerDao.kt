package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.database.entities.CustomerEntity
import com.example.data.database.entities.CustomerPaymentEntity
import com.example.data.database.entities.ExpenseEntity
import com.example.data.database.entities.PurchaseEntity
import com.example.data.database.entities.PurchaseItemEntity
import com.example.data.database.entities.SupplierEntity
import com.example.data.database.entities.SupplierPaymentEntity
import kotlinx.coroutines.flow.Flow

data class PurchaseWithItems(
    @Embedded val purchase: PurchaseEntity,
    @Relation(parentColumn = "id", entityColumn = "purchaseId")
    val items: List<PurchaseItemEntity>
)

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers ORDER BY name ASC")
    fun observeAllCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    fun observeCustomerById(id: Long): Flow<CustomerEntity?>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getCustomerById(id: Long): CustomerEntity?

    @Query("SELECT * FROM customers WHERE outstandingBalance > 0 ORDER BY outstandingBalance DESC")
    fun observeDebtors(): Flow<List<CustomerEntity>>

    @Query("SELECT COALESCE(SUM(outstandingBalance), 0.0) FROM customers WHERE outstandingBalance > 0")
    fun observeTotalOutstandingDebts(): Flow<Double>

    @Query("SELECT * FROM customers ORDER BY id ASC")
    suspend fun getAllCustomersOnce(): List<CustomerEntity>

    @Query("SELECT * FROM customer_payments WHERE customerId = :customerId ORDER BY createdAt DESC")
    fun observeCustomerPayments(customerId: Long): Flow<List<CustomerPaymentEntity>>

    @Query("SELECT * FROM customer_payments ORDER BY id ASC")
    suspend fun getAllCustomerPaymentsOnce(): List<CustomerPaymentEntity>

    @Query("SELECT * FROM customer_payments WHERE createdAt BETWEEN :startMillis AND :endMillis")
    fun observeCustomerPaymentsInRange(startMillis: Long, endMillis: Long): Flow<List<CustomerPaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomer(customer: CustomerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllCustomers(customers: List<CustomerEntity>)

    @Update
    suspend fun updateCustomer(customer: CustomerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomerPayment(payment: CustomerPaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllCustomerPayments(payments: List<CustomerPaymentEntity>)

    @Query("DELETE FROM customer_payments")
    suspend fun clearAllCustomerPayments()

    @Query("DELETE FROM customers")
    suspend fun clearAllCustomers()
}

@Dao
interface SupplierDao {
    @Query("SELECT * FROM suppliers ORDER BY supplierName ASC")
    fun observeAllSuppliers(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers WHERE id = :id LIMIT 1")
    suspend fun getSupplierById(id: Long): SupplierEntity?

    @Query("SELECT * FROM suppliers WHERE id = :id LIMIT 1")
    fun observeSupplierById(id: Long): Flow<SupplierEntity?>

    @Query("SELECT * FROM suppliers ORDER BY id ASC")
    suspend fun getAllSuppliersOnce(): List<SupplierEntity>

    @Query("SELECT * FROM supplier_payments WHERE supplierId = :supplierId ORDER BY createdAt DESC")
    fun observeSupplierPayments(supplierId: Long): Flow<List<SupplierPaymentEntity>>

    @Query("SELECT * FROM supplier_payments ORDER BY id ASC")
    suspend fun getAllSupplierPaymentsOnce(): List<SupplierPaymentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSupplier(supplier: SupplierEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllSuppliers(suppliers: List<SupplierEntity>)

    @Update
    suspend fun updateSupplier(supplier: SupplierEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSupplierPayment(payment: SupplierPaymentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllSupplierPayments(payments: List<SupplierPaymentEntity>)

    @Query("DELETE FROM supplier_payments")
    suspend fun clearAllSupplierPayments()

    @Query("DELETE FROM suppliers")
    suspend fun clearAllSuppliers()
}

@Dao
interface PurchaseDao {
    @Transaction
    @Query("SELECT * FROM purchases ORDER BY purchaseDate DESC")
    fun observeAllPurchasesWithItems(): Flow<List<PurchaseWithItems>>

    @Transaction
    @Query("SELECT * FROM purchases WHERE supplierId = :supplierId ORDER BY purchaseDate DESC")
    fun observePurchasesForSupplier(supplierId: Long): Flow<List<PurchaseWithItems>>

    @Query("SELECT * FROM purchases WHERE purchaseDate BETWEEN :startMillis AND :endMillis ORDER BY purchaseDate DESC")
    fun observePurchasesInRange(startMillis: Long, endMillis: Long): Flow<List<PurchaseEntity>>

    @Query("SELECT * FROM purchases ORDER BY id ASC")
    suspend fun getAllPurchasesOnce(): List<PurchaseEntity>

    @Query("SELECT * FROM purchase_items ORDER BY id ASC")
    suspend fun getAllPurchaseItemsOnce(): List<PurchaseItemEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPurchase(purchase: PurchaseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllPurchases(purchases: List<PurchaseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPurchaseItems(items: List<PurchaseItemEntity>)

    @Query("DELETE FROM purchase_items")
    suspend fun clearAllPurchaseItems()

    @Query("DELETE FROM purchases")
    suspend fun clearAllPurchases()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY expenseDate DESC")
    fun observeAllExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE expenseDate BETWEEN :startMillis AND :endMillis ORDER BY expenseDate DESC")
    fun observeExpensesInRange(startMillis: Long, endMillis: Long): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY id ASC")
    suspend fun getAllExpensesOnce(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllExpenses(expenses: List<ExpenseEntity>)

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpenseById(id: Long)

    @Query("DELETE FROM expenses")
    suspend fun clearAllExpenses()
}
