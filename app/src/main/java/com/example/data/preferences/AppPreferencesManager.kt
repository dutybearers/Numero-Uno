package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "shopscan_prefs")

@Singleton
class AppPreferencesManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val LOGGED_IN_USER_ID = longPreferencesKey("logged_in_user_id")
        val LAST_USERNAME = stringPreferencesKey("last_username")
        val IS_ONBOARDED = booleanPreferencesKey("is_onboarded")
        val LAST_LOW_STOCK_NOTIF = longPreferencesKey("last_low_stock_notif")
        val LAST_BACKUP_REMINDER_NOTIF = longPreferencesKey("last_backup_reminder_notif")
    }

    val loggedInUserId: Flow<Long?> = context.dataStore.data.map { prefs ->
        prefs[Keys.LOGGED_IN_USER_ID]?.takeIf { it > 0L }
    }

    val lastUsername: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_USERNAME] ?: ""
    }

    val isOnboarded: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.IS_ONBOARDED] ?: false
    }

    suspend fun setLoggedInUser(userId: Long?, username: String = "") {
        context.dataStore.edit { prefs ->
            if (userId != null && userId > 0L) {
                prefs[Keys.LOGGED_IN_USER_ID] = userId
                if (username.isNotBlank()) prefs[Keys.LAST_USERNAME] = username
            } else {
                prefs.remove(Keys.LOGGED_IN_USER_ID)
            }
        }
    }

    suspend fun setOnboarded(value: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.IS_ONBOARDED] = value
        }
    }

    suspend fun updateLastLowStockNotification(timestamp: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_LOW_STOCK_NOTIF] = timestamp
        }
    }

    suspend fun updateLastBackupReminderNotification(timestamp: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_BACKUP_REMINDER_NOTIF] = timestamp
        }
    }

    val lastLowStockNotification: Flow<Long> = context.dataStore.data.map { it[Keys.LAST_LOW_STOCK_NOTIF] ?: 0L }
    val lastBackupReminderNotification: Flow<Long> = context.dataStore.data.map { it[Keys.LAST_BACKUP_REMINDER_NOTIF] ?: 0L }
}
