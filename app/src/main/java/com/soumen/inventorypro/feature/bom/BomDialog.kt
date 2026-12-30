package com.soumen.inventorypro.feature.bom

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.database.AppDatabase
import com.soumen.inventorypro.core.database.BomComponentEntity
import com.soumen.inventorypro.core.database.ItemEntity
import com.soumen.inventorypro.core.model.Precision
import com.soumen.inventorypro.core.model.formatRupees
import com.soumen.inventorypro.core.ui.components.AppDropdownField
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.SemanticDanger
import com.soumen.inventorypro.core.ui.theme.SemanticDangerContainer
import com.soumen.inventorypro.core.ui.theme.SemanticPositive
import com.soumen.inventorypro.core.ui.theme.SemanticPositiveContainer
import kotlinx.coroutines.launch

@Composable
fun BomBuilderDialog(
    parentItem: ItemEntity,
    allItems: List<ItemEntity>,
    database: AppDatabase,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val dao = database.inventoryDao()
    val bomEngine = remember(database) { BomEngine(database, dao) }
    val components by dao.observeBomComponents(parentItem.id).collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()

    val candidateItems = remember(allItems, parentItem.id) {
        allItems.filter { it.id != parentItem.id }
    }
    val itemMap = remember(allItems) { allItems.associateBy { it.id } }

    var pickedComponentName by remember { mutableStateOf(candidateItems.firstOrNull()?.name ?: "") }
    var requiredQtyText by remember { mutableStateOf("1") }
    var produceQtyText by remember { mutableStateOf("1") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val produceQtyScaled = Precision.parseQtyToScaled(produceQtyText) ?: 0L
    val requirements = remember(components, itemMap, produceQtyScaled) {
        components.mapNotNull { comp ->
            val compItem = itemMap[comp.componentItemId] ?: return@mapNotNull null
            val needed = Precision.convertToBaseQtyScaled(produceQtyScaled, comp.requiredQtyScaled)
            BomRequirement(
                component = comp,
                item = compItem,
                requiredQtyScaled = needed,
                availableQtyScaled = compItem.cachedQtyScaled,
                estimatedCostPaise = Precision.lineTotalPaise(needed, compItem.avgCostPaise)
            )
        }
    }
    val totalEstCostPaise = requirements.sumOf { it.estimatedCostPaise }
    val estUnitCostPaise = BomEngine.computeUnitProductionCostPaise(totalEstCostPaise, produceQtyScaled)
    val canBuild = requirements.isNotEmpty() && produceQtyScaled > 0L && requirements.all { it.hasEnoughStock }

    ProtectedModalDialog(
        title = "BOM / Recipe: ${parentItem.name}",
        subtitle = "Per 1 ${parentItem.baseUnit} finished output",
        onDismiss = onDismiss,
        maxHeight = 760.dp,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (errorMsg != null) {
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            // Add component form
            if (candidateItems.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Add Component", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        AppDropdownField(
                            label = "Component Item",
                            selectedText = pickedComponentName,
                            options = candidateItems.map { it.name },
                            onOptionSelected = { pickedComponentName = it }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = requiredQtyText,
                                onValueChange = { requiredQtyText = it },
                                label = { Text("Qty per 1 ${parentItem.baseUnit}") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(onClick = {
                                val compItem = candidateItems.firstOrNull { it.name == pickedComponentName } ?: return@OutlinedButton
                                val reqScaled = Precision.parseQtyToScaled(requiredQtyText)
                                if (reqScaled == null || reqScaled <= 0L) {
                                    errorMsg = "Enter a valid positive component quantity."
                                    return@OutlinedButton
                                }
                                errorMsg = null
                                scope.launch {
                                    dao.insertBomComponent(
                                        BomComponentEntity(
                                            parentItemId = parentItem.id,
                                            componentItemId = compItem.id,
                                            requiredQtyScaled = reqScaled
                                        )
                                    )
                                    requiredQtyText = "1"
                                }
                            }) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                    }
                }
            }

            // Current BOM list
            if (components.isEmpty()) {
                Text(
                    "No components defined yet. Add raw ingredients or kit parts above.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                requirements.forEach { req ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(req.item.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Need: ${Precision.formatQtyWithUnit(req.requiredQtyScaled, req.item.baseUnit)}  •  Avail: ${Precision.formatQtyWithUnit(req.availableQtyScaled, req.item.baseUnit)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "Est. Cost: ${req.estimatedCostPaise.formatRupees()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusBadge(
                                    label = if (req.hasEnoughStock) "OK" else "Short",
                                    containerColor = if (req.hasEnoughStock) SemanticPositiveContainer else SemanticDangerContainer,
                                    contentColor = if (req.hasEnoughStock) SemanticPositive else SemanticDanger
                                )
                                IconButton(onClick = {
                                    scope.launch { dao.deleteBomComponent(req.component) }
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = SemanticDanger)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Build / Produce panel
                Text("Build / Produce", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = produceQtyText,
                    onValueChange = { produceQtyText = it; errorMsg = null },
                    label = { Text("Produce Qty (${parentItem.baseUnit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Total Production Cost", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(totalEstCostPaise.formatRupees(), fontWeight = FontWeight.Bold)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Unit Cost (${parentItem.baseUnit})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(estUnitCostPaise.formatRupees(), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }

                Button(
                    onClick = {
                        scope.launch {
                            runCatching {
                                bomEngine.produce(parentItem, produceQtyScaled)
                            }.onSuccess { result ->
                                onMessage("Built ${Precision.formatQtyWithUnit(result.producedQtyScaled, parentItem.baseUnit)} (${result.referenceId})")
                                onDismiss()
                            }.onFailure { err ->
                                errorMsg = err.message ?: "Production failed."
                            }
                        }
                    },
                    enabled = canBuild,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Build, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Build / Produce Now")
                }
            }
        }
    }
}
