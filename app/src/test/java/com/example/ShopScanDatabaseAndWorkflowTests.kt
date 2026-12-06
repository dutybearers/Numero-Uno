package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupManager
import com.example.data.database.ShopScanDatabase
import com.example.data.database.entities.ExpenseEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.database.entities.SupplierEntity
import com.example.data.preferences.AppPreferencesManager
import com.example.data.repository.AuthAndSystemRepository
import com.example.data.repository.CartLineRequest
import com.example.data.repository.InventoryRepository
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PaymentSplitRequest
import com.example.data.repository.PurchaseLineRequest
import com.example.data.repository.RefundLineRequest
import com.example.data.repository.SalesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShopScanDatabaseAndWorkflowTests {

    private lateinit var context: Context
    private lateinit var db: ShopScanDatabase
    private lateinit var prefs: AppPreferencesManager
    private lateinit var authRepo: AuthAndSystemRepository
    private lateinit var inventoryRepo: InventoryRepository
    private lateinit var salesRepo: SalesRepository
    private lateinit var ledgerRepo: LedgerRepository
    private lateinit var backupManager: BackupManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.databaseBuilder(context, ShopScanDatabase::class.java, "test_shopscan.db")
            .allowMainThreadQueries()
            .build()
        prefs = AppPreferencesManager(context)
        authRepo = AuthAndSystemRepository(
            database = db,
            roleDao = db.roleDao(),
            userDao = db.userDao(),
            settingsDao = db.businessSettingsDao(),
            auditLogDao = db.auditLogDao(),
            categoryDao = db.categoryDao(),
            supplierDao = db.supplierDao(),
            productDao = db.productDao(),
            customerDao = db.customerDao(),
            stockMovementDao = db.stockMovementDao(),
            prefs = prefs
        )
        inventoryRepo = InventoryRepository(
            database = db,
            productDao = db.productDao(),
            categoryDao = db.categoryDao(),
            stockMovementDao = db.stockMovementDao(),
            auditLogDao = db.auditLogDao()
        )
        salesRepo = SalesRepository(
            database = db,
            salesDao = db.salesDao(),
            refundDao = db.refundDao(),
            productDao = db.productDao(),
            customerDao = db.customerDao(),
            stockMovementDao = db.stockMovementDao(),
            settingsDao = db.businessSettingsDao(),
            auditLogDao = db.auditLogDao()
        )
        ledgerRepo = LedgerRepository(
            database = db,
            customerDao = db.customerDao(),
            supplierDao = db.supplierDao(),
            purchaseDao = db.purchaseDao(),
            productDao = db.productDao(),
            stockMovementDao = db.stockMovementDao(),
            expenseDao = db.expenseDao(),
            auditLogDao = db.auditLogDao()
        )
        backupManager = BackupManager(context, db)
    }

    @After
    fun teardown() {
        db.close()
        context.deleteDatabase("test_shopscan.db")
    }

    @Test
    fun `full offline retail workflow - auth, inventory, mixed checkout, refund, purchase, expense, backup restore`() = runTest {
        // 1. Offline initial owner setup & login
        val owner = authRepo.setupInitialOwner(
            businessName = "Abee Mini Mart",
            ownerName = "Mark Abee",
            username = "mark",
            password = "pass1234",
            currencyCode = "NGN",
            currencySymbol = "₦",
            loadDemoData = false
        ).getOrThrow()

        val loginResult = authRepo.login("mark", "pass1234")
        assertTrue(loginResult.isSuccess)

        // 2. Product creation, editing & barcode lookup
        val prodId = inventoryRepo.saveProduct(
            ProductEntity(
                name = "Peak Milk Tin",
                barcode = "8712400110023",
                sku = "PEAK-160",
                categoryName = "Groceries",
                purchasePrice = 400.0,
                sellingPrice = 550.0,
                currentStock = 20.0,
                minStock = 5.0,
                baseUnit = "Pieces",
                altUnit = "Dozens",
                altUnitMultiplier = 12.0,
                altUnitSellingPrice = 6000.0
            ),
            actor = owner
        ).getOrThrow()

        val found = inventoryRepo.findByBarcode("8712400110023")
        assertNotNull(found)
        assertEquals("Peak Milk Tin", found!!.name)

        // Edit product price
        inventoryRepo.saveProduct(found.copy(sellingPrice = 600.0), owner).getOrThrow()
        assertEquals(600.0, inventoryRepo.getProductById(prodId)!!.sellingPrice, 0.01)

        // 3. Supplier & Purchase stock addition with partial payment
        val supId = ledgerRepo.saveSupplier(
            SupplierEntity(supplierName = "Prime Wholesale", phone = "08030001111"),
            owner
        ).getOrThrow()

        val currentProd = inventoryRepo.getProductById(prodId)!!
        ledgerRepo.recordPurchase(
            supplierId = supId,
            supplierNameFallback = "Prime Wholesale",
            invoiceNumberInput = "INV-001",
            purchaseDate = System.currentTimeMillis(),
            items = listOf(PurchaseLineRequest(currentProd, quantity = 10.0, unitCost = 400.0)),
            paymentMethod = "CASH",
            amountPaid = 2500.0,
            notes = "Restock",
            actor = owner
        ).getOrThrow()

        assertEquals(30.0, inventoryRepo.getProductById(prodId)!!.currentStock, 0.01)
        assertEquals(1500.0, db.supplierDao().getSupplierById(supId)!!.balanceOwed, 0.01)

        // Pay remaining supplier balance
        ledgerRepo.recordSupplierPayment(supId, 1500.0, "BANK_TRANSFER", "TRF-10", "Cleared", owner).getOrThrow()
        assertEquals(0.0, db.supplierDao().getSupplierById(supId)!!.balanceOwed, 0.01)

        // 4. Customer creation + Mixed Payment POS Checkout + Change & Profit calculation
        val custId = ledgerRepo.saveCustomer(
            com.example.data.database.entities.CustomerEntity(name = "Bode Shopper", phone = "08022223333"),
            owner
        ).getOrThrow()

        // Sell 5 Pieces @ 600 = 3000, Cost = 5 * 400 = 2000, Gross Profit = 1000
        // Customer pays Mixed: Cash 1500 + Bank Transfer 2000 = 3500 -> Change Due = 500
        val saleDetails = salesRepo.completeSale(
            items = listOf(
                CartLineRequest(
                    product = inventoryRepo.getProductById(prodId)!!,
                    quantity = 5.0,
                    unitName = "Pieces",
                    unitMultiplier = 1.0,
                    unitPrice = 600.0,
                    originalUnitPrice = 600.0,
                    discountAmount = 0.0
                )
            ),
            cartDiscount = 0.0,
            payments = listOf(
                PaymentSplitRequest("CASH", 1500.0, transferConfirmed = true),
                PaymentSplitRequest("BANK_TRANSFER", 2000.0, reference = "NIP-99", transferConfirmed = true)
            ),
            customerId = custId,
            cashier = owner
        ).getOrThrow()

        assertEquals("MIXED", saleDetails.sale.paymentMethod)
        assertEquals(3000.0, saleDetails.sale.totalAmount, 0.01)
        assertEquals(3500.0, saleDetails.sale.amountPaid, 0.01)
        assertEquals(500.0, saleDetails.sale.changeDue, 0.01)
        assertEquals(1000.0, saleDetails.sale.estimatedGrossProfit, 0.01)
        assertEquals(25.0, inventoryRepo.getProductById(prodId)!!.currentStock, 0.01)

        // 5. Credit sale + Customer repayment
        val creditSale = salesRepo.completeSale(
            items = listOf(
                CartLineRequest(
                    product = inventoryRepo.getProductById(prodId)!!,
                    quantity = 2.0,
                    unitName = "Pieces",
                    unitMultiplier = 1.0,
                    unitPrice = 600.0,
                    originalUnitPrice = 600.0,
                    discountAmount = 0.0
                )
            ),
            cartDiscount = 0.0,
            payments = listOf(PaymentSplitRequest("CREDIT", 1200.0, transferConfirmed = true)),
            customerId = custId,
            cashier = owner
        ).getOrThrow()
        assertEquals(1200.0, creditSale.sale.outstandingBalance, 0.01)
        assertEquals(1200.0, db.customerDao().getCustomerById(custId)!!.outstandingBalance, 0.01)
        assertEquals(23.0, inventoryRepo.getProductById(prodId)!!.currentStock, 0.01)

        ledgerRepo.recordCustomerPayment(custId, 700.0, "CASH", "", "Part payment", owner).getOrThrow()
        assertEquals(500.0, db.customerDao().getCustomerById(custId)!!.outstandingBalance, 0.01)

        // 6. Refund restores stock and marks sale REFUNDED without deleting it
        val lineToReturn = saleDetails.items.first()
        salesRepo.processRefund(
            saleId = saleDetails.sale.id,
            linesToReturn = listOf(RefundLineRequest(lineToReturn, 2.0)),
            refundMethod = "CASH",
            reason = "Damaged lid",
            restockItems = true,
            approvedBy = owner.fullName,
            processedBy = owner
        ).getOrThrow()
        assertEquals(25.0, inventoryRepo.getProductById(prodId)!!.currentStock, 0.01)
        assertEquals("PARTIAL_REFUND", db.salesDao().getSaleWithDetails(saleDetails.sale.id)!!.sale.status)

        // 7. Expense & Net Operating Profit check
        ledgerRepo.saveExpense(
            ExpenseEntity(title = "Generator Fuel", category = "Generator Fuel", amount = 350.0, paymentMethod = "CASH"),
            owner
        ).getOrThrow()
        val totalExp = db.expenseDao().getAllExpensesOnce().sumOf { it.amount }
        assertEquals(350.0, totalExp, 0.01)

        // 8. Encrypted Backup & Atomic Restore
        val backupJson = backupManager.createBackupString("BackupSecret!").getOrThrow()
        // Wipe database
        db.productDao().clearAll()
        assertEquals(0, db.productDao().getAllProductsOnce().size)

        // Restore from encrypted archive
        val restored = backupManager.restoreFromBackupString(backupJson, "BackupSecret!").getOrThrow()
        assertEquals(1, restored.products.size)
        assertEquals(25.0, inventoryRepo.getProductById(prodId)!!.currentStock, 0.01)
        assertEquals(2, db.salesDao().getAllSalesOnce().size)

        // 9. Database persistence across DB close and reopen
        db.close()
        val reopened = Room.databaseBuilder(context, ShopScanDatabase::class.java, "test_shopscan.db")
            .allowMainThreadQueries()
            .build()
        val persistedProducts = reopened.productDao().getAllProductsOnce()
        assertEquals(1, persistedProducts.size)
        assertEquals("Peak Milk Tin", persistedProducts.first().name)
        reopened.close()
    }
}
