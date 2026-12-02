package com.github.caiheyu.keybook.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.github.caiheyu.keybook.core.validation.InputValidation
import com.github.caiheyu.keybook.data.catalog.CatalogType
import com.github.caiheyu.keybook.data.model.CatalogPresetDraft
import com.github.caiheyu.keybook.data.model.IconDraft
import com.github.caiheyu.keybook.ui.BottomSheetFrame
import com.github.caiheyu.keybook.ui.CatalogEntryUi
import com.github.caiheyu.keybook.ui.ConfirmActionSheet
import com.github.caiheyu.keybook.ui.KeyBookUiState
import com.github.caiheyu.keybook.ui.KeyBookViewModel
import com.github.caiheyu.keybook.ui.components.BackButton
import com.github.caiheyu.keybook.ui.components.CommonRecordFields
import com.github.caiheyu.keybook.ui.components.ConfirmDelete
import com.github.caiheyu.keybook.ui.components.IconEditor
import com.github.caiheyu.keybook.ui.components.NameAvatar
import com.github.caiheyu.keybook.ui.components.RecordFormScaffold
import com.github.caiheyu.keybook.ui.components.RecordRow
import com.github.caiheyu.keybook.ui.components.SectionHeader
import com.github.caiheyu.keybook.ui.components.keyBookTopAppBarColors
import com.github.caiheyu.keybook.ui.components.validationError
import com.github.caiheyu.keybook.ui.navigation.CatalogEditRoute

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogScreen(
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    navController: NavController,
) {
    var type by remember { mutableStateOf(CatalogType.COMPANY) }
    var selected by remember { mutableStateOf<CatalogEntryUi?>(null) }
    var deleteCustom by remember { mutableStateOf<CatalogEntryUi?>(null) }
    var restoreBuiltin by remember { mutableStateOf<CatalogEntryUi?>(null) }
    val entries = state.catalogEntries.filter { it.type == type }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = { Text("预定义项", style = MaterialTheme.typography.titleLarge) },
            navigationIcon = { BackButton(navController) },
            colors = keyBookTopAppBarColors(),
            actions = {
                IconButton(onClick = { navController.navigate(CatalogEditRoute(type.name)) }) {
                    Icon(
                        Icons.Outlined.Add,
                        "新增${if (type == CatalogType.COMPANY) "企业" else "应用"}预定义项",
                    )
                }
            },
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(CatalogType.COMPANY to "企业", CatalogType.APP to "应用").forEach { (value, label) ->
                if (type == value) {
                    Button(
                        onClick = { type = value },
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.small,
                    ) { Text(label) }
                } else {
                    OutlinedButton(
                        onClick = { type = value },
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.small,
                    ) { Text(label) }
                }
            }
        }
        SectionHeader(
            if (type == CatalogType.COMPANY) "企业预定义项" else "应用预定义项",
            "${entries.size} 项",
        )
        LazyColumn(
            Modifier.weight(1f).testTag("catalogList"),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            if (entries.isEmpty()) {
                item {
                    Text(
                        "暂无预定义项",
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(entries, key = { it.id }) { entry ->
                RecordRow(
                    name = entry.name,
                    subtitle = when {
                        entry.isBuiltin && entry.isModified -> "内置 · 已修改"
                        entry.isBuiltin -> "内置"
                        else -> "自定义"
                    },
                    iconPng = entry.iconPng,
                    onClick = { selected = entry },
                )
            }
        }
    }
    selected?.let { entry ->
        BottomSheetFrame(
            title = entry.name,
            onDismiss = { selected = null },
            content = {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    NameAvatar(entry.name, null, entry.iconPng)
                }
                Text(
                    if (entry.websiteUrl.isEmpty()) "未设置官网" else entry.websiteUrl,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 16.dp),
                )
                if (entry.note.isNotEmpty()) {
                    Text(
                        entry.note,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
                Text(
                    if (entry.isBuiltin) {
                        if (entry.isModified) "内置配置 · 当前空间已修改" else "内置配置"
                    } else {
                        "当前空间自定义配置"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp, bottom = 12.dp),
                )
                if (entry.isBuiltin) {
                    OutlinedButton(
                        onClick = {
                            selected = null
                            navController.navigate(CatalogEditRoute(entry.type.name, copyFromId = entry.id))
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                    ) { Text("基于此新建") }
                    if (entry.isModified) {
                        Spacer(Modifier.height(4.dp))
                        TextButton(
                            onClick = { selected = null; restoreBuiltin = entry },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("恢复默认") }
                    }
                } else {
                    TextButton(
                        onClick = { selected = null; deleteCustom = entry },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("删除", color = MaterialTheme.colorScheme.error) }
                }
            },
            actions = {
                OutlinedButton(
                    onClick = { selected = null },
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text("关闭")
                }
                Button(
                    onClick = {
                        selected = null
                        navController.navigate(CatalogEditRoute(entry.type.name, targetId = entry.id))
                    },
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small,
                ) { Text("编辑配置") }
            },
        )
    }
    deleteCustom?.let { entry ->
        ConfirmDelete(
            "删除预定义项？",
            "将删除“${entry.name}”，已创建的实际记录不会改变。",
            onDismiss = { deleteCustom = null },
            onConfirm = {
                deleteCustom = null
                viewModel.deleteCatalogPreset(entry.id)
            },
        )
    }
    restoreBuiltin?.let { entry ->
        ConfirmActionSheet(
            title = "恢复内置默认值？",
            text = "将移除“${entry.name}”在当前空间的本地修改，不影响已创建的实际记录。",
            confirmLabel = "恢复默认",
            onDismiss = { restoreBuiltin = null },
            onConfirm = {
                restoreBuiltin = null
                viewModel.restoreBuiltinCatalogDefault(entry.id)
            },
        )
    }
}

private data class CatalogEditorState(
    val id: String?,
    val builtinId: String?,
    val type: CatalogType,
    val name: String,
    val websiteUrl: String,
    val note: String,
    val previewIcon: ByteArray?,
    val initialNewIcon: IconDraft?,
) {
    companion object {
        fun blank(type: CatalogType) = CatalogEditorState(null, null, type, "", "", "", null, null)

        fun edit(entry: CatalogEntryUi) = CatalogEditorState(
            id = entry.id.takeUnless { entry.isBuiltin },
            builtinId = entry.id.takeIf { entry.isBuiltin },
            type = entry.type,
            name = entry.name,
            websiteUrl = entry.websiteUrl,
            note = entry.note,
            previewIcon = entry.iconPng,
            initialNewIcon = if (entry.isBuiltin && !entry.isModified && entry.iconPng != null) {
                IconDraft(entry.iconPng, entry.iconWidth, entry.iconHeight)
            } else null,
        )

        fun copyOf(entry: CatalogEntryUi) = CatalogEditorState(
            id = null,
            builtinId = null,
            type = entry.type,
            name = entry.name,
            websiteUrl = entry.websiteUrl,
            note = entry.note,
            previewIcon = entry.iconPng,
            initialNewIcon = entry.iconPng?.let { IconDraft(it, entry.iconWidth, entry.iconHeight) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogForm(
    route: CatalogEditRoute,
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    navController: NavController,
) {
    val type = CatalogType.entries.firstOrNull { it.name == route.type }
    LaunchedEffect(type, route.sourceRecordId) {
        if (type == CatalogType.APP && route.sourceRecordId != null) viewModel.loadAllApps()
    }
    val initial = when {
        type == null -> null
        route.targetId != null -> state.catalogEntries
            .firstOrNull { it.id == route.targetId && it.type == type }
            ?.let(CatalogEditorState::edit)
        route.copyFromId != null -> state.catalogEntries
            .firstOrNull { it.id == route.copyFromId && it.type == type }
            ?.let(CatalogEditorState::copyOf)
        route.sourceRecordId != null && type == CatalogType.COMPANY -> state.companies
            .firstOrNull { it.company.id == route.sourceRecordId }
            ?.company
            ?.let { company ->
                val asset = company.iconAssetId?.let(state.icons::get)
                CatalogEditorState(
                    id = null,
                    builtinId = null,
                    type = type,
                    name = company.name,
                    websiteUrl = company.websiteUrl,
                    note = company.note,
                    previewIcon = asset?.pngBytes,
                    initialNewIcon = asset?.let { IconDraft(it.pngBytes, it.width, it.height) },
                )
            }
        route.sourceRecordId != null && type == CatalogType.APP ->
            (state.apps.firstOrNull { it.app.id == route.sourceRecordId }?.app
                ?: state.allApps.firstOrNull { it.id == route.sourceRecordId })
                ?.let { app ->
                    val asset = app.iconAssetId?.let(state.icons::get)
                    CatalogEditorState(
                        id = null,
                        builtinId = null,
                        type = type,
                        name = app.name,
                        websiteUrl = app.websiteUrl,
                        note = app.note,
                        previewIcon = asset?.pngBytes,
                        initialNewIcon = asset?.let { IconDraft(it.pngBytes, it.width, it.height) },
                    )
                }
        else -> CatalogEditorState.blank(type)
    }
    if (initial == null) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            TopAppBar(
                title = { Text("预定义项", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { BackButton(navController) },
                colors = keyBookTopAppBarColors(),
            )
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (type == null) "预定义项类型无效" else "正在读取预定义项…")
            }
        }
        return
    }
    CatalogEditorPage(initial, state, viewModel, navController)
}

@Composable
private fun CatalogEditorPage(
    initial: CatalogEditorState,
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    navController: NavController,
) {
    var name by remember(initial) { mutableStateOf(initial.name) }
    var website by remember(initial) { mutableStateOf(initial.websiteUrl) }
    var note by remember(initial) { mutableStateOf(initial.note) }
    var newIcon by remember(initial) { mutableStateOf(initial.initialNewIcon) }
    var removeIcon by remember(initial) { mutableStateOf(false) }
    val nameError = validationError { InputValidation.normalizeName(name) }
    val websiteError = validationError { InputValidation.validateWebsite(website) }
    val noteError = validationError { InputValidation.normalizeNote(note) }
    RecordFormScaffold(
        title = when {
            initial.builtinId != null -> "编辑内置配置"
            initial.id != null -> "编辑预定义项"
            else -> "新建预定义项"
        },
        navController = navController,
        isDirty = {
            name != initial.name || website != initial.websiteUrl || note != initial.note ||
                newIcon !== initial.initialNewIcon || removeIcon
        },
        saveEnabled = nameError == null && websiteError == null && noteError == null && !state.busy,
        onSave = {
            val draft = CatalogPresetDraft(
                type = initial.type,
                name = name,
                note = note,
                websiteUrl = website,
                newIcon = newIcon,
                removeIcon = removeIcon,
            )
            if (initial.builtinId != null) {
                viewModel.saveBuiltinCatalogOverride(initial.builtinId, draft) {
                    navController.popBackStack()
                }
            } else {
                viewModel.saveCatalogPreset(initial.id, draft) {
                    navController.popBackStack()
                }
            }
        },
    ) {
        IconEditor(
            iconBytes = newIcon?.pngBytes ?: initial.previewIcon?.takeUnless { removeIcon },
            viewModel = viewModel,
            onIcon = { newIcon = it; removeIcon = false },
            onRemove = { newIcon = null; removeIcon = true },
            websiteUrl = website,
            busy = state.busy,
        )
        CommonRecordFields(
            name,
            { name = it },
            website,
            { website = it },
            note,
            { note = it },
            nameError,
            websiteError,
            noteError,
        )
    }
}
