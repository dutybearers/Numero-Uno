package com.example.utils

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object CurrencyFormatter {
    data class CurrencyOption(val code: String, val symbol: String, val label: String)

    val supportedCurrencies = listOf(
        CurrencyOption("NGN", "₦", "Nigerian Naira (₦)"),
        CurrencyOption("USD", "$", "US Dollar ($)"),
        CurrencyOption("GBP", "£", "British Pound (£)"),
        CurrencyOption("EUR", "€", "Euro (€)"),
        CurrencyOption("GHS", "₵", "Ghanaian Cedi (₵)"),
        CurrencyOption("KES", "KSh", "Kenyan Shilling (KSh)"),
        CurrencyOption("ZAR", "R", "South African Rand (R)")
    )

    fun format(amount: Double, symbol: String = "₦"): String {
        val symbols = DecimalFormatSymbols(Locale.US)
        val df = DecimalFormat("#,##0.00", symbols)
        val sign = if (amount < -0.005) "-" else ""
        return "$sign$symbol${df.format(abs(amount))}"
    }

    fun formatCompact(amount: Double, symbol: String = "₦"): String {
        val absVal = abs(amount)
        val sign = if (amount < -0.005) "-" else ""
        return when {
            absVal >= 1_000_000 -> "$sign$symbol${String.format(Locale.US, "%.1fM", absVal / 1_000_000)}"
            absVal >= 1_000 -> "$sign$symbol${String.format(Locale.US, "%.1fK", absVal / 1_000)}"
            else -> format(amount, symbol)
        }
    }

    fun formatQuantity(qty: Double): String {
        return if (qty % 1.0 == 0.0) {
            qty.roundToLong().toString()
        } else {
            String.format(Locale.US, "%.2f", qty).trimEnd('0').trimEnd('.')
        }
    }
}

object DateTimeFormatterUtil {
    fun formatDateTime(
        millis: Long,
        datePattern: String = "dd MMM yyyy",
        timePattern: String = "hh:mm a"
    ): String {
        return try {
            val zdt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
            val d = DateTimeFormatter.ofPattern(datePattern, Locale.getDefault()).format(zdt)
            val t = DateTimeFormatter.ofPattern(timePattern, Locale.getDefault()).format(zdt)
            "$d • $t"
        } catch (_: Exception) {
            Instant.ofEpochMilli(millis).toString()
        }
    }

    fun formatDate(millis: Long, datePattern: String = "dd MMM yyyy"): String {
        return try {
            val zdt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
            DateTimeFormatter.ofPattern(datePattern, Locale.getDefault()).format(zdt)
        } catch (_: Exception) {
            LocalDate.now().toString()
        }
    }

    fun startOfTodayMillis(): Long =
        LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun endOfTodayMillis(): Long =
        LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1

    fun startOfDaysAgoMillis(daysAgo: Long): Long =
        LocalDate.now().minusDays(daysAgo).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun startOfMonthMillis(): Long =
        LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun startOfYearMillis(): Long =
        LocalDate.now().withDayOfYear(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

object BarcodeGenerator {
    fun generateInternalCode(prefix: String = "200"): String {
        val timestampPart = (System.currentTimeMillis() % 100_000_000L).toString().padStart(8, '0')
        val randomDigit = (10..99).random()
        val base12 = (prefix.take(3).padStart(3, '2') + timestampPart + randomDigit).take(12)
        val checkDigit = calculateEan13CheckDigit(base12)
        return base12 + checkDigit
    }

    fun generateSku(name: String): String {
        val clean = name.uppercase(Locale.US).replace(Regex("[^A-Z0-9]"), "").take(4).ifEmpty { "ITEM" }
        val suffix = (1000..9999).random()
        return "$clean-$suffix"
    }

    fun generateReceiptNumber(): String {
        val dateStr = DateTimeFormatter.ofPattern("yyMMdd", Locale.US)
            .format(LocalDate.now())
        val seq = (10000..99999).random()
        return "RCP-$dateStr-$seq"
    }

    fun generatePurchaseInvoice(): String {
        val dateStr = DateTimeFormatter.ofPattern("yyMMdd", Locale.US)
            .format(LocalDate.now())
        val seq = (1000..9999).random()
        return "INV-$dateStr-$seq"
    }

    private fun calculateEan13CheckDigit(twelveDigits: String): Int {
        var sum = 0
        twelveDigits.forEachIndexed { idx, ch ->
            val digit = ch.digitToIntOrNull() ?: 0
            sum += if (idx % 2 == 0) digit else digit * 3
        }
        return (10 - (sum % 10)) % 10
    }
}

object ShopConstants {
    val PRODUCT_UNITS = listOf(
        "Pieces", "Packs", "Cartons", "Bottles", "Kilograms", "Grams", "Litres", "Dozens"
    )

    val EXPENSE_CATEGORIES = listOf(
        "Rent", "Electricity", "Transportation", "Staff Salaries",
        "Generator Fuel", "Maintenance", "Packaging", "Miscellaneous"
    )

    val PAYMENT_METHODS = listOf(
        "CASH", "BANK_TRANSFER", "POS_TERMINAL", "CARD"
    )

    fun paymentMethodLabel(method: String): String = when (method) {
        "CASH" -> "Cash"
        "BANK_TRANSFER" -> "Bank Transfer"
        "POS_TERMINAL" -> "POS Terminal"
        "CARD" -> "Card"
        "MIXED" -> "Mixed Payment"
        "CREDIT" -> "Credit Sale"
        else -> method
    }

    const val ROLE_ADMIN = "ADMIN"
    const val ROLE_MANAGER = "MANAGER"
    const val ROLE_CASHIER = "CASHIER"
}
