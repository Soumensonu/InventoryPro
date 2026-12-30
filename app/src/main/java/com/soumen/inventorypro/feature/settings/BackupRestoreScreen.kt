package com.soumen.inventorypro.feature.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.backup.BackupCrypto
import com.soumen.inventorypro.core.backup.CsvBackupEngine
import com.soumen.inventorypro.core.backup.DriveBackupMeta
import com.soumen.inventorypro.core.backup.GoogleDriveBackupManager
import com.soumen.inventorypro.core.backup.JsonBackupEngine
import com.soumen.inventorypro.core.backup.RestoreMode
import com.soumen.inventorypro.core.security.SecureSecretsStore
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.GlassCard
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.components.SectionHeader
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BackupRestoreScreen(
    appState: AppStateViewModel,
    secretsStore: SecureSecretsStore,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activeStore by appState.activeStore.collectAsStateWithLifecycle()
    val config by appState.config.collectAsStateWithLifecycle()

    val driveManager = remember(context) { GoogleDriveBackupManager(context) }

    var exportPassword by remember { mutableStateOf("") }
    var restoreMode by remember { mutableStateOf(RestoreMode.ALL_STORES) }
    var pendingRestoreRaw by remember { mutableStateOf<String?>(null) }
    var restorePassword by remember { mutableStateOf("") }
    var restoreError by remember { mutableStateOf<String?>(null) }

    var clientIdInput by remember { mutableStateOf(secretsStore.getGoogleOAuthClientId()) }
    var driveTokenInput by remember { mutableStateOf(secretsStore.getDriveAccessToken()) }
    var driveBackups by remember { mutableStateOf<List<DriveBackupMeta>>(emptyList()) }
    var isBusy by remember { mutableStateOf(false) }

    val jsonPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                }
                if (raw.isNullOrBlank()) {
                    appState.showMessage("Selected backup file is empty.")
                } else {
                    restorePassword = ""
                    restoreError = null
                    pendingRestoreRaw = raw
                }
            }
        }
    }

    val csvPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val storeId = activeStore?.id ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                isBusy = true
                runCatching {
                    val csv = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                    }
                    CsvBackupEngine.importItemsCsv(
                        database = appState.database,
                        storeId = storeId,
                        csvText = csv,
                        existingCategories = config.customCategories,
                        existingUnits = config.customUnits,
                        onNewCategory = appState::addCategory,
                        onNewUnit = appState::addUnit
                    )
                }.onSuccess { summary ->
                    appState.showMessage(
                        "CSV imported: ${summary.insertedCount} added, ${summary.updatedCount} updated."
                    )
                }.onFailure { err ->
                    appState.showMessage(err.message ?: "CSV import failed.")
                }
                isBusy = false
            }
        }
    }

    fun shareTempFile(file: File, mime: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (isBusy) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Working…")
                }
            }
        }

        // Local Encrypted JSON Backup & 3-Mode Restore
        item {
            GlassCard {
                SectionHeader(title = "Local JSON Backup & 3-Mode Restore")
                Spacer(Modifier.height(6.dp))
                Text(
                    "Exports all 14 tables with exact scaled quantities and paise values. Optional password enables AES-256-GCM encryption.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = exportPassword,
                    onValueChange = { exportPassword = it },
                    label = { Text("Encryption Password (optional)") },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            scope.launch {
                                isBusy = true
                                runCatching {
                                    withContext(Dispatchers.IO) {
                                        val payloadStr = JsonBackupEngine.exportDatabase(
                                            database = appState.database,
                                            password = exportPassword.ifBlank { null }
                                        )
                                        val ext = if (exportPassword.isBlank()) "json" else "enc.json"
                                        val out = File(context.cacheDir, "inventory_pro_backup_${System.currentTimeMillis()}.$ext")
                                        out.writeText(payloadStr, Charsets.UTF_8)
                                        out
                                    }
                                }.onSuccess { file ->
                                    shareTempFile(file, "application/json", "Export JSON Backup")
                                }.onFailure { err ->
                                    appState.showMessage(err.message ?: "Backup export failed.")
                                }
                                isBusy = false
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export JSON")
                    }
                    OutlinedButton(
                        onClick = { jsonPicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore JSON")
                    }
                }
            }
        }

        // CSV Bulk Import / Export
        item {
            GlassCard {
                SectionHeader(title = "CSV Bulk Items Import & Export")
                Spacer(Modifier.height(6.dp))
                Text(
                    "Matches existing items by ID, SKU, or Name and automatically creates missing categories and units.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val storeId = activeStore?.id ?: return@Button
                            scope.launch {
                                isBusy = true
                                runCatching {
                                    withContext(Dispatchers.IO) {
                                        val csv = CsvBackupEngine.exportItemsCsv(appState.dao, storeId)
                                        val out = File(context.cacheDir, "items_${System.currentTimeMillis()}.csv")
                                        out.writeText(csv, Charsets.UTF_8)
                                        out
                                    }
                                }.onSuccess { file ->
                                    shareTempFile(file, "text/csv", "Export Items CSV")
                                }.onFailure { err ->
                                    appState.showMessage(err.message ?: "CSV export failed.")
                                }
                                isBusy = false
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export CSV")
                    }
                    OutlinedButton(
                        onClick = { csvPicker.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import CSV")
                    }
                }
            }
        }

        // Google Drive appDataFolder Cloud Backup
        item {
            val hasClientId = clientIdInput.isNotBlank()
            val hasToken = driveTokenInput.isNotBlank()
            GlassCard {
                SectionHeader(title = "Google Drive Backup (appDataFolder)")
                Spacer(Modifier.height(6.dp))
                if (!hasClientId) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = "Setup required: Create an Android OAuth 2.0 Client ID in Google Cloud Console with the Drive appDataFolder scope (${GoogleDriveBackupManager.DRIVE_APPDATA_SCOPE}), then enter it below.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = clientIdInput,
                    onValueChange = { clientIdInput = it },
                    label = { Text("Google Cloud OAuth Client ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = driveTokenInput,
                    onValueChange = { driveTokenInput = it },
                    label = { Text("Drive OAuth Access Token") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            secretsStore.setGoogleOAuthClientId(clientIdInput)
                            secretsStore.setDriveAccessToken(driveTokenInput)
                            appState.showMessage("Drive settings saved securely.")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save Config")
                    }
                    Button(
                        onClick = {
                            secretsStore.setGoogleOAuthClientId(clientIdInput)
                            secretsStore.setDriveAccessToken(driveTokenInput)
                            scope.launch {
                                isBusy = true
                                driveManager.uploadDatabaseBackup(driveTokenInput)
                                    .onSuccess { meta ->
                                        appState.showMessage("Uploaded ${meta.name} (${meta.sizeBytes / 1024} KB)")
                                        driveManager.listBackups(driveTokenInput).onSuccess { driveBackups = it }
                                    }
                                    .onFailure { appState.showMessage(it.message ?: "Drive upload failed.") }
                                isBusy = false
                            }
                        },
                        enabled = hasToken && !isBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Backup Now")
                    }
                }
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        scope.launch {
                            isBusy = true
                            driveManager.listBackups(driveTokenInput)
                                .onSuccess { driveBackups = it }
                                .onFailure { appState.showMessage(it.message ?: "Could not list Drive backups.") }
                            isBusy = false
                        }
                    },
                    enabled = hasToken && !isBusy
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Refresh Drive Backups")
                }

                if (driveBackups.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    driveBackups.forEach { meta ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(meta.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "${meta.modifiedTime} • ${meta.sizeBytes / 1024} KB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        driveManager.restoreDatabaseBackup(driveTokenInput, meta.fileId)
                                            .onSuccess { msg -> appState.showMessage(msg) }
                                            .onFailure { appState.showMessage(it.message ?: "Drive restore failed.") }
                                        isBusy = false
                                    }
                                }
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Restore")
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRestoreRaw?.let { raw ->
        val encrypted = BackupCrypto.isEncrypted(raw)
        ProtectedModalDialog(
            title = "Restore JSON Backup",
            subtitle = if (encrypted) "AES-256-GCM encrypted backup detected" else "Choose how to restore this file",
            onDismiss = { pendingRestoreRaw = null },
            footer = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { pendingRestoreRaw = null }) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        scope.launch {
                            runCatching {
                                val payload = JsonBackupEngine.decodePayload(raw, restorePassword.ifBlank { null })
                                val (targetStoreId, msg) = JsonBackupEngine.restoreDatabase(
                                    database = appState.database,
                                    payload = payload,
                                    mode = restoreMode,
                                    activeStoreId = activeStore?.id ?: 1L
                                )
                                appState.setActiveStore(targetStoreId)
                                msg
                            }.onSuccess { msg ->
                                appState.showMessage(msg)
                                pendingRestoreRaw = null
                            }.onFailure { err ->
                                restoreError = err.message ?: "Could not decrypt or restore backup."
                            }
                        }
                    }) {
                        Text("Restore")
                    }
                }
            }
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                restoreError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (encrypted) {
                    OutlinedTextField(
                        value = restorePassword,
                        onValueChange = { restorePassword = it; restoreError = null },
                        label = { Text("Backup Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                RestoreMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = restoreMode == mode, onClick = { restoreMode = mode })
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mode.label, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text(mode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
