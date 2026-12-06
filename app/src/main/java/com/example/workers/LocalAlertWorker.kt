package com.example.workers

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.database.dao.BusinessSettingsDao
import com.example.data.database.dao.ProductDao
import com.example.data.preferences.AppPreferencesManager
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

@HiltWorker
class LocalAlertWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val productDao: ProductDao,
    private val settingsDao: BusinessSettingsDao,
    private val prefs: AppPreferencesManager
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        ensureNotificationChannels(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return Result.success()
        }

        val now = System.currentTimeMillis()
        val lowOrOut = productDao.getLowOrOutStockProductsOnce()
        val outCount = lowOrOut.count { it.currentStock <= 0.0 }
        val lowCount = lowOrOut.count { it.currentStock > 0.0 }

        val lastStockNotif = prefs.lastLowStockNotification.first()
        if ((outCount > 0 || lowCount > 0) && now - lastStockNotif > TimeUnit.HOURS.toMillis(12)) {
            val message = buildString {
                if (outCount > 0) append("$outCount out-of-stock")
                if (outCount > 0 && lowCount > 0) append(" and ")
                if (lowCount > 0) append("$lowCount low-stock")
                append(" product(s) need restocking.")
            }
            val notif = NotificationCompat.Builder(context, CHANNEL_INVENTORY)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("ShopScan Inventory Alert")
                .setContentText(message)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(1001, notif)
            prefs.updateLastLowStockNotification(now)
        }

        val settings = settingsDao.getSettingsOnce()
        if (settings != null && settings.backupReminderDays > 0) {
            val intervalMillis = TimeUnit.DAYS.toMillis(settings.backupReminderDays.toLong())
            val lastBackupOrInit = if (settings.lastBackupTimestamp > 0L) settings.lastBackupTimestamp else settings.updatedAt
            val lastReminder = prefs.lastBackupReminderNotification.first()
            if (now - lastBackupOrInit >= intervalMillis && now - lastReminder >= TimeUnit.DAYS.toMillis(1)) {
                val notif = NotificationCompat.Builder(context, CHANNEL_BACKUP)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle("ShopScan Backup Reminder")
                    .setContentText("Export a local backup of your sales and inventory to keep your shop data safe.")
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .build()
                NotificationManagerCompat.from(context).notify(1002, notif)
                prefs.updateLastBackupReminderNotification(now)
            }
        }

        return Result.success()
    }

    companion object {
        const val CHANNEL_INVENTORY = "shopscan_inventory_alerts"
        const val CHANNEL_BACKUP = "shopscan_backup_reminders"
        const val WORK_NAME = "shopscan_local_alert_worker"

        fun ensureNotificationChannels(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val invChannel = NotificationChannel(
                CHANNEL_INVENTORY,
                "Inventory & Stock Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Offline alerts for low-stock and out-of-stock products"
            }
            val backupChannel = NotificationChannel(
                CHANNEL_BACKUP,
                "Backup Reminders",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Periodic reminders to export local backups"
            }
            manager.createNotificationChannel(invChannel)
            manager.createNotificationChannel(backupChannel)
        }
    }
}
