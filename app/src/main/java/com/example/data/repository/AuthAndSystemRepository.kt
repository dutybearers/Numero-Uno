package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.database.ShopScanDatabase
import com.example.data.database.dao.AuditLogDao
import com.example.data.database.dao.BusinessSettingsDao
import com.example.data.database.dao.CategoryDao
import com.example.data.database.dao.CustomerDao
import com.example.data.database.dao.ProductDao
import com.example.data.database.dao.RoleDao
import com.example.data.database.dao.StockMovementDao
import com.example.data.database.dao.SupplierDao
import com.example.data.database.dao.UserDao
import com.example.data.database.entities.AuditLogEntity
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.CategoryEntity
import com.example.data.database.entities.CustomerEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.database.entities.RoleEntity
import com.example.data.database.entities.StockMovementEntity
import com.example.data.database.entities.SupplierEntity
import com.example.data.database.entities.UserEntity
import com.example.data.preferences.AppPreferencesManager
import com.example.utils.PasswordHasher
import com.example.utils.ShopConstants
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthAndSystemRepository @Inject constructor(
    private val database: ShopScanDatabase,
    private val roleDao: RoleDao,
    private val userDao: UserDao,
    private val settingsDao: BusinessSettingsDao,
    private val auditLogDao: AuditLogDao,
    private val categoryDao: CategoryDao,
    private val supplierDao: SupplierDao,
    private val productDao: ProductDao,
    private val customerDao: CustomerDao,
    private val stockMovementDao: StockMovementDao,
    private val prefs: AppPreferencesManager
) {
    val hasAnyUser: Flow<Boolean> = userDao.observeUserCount().map { it > 0 }

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentUser: Flow<UserEntity?> = prefs.loggedInUserId.flatMapLatest { id ->
        if (id == null) flowOf(null) else userDao.observeUserById(id)
    }

    val allUsers: Flow<List<UserEntity>> = userDao.observeAllUsers()
    val settings: Flow<BusinessSettingsEntity> = settingsDao.observeSettings().map {
        it ?: BusinessSettingsEntity()
    }
    val auditLogs: Flow<List<AuditLogEntity>> = auditLogDao.observeRecentLogs()

    suspend fun ensureDefaultsInitialized() {
        if (roleDao.getAllRolesOnce().isEmpty()) {
            roleDao.insertAll(
                listOf(
                    RoleEntity(
                        ShopConstants.ROLE_ADMIN,
                        "Owner / Admin",
                        "Full access to sales, inventory, reports, staff, settings, and backups"
                    ),
                    RoleEntity(
                        ShopConstants.ROLE_MANAGER,
                        "Store Manager",
                        "Manage inventory, purchases, adjustments, customers, suppliers, and refunds"
                    ),
                    RoleEntity(
                        ShopConstants.ROLE_CASHIER,
                        "Cashier",
                        "Process POS sales, scan barcodes, print receipts, and register walk-in customers"
                    )
                )
            )
        }
        if (settingsDao.getSettingsOnce() == null) {
            settingsDao.upsertSettings(BusinessSettingsEntity())
        }
    }

    suspend fun setupInitialOwner(
        businessName: String,
        ownerName: String,
        username: String,
        password: String,
        currencyCode: String,
        currencySymbol: String,
        loadDemoData: Boolean
    ): Result<UserEntity> = runCatching {
        require(businessName.isNotBlank()) { "Business name is required" }
        require(ownerName.isNotBlank()) { "Owner name is required" }
        require(username.trim().length >= 3) { "Username must be at least 3 characters" }
        require(password.length >= 4) { "Password must be at least 4 characters" }

        ensureDefaultsInitialized()

        val createdUser = database.withTransaction {
            val salt = PasswordHasher.generateSalt()
            val hash = PasswordHasher.hashPassword(password, salt)
            val now = System.currentTimeMillis()
            val admin = UserEntity(
                fullName = ownerName.trim(),
                username = username.trim(),
                passwordHash = hash,
                passwordSalt = salt,
                role = ShopConstants.ROLE_ADMIN,
                isActive = true,
                canDiscount = true,
                canPriceOverride = true,
                canRefund = true,
                canCreditSale = true,
                canAdjustStock = true,
                canViewReports = true,
                createdAt = now,
                updatedAt = now
            )
            val id = userDao.insertUser(admin)
            val saved = admin.copy(id = id)

            val currentSettings = settingsDao.getSettingsOnce() ?: BusinessSettingsEntity()
            settingsDao.upsertSettings(
                currentSettings.copy(
                    businessName = businessName.trim(),
                    currencyCode = currencyCode,
                    currencySymbol = currencySymbol,
                    updatedAt = now
                )
            )

            auditLogDao.insertLog(
                AuditLogEntity(
                    userId = id,
                    userName = saved.fullName,
                    userRole = saved.role,
                    action = "INITIAL_SETUP",
                    module = "SYSTEM",
                    details = "Initialized ShopScan POS for ${businessName.trim()}"
                )
            )
            saved
        }

        if (loadDemoData) {
            seedOptionalDemoStoreData(createdUser)
        }
        prefs.setLoggedInUser(createdUser.id, createdUser.username)
        prefs.setOnboarded(true)
        createdUser
    }

    suspend fun login(username: String, password: String): Result<UserEntity> = runCatching {
        ensureDefaultsInitialized()
        val user = userDao.findByUsername(username.trim())
            ?: throw IllegalArgumentException("Invalid username or password")
        require(user.isActive) { "This staff account is currently disabled. Contact the owner." }
        val ok = PasswordHasher.verifyPassword(password, user.passwordSalt, user.passwordHash)
        require(ok) { "Invalid username or password" }

        prefs.setLoggedInUser(user.id, user.username)
        auditLogDao.insertLog(
            AuditLogEntity(
                userId = user.id,
                userName = user.fullName,
                userRole = user.role,
                action = "LOGIN",
                module = "AUTH",
                details = "${user.fullName} signed in offline"
            )
        )
        user
    }

    suspend fun logout(currentUser: UserEntity?) {
        if (currentUser != null) {
            auditLogDao.insertLog(
                AuditLogEntity(
                    userId = currentUser.id,
                    userName = currentUser.fullName,
                    userRole = currentUser.role,
                    action = "LOGOUT",
                    module = "AUTH",
                    details = "${currentUser.fullName} signed out"
                )
            )
        }
        prefs.setLoggedInUser(null)
    }

    suspend fun verifyManagerCredentials(username: String, password: String): Result<UserEntity> = runCatching {
        val user = userDao.findByUsername(username.trim())
            ?: throw IllegalArgumentException("Manager credentials invalid")
        require(user.isActive) { "Manager account is disabled" }
        require(user.role == ShopConstants.ROLE_ADMIN || user.role == ShopConstants.ROLE_MANAGER) {
            "User ${user.fullName} does not have manager authorization"
        }
        val ok = PasswordHasher.verifyPassword(password, user.passwordSalt, user.passwordHash)
        require(ok) { "Incorrect password" }
        user
    }

    suspend fun saveStaffMember(
        existingId: Long,
        fullName: String,
        username: String,
        passwordIfNewOrReset: String?,
        role: String,
        isActive: Boolean,
        canDiscount: Boolean,
        canPriceOverride: Boolean,
        canRefund: Boolean,
        canCreditSale: Boolean,
        canAdjustStock: Boolean,
        canViewReports: Boolean,
        actor: UserEntity?
    ): Result<Long> = runCatching {
        ensureDefaultsInitialized()
        require(fullName.isNotBlank()) { "Full name is required" }
        require(username.trim().length >= 3) { "Username must be at least 3 characters" }
        val now = System.currentTimeMillis()

        if (existingId == 0L) {
            require(!passwordIfNewOrReset.isNullOrBlank() && passwordIfNewOrReset.length >= 4) {
                "Password must be at least 4 characters"
            }
            val duplicate = userDao.findByUsername(username.trim())
            require(duplicate == null) { "Username '${username.trim()}' already exists" }

            val salt = PasswordHasher.generateSalt()
            val hash = PasswordHasher.hashPassword(passwordIfNewOrReset, salt)
            val id = userDao.insertUser(
                UserEntity(
                    fullName = fullName.trim(),
                    username = username.trim(),
                    passwordHash = hash,
                    passwordSalt = salt,
                    role = role,
                    isActive = isActive,
                    canDiscount = canDiscount,
                    canPriceOverride = canPriceOverride,
                    canRefund = canRefund,
                    canCreditSale = canCreditSale,
                    canAdjustStock = canAdjustStock,
                    canViewReports = canViewReports,
                    createdAt = now,
                    updatedAt = now
                )
            )
            auditLogDao.insertLog(
                AuditLogEntity(
                    userId = actor?.id,
                    userName = actor?.fullName ?: "Owner",
                    userRole = actor?.role ?: "ADMIN",
                    action = "CREATE_STAFF",
                    module = "STAFF",
                    details = "Created $role account for ${fullName.trim()} (@${username.trim()})"
                )
            )
            id
        } else {
            val existing = userDao.getUserById(existingId)
                ?: throw IllegalArgumentException("Staff account not found")
            val duplicate = userDao.findByUsername(username.trim())
            require(duplicate == null || duplicate.id == existingId) {
                "Username '${username.trim()}' belongs to another user"
            }

            val (newSalt, newHash) = if (!passwordIfNewOrReset.isNullOrBlank()) {
                require(passwordIfNewOrReset.length >= 4) { "Password must be at least 4 characters" }
                val s = PasswordHasher.generateSalt()
                s to PasswordHasher.hashPassword(passwordIfNewOrReset, s)
            } else {
                existing.passwordSalt to existing.passwordHash
            }

            userDao.updateUser(
                existing.copy(
                    fullName = fullName.trim(),
                    username = username.trim(),
                    passwordSalt = newSalt,
                    passwordHash = newHash,
                    role = role,
                    isActive = isActive,
                    canDiscount = canDiscount,
                    canPriceOverride = canPriceOverride,
                    canRefund = canRefund,
                    canCreditSale = canCreditSale,
                    canAdjustStock = canAdjustStock,
                    canViewReports = canViewReports,
                    updatedAt = now
                )
            )
            auditLogDao.insertLog(
                AuditLogEntity(
                    userId = actor?.id,
                    userName = actor?.fullName ?: "Owner",
                    userRole = actor?.role ?: "ADMIN",
                    action = "UPDATE_STAFF",
                    module = "STAFF",
                    details = "Updated ${fullName.trim()} (role=$role, active=$isActive)"
                )
            )
            existingId
        }
    }

    suspend fun updateSettings(updated: BusinessSettingsEntity, actor: UserEntity?) {
        settingsDao.upsertSettings(updated.copy(id = 1, updatedAt = System.currentTimeMillis()))
        auditLogDao.insertLog(
            AuditLogEntity(
                userId = actor?.id,
                userName = actor?.fullName ?: "Owner",
                userRole = actor?.role ?: "ADMIN",
                action = "UPDATE_SETTINGS",
                module = "SETTINGS",
                details = "Updated business settings for ${updated.businessName}"
            )
        )
    }

    suspend fun seedOptionalDemoStoreData(actor: UserEntity?) {
        if (productDao.getAllProductsOnce().isNotEmpty()) return
        database.withTransaction {
            val now = System.currentTimeMillis()
            val catBeverages = categoryDao.insertCategory(CategoryEntity(name = "Beverages", colorHex = "#059669"))
            val catGroceries = categoryDao.insertCategory(CategoryEntity(name = "Groceries", colorHex = "#0284C7"))
            val catHousehold = categoryDao.insertCategory(CategoryEntity(name = "Household", colorHex = "#D97706"))
            val catPharmacy = categoryDao.insertCategory(CategoryEntity(name = "Health & Care", colorHex = "#7C3AED"))

            val sup1Id = supplierDao.insertSupplier(
                SupplierEntity(
                    supplierName = "Prime Distributors Ltd",
                    contactPerson = "Chinedu Okafor",
                    phone = "08030001122",
                    businessName = "Prime Wholesale",
                    address = "Trade Fair Complex"
                )
            )
            val sup2Id = supplierDao.insertSupplier(
                SupplierEntity(
                    supplierName = "Metro Consumer Goods",
                    contactPerson = "Amina Bello",
                    phone = "08050003344",
                    businessName = "Metro FMCG"
                )
            )

            val demoProducts = listOf(
                ProductEntity(
                    name = "Golden Penny Semovita 1kg",
                    barcode = "6154000010015",
                    sku = "SEMO-1KG",
                    categoryId = catGroceries,
                    categoryName = "Groceries",
                    brand = "Golden Penny",
                    purchasePrice = 1150.0,
                    sellingPrice = 1450.0,
                    currentStock = 48.0,
                    minStock = 10.0,
                    baseUnit = "Packs",
                    altUnit = "Cartons",
                    altUnitMultiplier = 10.0,
                    altUnitSellingPrice = 14000.0,
                    supplierId = sup1Id
                ),
                ProductEntity(
                    name = "Peak Evaporated Milk 160g",
                    barcode = "8712400110023",
                    sku = "PEAK-160",
                    categoryId = catGroceries,
                    categoryName = "Groceries",
                    brand = "Peak",
                    purchasePrice = 420.0,
                    sellingPrice = 550.0,
                    currentStock = 72.0,
                    minStock = 15.0,
                    baseUnit = "Pieces",
                    altUnit = "Dozens",
                    altUnitMultiplier = 12.0,
                    altUnitSellingPrice = 6300.0,
                    supplierId = sup1Id
                ),
                ProductEntity(
                    name = "Coca-Cola Pet Bottle 50cl",
                    barcode = "5449000000996",
                    sku = "COKE-50CL",
                    categoryId = catBeverages,
                    categoryName = "Beverages",
                    brand = "Coca-Cola",
                    purchasePrice = 260.0,
                    sellingPrice = 350.0,
                    currentStock = 96.0,
                    minStock = 24.0,
                    baseUnit = "Bottles",
                    altUnit = "Packs",
                    altUnitMultiplier = 12.0,
                    altUnitSellingPrice = 4000.0,
                    supplierId = sup2Id
                ),
                ProductEntity(
                    name = "Eva Table Water 75cl",
                    barcode = "5449000120038",
                    sku = "EVA-75CL",
                    categoryId = catBeverages,
                    categoryName = "Beverages",
                    brand = "Eva",
                    purchasePrice = 140.0,
                    sellingPrice = 200.0,
                    currentStock = 120.0,
                    minStock = 24.0,
                    baseUnit = "Bottles",
                    altUnit = "Packs",
                    altUnitMultiplier = 12.0,
                    altUnitSellingPrice = 2200.0,
                    supplierId = sup2Id
                ),
                ProductEntity(
                    name = "Sunlight Detergent 400g",
                    barcode = "6001087352116",
                    sku = "SUNL-400",
                    categoryId = catHousehold,
                    categoryName = "Household",
                    brand = "Sunlight",
                    purchasePrice = 680.0,
                    sellingPrice = 850.0,
                    currentStock = 4.0,
                    minStock = 8.0,
                    baseUnit = "Packs",
                    supplierId = sup2Id
                ),
                ProductEntity(
                    name = "Paracetamol 500mg Strip (10s)",
                    barcode = "8901234567892",
                    sku = "PARA-500",
                    categoryId = catPharmacy,
                    categoryName = "Health & Care",
                    brand = "Emzor",
                    purchasePrice = 120.0,
                    sellingPrice = 200.0,
                    currentStock = 65.0,
                    minStock = 10.0,
                    baseUnit = "Packs",
                    supplierId = sup1Id
                )
            )

            demoProducts.forEach { product ->
                val prodId = productDao.insertProduct(product)
                stockMovementDao.insertMovement(
                    StockMovementEntity(
                        productId = prodId,
                        productName = product.name,
                        movementType = "INITIAL",
                        previousQty = 0.0,
                        quantityDelta = product.currentStock,
                        newQty = product.currentStock,
                        reason = "Optional demo catalog initialization",
                        referenceId = product.sku,
                        userId = actor?.id,
                        userName = actor?.fullName ?: "Owner",
                        createdAt = now
                    )
                )
            }

            customerDao.insertCustomer(
                CustomerEntity(
                    name = "Bode Adeyemi",
                    phone = "08023456789",
                    customerType = "Regular",
                    address = "14 Market Road"
                )
            )
            customerDao.insertCustomer(
                CustomerEntity(
                    name = "Grace Supermarket Annex",
                    phone = "08098765432",
                    customerType = "Wholesale",
                    address = "Plot 8 Commercial Layout"
                )
            )
        }
    }
}
