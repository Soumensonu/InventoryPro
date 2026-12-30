package com.soumen.inventorypro.feature.settings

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.soumen.inventorypro.BuildConfig
import com.soumen.inventorypro.core.ota.OtaUpdateManager
import com.soumen.inventorypro.core.ota.ReleaseInfo
import com.soumen.inventorypro.core.security.SecureSecretsStore
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.GlassCard
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.components.SectionHeader
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.SemanticPositive
import com.soumen.inventorypro.core.ui.theme.SemanticPositiveContainer
import com.soumen.inventorypro.core.ui.theme.SemanticWarning
import com.soumen.inventorypro.core.ui.theme.SemanticWarningContainer
import kotlinx.coroutines.launch

@Composable
fun OtaUpdateScreen(
    appState: AppStateViewModel,
    secretsStore: SecureSecretsStore,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { OtaUpdateManager(context) }

    var repoInput by remember { mutableStateOf(secretsStore.getOtaRepo()) }
    var isChecking by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var showChangelogDialog by remember { mutableStateOf(false) }

    val currentVersion = BuildConfig.VERSION_NAME

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Current Version", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("v$currentVersion (build ${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                }
            }
        }

        item {
            GlassCard {
                SectionHeader(title = "GitHub Releases OTA Source")
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = repoInput,
                    onValueChange = { repoInput = it },
                    label = { Text("Repository (owner/repo)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            secretsStore.setOtaRepo(repoInput)
                            repoInput = secretsStore.getOtaRepo()
                            appState.showMessage("Saved OTA repository: $repoInput")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save Repo")
                    }
                    Button(
                        onClick = {
                            secretsStore.setOtaRepo(repoInput)
                            isChecking = true
                            statusMessage = null
                            scope.launch {
                                manager.fetchLatestRelease(secretsStore.getOtaRepo())
                                    .onSuccess { info ->
                                        val cmp = OtaUpdateManager.compareSemver(info.tagName, currentVersion)
                                        if (cmp > 0) {
                                            availableRelease = info
                                            showChangelogDialog = true
                                            statusMessage = "Update available: ${info.tagName}"
                                        } else {
                                            availableRelease = null
                                            statusMessage = "You are up to date (latest: ${info.tagName.ifBlank { currentVersion }})."
                                        }
                                    }
                                    .onFailure { err ->
                                        statusMessage = err.message ?: "Could not check GitHub releases."
                                    }
                                isChecking = false
                            }
                        },
                        enabled = !isChecking && !isDownloading,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isChecking) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Text("Check Updates")
                        }
                    }
                }
                statusMessage?.let { msg ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (availableRelease != null) SemanticWarning else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        availableRelease?.let { info ->
            item {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(info.tagName.ifBlank { "New Release" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        StatusBadge("Update Ready", SemanticPositiveContainer, SemanticPositive)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = info.changelog.ifBlank { "Tap below to view details and download the APK." },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4
                    )
                    if (isDownloading) {
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { downloadProgress / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Downloading… $downloadProgress%", style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { showChangelogDialog = true },
                        enabled = !isDownloading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Review & Install")
                    }
                }
            }
        }
    }

    if (showChangelogDialog && availableRelease != null) {
        val info = availableRelease!!
        ProtectedModalDialog(
            title = "Update ${info.tagName}",
            subtitle = if (info.apkSizeBytes > 0L) "APK size: ${info.apkSizeBytes / (1024 * 1024)} MB" else "GitHub Release",
            onDismiss = { showChangelogDialog = false },
            footer = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showChangelogDialog = false }) { Text("Close") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val url = info.apkDownloadUrl
                            if (url.isNullOrBlank()) {
                                appState.showMessage("No APK asset attached to ${info.tagName}.")
                                return@Button
                            }
                            if (!manager.canInstallPackages()) {
                                appState.showMessage("Allow installing unknown apps to finish OTA update.")
                                manager.openInstallPermissionSettings()
                                return@Button
                            }
                            showChangelogDialog = false
                            isDownloading = true
                            downloadProgress = 0
                            scope.launch {
                                manager.downloadApk(url, "inventory_pro_${info.tagName}.apk") { pct ->
                                    downloadProgress = pct
                                }.onSuccess { apkFile ->
                                    manager.launchApkInstaller(apkFile)
                                }.onFailure { err ->
                                    appState.showMessage(err.message ?: "APK download failed.")
                                }
                                isDownloading = false
                            }
                        },
                        enabled = !isDownloading
                    ) {
                        Text("Download & Install")
                    }
                }
            }
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (info.name.isNotBlank()) {
                    Text(info.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = info.changelog.ifBlank { "No release notes provided." },
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}
