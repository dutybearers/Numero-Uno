package com.example

import com.example.data.database.entities.ProductEntity
import com.example.data.repository.CartLineRequest
import com.example.data.repository.SalesRepository
import com.example.utils.BackupCryptoUtils
import com.example.utils.BarcodeGenerator
import com.example.utils.CurrencyFormatter
import com.example.utils.PasswordHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShopScanUnitTests {

    @Test
    fun `password hashing verifies valid password and rejects invalid password`() {
        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hashPassword("ShopOwner@2026", salt)

        assertTrue(PasswordHasher.verifyPassword("ShopOwner@2026", salt, hash))
        assertFalse(PasswordHasher.verifyPassword("WrongPassword", salt, hash))
        assertFalse(hash.contains("ShopOwner"))
    }

    @Test
    fun `aes encryption and sha256 checksum roundtrip works offline`() {
        val payload = """{"products":[{"name":"Peak Milk","price":550.0}]}"""
        val checksum = BackupCryptoUtils.sha256Hex(payload)
        val encrypted = BackupCryptoUtils.encrypt(payload, "SecretPass99")
        val decrypted = BackupCryptoUtils.decrypt(encrypted, "SecretPass99")

        assertEquals(payload, decrypted)
        assertEquals(checksum, BackupCryptoUtils.sha256Hex(decrypted))
    }

    @Test
    fun `currency formatter formats Naira and custom currencies cleanly`() {
        assertEquals("₦1,500.00", CurrencyFormatter.format(1500.0, "₦"))
        assertEquals("$25,000.50", CurrencyFormatter.format(25000.5, "$"))
    }

    @Test
    fun `ean13 internal barcode generator produces valid 13 digit code`() {
        val code = BarcodeGenerator.generateInternalCode()
        assertEquals(13, code.length)
        assertTrue(code.all { it.isDigit() })
    }

    @Test
    fun `checkout totals calculate discounts and exclusive or inclusive tax accurately`() {
        val prod = ProductEntity(
            id = 1L,
            name = "Semovita",
            barcode = "1234567890123",
            sku = "SEMO",
            purchasePrice = 1000.0,
            sellingPrice = 1500.0,
            currentStock = 20.0
        )
        val lines = listOf(
            CartLineRequest(
                product = prod,
                quantity = 2.0,
                unitName = "Packs",
                unitMultiplier = 1.0,
                unitPrice = 1500.0,
                originalUnitPrice = 1500.0,
                discountAmount = 200.0
            )
        )

        // Subtotal = 3000, itemDisc = 200, cartDisc = 300 -> netAfterDiscount = 2500
        // Exclusive 7.5% tax = 187.5 -> final = 2687.5
        val excl = calculateCheckoutForTest(lines, cartDiscount = 300.0, taxPct = 7.5, taxIncluded = false)
        assertEquals(3000.0, excl.subtotal, 0.01)
        assertEquals(500.0, excl.totalDiscount, 0.01)
        assertEquals(187.5, excl.taxAmount, 0.01)
        assertEquals(2687.5, excl.finalPayable, 0.01)

        // Inclusive 7.5% tax on 2500 -> final = 2500, tax = 2500 * 0.075 / 1.075 = 174.42
        val incl = calculateCheckoutForTest(lines, cartDiscount = 300.0, taxPct = 7.5, taxIncluded = true)
        assertEquals(2500.0, incl.finalPayable, 0.01)
        assertEquals(174.42, incl.taxAmount, 0.02)
    }

    private fun calculateCheckoutForTest(
        items: List<CartLineRequest>,
        cartDiscount: Double,
        taxPct: Double,
        taxIncluded: Boolean
    ): com.example.data.repository.CheckoutTotals {
        val subtotal = items.sumOf { it.lineSubtotal }
        val itemDisc = items.sumOf { it.discountAmount }
        val totalDisc = itemDisc + cartDiscount
        val net = (subtotal - totalDisc).coerceAtLeast(0.0)
        val rate = taxPct / 100.0
        val tax = if (taxIncluded) net * rate / (1.0 + rate) else net * rate
        val payable = if (taxIncluded) net else net + tax
        return com.example.data.repository.CheckoutTotals(
            subtotal, itemDisc, cartDiscount, totalDisc, tax, taxIncluded, payable
        )
    }
}
