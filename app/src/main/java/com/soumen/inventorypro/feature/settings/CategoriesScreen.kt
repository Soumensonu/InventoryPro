package com.soumen.inventorypro.feature.settings

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.soumen.inventorypro.core.database.CategoryEntity
import com.soumen.inventorypro.core.model.CategoryTemplates
import com.soumen.inventorypro.core.model.IndustryCategoryTemplate
import com.soumen.inventorypro.core.state.AppStateViewModel
import com.soumen.inventorypro.core.ui.components.EmptyStateCard
import com.soumen.inventorypro.core.ui.components.GlassCard
import com.soumen.inventorypro.core.ui.components.ProtectedConfirmDialog
import com.soumen.inventorypro.core.ui.components.ProtectedModalDialog
import com.soumen.inventorypro.core.ui.components.StatusBadge
import com.soumen.inventorypro.core.ui.theme.SemanticDanger
import com.soumen.inventorypro.core.util.CategoryHierarchyHelper

@Composable
fun ManageCategoriesScreen(
    appState: AppStateViewModel,
    modifier: Modifier = Modifier
) {
    val allCategories by appState.categories.collectAsStateWithLifecycle()
    val mainCats = remember(allCategories) { CategoryHierarchyHelper.mainCategories(allCategories) }
    val expandedState = remember { mutableStateMapOf<Long, Boolean>() }

    var showTemplatePicker by remember { mutableStateOf(false) }
    var showAddMainDialog by remember { mutableStateOf(false) }
    var addSubParent by remember { mutableStateOf<CategoryEntity?>(null) }
    var renameTarget by remember { mutableStateOf<CategoryEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<CategoryEntity?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "2-Level Category Hierarchy",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Organize items into Main Categories and Sub-Categories, or load any of the 14 ready-made industry packs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showAddMainDialog = true },
                            modifier = Modifier.weight(1f).testTag("add_main_category_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Main Category")
                        }
                        OutlinedButton(
                            onClick = { showTemplatePicker = true },
                            modifier = Modifier.weight(1f).testTag("load_industry_template_btn")
                        ) {
                            Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("14 Templates")
                        }
                    }
                }
            }
        }

        if (mainCats.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Category,
                    title = "No categories yet",
                    subtitle = "Create a Main Category or load an Industry Template pack.",
                    actionLabel = "Load Industry Categories",
                    onAction = { showTemplatePicker = true }
                )
            }
        } else {
            items(mainCats, key = { it.id }) { main ->
                val subs = remember(allCategories, main.id) {
                    CategoryHierarchyHelper.subCategoriesForParent(allCategories, main.id)
                }
                val isExpanded = expandedState[main.id] ?: true
                val index = mainCats.indexOfFirst { it.id == main.id }

                GlassCard(contentPadding = PaddingValues(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedState[main.id] = !isExpanded }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse" else "Expand",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(4.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = main.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${subs.size} sub-categor${if (subs.size == 1) "y" else "ies"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { appState.moveCategoryEntity(main, -1) },
                                enabled = index > 0
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { appState.moveCategoryEntity(main, 1) },
                                enabled = index < mainCats.lastIndex
                            ) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { renameTarget = main }) {
                                Icon(Icons.Default.Edit, contentDescription = "Rename", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { deleteTarget = main }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = SemanticDanger, modifier = Modifier.size(18.dp))
                            }
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                if (subs.isEmpty()) {
                                    Text(
                                        text = "No sub-categories yet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(start = 28.dp, top = 6.dp, bottom = 2.dp)
                                    )
                                } else {
                                    subs.forEachIndexed { subIdx, sub ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 16.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Default.SubdirectoryArrowRight,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = sub.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = { appState.moveCategoryEntity(sub, -1) },
                                                enabled = subIdx > 0
                                            ) {
                                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = { appState.moveCategoryEntity(sub, 1) },
                                                enabled = subIdx < subs.lastIndex
                                            ) {
                                                Icon(Icons.Default.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(onClick = { renameTarget = sub }) {
                                                Icon(Icons.Default.Edit, contentDescription = "Rename", modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(onClick = { deleteTarget = sub }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = SemanticDanger, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                                TextButton(
                                    onClick = { addSubParent = main },
                                    modifier = Modifier.padding(start = 16.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Sub-Category")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTemplatePicker) {
        IndustryTemplatePickerDialog(
            onSelectTemplate = { tpl ->
                appState.applyIndustryTemplate(tpl.id)
                showTemplatePicker = false
            },
            onDismiss = { showTemplatePicker = false }
        )
    }

    if (showAddMainDialog) {
        var newName by remember { mutableStateOf("") }
        ProtectedModalDialog(
            title = "Add Main Category",
            onDismiss = { showAddMainDialog = false },
            footer = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showAddMainDialog = false }) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (newName.isNotBlank()) {
                                appState.addMainCategory(newName)
                                showAddMainDialog = false
                            }
                        }
                    ) { Text("Add") }
                }
            }
        ) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("Main Category Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(20.dp)
            )
        }
    }

    addSubParent?.let { parent ->
        var subName by remember { mutableStateOf("") }
        ProtectedModalDialog(
            title = "Add Sub-Category",
            subtitle = "Inside ${parent.name}",
            onDismiss = { addSubParent = null },
            footer = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { addSubParent = null }) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (subName.isNotBlank()) {
                                appState.addSubCategory(parent.id, subName)
                                expandedState[parent.id] = true
                                addSubParent = null
                            }
                        }
                    ) { Text("Add") }
                }
            }
        ) {
            OutlinedTextField(
                value = subName,
                onValueChange = { subName = it },
                label = { Text("Sub-Category Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(20.dp)
            )
        }
    }

    renameTarget?.let { target ->
        var updated by remember { mutableStateOf(target.name) }
        ProtectedModalDialog(
            title = "Rename Category",
            onDismiss = { renameTarget = null },
            footer = {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (updated.isNotBlank()) {
                                appState.renameCategoryEntity(target, updated)
                                renameTarget = null
                            }
                        }
                    ) { Text("Save") }
                }
            }
        ) {
            OutlinedTextField(
                value = updated,
                onValueChange = { updated = it },
                label = { Text("New Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(20.dp)
            )
        }
    }

    deleteTarget?.let { target ->
        val isMain = target.parentId == null
        ProtectedConfirmDialog(
            title = "Delete \"${target.name}\"?",
            message = if (isMain) {
                "This removes the main category and all of its sub-categories. Existing items keep their saved label."
            } else {
                "This removes the sub-category from dropdown lists. Existing items keep their saved label."
            },
            confirmLabel = "Delete",
            destructive = true,
            onConfirm = {
                appState.deleteCategoryEntity(target)
                deleteTarget = null
            },
            onCancel = { deleteTarget = null }
        )
    }
}

@Composable
fun IndustryTemplatePickerDialog(
    onSelectTemplate: (IndustryCategoryTemplate) -> Unit,
    onDismiss: () -> Unit
) {
    ProtectedModalDialog(
        title = "14 Industry Category Packs",
        subtitle = "Each pack adds a Main Category + editable Sub-Categories",
        onDismiss = onDismiss,
        maxHeight = 640.dp,
        footer = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(CategoryTemplates.ALL_TEMPLATES, key = { it.id }) { tpl ->
                Surface(
                    onClick = { onSelectTemplate(tpl) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    )
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tpl.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            StatusBadge(
                                label = "${tpl.subCategories.size} subs",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = tpl.subCategories.take(5).joinToString(" • ") +
                                if (tpl.subCategories.size > 5) " • +${tpl.subCategories.size - 5} more" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
