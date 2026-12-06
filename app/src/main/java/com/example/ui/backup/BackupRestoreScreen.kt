package com.example.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.data.backup.BackupInspectSummary
import com.example.data.backup.BackupManager
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.repository.AuthAndSystemRepository
import com.example.ui.components.ShopScanTopBar
import com.example.ui.theme.LocalShopScanColors
import com.example.utils.DateTimeFormatterUtil
import com.example.utils.PdfAndCsvExportUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BackupRestoreViewModel @Inject constructor(
    val backupManager: BackupManager,
    authRepo: AuthAndSystemRepository
) : ViewModel() {
    val settings: StateFlow<BusinessSettingsEntity> = authRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BusinessSettingsEntity())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun clearMessage() { _message.value = null }

    fun setMessage(msg: String) { _message.value = msg }
}

@Composable
fun BackupRestoreScreen(
    onBack: () -> Unit,
    viewModel: BackupRestoreViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val msg by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val ext = LocalShopScanColors.current

    var encryptBackup by remember { mutableStateOf(true) }
    var backupPassword by remember { mutableStateOf("") }

    var pendingRestoreRaw by remember { mutableStateOf<String?>(null) }
    var pendingInspect by remember { mutableStateOf<BackupInspectSummary?>(null) }
    var restorePassword by remember { mutableStateOf("") }

    LaunchedEffect(msg) {
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg!!)
            viewModel.clearMessage()
        }
    }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val pwd = if (encryptBackup) backupPassword else null
                viewModel.backupManager.exportBackupToUri(uri, pwd)
                    .onSuccess { viewModel.setMessage("Offline backup saved to selected storage") }
                    .onFailure { viewModel.setMessage(it.message ?: "Backup failed") }
            }
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                viewModel.backupManager.readUriContent(uri)
                    .onSuccess { raw ->
                        viewModel.backupManager.inspectBackupString(raw)
                            .onSuccess { summary ->
                                pendingRestoreRaw = raw
                                pendingInspect = summary
                                restorePassword = ""
                            }
                            .onFailure { viewModel.setMessage(it.message ?: "Invalid backup file") }
                    }
                    .onFailure { viewModel.setMessage(it.message ?: "Could not read file") }
            }
        }
    }

    Scaffold(
        topBar = { ShopScanTopBar(title = "Backup & Restore", subtitle = "Offline Storage Access Framework", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ext.cardBorder)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Local Backup Status", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = if (settings.lastBackupTimestamp > 0L) {
                            "Last backup: ${DateTimeFormatterUtil.formatDateTime(settings.lastBackupTimestamp, settings.dateFormat, settings.timeFormat)}"
                        } else {
                            "No backup created yet"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "Backups include all products, categories, sales, receipts, customers, suppliers, purchases, expenses, staff accounts, and settings. No cloud or internet needed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ext.cardBorder)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Create Local Backup", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = encryptBackup, onCheckedChange = { encryptBackup = it })
                        Text("Password-protect with AES-256 encryption", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (encryptBackup) {
                        OutlinedTextField(
                            value = backupPassword,
                            onValueChange = { backupPassword = it },
                            label = { Text("Backup Password *") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    val canExport = !encryptBackup || backupPassword.length >= 4
                    Button(
                        onClick = { createBackupLauncher.launch("ShopScan_Backup_${System.currentTimeMillis()}.shopscan") },
                        enabled = canExport,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Backup, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Save Backup to Phone / SD Card")
                    }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val pwd = if (encryptBackup) backupPassword else null
                                viewModel.backupManager.exportBackupToTempFile(pwd)
                                    .onSuccess { file ->
                                        PdfAndCsvExportUtil.shareFile(context, file, "application/octet-stream", "Share ShopScan Backup")
                                    }
                                    .onFailure { viewModel.setMessage(it.message ?: "Export failed") }
                            }
                        },
                        enabled = canExport,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Share Backup File")
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, ext.cardBorder)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Restore from Backup", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Select a .shopscan backup file from device storage or SD card. Integrity checksums are verified before restoring.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { openBackupLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Select Backup File to Restore")
                    }
                }
            }
        }
    }

    if (pendingInspect != null && pendingRestoreRaw != null) {
        val summary = pendingInspect!!
        AlertDialog(
            onDismissRequest = {
                pendingInspect = null
                pendingRestoreRaw = null
            },
            title = { Text("Confirm Database Restore") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "WARNING: Restoring will replace all current business data on this device with the backup contents.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!summary.isEncrypted) {
                        Text(
                            "Archive contains ${summary.productCount ?: 0} products, ${summary.saleCount ?: 0} sales, ${summary.customerCount ?: 0} customers.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text("This backup is AES-256 encrypted. Enter its password:", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            value = restorePassword,
                            onValueChange = { restorePassword = it },
                            label = { Text("Backup Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val raw = pendingRestoreRaw!!
                        val pwd = if (summary.isEncrypted) restorePassword else null
                        pendingInspect = null
                        pendingRestoreRaw = null
                        scope.launch {
                            viewModel.backupManager.restoreFromBackupString(raw, pwd)
                                .onSuccess { viewModel.setMessage("Database restored successfully (${it.products.size} products, ${it.sales.size} sales)") }
                                .onFailure { viewModel.setMessage(it.message ?: "Restore failed") }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    enabled = !summary.isEncrypted || restorePassword.isNotBlank()
                ) {
                    Text("Replace & Restore")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingInspect = null
                        pendingRestoreRaw = null
                    }
                ) { Text("Cancel") }
            }
        )
    }
}
