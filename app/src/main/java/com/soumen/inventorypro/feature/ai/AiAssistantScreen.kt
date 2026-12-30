package com.soumen.inventorypro.feature.ai

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.ai.AiActionPreviewLine
import com.soumen.inventorypro.core.ai.AiChatMessage
import com.soumen.inventorypro.core.ai.AiToolNames
import com.soumen.inventorypro.core.ai.GeminiAiService
import com.soumen.inventorypro.core.ai.PendingActionStatus
import com.soumen.inventorypro.core.ai.PendingWriteAction
import com.soumen.inventorypro.core.model.PaymentMode
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.WorkspaceMode
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.security.SecureSecretsStore
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.AppDropdownField
import com.soumen.inventorypro.core.ui.components.GlassCard
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.SemanticDanger
import com.soumen.inventorypro.core.ui.theme.SemanticDangerContainer
import com.soumen.inventorypro.core.ui.theme.SemanticPositive
import com.soumen.inventorypro.core.ui.theme.SemanticPositiveContainer
import com.soumen.inventorypro.core.ui.theme.SemanticWarning
import com.soumen.inventorypro.core.ui.theme.SemanticWarningContainer
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun AiAssistantScreen(
    viewModel: AiAssistantViewModel,
    appState: AppStateViewModel,
    secretsStore: SecureSecretsStore,
    onOpenBillOcr: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activeStore by appState.activeStore.collectAsStateWithLifecycle()
    val mode = activeStore?.mode ?: WorkspaceMode.COMMERCIAL

    var input by remember { mutableStateOf("") }
    var showKeyDialog by remember { mutableStateOf(false) }
    var editingTarget by remember { mutableStateOf<Pair<String, PendingWriteAction>?>(null) }

    val listState = rememberLazyListState()
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            if (spoken.isNotBlank()) {
                input = spoken
            }
        }
    }

    val suggestions = remember(mode) {
        if (mode == WorkspaceMode.COMMERCIAL) {
            listOf(
                "Check low stock",
                "Expiring in 30 days",
                "Stock valuation summary",
                "Pending purchase orders",
                "Draft bill for Rahul Traders"
            )
        } else {
            listOf(
                "Guest Meal usage",
                "Weekly restock list",
                "Expiring in 7 days",
                "Slow moving items",
                "Stock summary"
            )
        }
    }

    Column(modifier = modifier.fillMaxSize().padding(bottom = 84.dp)) {
        // Header utility bar: API key status + Bill OCR shortcut
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { showKeyDialog = true },
                modifier = Modifier.testTag("ai_key_button")
            ) {
                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (state.hasApiKey) "Gemini Key Set" else "Set Gemini Key")
            }
            OutlinedButton(
                onClick = onOpenBillOcr,
                modifier = Modifier.testTag("ai_bill_ocr_button")
            ) {
                Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Scan Bill OCR")
            }
        }

        // Mode-tailored suggestion chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(suggestions, key = { it }) { chip ->
                FilterChip(
                    selected = false,
                    onClick = { viewModel.sendMessage(chip) },
                    label = { Text(chip) },
                    leadingIcon = {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                )
            }
        }

        // Chat transcript
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            items(state.messages, key = { it.id }) { msg ->
                ChatBubble(
                    message = msg,
                    mode = mode,
                    onEdit = { pa -> editingTarget = msg.id to pa },
                    onCancel = { viewModel.cancelPendingAction(msg.id) },
                    onConfirm = { viewModel.executePendingAction(msg.id) }
                )
            }
            if (state.isLoading) {
                item(key = "loading") {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Thinking…", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // Input row with Voice-to-Text
        Surface(
            tonalElevation = 3.dp,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(
                                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                                )
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak inventory command")
                            }
                            voiceLauncher.launch(intent)
                        }.onFailure {
                            appState.showMessage("Voice input is not available on this device.")
                        }
                    },
                    modifier = Modifier.testTag("ai_voice_button")
                ) {
                    Icon(Icons.Default.Mic, contentDescription = "Voice input")
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Ask Inventory Pro AI…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("ai_prompt_input")
                )
                IconButton(
                    onClick = {
                        val text = input
                        input = ""
                        viewModel.sendMessage(text)
                    },
                    enabled = input.isNotBlank() && !state.isLoading,
                    modifier = Modifier.testTag("ai_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
                }
            }
        }
    }

    if (showKeyDialog) {
        GeminiApiKeyDialog(
            secretsStore = secretsStore,
            onDismiss = {
                viewModel.refreshKeyStatus()
                showKeyDialog = false
            },
            onMessage = appState::showMessage
        )
    }

    editingTarget?.let { (messageId, action) ->
        EditPendingActionDialog(
            action = action,
            onSave = { updated ->
                viewModel.updatePendingAction(messageId, updated)
                editingTarget = null
            },
            onDismiss = { editingTarget = null }
        )
    }
}

@Composable
private fun ChatBubble(
    message: AiChatMessage,
    mode: WorkspaceMode,
    onEdit: (PendingWriteAction) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (message.isUser) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
            },
            modifier = Modifier.widthIn(max = 330.dp)
        ) {
            Text(
                text = message.text,
                color = if (message.isUser) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }

        message.pendingAction?.let { action ->
            Spacer(Modifier.height(8.dp))
            ActionPreviewCard(
                action = action,
                mode = mode,
                onEdit = { onEdit(action) },
                onCancel = onCancel,
                onConfirm = onConfirm
            )
        }
    }
}

@Composable
private fun ActionPreviewCard(
    action: PendingWriteAction,
    mode: WorkspaceMode,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(action.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            when (action.status) {
                PendingActionStatus.PENDING -> StatusBadge("Awaiting Confirmation", SemanticWarningContainer, SemanticWarning)
                PendingActionStatus.EXECUTED -> StatusBadge("Executed", SemanticPositiveContainer, SemanticPositive)
                PendingActionStatus.CANCELLED -> StatusBadge("Cancelled", SemanticDangerContainer, SemanticDanger)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "${if (action.toolName == AiToolNames.RECORD_USAGE) "Purpose" else "Party"}: ${action.partyOrPurpose}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (action.toolName == AiToolNames.CREATE_OUTBOUND_ORDER && mode == WorkspaceMode.COMMERCIAL) {
            Text(
                text = "Payment: ${action.paymentMode.name.replace('_', ' ')}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        action.lines.forEach { line ->
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = line.matchedItemName,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = Precision.formatQtyWithUnit(line.qtyScaled, line.unitName),
                        fontWeight = FontWeight.Bold
                    )
                }
                if (line.factorToBaseScaled != Precision.QTY_SCALE) {
                    Text(
                        text = "Converted base qty: ${Precision.formatQty(line.baseQtyScaled)} (1 ${line.unitName} = ${Precision.formatQty(line.factorToBaseScaled)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (line.batchBreakdown.isNotEmpty()) {
                    line.batchBreakdown.forEach { slice ->
                        Text(
                            text = "  • Batch ${slice.batchCode} (${slice.expiryLabel}): ${Precision.formatQty(slice.takeQtyScaled)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (mode == WorkspaceMode.COMMERCIAL && line.lineTotalPaise > 0L) {
                    Text(
                        text = "Est. ${line.lineTotalPaise.formatRupees()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (mode == WorkspaceMode.COMMERCIAL && action.estimatedTotalPaise > 0L) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Estimated Total", fontWeight = FontWeight.SemiBold)
                Text(
                    action.estimatedTotalPaise.formatRupees(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        action.resultMessage?.let { msg ->
            Spacer(Modifier.height(6.dp))
            Text(msg, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        }

        if (action.status == PendingActionStatus.PENDING) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                TextButton(onClick = onCancel, modifier = Modifier.testTag("ai_action_cancel")) {
                    Text("Cancel", color = SemanticDanger)
                }
                OutlinedButton(onClick = onEdit, modifier = Modifier.testTag("ai_action_edit")) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Edit")
                }
                Button(onClick = onConfirm, modifier = Modifier.testTag("ai_action_confirm")) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Confirm & Execute")
                }
            }
        }
    }
}

@Composable
fun GeminiApiKeyDialog(
    secretsStore: SecureSecretsStore,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val service = remember { GeminiAiService() }
    val initialModel = remember { secretsStore.getGeminiModel() }
    var keyInput by remember { mutableStateOf(secretsStore.getGeminiApiKey()) }
    var selectedModel by remember { mutableStateOf(initialModel) }
    var modelOptions by remember {
        mutableStateOf(
            buildList {
                addAll(GeminiAiService.RECOMMENDED_MODELS)
                if (initialModel !in this) add(0, initialModel)
            }
        )
    }
    var testing by remember { mutableStateOf(false) }
    var refreshingModels by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var modelsHint by remember { mutableStateOf<String?>(null) }

    ProtectedModalDialog(
        title = "Gemini AI Configuration",
        subtitle = "Stored encrypted with Android Keystore",
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    if (secretsStore.hasGeminiApiKey()) {
                        TextButton(onClick = {
                            secretsStore.clearGeminiApiKey()
                            keyInput = ""
                            statusText = "Key cleared."
                            onMessage("Gemini API key cleared.")
                        }) {
                            Text("Clear", color = SemanticDanger)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { Text("Close") }
                    Spacer(Modifier.width(4.dp))
                    OutlinedButton(
                        onClick = {
                            val trimmed = keyInput.trim()
                            if (trimmed.isEmpty()) {
                                statusText = "Enter an API key first."
                                return@OutlinedButton
                            }
                            testing = true
                            statusText = null
                            val modelToTest = selectedModel
                            scope.launch {
                                service.testApiKey(trimmed, modelOverride = modelToTest)
                                    .onSuccess { msg -> statusText = "Success: $msg" }
                                    .onFailure { err -> statusText = "Failed ($modelToTest): ${err.message}" }
                                testing = false
                            }
                        },
                        enabled = !testing && !refreshingModels
                    ) {
                        Text(if (testing) "Testing…" else "Test")
                    }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = {
                            secretsStore.setGeminiApiKey(keyInput)
                            secretsStore.setGeminiModel(selectedModel)
                            onMessage(
                                if (keyInput.isBlank()) {
                                    "Saved model ($selectedModel); Gemini key removed"
                                } else {
                                    "Saved Gemini API key & model ($selectedModel)"
                                }
                            )
                            onDismiss()
                        },
                        modifier = Modifier.testTag("gemini_save_button")
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Your key stays on this device inside hardware-backed Android Keystore encryption and is sent only in the x-goog-api-key request header.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = keyInput,
                onValueChange = { keyInput = it; statusText = null },
                label = { Text("Gemini API Key") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("gemini_api_key_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AppDropdownField(
                    label = "Gemini Model",
                    selectedText = selectedModel,
                    options = modelOptions,
                    onOptionSelected = { modelId ->
                        selectedModel = modelId
                        statusText = null
                    },
                    modifier = Modifier.weight(1f).testTag("gemini_model_dropdown")
                )
                IconButton(
                    onClick = {
                        val trimmed = keyInput.trim()
                        if (trimmed.isEmpty()) {
                            modelsHint = "Enter an API key first to refresh models."
                            return@IconButton
                        }
                        refreshingModels = true
                        modelsHint = null
                        scope.launch {
                            service.listModels(trimmed)
                                .onSuccess { fetched ->
                                    if (fetched.isEmpty()) {
                                        modelsHint = "No generateContent models returned. Showing recommended options."
                                    } else {
                                        val merged = buildList {
                                            addAll(fetched)
                                            GeminiAiService.RECOMMENDED_MODELS.forEach { rec ->
                                                if (rec !in this) add(rec)
                                            }
                                            if (selectedModel !in this) add(0, selectedModel)
                                        }
                                        modelOptions = merged
                                        if (selectedModel !in merged) {
                                            selectedModel = merged.first()
                                        }
                                        modelsHint = "Loaded ${fetched.size} available models."
                                    }
                                }
                                .onFailure { err ->
                                    modelsHint = "Could not refresh models: ${err.message}"
                                }
                            refreshingModels = false
                        }
                    },
                    enabled = !refreshingModels && !testing,
                    modifier = Modifier.testTag("gemini_refresh_models_button")
                ) {
                    if (refreshingModels) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh Models",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            modelsHint?.let { hint ->
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hint.startsWith("Loaded")) SemanticPositive else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            statusText?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (it.startsWith("Success")) SemanticPositive else SemanticDanger
                )
            }
        }
    }
}

@Composable
private fun EditPendingActionDialog(
    action: PendingWriteAction,
    onSave: (PendingWriteAction) -> Unit,
    onDismiss: () -> Unit
) {
    var party by remember { mutableStateOf(action.partyOrPurpose) }
    var note by remember { mutableStateOf(action.note) }
    var paymentMode by remember { mutableStateOf(action.paymentMode) }
    val editedLines = remember { mutableStateListOf<AiActionPreviewLine>().apply { addAll(action.lines) } }

    ProtectedModalDialog(
        title = "Edit Draft Action",
        subtitle = action.title,
        onDismiss = onDismiss,
        maxHeight = 680.dp,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = {
                    onSave(
                        action.copy(
                            partyOrPurpose = party.trim(),
                            note = note.trim(),
                            paymentMode = paymentMode,
                            lines = editedLines.toList()
                        )
                    )
                }) {
                    Text("Apply Changes")
                }
            }
        }
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = party,
                onValueChange = { party = it },
                label = { Text(if (action.toolName == AiToolNames.RECORD_USAGE) "Purpose" else "Party / Supplier") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (action.toolName == AiToolNames.CREATE_OUTBOUND_ORDER) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(PaymentMode.CASH, PaymentMode.UPI_QR, PaymentMode.CREDIT_UDHARI).forEach { pm ->
                        FilterChip(
                            selected = paymentMode == pm,
                            onClick = { paymentMode = pm },
                            label = { Text(pm.name.replace('_', ' ')) }
                        )
                    }
                }
            }
            editedLines.forEachIndexed { idx, line ->
                var qtyStr by remember(idx, line.qtyScaled) { mutableStateOf(Precision.formatQty(line.qtyScaled)) }
                var rateStr by remember(idx, line.unitPricePaise, line.unitCostPaise) {
                    val v = line.unitPricePaise.takeIf { it > 0L } ?: line.unitCostPaise
                    mutableStateOf(if (v > 0L) Precision.paiseToBigDecimal(v).toPlainString() else "")
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(line.matchedItemName, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = qtyStr,
                                onValueChange = { raw ->
                                    qtyStr = raw
                                    Precision.parseQtyToScaled(raw)?.let { q ->
                                        if (q > 0L) editedLines[idx] = line.copy(qtyScaled = q)
                                    }
                                },
                                label = { Text("Qty (${line.unitName})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = rateStr,
                                onValueChange = { raw ->
                                    rateStr = raw
                                    val p = Precision.parseRupeesToPaise(raw) ?: 0L
                                    editedLines[idx] = line.copy(unitPricePaise = p, unitCostPaise = p)
                                },
                                label = { Text("Rate (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
