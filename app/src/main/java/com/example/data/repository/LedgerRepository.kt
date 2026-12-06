package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.database.ShopScanDatabase
import com.example.data.database.dao.AuditLogDao
import com.example.data.database.dao.CustomerDao
import com.example.data.database.dao.ExpenseDao
import com.example.data.database.dao.ProductDao
import com.example.data.database.dao.PurchaseDao
import com.example.data.database.dao.PurchaseWithItems
import com.example.data.database.dao.StockMovementDao
import com.example.data.database.dao.SupplierDao
import com.example.data.database.entities.AuditLogEntity
import com.example.data.database.entities.CustomerEntity
import com.example.data.database.entities.CustomerPaymentEntity
import com.example.data.database.entities.ExpenseEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.database.entities.PurchaseEntity
import com.example.data.database.entities.PurchaseItemEntity
import com.example.data.database.entities.StockMovementEntity
import com.example.data.database.entities.SupplierEntity
import com.example.data.database.entities.SupplierPaymentEntity
import com.example.data.database.entities.UserEntity
import com.example.utils.BarcodeGenerator
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

data class PurchaseLineRequest(
    val product: ProductEntity,
    val quantity: Double,
    val unitCost: Double
) {
    val lineTotal: Double get() = quantity * unitCost
}

@Singleton
class LedgerRepository @Inject constructor(
    private val database: ShopScanDatabase,
    private val customerDao: CustomerDao,
    private val supplierDao: SupplierDao,
    private val purchaseDao: PurchaseDao,
    private val productDao: ProductDao,
    private val stockMovementDao: StockMovementDao,
    private val expenseDao: ExpenseDao,
    private val auditLogDao: AuditLogDao
) {
    val allCustomers: Flow<List<CustomerEntity>> = customerDao.observeAllCustomers()
    val debtors: Flow<List<CustomerEntity>> = customerDao.observeDebtors()
    val totalOutstandingDebts: Flow<Double> = customerDao.observeTotalOutstandingDebts()

    val allSuppliers: Flow<List<SupplierEntity>> = supplierDao.observeAllSuppliers()
    val allPurchases: Flow<List<PurchaseWithItems>> = purchaseDao.observeAllPurchasesWithItems()
    val allExpenses: Flow<List<ExpenseEntity>> = expenseDao.observeAllExpenses()

    fun observeCustomer(id: Long): Flow<CustomerEntity?> = customerDao.observeCustomerById(id)
    fun observeCustomerPayments(customerId: Long): Flow<List<CustomerPaymentEntity>> =
        customerDao.observeCustomerPayments(customerId)
    fun observeCustomerPaymentsInRange(start: Long, end: Long): Flow<List<CustomerPaymentEntity>> =
        customerDao.observeCustomerPaymentsInRange(start, end)

    fun observeSupplier(id: Long): Flow<SupplierEntity?> = supplierDao.observeSupplierById(id)
    fun observeSupplierPurchases(supplierId: Long): Flow<List<PurchaseWithItems>> =
        purchaseDao.observePurchasesForSupplier(supplierId)
    fun observeSupplierPayments(supplierId: Long): Flow<List<SupplierPaymentEntity>> =
        supplierDao.observeSupplierPayments(supplierId)

    fun observePurchasesInRange(start: Long, end: Long): Flow<List<PurchaseEntity>> =
        purchaseDao.observePurchasesInRange(start, end)
    fun observeExpensesInRange(start: Long, end: Long): Flow<List<ExpenseEntity>> =
        expenseDao.observeExpensesInRange(start, end)

    suspend fun saveCustomer(customer: CustomerEntity, actor: UserEntity?): Result<Long> = runCatching {
        require(customer.name.isNotBlank()) { "Customer name is required" }
        val now = System.currentTimeMillis()
        if (customer.id == 0L) {
            val toInsert = customer.copy(
                name = customer.name.trim(),
                outstandingBalance = customer.openingBalance.coerceAtLeast(0.0),
                createdAt = now,
                updatedAt = now
            )
            val id = customerDao.insertCustomer(toInsert)
            auditLogDao.insertLog(
                AuditLogEntity(
                    userId = actor?.id,
                    userName = actor?.fullName ?: "Staff",
                    userRole = actor?.role ?: "CASHIER",
                    action = "CREATE_CUSTOMER",
                    module = "CUSTOMERS",
                    details = "Added customer ${toInsert.name}"
                )
            )
            id
        } else {
            val updated = customer.copy(name = customer.name.trim(), updatedAt = now)
            customerDao.updateCustomer(updated)
            updated.id
        }
    }

    suspend fun recordCustomerPayment(
        customerId: Long,
        amount: Double,
        paymentMethod: String,
        reference: String,
        notes: String,
        actor: UserEntity?
    ): Result<Unit> = runCatching {
        require(amount > 0.0) { "Payment amount must be greater than 0" }
        database.withTransaction {
            val customer = customerDao.getCustomerById(customerId)
                ?: throw IllegalArgumentException("Customer not found")
            val now = System.currentTimeMillis()
            customerDao.insertCustomerPayment(
                CustomerPaymentEntity(
                    customerId = customerId,
                    amount = amount,
                    paymentMethod = paymentMethod,
                    reference = reference.trim(),
                    recordedBy = actor?.fullName ?: "Staff",
                    notes = notes.trim(),
                    createdAt = now
                )
            )
            customerDao.updateCustomer(
                customer.copy(
                    outstandingBalance = max(0.0, customer.outstandingBalance - amount),
                    updatedAt = now
                )
            )
            auditLogDao.insertLog(
                AuditLogEntity(
                    userId = actor?.id,
                    userName = actor?.fullName ?: "Staff",
                    userRole = actor?.role ?: "CASHIER",
                    action = "CUSTOMER_PAYMENT",
                    module = "CUSTOMERS",
                    details = "Recorded payment of $amount from ${customer.name} ($paymentMethod)"
                )
            )
        }
    }

    suspend fun saveSupplier(supplier: SupplierEntity, actor: UserEntity?): Result<Long> = runCatching {
        require(supplier.supplierName.isNotBlank()) { "Supplier name is required" }
        val now = System.currentTimeMillis()
        if (supplier.id == 0L) {
            val id = supplierDao.insertSupplier(
                supplier.copy(supplierName = supplier.supplierName.trim(), createdAt = now, updatedAt = now)
            )
            auditLogDao.insertLog(
                AuditLogEntity(
                    userId = actor?.id,
                    userName = actor?.fullName ?: "Manager",
                    userRole = actor?.role ?: "MANAGER",
                    action = "CREATE_SUPPLIER",
                    module = "SUPPLIERS",
                    details = "Added supplier ${supplier.supplierName}"
                )
            )
            id
        } else {
            supplierDao.updateSupplier(
                supplier.copy(supplierName = supplier.supplierName.trim(), updatedAt = now)
            )
            supplier.id
        }
    }

    suspend fun recordPurchase(
        supplierId: Long?,
        supplierNameFallback: String,
        invoiceNumberInput: String,
        purchaseDate: Long,
        items: List<PurchaseLineRequest>,
        paymentMethod: String,
        amountPaid: Double,
        notes: String,
        actor: UserEntity?
    ): Result<Long> = runCatching {
        require(items.isNotEmpty()) { "Add at least one product to receive" }
        require(items.all { it.quantity > 0.0 && it.unitCost >= 0.0 }) {
            "Quantities must be positive and costs non-negative"
        }
        require(amountPaid >= 0.0) { "Amount paid cannot be negative" }

        database.withTransaction {
            val supplier = supplierId?.let { supplierDao.getSupplierById(it) }
            val resolvedSupplierName = supplier?.supplierName ?: supplierNameFallback.ifBlank { "Walk-in Supplier" }
            val totalCost = items.sumOf { it.lineTotal }
            val safePaid = amountPaid.coerceAtMost(totalCost)
            val outstanding = max(0.0, totalCost - safePaid)
            val invoiceNumber = invoiceNumberInput.trim().ifEmpty { BarcodeGenerator.generatePurchaseInvoice() }
            val now = System.currentTimeMillis()

            val purchaseId = purchaseDao.insertPurchase(
                PurchaseEntity(
                    invoiceNumber = invoiceNumber,
                    supplierId = supplier?.id,
                    supplierName = resolvedSupplierName,
                    totalCost = totalCost,
                    amountPaid = safePaid,
                    outstandingBalance = outstanding,
                    paymentMethod = paymentMethod,
                    recordedBy = actor?.fullName ?: "Manager",
                    notes = notes.trim(),
                    purchaseDate = purchaseDate,
                    createdAt = now
                )
            )

            purchaseDao.insertPurchaseItems(
                items.map {
                    PurchaseItemEntity(
                        purchaseId = purchaseId,
                        productId = it.product.id,
                        productName = it.product.name,
                        quantity = it.quantity,
                        unitCost = it.unitCost,
                        lineTotal = it.lineTotal
                    )
                }
            )

            for (line in items) {
                val prod = productDao.getProductById(line.product.id) ?: continue
                val nextStock = prod.currentStock + line.quantity
                productDao.updateProduct(
                    prod.copy(
                        currentStock = nextStock,
                        purchasePrice = line.unitCost,
                        supplierId = supplier?.id ?: prod.supplierId,
                        updatedAt = now
                    )
                )
                stockMovementDao.insertMovement(
                    StockMovementEntity(
                        productId = prod.id,
                        productName = prod.name,
                        movementType = "PURCHASE",
                        previousQty = prod.currentStock,
                        quantityDelta = line.quantity,
                        newQty = nextStock,
                        reason = "Stock received ($invoiceNumber from $resolvedSupplierName)",
                        referenceId = invoiceNumber,
                        userId = actor?.id,
                        userName = actor?.fullName ?: "Manager",
                        createdAt = now
                    )
                )
            }

            if (supplier != null) {
                supplierDao.updateSupplier(
                    supplier.copy(
                        balanceOwed = supplier.balanceOwed + outstanding,
                        updatedAt = now
                    )
                )
            }

            auditLogDao.insertLog(
                AuditLogEntity(
                    userId = actor?.id,
                    userName = actor?.fullName ?: "Manager",
                    userRole = actor?.role ?: "MANAGER",
                    action = "RECORD_PURCHASE",
                    module = "PURCHASES",
                    details = "Received $invoiceNumber total=$totalCost paid=$safePaid from $resolvedSupplierName"
                )
            )
            purchaseId
        }
    }

    suspend fun recordSupplierPayment(
        supplierId: Long,
        amount: Double,
        paymentMethod: String,
        reference: String,
        notes: String,
        actor: UserEntity?
    ): Result<Unit> = runCatching {
        require(amount > 0.0) { "Payment amount must be greater than 0" }
        database.withTransaction {
            val supplier = supplierDao.getSupplierById(supplierId)
                ?: throw IllegalArgumentException("Supplier not found")
            val now = System.currentTimeMillis()
            supplierDao.insertSupplierPayment(
                SupplierPaymentEntity(
                    supplierId = supplierId,
                    amount = amount,
                    paymentMethod = paymentMethod,
                    reference = reference.trim(),
                    recordedBy = actor?.fullName ?: "Manager",
                    notes = notes.trim(),
                    createdAt = now
                )
            )
            supplierDao.updateSupplier(
                supplier.copy(
                    balanceOwed = max(0.0, supplier.balanceOwed - amount),
                    updatedAt = now
                )
            )
            auditLogDao.insertLog(
                AuditLogEntity(
                    userId = actor?.id,
                    userName = actor?.fullName ?: "Manager",
                    userRole = actor?.role ?: "MANAGER",
                    action = "SUPPLIER_PAYMENT",
                    module = "SUPPLIERS",
                    details = "Paid $amount to ${supplier.supplierName} ($paymentMethod)"
                )
            )
        }
    }

    suspend fun saveExpense(expense: ExpenseEntity, actor: UserEntity?): Result<Long> = runCatching {
        require(expense.title.isNotBlank()) { "Expense title is required" }
        require(expense.amount > 0.0) { "Expense amount must be greater than 0" }
        val now = System.currentTimeMillis()
        if (expense.id == 0L) {
            val id = expenseDao.insertExpense(
                expense.copy(
                    title = expense.title.trim(),
                    recordedBy = actor?.fullName ?: expense.recordedBy,
                    createdAt = now,
                    updatedAt = now
                )
            )
            auditLogDao.insertLog(
                AuditLogEntity(
                    userId = actor?.id,
                    userName = actor?.fullName ?: "Staff",
                    userRole = actor?.role ?: "ADMIN",
                    action = "ADD_EXPENSE",
                    module = "EXPENSES",
                    details = "Recorded ${expense.category}: ${expense.title} (${expense.amount})"
                )
            )
            id
        } else {
            expenseDao.updateExpense(expense.copy(title = expense.title.trim(), updatedAt = now))
            expense.id
        }
    }

    suspend fun deleteExpense(expense: ExpenseEntity, actor: UserEntity?) {
        expenseDao.deleteExpenseById(expense.id)
        auditLogDao.insertLog(
            AuditLogEntity(
                userId = actor?.id,
                userName = actor?.fullName ?: "Admin",
                userRole = actor?.role ?: "ADMIN",
                action = "DELETE_EXPENSE",
                module = "EXPENSES",
                details = "Deleted expense ${expense.title} (${expense.amount})"
            )
        )
    }
}
