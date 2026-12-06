package com.example.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.data.database.ShopScanDatabase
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
import com.example.utils.BackupCryptoUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupPayload(
    val formatVersion: Int = 1,
    val exportedAt: Long,
    val categories: List<CategoryEntity> = emptyList(),
    val suppliers: List<SupplierEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val roles: List<RoleEntity> = emptyList(),
    val users: List<UserEntity> = emptyList(),
    val sales: List<SaleEntity> = emptyList(),
    val saleItems: List<SaleItemEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val customerPayments: List<CustomerPaymentEntity> = emptyList(),
    val refunds: List<RefundEntity> = emptyList(),
    val refundItems: List<RefundItemEntity> = emptyList(),
    val purchases: List<PurchaseEntity> = emptyList(),
    val purchaseItems: List<PurchaseItemEntity> = emptyList(),
    val supplierPayments: List<SupplierPaymentEntity> = emptyList(),
    val stockMovements: List<StockMovementEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val businessSettings: BusinessSettingsEntity? = null,
    val auditLogs: List<AuditLogEntity> = emptyList()
)

@Serializable
data class BackupEnvelope(
    val app: String = "ShopScanPOS",
    val schemaVersion: Int = 1,
    val encrypted: Boolean = false,
    val checksumSha256: String,
    val saltBase64: String = "",
    val ivBase64: String = "",
    val payloadJsonOrCipher: String
)

data class BackupInspectSummary(
    val isEncrypted: Boolean,
    val exportedAt: Long?,
    val productCount: Int?,
    val saleCount: Int?,
    val customerCount: Int?,
    val rawEnvelope: BackupEnvelope
)

@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: ShopScanDatabase
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    suspend fun createBackupString(password: String?): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val now = System.currentTimeMillis()
            val payload = BackupPayload(
                exportedAt = now,
                categories = database.categoryDao().getAllCategoriesOnce(),
                suppliers = database.supplierDao().getAllSuppliersOnce(),
                products = database.productDao().getAllProductsOnce(),
                customers = database.customerDao().getAllCustomersOnce(),
                roles = database.roleDao().getAllRolesOnce(),
                users = database.userDao().getAllUsersOnce(),
                sales = database.salesDao().getAllSalesOnce(),
                saleItems = database.salesDao().getAllSaleItemsOnce(),
                payments = database.salesDao().getAllPaymentsOnce(),
                customerPayments = database.customerDao().getAllCustomerPaymentsOnce(),
                refunds = database.refundDao().getAllRefundsOnce(),
                refundItems = database.refundDao().getAllRefundItemsOnce(),
                purchases = database.purchaseDao().getAllPurchasesOnce(),
                purchaseItems = database.purchaseDao().getAllPurchaseItemsOnce(),
                supplierPayments = database.supplierDao().getAllSupplierPaymentsOnce(),
                stockMovements = database.stockMovementDao().getAllMovementsOnce(),
                expenses = database.expenseDao().getAllExpensesOnce(),
                businessSettings = database.businessSettingsDao().getSettingsOnce(),
                auditLogs = database.auditLogDao().getAllLogsOnce()
            )
            val payloadStr = json.encodeToString(payload)
            val checksum = BackupCryptoUtils.sha256Hex(payloadStr)

            val envelope = if (!password.isNullOrBlank()) {
                val enc = BackupCryptoUtils.encrypt(payloadStr, password)
                BackupEnvelope(
                    encrypted = true,
                    checksumSha256 = checksum,
                    saltBase64 = enc.saltBase64,
                    ivBase64 = enc.ivBase64,
                    payloadJsonOrCipher = enc.cipherTextBase64
                )
            } else {
                BackupEnvelope(
                    encrypted = false,
                    checksumSha256 = checksum,
                    payloadJsonOrCipher = payloadStr
                )
            }

            val currentSettings = database.businessSettingsDao().getSettingsOnce() ?: BusinessSettingsEntity()
            database.businessSettingsDao().upsertSettings(currentSettings.copy(lastBackupTimestamp = now))

            json.encodeToString(envelope)
        }
    }

    suspend fun exportBackupToUri(uri: Uri, password: String?): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val data = createBackupString(password).getOrThrow()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(data.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: throw IllegalStateException("Unable to open destination file for writing")
        }
    }

    suspend fun exportBackupToTempFile(password: String?): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val data = createBackupString(password).getOrThrow()
            val fileName = "ShopScan_Backup_${System.currentTimeMillis()}.shopscan"
            val file = File(context.cacheDir, fileName)
            file.writeText(data, Charsets.UTF_8)
            file
        }
    }

    fun inspectBackupString(rawContent: String): Result<BackupInspectSummary> = runCatching {
        val envelope = json.decodeFromString<BackupEnvelope>(rawContent)
        require(envelope.app == "ShopScanPOS") { "Invalid backup file: not a ShopScan POS backup" }
        require(envelope.schemaVersion <= 1) { "Backup was created with a newer app version" }
        if (!envelope.encrypted) {
            val actualHash = BackupCryptoUtils.sha256Hex(envelope.payloadJsonOrCipher)
            require(actualHash == envelope.checksumSha256) {
                "Backup file integrity check failed (file may be corrupted)"
            }
            val payload = json.decodeFromString<BackupPayload>(envelope.payloadJsonOrCipher)
            BackupInspectSummary(
                isEncrypted = false,
                exportedAt = payload.exportedAt,
                productCount = payload.products.size,
                saleCount = payload.sales.size,
                customerCount = payload.customers.size,
                rawEnvelope = envelope
            )
        } else {
            BackupInspectSummary(
                isEncrypted = true,
                exportedAt = null,
                productCount = null,
                saleCount = null,
                customerCount = null,
                rawEnvelope = envelope
            )
        }
    }

    suspend fun readUriContent(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: throw IllegalStateException("Unable to read selected backup file")
        }
    }

    suspend fun restoreFromBackupString(rawContent: String, password: String?): Result<BackupPayload> =
        withContext(Dispatchers.IO) {
            runCatching {
                val envelope = json.decodeFromString<BackupEnvelope>(rawContent)
                require(envelope.app == "ShopScanPOS") { "Not a valid ShopScan POS backup file" }

                val plainPayloadJson = if (envelope.encrypted) {
                    require(!password.isNullOrBlank()) { "Backup password is required" }
                    try {
                        BackupCryptoUtils.decrypt(
                            BackupCryptoUtils.EncryptedPayload(
                                saltBase64 = envelope.saltBase64,
                                ivBase64 = envelope.ivBase64,
                                cipherTextBase64 = envelope.payloadJsonOrCipher
                            ),
                            password
                        )
                    } catch (_: Exception) {
                        throw IllegalArgumentException("Incorrect backup password or corrupted encrypted file")
                    }
                } else {
                    envelope.payloadJsonOrCipher
                }

                val actualChecksum = BackupCryptoUtils.sha256Hex(plainPayloadJson)
                require(actualChecksum == envelope.checksumSha256) {
                    "Backup checksum mismatch: data integrity verification failed"
                }

                val payload = json.decodeFromString<BackupPayload>(plainPayloadJson)
                require(payload.roles.isNotEmpty() || payload.users.isNotEmpty() || payload.products.isNotEmpty() || payload.businessSettings != null) {
                    "Backup archive appears empty"
                }

                database.withTransaction {
                    // Clear child tables first to satisfy foreign key constraints
                    database.refundDao().clearAllRefundItems()
                    database.refundDao().clearAllRefunds()
                    database.salesDao().clearAllPayments()
                    database.salesDao().clearAllSaleItems()
                    database.customerDao().clearAllCustomerPayments()
                    database.salesDao().clearAllSales()
                    database.purchaseDao().clearAllPurchaseItems()
                    database.supplierDao().clearAllSupplierPayments()
                    database.purchaseDao().clearAllPurchases()
                    database.stockMovementDao().clearAll()
                    database.expenseDao().clearAllExpenses()
                    database.productDao().clearAll()
                    database.categoryDao().clearAll()
                    database.supplierDao().clearAllSuppliers()
                    database.customerDao().clearAllCustomers()
                    database.auditLogDao().clearAll()
                    database.userDao().clearAll()
                    database.roleDao().clearAll()
                    database.businessSettingsDao().clearAll()

                    // Re-insert parent tables first
                    if (payload.roles.isNotEmpty()) database.roleDao().insertAll(payload.roles)
                    if (payload.users.isNotEmpty()) database.userDao().insertAll(payload.users)
                    if (payload.categories.isNotEmpty()) database.categoryDao().insertAll(payload.categories)
                    if (payload.suppliers.isNotEmpty()) database.supplierDao().insertAllSuppliers(payload.suppliers)
                    if (payload.customers.isNotEmpty()) database.customerDao().insertAllCustomers(payload.customers)
                    if (payload.products.isNotEmpty()) database.productDao().insertAll(payload.products)
                    if (payload.sales.isNotEmpty()) database.salesDao().insertAllSales(payload.sales)
                    if (payload.saleItems.isNotEmpty()) database.salesDao().insertSaleItems(payload.saleItems)
                    if (payload.payments.isNotEmpty()) database.salesDao().insertPayments(payload.payments)
                    if (payload.customerPayments.isNotEmpty()) database.customerDao().insertAllCustomerPayments(payload.customerPayments)
                    if (payload.refunds.isNotEmpty()) database.refundDao().insertAllRefunds(payload.refunds)
                    if (payload.refundItems.isNotEmpty()) database.refundDao().insertRefundItems(payload.refundItems)
                    if (payload.purchases.isNotEmpty()) database.purchaseDao().insertAllPurchases(payload.purchases)
                    if (payload.purchaseItems.isNotEmpty()) database.purchaseDao().insertPurchaseItems(payload.purchaseItems)
                    if (payload.supplierPayments.isNotEmpty()) database.supplierDao().insertAllSupplierPayments(payload.supplierPayments)
                    if (payload.stockMovements.isNotEmpty()) database.stockMovementDao().insertAll(payload.stockMovements)
                    if (payload.expenses.isNotEmpty()) database.expenseDao().insertAllExpenses(payload.expenses)
                    payload.businessSettings?.let { database.businessSettingsDao().upsertSettings(it) }
                    if (payload.auditLogs.isNotEmpty()) database.auditLogDao().insertAll(payload.auditLogs)
                }

                payload
            }
        }
}
