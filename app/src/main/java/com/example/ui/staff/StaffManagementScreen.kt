package com.example.ui.staff

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.data.database.entities.AuditLogEntity
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.UserEntity
import com.example.data.repository.AuthAndSystemRepository
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ShopScanTopBar
import com.example.ui.theme.LocalShopScanColors
import com.example.utils.DateTimeFormatterUtil
import com.example.utils.ShopConstants
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class StaffViewModel @Inject constructor(
    private val authRepo: AuthAndSystemRepository
) : ViewModel() {
    val users: StateFlow<List<UserEntity>> = authRepo.allUsers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val auditLogs: StateFlow<List<AuditLogEntity>> = authRepo.auditLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val currentUser: StateFlow<UserEntity?> = authRepo.currentUser
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val settings: StateFlow<BusinessSettingsEntity> = authRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BusinessSettingsEntity())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun clearMessage() { _message.value = null }

    fun saveStaff(
        existingId: Long,
        fullName: String,
        username: String,
        password: String?,
        role: String,
        isActive: Boolean,
        canDiscount: Boolean,
        canPriceOverride: Boolean,
        canRefund: Boolean,
        canCreditSale: Boolean,
        canAdjustStock: Boolean,
        canViewReports: Boolean,
        onDone: () -> Unit
    ) {
        viewModelScope.launch {
            authRepo.saveStaffMember(
                existingId, fullName, username, password, role, isActive,
                canDiscount, canPriceOverride, canRefund, canCreditSale, canAdjustStock, canViewReports,
                currentUser.value
            ).onSuccess {
                _message.value = "Staff account saved"
                onDone()
            }.onFailure {
                _message.value = it.message ?: "Failed to save staff account"
            }
        }
    }
}

@Composable
fun StaffManagementScreen(
    onBack: () -> Unit,
    viewModel: StaffViewModel = hiltViewModel()
) {
    val users by viewModel.users.collectAsStateWithLifecycle()
    val logs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val msg by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val ext = LocalShopScanColors.current

    var showAuditLogs by remember { mutableStateOf(false) }
    var editingUser by remember { mutableStateOf<UserEntity?>(null) }
    var creatingNew by remember { mutableStateOf(false) }

    val isAdmin = currentUser?.role == ShopConstants.ROLE_ADMIN

    LaunchedEffect(msg) {
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg!!)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = { ShopScanTopBar(title = "Staff & Audit Logs", onBack = onBack) },
        floatingActionButton = {
            if (isAdmin && !showAuditLogs) {
                FloatingActionButton(onClick = { creatingNew = true }) {
                    Icon(Icons.Default.Add, contentDescription = "Add Staff")
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding).padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !showAuditLogs, onClick = { showAuditLogs = false }, label = { Text("Staff Accounts (${users.size})") })
                FilterChip(selected = showAuditLogs, onClick = { showAuditLogs = true }, label = { Text("Audit Log (${logs.size})") })
            }
            Spacer(Modifier.height(10.dp))

            if (!showAuditLogs) {
                if (!isAdmin) {
                    EmptyStateCard(
                        icon = Icons.Default.AdminPanelSettings,
                        title = "Owner Access Required",
                        message = "Only the Store Owner (ADMIN) can create, disable, or reset passwords for staff accounts."
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 84.dp)) {
                        items(users, key = { it.id }) { u ->
                            Card(
                                modifier = Modifier.fillMaxWidth().clickable { editingUser = u },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, ext.cardBorder)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(u.fullName, style = MaterialTheme.typography.titleMedium)
                                        Text("@${u.username} • ${u.role}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (u.isActive) ext.profitContainer else ext.dangerContainer
                                    ) {
                                        Text(
                                            if (u.isActive) "ACTIVE" else "DISABLED",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (u.isActive) ext.profitGreen else ext.dangerRed,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(logs, key = { it.id }) { log ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, ext.cardBorder)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${log.module} • ${log.action}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        DateTimeFormatterUtil.formatDateTime(log.createdAt, settings.dateFormat, settings.timeFormat),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(log.details, style = MaterialTheme.typography.bodySmall)
                                Text("By ${log.userName} (${log.userRole})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (creatingNew || editingUser != null) {
        StaffEditDialog(
            initial = editingUser,
            onSave = { fullName, username, pwd, role, active, disc, priceOv, refund, credit, adj, rep ->
                viewModel.saveStaff(
                    existingId = editingUser?.id ?: 0L,
                    fullName = fullName,
                    username = username,
                    password = pwd,
                    role = role,
                    isActive = active,
                    canDiscount = disc,
                    canPriceOverride = priceOv,
                    canRefund = refund,
                    canCreditSale = credit,
                    canAdjustStock = adj,
                    canViewReports = rep
                ) {
                    creatingNew = false
                    editingUser = null
                }
            },
            onDismiss = {
                creatingNew = false
                editingUser = null
            }
        )
    }
}

@Composable
private fun StaffEditDialog(
    initial: UserEntity?,
    onSave: (String, String, String?, String, Boolean, Boolean, Boolean, Boolean, Boolean, Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var fullName by remember { mutableStateOf(initial?.fullName ?: "") }
    var username by remember { mutableStateOf(initial?.username ?: "") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(initial?.role ?: ShopConstants.ROLE_CASHIER) }
    var isActive by remember { mutableStateOf(initial?.isActive ?: true) }
    var canDiscount by remember { mutableStateOf(initial?.canDiscount ?: true) }
    var canPriceOverride by remember { mutableStateOf(initial?.canPriceOverride ?: false) }
    var canRefund by remember { mutableStateOf(initial?.canRefund ?: false) }
    var canCreditSale by remember { mutableStateOf(initial?.canCreditSale ?: false) }
    var canAdjustStock by remember { mutableStateOf(initial?.canAdjustStock ?: false) }
    var canViewReports by remember { mutableStateOf(initial?.canViewReports ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Staff Account" else "Edit Staff Account") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(if (initial == null) "Password (min 4 chars) *" else "Reset Password (leave blank to keep)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Role", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(ShopConstants.ROLE_ADMIN, ShopConstants.ROLE_MANAGER, ShopConstants.ROLE_CASHIER).forEach { r ->
                        FilterChip(
                            selected = role == r,
                            onClick = {
                                role = r
                                if (r == ShopConstants.ROLE_ADMIN) {
                                    canDiscount = true; canPriceOverride = true; canRefund = true
                                    canCreditSale = true; canAdjustStock = true; canViewReports = true
                                } else if (r == ShopConstants.ROLE_MANAGER) {
                                    canDiscount = true; canPriceOverride = true; canRefund = true
                                    canCreditSale = true; canAdjustStock = true; canViewReports = true
                                }
                            },
                            label = { Text(r) }
                        )
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Account Active")
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }

                Text("Permissions", style = MaterialTheme.typography.titleSmall)
                PermCheck("Apply Discounts", canDiscount) { canDiscount = it }
                PermCheck("Override Selling Price", canPriceOverride) { canPriceOverride = it }
                PermCheck("Approve / Process Refunds", canRefund) { canRefund = it }
                PermCheck("Process Credit Sales", canCreditSale) { canCreditSale = it }
                PermCheck("Adjust Inventory Stock", canAdjustStock) { canAdjustStock = it }
                PermCheck("View Financial Reports", canViewReports) { canViewReports = it }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        fullName, username, password.ifBlank { null }, role, isActive,
                        canDiscount, canPriceOverride, canRefund, canCreditSale, canAdjustStock, canViewReports
                    )
                },
                enabled = fullName.isNotBlank() && username.trim().length >= 3 && (initial != null || password.length >= 4)
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PermCheck(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
