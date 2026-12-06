package com.example.utils

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.database.dao.SaleWithDetails
import com.example.data.database.entities.BusinessSettingsEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object PdfAndCsvExportUtil {

    suspend fun generateReceiptPdfFile(
        context: Context,
        saleDetails: SaleWithDetails,
        settings: BusinessSettingsEntity
    ): File = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "Receipt_${saleDetails.sale.receiptNumber}.pdf")
        writeReceiptPdf(file, saleDetails, settings)
        file
    }

    suspend fun writeReceiptPdfToUri(
        context: Context,
        uri: Uri,
        saleDetails: SaleWithDetails,
        settings: BusinessSettingsEntity
    ) = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "tmp_receipt_${System.currentTimeMillis()}.pdf")
        try {
            writeReceiptPdf(tempFile, saleDetails, settings)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                tempFile.inputStream().use { input -> input.copyTo(out) }
                out.flush()
            } ?: throw IllegalStateException("Cannot open destination URI")
        } finally {
            tempFile.delete()
        }
    }

    private fun writeReceiptPdf(
        file: File,
        details: SaleWithDetails,
        settings: BusinessSettingsEntity
    ) {
        val sale = details.sale
        val is58 = settings.defaultReceiptSize == "58mm"
        val pageWidth = if (is58) 220 else 300
        val estimatedHeight = 320 + (details.items.size * 34) + (details.payments.size * 18)
        val pageHeight = estimatedHeight.coerceAtLeast(420)

        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val centerPaint = Paint().apply {
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
            textSize = if (is58) 10f else 12f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.BLACK
            textAlign = Paint.Align.LEFT
            textSize = if (is58) 7.5f else 9f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            isAntiAlias = true
        }
        val boldBodyPaint = Paint().apply {
            color = Color.BLACK
            textAlign = Paint.Align.LEFT
            textSize = if (is58) 8f else 9.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            isAntiAlias = true
        }
        val rightPaint = Paint().apply {
            color = Color.BLACK
            textAlign = Paint.Align.RIGHT
            textSize = if (is58) 7.5f else 9f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            isAntiAlias = true
        }

        val leftMargin = 12f
        val rightEdge = pageWidth - 12f
        var y = 24f

        canvas.drawText(settings.businessName.take(28), pageWidth / 2f, y, centerPaint)
        y += 14f
        if (settings.businessAddress.isNotBlank()) {
            canvas.drawText(settings.businessAddress.take(36), pageWidth / 2f, y, bodyPaint.apply { textAlign = Paint.Align.CENTER })
            y += 11f
        }
        if (settings.phoneNumber.isNotBlank()) {
            canvas.drawText("Tel: ${settings.phoneNumber}", pageWidth / 2f, y, bodyPaint.apply { textAlign = Paint.Align.CENTER })
            y += 11f
        }
        bodyPaint.textAlign = Paint.Align.LEFT
        if (settings.receiptHeader.isNotBlank()) {
            canvas.drawText(settings.receiptHeader, pageWidth / 2f, y, boldBodyPaint.apply { textAlign = Paint.Align.CENTER })
            boldBodyPaint.textAlign = Paint.Align.LEFT
            y += 14f
        }

        canvas.drawLine(leftMargin, y, rightEdge, y, bodyPaint)
        y += 12f

        canvas.drawText("Receipt: ${sale.receiptNumber}", leftMargin, y, bodyPaint)
        y += 11f
        canvas.drawText(
            "Date: ${DateTimeFormatterUtil.formatDateTime(sale.createdAt, settings.dateFormat, settings.timeFormat)}",
            leftMargin, y, bodyPaint
        )
        y += 11f
        canvas.drawText("Cashier: ${sale.cashierName}", leftMargin, y, bodyPaint)
        y += 11f
        canvas.drawText("Customer: ${sale.customerName}", leftMargin, y, bodyPaint)
        y += 10f

        canvas.drawLine(leftMargin, y, rightEdge, y, bodyPaint)
        y += 12f
        canvas.drawText("ITEM", leftMargin, y, boldBodyPaint)
        canvas.drawText("AMOUNT", rightEdge, y, rightPaint)
        y += 12f

        val sym = settings.currencySymbol
        details.items.forEach { item ->
            canvas.drawText(item.productName.take(if (is58) 24 else 34), leftMargin, y, boldBodyPaint)
            y += 10f
            val qtyLine = "${CurrencyFormatter.formatQuantity(item.quantity)} ${item.unitName} x ${CurrencyFormatter.format(item.unitPrice, sym)}"
            canvas.drawText(qtyLine, leftMargin + 4f, y, bodyPaint)
            canvas.drawText(CurrencyFormatter.format(item.lineTotal, sym), rightEdge, y, rightPaint)
            y += 12f
        }

        canvas.drawLine(leftMargin, y, rightEdge, y, bodyPaint)
        y += 12f

        fun drawRow(label: String, value: String, bold: Boolean = false) {
            val p = if (bold) boldBodyPaint else bodyPaint
            canvas.drawText(label, leftMargin, y, p)
            canvas.drawText(value, rightEdge, y, rightPaint)
            y += 12f
        }

        drawRow("Subtotal", CurrencyFormatter.format(sale.subtotal, sym))
        if (sale.discountTotal > 0.0) {
            drawRow("Discount", "-${CurrencyFormatter.format(sale.discountTotal, sym)}")
        }
        if (sale.taxAmount > 0.0) {
            val taxLabel = if (sale.taxIncluded) "Tax (Incl.)" else "Tax"
            drawRow(taxLabel, CurrencyFormatter.format(sale.taxAmount, sym))
        }
        drawRow("TOTAL PAYABLE", CurrencyFormatter.format(sale.totalAmount, sym), bold = true)
        y += 4f
        details.payments.forEach { pay ->
            drawRow("Paid (${ShopConstants.paymentMethodLabel(pay.method)})", CurrencyFormatter.format(pay.amount, sym))
        }
        if (sale.changeDue > 0.0) {
            drawRow("Change Due", CurrencyFormatter.format(sale.changeDue, sym), bold = true)
        }
        if (sale.outstandingBalance > 0.0) {
            drawRow("Credit Balance", CurrencyFormatter.format(sale.outstandingBalance, sym), bold = true)
        }

        y += 8f
        canvas.drawLine(leftMargin, y, rightEdge, y, bodyPaint)
        y += 16f
        val footerPaint = Paint(bodyPaint).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(settings.receiptFooter.take(38), pageWidth / 2f, y, footerPaint)

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
    }

    suspend fun generateReportPdfFile(
        context: Context,
        title: String,
        subtitle: String,
        summaryLines: List<Pair<String, String>>,
        tableHeaders: List<String>,
        tableRows: List<List<String>>,
        settings: BusinessSettingsEntity
    ): File = withContext(Dispatchers.IO) {
        val safeName = title.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(context.cacheDir, "Report_${safeName}_${System.currentTimeMillis()}.pdf")
        writeReportPdf(file, title, subtitle, summaryLines, tableHeaders, tableRows, settings)
        file
    }

    suspend fun writeReportPdfToUri(
        context: Context,
        uri: Uri,
        title: String,
        subtitle: String,
        summaryLines: List<Pair<String, String>>,
        tableHeaders: List<String>,
        tableRows: List<List<String>>,
        settings: BusinessSettingsEntity
    ) = withContext(Dispatchers.IO) {
        val temp = File(context.cacheDir, "tmp_report_${System.currentTimeMillis()}.pdf")
        try {
            writeReportPdf(temp, title, subtitle, summaryLines, tableHeaders, tableRows, settings)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                temp.inputStream().use { it.copyTo(out) }
                out.flush()
            } ?: throw IllegalStateException("Cannot open destination URI")
        } finally {
            temp.delete()
        }
    }

    private fun writeReportPdf(
        file: File,
        title: String,
        subtitle: String,
        summaryLines: List<Pair<String, String>>,
        tableHeaders: List<String>,
        tableRows: List<List<String>>,
        settings: BusinessSettingsEntity
    ) {
        val pageWidth = 595
        val pageHeight = 842
        val doc = PdfDocument()
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.rgb(15, 23, 42)
            textSize = 16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val subPaint = Paint().apply {
            color = Color.rgb(71, 85, 105)
            textSize = 10f
            isAntiAlias = true
        }
        val boldPaint = Paint().apply {
            color = Color.rgb(15, 23, 42)
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val textPaint = Paint().apply {
            color = Color.rgb(30, 41, 59)
            textSize = 9.5f
            isAntiAlias = true
        }

        val left = 36f
        val right = pageWidth - 36f
        var y = 44f

        canvas.drawText(settings.businessName, left, y, titlePaint)
        y += 18f
        canvas.drawText(title, left, y, boldPaint)
        y += 14f
        canvas.drawText(subtitle, left, y, subPaint)
        y += 12f
        canvas.drawLine(left, y, right, y, subPaint)
        y += 18f

        summaryLines.forEach { (k, v) ->
            canvas.drawText(k, left, y, textPaint)
            canvas.drawText(v, right - boldPaint.measureText(v), y, boldPaint)
            y += 15f
        }

        y += 10f
        if (tableHeaders.isNotEmpty()) {
            val colWidth = (right - left) / tableHeaders.size
            tableHeaders.forEachIndexed { idx, h ->
                canvas.drawText(h.take(18), left + idx * colWidth, y, boldPaint)
            }
            y += 6f
            canvas.drawLine(left, y, right, y, subPaint)
            y += 14f

            for (row in tableRows) {
                if (y > pageHeight - 48) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = 44f
                }
                row.forEachIndexed { idx, cell ->
                    canvas.drawText(cell.take(20), left + idx * colWidth, y, textPaint)
                }
                y += 14f
            }
        }

        doc.finishPage(page)
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
    }

    suspend fun writeCsvToUri(
        context: Context,
        uri: Uri,
        headers: List<String>,
        rows: List<List<String>>
    ) = withContext(Dispatchers.IO) {
        val sb = StringBuilder()
        fun escapeCsv(value: String): String {
            val escaped = value.replace("\"", "\"\"")
            return "\"$escaped\""
        }
        sb.appendLine(headers.joinToString(",") { escapeCsv(it) })
        rows.forEach { row ->
            sb.appendLine(row.joinToString(",") { escapeCsv(it) })
        }
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(sb.toString().toByteArray(Charsets.UTF_8))
            out.flush()
        } ?: throw IllegalStateException("Cannot write CSV file")
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}
