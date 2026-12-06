package com.example.utils

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.data.database.dao.SaleWithDetails
import com.example.data.database.entities.BusinessSettingsEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

data class PairedPrinterDevice(
    val name: String,
    val address: String
)

object BluetoothThermalPrinter {
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    @SuppressLint("MissingPermission")
    fun getPairedPrinters(context: Context): List<PairedPrinterDevice> {
        return try {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter: BluetoothAdapter = manager?.adapter ?: return emptyList()
            if (!adapter.isEnabled) return emptyList()
            adapter.bondedDevices.orEmpty().map { dev: BluetoothDevice ->
                PairedPrinterDevice(
                    name = dev.name ?: "Bluetooth Printer",
                    address = dev.address
                )
            }
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun printReceiptEscPos(
        context: Context,
        printerAddress: String,
        saleDetails: SaleWithDetails,
        settings: BusinessSettingsEntity
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(printerAddress.isNotBlank()) { "No Bluetooth printer selected" }
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = manager?.adapter ?: throw IllegalStateException("Bluetooth unavailable on this device")
            require(adapter.isEnabled) { "Please enable Bluetooth to print" }

            val device = adapter.getRemoteDevice(printerAddress)
            val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket.use { sock ->
                sock.connect()
                val out = sock.outputStream
                val escPosBytes = buildEscPosReceiptBytes(saleDetails, settings)
                out.write(escPosBytes)
                out.flush()
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun printTestPage(
        context: Context,
        printerAddress: String,
        settings: BusinessSettingsEntity
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = manager?.adapter ?: throw IllegalStateException("Bluetooth unavailable")
            require(adapter.isEnabled) { "Bluetooth is turned off" }
            val device = adapter.getRemoteDevice(printerAddress)
            val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket.use { sock ->
                sock.connect()
                val width = if (settings.defaultReceiptSize == "80mm") 48 else 32
                val text = buildString {
                    appendLine(centerText(settings.businessName, width))
                    appendLine(centerText("PRINTER TEST OK", width))
                    appendLine("-".repeat(width))
                    appendLine("Paper Width: ${settings.defaultReceiptSize}")
                    appendLine("ShopScan POS Ready")
                    appendLine("\n\n")
                }
                val init = byteArrayOf(0x1B, 0x40)
                val cut = byteArrayOf(0x1D, 0x56, 0x41, 0x10)
                sock.outputStream.write(init + text.toByteArray(Charsets.UTF_8) + cut)
                sock.outputStream.flush()
            }
        }
    }

    fun buildEscPosReceiptBytes(
        details: SaleWithDetails,
        settings: BusinessSettingsEntity
    ): ByteArray {
        val width = if (settings.defaultReceiptSize == "80mm") 48 else 32
        val sale = details.sale
        val sym = settings.currencySymbol
        val sb = StringBuilder()
        sb.appendLine(centerText(settings.businessName, width))
        if (settings.businessAddress.isNotBlank()) sb.appendLine(centerText(settings.businessAddress, width))
        if (settings.phoneNumber.isNotBlank()) sb.appendLine(centerText("Tel: ${settings.phoneNumber}", width))
        if (settings.receiptHeader.isNotBlank()) sb.appendLine(centerText(settings.receiptHeader, width))
        sb.appendLine("-".repeat(width))
        sb.appendLine("Receipt: ${sale.receiptNumber}")
        sb.appendLine("Date: ${DateTimeFormatterUtil.formatDateTime(sale.createdAt, settings.dateFormat, settings.timeFormat)}")
        sb.appendLine("Cashier: ${sale.cashierName}")
        sb.appendLine("Customer: ${sale.customerName}")
        sb.appendLine("-".repeat(width))
        details.items.forEach { item ->
            sb.appendLine(item.productName.take(width))
            val left = "${CurrencyFormatter.formatQuantity(item.quantity)} ${item.unitName} x ${CurrencyFormatter.format(item.unitPrice, sym)}"
            val right = CurrencyFormatter.format(item.lineTotal, sym)
            sb.appendLine(formatLeftRight(left, right, width))
        }
        sb.appendLine("-".repeat(width))
        sb.appendLine(formatLeftRight("Subtotal", CurrencyFormatter.format(sale.subtotal, sym), width))
        if (sale.discountTotal > 0.0) {
            sb.appendLine(formatLeftRight("Discount", "-${CurrencyFormatter.format(sale.discountTotal, sym)}", width))
        }
        if (sale.taxAmount > 0.0) {
            sb.appendLine(formatLeftRight("Tax", CurrencyFormatter.format(sale.taxAmount, sym), width))
        }
        sb.appendLine(formatLeftRight("TOTAL", CurrencyFormatter.format(sale.totalAmount, sym), width))
        details.payments.forEach { p ->
            sb.appendLine(formatLeftRight(ShopConstants.paymentMethodLabel(p.method), CurrencyFormatter.format(p.amount, sym), width))
        }
        if (sale.changeDue > 0.0) {
            sb.appendLine(formatLeftRight("Change", CurrencyFormatter.format(sale.changeDue, sym), width))
        }
        if (sale.outstandingBalance > 0.0) {
            sb.appendLine(formatLeftRight("Balance Due", CurrencyFormatter.format(sale.outstandingBalance, sym), width))
        }
        sb.appendLine("-".repeat(width))
        sb.appendLine(centerText(settings.receiptFooter, width))
        sb.appendLine("\n\n\n")

        val initCmd = byteArrayOf(0x1B, 0x40)
        val cutCmd = byteArrayOf(0x1D, 0x56, 0x42, 0x00)
        return initCmd + sb.toString().toByteArray(Charsets.UTF_8) + cutCmd
    }

    private fun centerText(text: String, width: Int): String {
        val t = text.take(width)
        val pad = ((width - t.length) / 2).coerceAtLeast(0)
        return " ".repeat(pad) + t
    }

    private fun formatLeftRight(left: String, right: String, width: Int): String {
        val spaces = (width - left.length - right.length).coerceAtLeast(1)
        return if (left.length + right.length + 1 > width) {
            left.take((width - right.length - 1).coerceAtLeast(4)) + " " + right
        } else {
            left + " ".repeat(spaces) + right
        }
    }

    suspend fun printViaAndroidPrintService(
        context: Context,
        saleDetails: SaleWithDetails,
        settings: BusinessSettingsEntity
    ) {
        val pdfFile = PdfAndCsvExportUtil.generateReceiptPdfFile(context, saleDetails, settings)
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val jobName = "Receipt_${saleDetails.sale.receiptNumber}"
        printManager.print(jobName, object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(jobName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(1)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }, null)
    }
}
