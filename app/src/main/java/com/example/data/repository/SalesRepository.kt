package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.database.ShopScanDatabase
import com.example.data.database.dao.AuditLogDao
import com.example.data.database.dao.BusinessSettingsDao
import com.example.data.database.dao.CustomerDao
import com.example.data.database.dao.ProductDao
import com.example.data.database.dao.RefundDao
import com.example.data.database.dao.RefundWithItems
import com.example.data.database.dao.SaleWithDetails
import com.example.data.database.dao.SalesDao
import com.example.data.database.dao.StockMovementDao
import com.example.data.database.entities.AuditLogEntity
import com.example.data.database.entities.PaymentEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.database.entities.RefundEntity
import com.example.data.database.entities.RefundItemEntity
import com.example.data.database.entities.SaleEntity
import com.example.data.database.entities.SaleItemEntity
import com.example.data.database.entities.StockMovementEntity
import com.example.data.database.entities.UserEntity
import com.example.utils.BarcodeGenerator
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

data class CartLineRequest(
    val product: ProductEntity,
    val quantity: Double,
    val unitName: String,
    val unitMultiplier: Double,
    val unitPrice: Double,
    val originalUnitPrice: Double,
    val discountAmount: Double
) {
    val lineSubtotal: Double get() = quantity * unitPrice
    val lineTotal: Double get() = max(0.0, lineSubtotal - discountAmount)
    val baseQuantity: Double get() = quantity * unitMultiplier
}

data class PaymentSplitRequest(
    val method: String,
    val amount: Double,
    val reference: String = "",
    val transferConfirmed: Boolean = true
)

data class CheckoutTotals(
    val subtotal: Double,
    val itemDiscountTotal: Double,
    val cartDiscount: Double,
    val totalDiscount: Double,
    val taxAmount: Double,
    val taxIncluded: Boolean,
    val finalPayable: Double
)

data class RefundLineRequest(
    val saleItem: SaleItemEntity,
    val quantityToReturn: Double
)

@Singleton
class SalesRepository @Inject constructor(
    private val database: ShopScanDatabase,
    private val salesDao: SalesDao,
    private val refundDao: RefundDao,
    private val productDao: ProductDao,
    private val customerDao: CustomerDao,
    private val stockMovementDao: StockMovementDao,
    private val settingsDao: BusinessSettingsDao,
    private val auditLogDao: AuditLogDao
) {
    val allSales: Flow<List<SaleWithDetails>> = salesDao.observeAllSalesWithDetails()
    val recentSales: Flow<List<SaleEntity>> = salesDao.observeRecentSales()
    val allRefunds: Flow<List<RefundWithItems>> = refundDao.observeAllRefunds()

    fun observeSale(saleId: Long): Flow<SaleWithDetails?> = salesDao.observeSaleWithDetails(saleId)
    fun observeSalesInRange(startMillis: Long, endMillis: Long): Flow<List<SaleEntity>> =
        salesDao.observeSalesInRange(startMillis, endMillis)
    fun observeSaleItemsInRange(startMillis: Long, endMillis: Long): Flow<List<SaleItemEntity>> =
        salesDao.observeSaleItemsInRange(startMillis, endMillis)
    fun observePaymentsInRange(startMillis: Long, endMillis: Long): Flow<List<PaymentEntity>> =
        salesDao.observePaymentsInRange(startMillis, endMillis)
    fun observeRefundsInRange(startMillis: Long, endMillis: Long): Flow<List<RefundEntity>> =
        refundDao.observeRefundsInRange(startMillis, endMillis)

    suspend fun getSaleWithDetails(saleId: Long): SaleWithDetails? = salesDao.getSaleWithDetails(saleId)

    fun calculateCheckoutTotals(
        items: List<CartLineRequest>,
        cartDiscount: Double,
        taxPercentage: Double,
        taxIncludedInPrice: Boolean
    ): CheckoutTotals {
        val subtotal = items.sumOf { it.lineSubtotal }
        val itemDiscountTotal = items.sumOf { it.discountAmount }
        val safeCartDiscount = cartDiscount.coerceIn(0.0, max(0.0, subtotal - itemDiscountTotal))
        val totalDiscount = itemDiscountTotal + safeCartDiscount
        val netAfterDiscount = max(0.0, subtotal - totalDiscount)
        val rate = (taxPercentage.coerceAtLeast(0.0)) / 100.0
        val taxAmount: Double
        val finalPayable: Double
        if (rate <= 0.0) {
            taxAmount = 0.0
            finalPayable = netAfterDiscount
        } else if (taxIncludedInPrice) {
            taxAmount = netAfterDiscount * rate / (1.0 + rate)
            finalPayable = netAfterDiscount
        } else {
            taxAmount = netAfterDiscount * rate
            finalPayable = netAfterDiscount + taxAmount
        }
        return CheckoutTotals(
            subtotal = subtotal,
            itemDiscountTotal = itemDiscountTotal,
            cartDiscount = safeCartDiscount,
            totalDiscount = totalDiscount,
            taxAmount = taxAmount,
            taxIncluded = taxIncludedInPrice,
            finalPayable = finalPayable
        )
    }

    suspend fun completeSale(
        items: List<CartLineRequest>,
        cartDiscount: Double,
        payments: List<PaymentSplitRequest>,
        customerId: Long?,
        cashier: UserEntity?,
        allowNegativeStockOverride: Boolean = false,
        notes: String = ""
    ): Result<SaleWithDetails> = runCatching {
        require(items.isNotEmpty()) { "Shopping cart is empty" }
        require(items.all { it.quantity > 0.0 }) { "All item quantities must be greater than 0" }
        require(payments.isNotEmpty()) { "At least one payment entry is required" }

        payments.forEach { split ->
            require(split.amount >= 0.0) { "Payment amount cannot be negative" }
            if (split.method == "BANK_TRANSFER") {
                require(split.transferConfirmed) {
                    "Cashier must manually confirm that the bank transfer was received"
                }
            }
        }

        database.withTransaction {
            val settings = settingsDao.getSettingsOnce()
            val allowNegative = settings?.allowNegativeStock == true || allowNegativeStockOverride
            val taxRate = settings?.taxPercentage ?: 0.0
            val taxIncluded = settings?.taxIncludedInPrice ?: true

            val totals = calculateCheckoutTotals(items, cartDiscount, taxRate, taxIncluded)
            val paidNonCredit = payments.filter { it.method != "CREDIT" }.sumOf { it.amount }
            val changeDue = max(0.0, paidNonCredit - totals.finalPayable)
            val outstanding = max(0.0, totals.finalPayable - paidNonCredit)

            val customer = if (customerId != null) customerDao.getCustomerById(customerId) else null
            if (outstanding > 0.01) {
                require(customer != null) {
                    "Please select a registered customer to record a credit balance"
                }
            }

            // Re-validate stock inside transaction against fresh Room rows
            val freshProducts = mutableMapOf<Long, ProductEntity>()
            for (line in items) {
                val dbProduct = productDao.getProductById(line.product.id)
                    ?: throw IllegalStateException("Product ${line.product.name} no longer exists")
                val requiredBase = line.baseQuantity
                if (!allowNegative && dbProduct.currentStock + 1e-6 < requiredBase) {
                    throw IllegalStateException(
                        "Insufficient stock for ${dbProduct.name}: available ${dbProduct.currentStock} ${dbProduct.baseUnit}, requested $requiredBase"
                    )
                }
                freshProducts[dbProduct.id] = dbProduct
            }

            var receiptNumber = BarcodeGenerator.generateReceiptNumber()
            while (salesDao.findSaleByReceiptNumber(receiptNumber) != null) {
                receiptNumber = BarcodeGenerator.generateReceiptNumber()
            }

            val distinctMethods = payments.filter { it.amount > 0.0 }.map { it.method }.distinct()
            val summaryMethod = when {
                distinctMethods.isEmpty() -> "CREDIT"
                distinctMethods.size > 1 -> "MIXED"
                else -> distinctMethods.first()
            }

            val now = System.currentTimeMillis()

            // Calculate COGS and Gross Profit proportionally distributing cartDiscount across lines
            val netLinesSum = items.sumOf { it.lineTotal }.coerceAtLeast(1e-9)
            var totalCost = 0.0
            val builtItems = mutableListOf<SaleItemEntity>()

            for (line in items) {
                val dbProd = freshProducts.getValue(line.product.id)
                val baseQty = line.baseQuantity
                val costAtSale = dbProd.purchasePrice
                val lineCost = costAtSale * baseQty
                totalCost += lineCost

                val shareOfCartDiscount = if (totals.cartDiscount > 0.0) {
                    totals.cartDiscount * (line.lineTotal / netLinesSum)
                } else 0.0
                val netLineRevenueExTax = if (taxIncluded && taxRate > 0.0) {
                    max(0.0, line.lineTotal - shareOfCartDiscount) / (1.0 + taxRate / 100.0)
                } else {
                    max(0.0, line.lineTotal - shareOfCartDiscount)
                }
                val lineProfit = netLineRevenueExTax - lineCost

                builtItems.add(
                    SaleItemEntity(
                        saleId = 0L,
                        productId = dbProd.id,
                        productName = dbProd.name,
                        barcode = dbProd.barcode,
                        unitName = line.unitName,
                        unitMultiplier = line.unitMultiplier,
                        quantity = line.quantity,
                        baseQuantityDeducted = baseQty,
                        unitPrice = line.unitPrice,
                        originalUnitPrice = line.originalUnitPrice,
                        costPriceAtSale = costAtSale,
                        discountAmount = line.discountAmount,
                        lineTotal = line.lineTotal,
                        lineProfit = lineProfit
                    )
                )
            }

            val revenueExTax = max(0.0, totals.finalPayable - totals.taxAmount)
            val grossProfit = revenueExTax - totalCost

            val sale = SaleEntity(
                receiptNumber = receiptNumber,
                customerId = customer?.id,
                customerName = customer?.name ?: "Walk-in Customer",
                cashierId = cashier?.id,
                cashierName = cashier?.fullName ?: "Cashier",
                subtotal = totals.subtotal,
                discountTotal = totals.totalDiscount,
                taxAmount = totals.taxAmount,
                taxIncluded = totals.taxIncluded,
                totalAmount = totals.finalPayable,
                amountPaid = paidNonCredit,
                changeDue = changeDue,
                outstandingBalance = outstanding,
                estimatedCostTotal = totalCost,
                estimatedGrossProfit = grossProfit,
                paymentMethod = summaryMethod,
                status = "COMPLETED",
                notes = notes.trim(),
                createdAt = now
            )

            val saleId = salesDao.insertSale(sale)
            salesDao.insertSaleItems(builtItems.map { it.copy(saleId = saleId) })
            salesDao.insertPayments(
                payments.map {
                    PaymentEntity(
                        saleId = saleId,
                        method = it.method,
                        amount = it.amount,
                        reference = it.reference.trim(),
                        transferConfirmed = it.transferConfirmed,
                        createdAt = now
                    )
                }
            )

            // Deduct inventory & record stock movements
            val runningStock = freshProducts.mapValues { it.value.currentStock }.toMutableMap()
            for (line in items) {
                val prodId = line.product.id
                val prev = runningStock.getValue(prodId)
                val next = prev - line.baseQuantity
                runningStock[prodId] = next
                productDao.updateStock(prodId, next, now)
                stockMovementDao.insertMovement(
                    StockMovementEntity(
                        productId = prodId,
                        productName = line.product.name,
                        movementType = "SALE",
                        previousQty = prev,
                        quantityDelta = -line.baseQuantity,
                        newQty = next,
                        reason = "POS Sale $receiptNumber (${line.quantity} ${line.unitName})",
                        referenceId = receiptNumber,
                        userId = cashier?.id,
                        userName = cashier?.fullName ?: "Cashier",
                        createdAt = now
                    )
                )
            }

            // Update customer balance & lifetime purchases
            if (customer != null) {
                customerDao.updateCustomer(
                    customer.copy(
                        totalPurchases = customer.totalPurchases + totals.finalPayable,
                        outstandingBalance = customer.outstandingBalance + outstanding,
                        updatedAt = now
                    )
                )
            }

            auditLogDao.insertLog(
                AuditLogEntity(
                    userId = cashier?.id,
                    userName = cashier?.fullName ?: "Cashier",
                    userRole = cashier?.role ?: "CASHIER",
                    action = "COMPLETE_SALE",
                    module = "POS",
                    details = "Sale $receiptNumber total=${totals.finalPayable}, paid=$paidNonCredit, method=$summaryMethod"
                )
            )

            salesDao.getSaleWithDetails(saleId)
                ?: throw IllegalStateException("Failed to load saved sale")
        }
    }

    suspend fun processRefund(
        saleId: Long,
        linesToReturn: List<RefundLineRequest>,
        refundMethod: String,
        reason: String,
        restockItems: Boolean,
        approvedBy: String,
        processedBy: UserEntity?
    ): Result<RefundEntity> = runCatching {
        require(reason.isNotBlank()) { "Refund reason is required" }
        require(linesToReturn.any { it.quantityToReturn > 0.0 }) { "Select at least one item to return" }

        database.withTransaction {
            val details = salesDao.getSaleWithDetails(saleId)
                ?: throw IllegalArgumentException("Sale not found")
            val sale = details.sale
            require(sale.status != "REFUNDED") { "This sale has already been fully refunded" }

            val now = System.currentTimeMillis()
            var totalRefundAmount = 0.0
            val refundItems = mutableListOf<RefundItemEntity>()

            for (req in linesToReturn) {
                if (req.quantityToReturn <= 0.0) continue
                val saleItem = req.saleItem
                require(req.quantityToReturn <= saleItem.quantity + 1e-6) {
                    "Cannot return more than purchased for ${saleItem.productName}"
                }
                val fraction = (req.quantityToReturn / saleItem.quantity).coerceIn(0.0, 1.0)
                val itemRefund = saleItem.lineTotal * fraction
                val baseRestock = saleItem.baseQuantityDeducted * fraction
                totalRefundAmount += itemRefund

                refundItems.add(
                    RefundItemEntity(
                        refundId = 0L,
                        saleItemId = saleItem.id,
                        productId = saleItem.productId,
                        productName = saleItem.productName,
                        quantityReturned = req.quantityToReturn,
                        baseQuantityRestocked = if (restockItems) baseRestock else 0.0,
                        refundAmount = itemRefund
                    )
                )

                if (restockItems && saleItem.productId != null) {
                    val prod = productDao.getProductById(saleItem.productId)
                    if (prod != null) {
                        val nextQty = prod.currentStock + baseRestock
                        productDao.updateStock(prod.id, nextQty, now)
                        stockMovementDao.insertMovement(
                            StockMovementEntity(
                                productId = prod.id,
                                productName = prod.name,
                                movementType = "REFUND",
                                previousQty = prod.currentStock,
                                quantityDelta = baseRestock,
                                newQty = nextQty,
                                reason = "Refund for ${sale.receiptNumber}: $reason",
                                referenceId = sale.receiptNumber,
                                userId = processedBy?.id,
                                userName = processedBy?.fullName ?: "Manager",
                                createdAt = now
                            )
                        )
                    }
                }
            }

            val previousRefunded = details.refunds.sumOf { it.refundAmount }
            val cumulativeRefund = previousRefunded + totalRefundAmount
            val newStatus = if (cumulativeRefund + 0.01 >= sale.totalAmount) "REFUNDED" else "PARTIAL_REFUND"

            val refund = RefundEntity(
                saleId = sale.id,
                receiptNumber = sale.receiptNumber,
                refundAmount = totalRefundAmount,
                refundMethod = refundMethod,
                reason = reason.trim(),
                approvedBy = approvedBy,
                processedBy = processedBy?.fullName ?: approvedBy,
                restockItems = restockItems,
                createdAt = now
            )
            val refundId = refundDao.insertRefund(refund)
            refundDao.insertRefundItems(refundItems.map { it.copy(refundId = refundId) })

            val newOutstanding = max(0.0, sale.outstandingBalance - totalRefundAmount)
            salesDao.updateSale(sale.copy(status = newStatus, outstandingBalance = newOutstanding))

            if (sale.customerId != null && sale.outstandingBalance > 0.0) {
                val customer = customerDao.getCustomerById(sale.customerId)
                if (customer != null) {
                    val debtReduction = minOf(sale.outstandingBalance, totalRefundAmount)
                    customerDao.updateCustomer(
                        customer.copy(
                            outstandingBalance = max(0.0, customer.outstandingBalance - debtReduction),
                            updatedAt = now
                        )
                    )
                }
            }

            auditLogDao.insertLog(
                AuditLogEntity(
                    userId = processedBy?.id,
                    userName = processedBy?.fullName ?: approvedBy,
                    userRole = processedBy?.role ?: "MANAGER",
                    action = "PROCESS_REFUND",
                    module = "SALES",
                    details = "Refunded $totalRefundAmount on ${sale.receiptNumber} (approved by $approvedBy, restock=$restockItems)"
                )
            )

            refund.copy(id = refundId)
        }
    }
}
