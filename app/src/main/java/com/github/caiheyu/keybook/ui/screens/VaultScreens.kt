package com.github.caiheyu.keybook.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Wifi
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.caiheyu.keybook.feature.lan.LanServerStatus
import com.github.caiheyu.keybook.ui.LanAccessViewModel
import com.github.caiheyu.keybook.ui.navigation.LanAccessRoute
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.github.caiheyu.keybook.data.catalog.CatalogType
import com.github.caiheyu.keybook.data.model.AppDeletionCounts
import com.github.caiheyu.keybook.data.model.SearchResultType
import com.github.caiheyu.keybook.ui.ActionSheetItem
import com.github.caiheyu.keybook.ui.BottomSheetFrame
import com.github.caiheyu.keybook.ui.KeyBookUiState
import com.github.caiheyu.keybook.ui.KeyBookViewModel
import com.github.caiheyu.keybook.ui.components.BackButton
import com.github.caiheyu.keybook.ui.components.ConfirmDelete
import com.github.caiheyu.keybook.ui.components.ConfirmMove
import com.github.caiheyu.keybook.ui.components.HierarchyTitle
import com.github.caiheyu.keybook.ui.components.RecordRow
import com.github.caiheyu.keybook.ui.components.SectionHeader
import com.github.caiheyu.keybook.ui.components.SortControls
import com.github.caiheyu.keybook.ui.components.TargetPickerDialog
import com.github.caiheyu.keybook.ui.components.keyBookTopAppBarColors
import com.github.caiheyu.keybook.ui.navigateRoot
import com.github.caiheyu.keybook.ui.navigation.AccountEditRoute
import com.github.caiheyu.keybook.ui.navigation.AccountRoute
import com.github.caiheyu.keybook.ui.navigation.AppEditRoute
import com.github.caiheyu.keybook.ui.navigation.AppRoute
import com.github.caiheyu.keybook.ui.navigation.CatalogEditRoute
import com.github.caiheyu.keybook.ui.navigation.CompanyEditRoute
import com.github.caiheyu.keybook.ui.navigation.CompanyRoute
import com.github.caiheyu.keybook.ui.navigation.ExportRoute
import com.github.caiheyu.keybook.ui.navigation.VaultRoute

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VaultScreen(
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    navController: NavController,
    lanViewModel: LanAccessViewModel = hiltViewModel(),
) {
    val lanState by lanViewModel.state.collectAsStateWithLifecycle()
    val query = state.searchQuery
    val recordsListState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    var workspaceMenu by remember { mutableStateOf(false) }
    var manageWorkspaces by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = { Text("密钥册", style = MaterialTheme.typography.titleLarge) },
            colors = keyBookTopAppBarColors(),
            actions = {
                Surface(
                    onClick = { workspaceMenu = true },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                ) {
                    Row(
                        Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            state.currentWorkspace?.name ?: "工作空间",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            Icons.Outlined.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(
                    onClick = { sorting = !sorting },
                    enabled = query.isBlank() && state.companies.size > 1,
                ) {
                    Icon(
                        Icons.Outlined.SwapVert,
                        "调整企业顺序",
                        tint = if (sorting) {
                            MaterialTheme.colorScheme.primary
                        } else if (query.isBlank() && state.companies.size > 1) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        },
                    )
                }
            },
        )
        if (lanState.enabled) {
            Surface(
                onClick = { navController.navigate(LanAccessRoute) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Wifi,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when (lanState.status) {
                            LanServerStatus.RUNNING -> "局域网访问运行中 · ${lanState.accessUrl.orEmpty()}"
                            LanServerStatus.WAITING_WIFI -> "局域网访问已开启 · 等待 Wi-Fi"
                            LanServerStatus.ERROR -> "局域网访问异常 · 点击查看"
                            LanServerStatus.STOPPED -> "局域网访问"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = viewModel::search,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("vaultSearchField"),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                unfocusedBorderColor = Color.Transparent,
            ),
            placeholder = {
                Text(
                    "搜索企业、应用、账号或附加项",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            leadingIcon = {
                Icon(
                    Icons.Outlined.Search,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = viewModel::clearSearch) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else null,
            singleLine = true,
        )
        if (query.isBlank()) {
            SectionHeader("企业", "${state.companies.size} 个企业")
            LazyColumn(
                Modifier.weight(1f),
                state = recordsListState,
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                itemsIndexed(state.companies, key = { _, row -> row.company.id }) { index, row ->
                    RecordRow(
                        name = row.company.name,
                        subtitle = "${row.appCount} 个应用",
                        iconPng = row.company.iconAssetId?.let(state.icons::get)?.pngBytes,
                        onClick = { navController.navigate(CompanyRoute(row.company.id)) },
                        trailing = if (sorting) {
                            {
                                SortControls(
                                    index,
                                    state.companies.lastIndex,
                                    onMove = { offset -> viewModel.moveCompanyBy(row.company.id, offset) },
                                    onUp = { viewModel.moveCompanyBy(row.company.id, -1) },
                                    onDown = { viewModel.moveCompanyBy(row.company.id, 1) },
                                )
                            }
                        } else null,
                    )
                }
                item {
                    OutlinedButton(
                        onClick = { navController.navigate(CompanyEditRoute()) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .heightIn(min = 48.dp),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(Icons.Outlined.Add, null)
                        Spacer(Modifier.width(8.dp))
                        Text("新增企业")
                    }
                }
            }
        } else {
            SectionHeader("搜索结果", "${state.searchResults.size} 项")
            LazyColumn(
                Modifier.weight(1f).testTag("searchResultsList"),
                state = searchListState,
                contentPadding = PaddingValues(bottom = 16.dp),
            ) {
                items(state.searchResults, key = { "${it.type}:${it.id}" }) { result ->
                    RecordRow(
                        name = result.title,
                        subtitle = result.subtitle,
                        modifier = Modifier.testTag("search-result:${result.type}:${result.id}"),
                    ) {
                        when (result.type) {
                            SearchResultType.COMPANY -> navController.navigate(CompanyRoute(requireNotNull(result.companyId)))
                            SearchResultType.APP -> navController.navigate(
                                AppRoute(requireNotNull(result.companyId), requireNotNull(result.appId)),
                            )
                            SearchResultType.ACCOUNT, SearchResultType.SECRET_ITEM -> navController.navigate(
                                AccountRoute(
                                    requireNotNull(result.companyId),
                                    requireNotNull(result.appId),
                                    requireNotNull(result.accountId),
                                    highlightSecretId = result.id.takeIf {
                                        result.type == SearchResultType.SECRET_ITEM
                                    },
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
    if (workspaceMenu) {
        BottomSheetFrame(title = "切换工作空间", onDismiss = { workspaceMenu = false }) {
            state.workspaces.forEach { workspace ->
                ActionSheetItem(
                    icon = if (workspace.id == state.currentWorkspaceId) Icons.Outlined.Check else Icons.Outlined.Apartment,
                    label = workspace.name,
                    enabled = !state.transferLocked && !state.busy,
                    onClick = {
                        workspaceMenu = false
                        viewModel.switchWorkspace(workspace.id) {
                            navController.navigateRoot(VaultRoute)
                        }
                    },
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            ActionSheetItem(Icons.Outlined.Settings, "管理工作空间") {
                workspaceMenu = false
                manageWorkspaces = true
            }
        }
    }
    if (manageWorkspaces) {
        WorkspaceManager(state, viewModel, onDismiss = { manageWorkspaces = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CompanyScreen(
    route: CompanyRoute,
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    navController: NavController,
) {
    val company = state.companies.firstOrNull { it.company.id == route.companyId }?.company
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    LaunchedEffect(route.companyId) { viewModel.loadApps(route.companyId) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = {
                HierarchyTitle(
                    company?.name ?: "企业",
                    state.currentWorkspace?.name.orEmpty(),
                )
            },
            colors = keyBookTopAppBarColors(),
            navigationIcon = { BackButton(navController) },
            actions = {
                IconButton(onClick = { sorting = !sorting }, enabled = state.apps.size > 1) {
                    Icon(
                        Icons.Outlined.SwapVert,
                        "调整应用顺序",
                        tint = if (sorting) {
                            MaterialTheme.colorScheme.primary
                        } else if (state.apps.size > 1) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        },
                    )
                }
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "更多操作") }
            },
        )
        SectionHeader("应用", "${state.apps.size} 个应用")
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            itemsIndexed(state.apps, key = { _, row -> row.app.id }) { index, row ->
                RecordRow(
                    name = row.app.name,
                    subtitle = "${row.accountCount} 个账号",
                    iconPng = row.app.iconAssetId?.let(state.icons::get)?.pngBytes,
                    onClick = { navController.navigate(AppRoute(route.companyId, row.app.id)) },
                    trailing = if (sorting) {
                        {
                            SortControls(
                                index,
                                state.apps.lastIndex,
                                onMove = { offset -> viewModel.moveAppBy(row.app.id, route.companyId, offset) },
                                onUp = { viewModel.moveAppBy(row.app.id, route.companyId, -1) },
                                onDown = { viewModel.moveAppBy(row.app.id, route.companyId, 1) },
                            )
                        }
                    } else null,
                )
            }
            item {
                OutlinedButton(
                    onClick = { navController.navigate(AppEditRoute(route.companyId)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Icon(Icons.Outlined.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("新增应用")
                }
            }
        }
    }
    if (menu) {
        BottomSheetFrame(title = "企业操作", onDismiss = { menu = false }) {
            ActionSheetItem(Icons.Outlined.Edit, "编辑") {
                menu = false
                navController.navigate(CompanyEditRoute(route.companyId))
            }
            ActionSheetItem(
                icon = Icons.Outlined.Category,
                label = "保存为预定义项",
                enabled = company != null,
                onClick = {
                    menu = false
                    navController.navigate(
                        CatalogEditRoute(
                            type = CatalogType.COMPANY.name,
                            sourceRecordId = route.companyId,
                        ),
                    )
                },
            )
            ActionSheetItem(
                icon = Icons.Outlined.Delete,
                label = if (state.apps.isEmpty()) "删除" else "企业下还有应用，请先删除或移走应用",
                enabled = state.apps.isEmpty(),
                destructive = true,
                onClick = { menu = false; confirmDelete = true },
            )
        }
    }
    if (confirmDelete && company != null) {
        ConfirmDelete(
            title = "删除企业？",
            text = "将永久删除“${company.name}”，删除后无法恢复。",
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                viewModel.deleteCompany(route.companyId) { navController.popBackStack() }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppScreen(
    route: AppRoute,
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    navController: NavController,
) {
    val app = state.apps.firstOrNull { it.app.id == route.appId }?.app
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<AppDeletionCounts?>(null) }
    var sorting by remember { mutableStateOf(false) }
    var moveDialog by remember { mutableStateOf(false) }
    var moveTargetId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(route.appId) {
        viewModel.loadApps(route.companyId)
        viewModel.loadAccounts(route.appId)
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val companyName = state.companies.firstOrNull { it.company.id == route.companyId }
            ?.company?.name.orEmpty()
        TopAppBar(
            title = {
                HierarchyTitle(
                    app?.name ?: "应用",
                    listOf(state.currentWorkspace?.name.orEmpty(), companyName)
                        .filter(String::isNotEmpty).joinToString(" / "),
                )
            },
            colors = keyBookTopAppBarColors(),
            navigationIcon = { BackButton(navController) },
            actions = {
                IconButton(onClick = { sorting = !sorting }, enabled = state.accounts.size > 1) {
                    Icon(
                        Icons.Outlined.SwapVert,
                        "调整账号顺序",
                        tint = if (sorting) {
                            MaterialTheme.colorScheme.primary
                        } else if (state.accounts.size > 1) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        },
                    )
                }
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "更多操作") }
            },
        )
        SectionHeader("账号", "${state.accounts.size} 个账号")
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            itemsIndexed(state.accounts, key = { _, account -> account.id }) { index, account ->
                RecordRow(
                    name = account.name,
                    subtitle = account.login,
                    icon = Icons.Outlined.Person,
                    onClick = { navController.navigate(AccountRoute(route.companyId, route.appId, account.id)) },
                    trailing = if (sorting) {
                        {
                            SortControls(
                                index,
                                state.accounts.lastIndex,
                                onMove = { offset -> viewModel.moveAccountBy(account.id, route.appId, offset) },
                                onUp = { viewModel.moveAccountBy(account.id, route.appId, -1) },
                                onDown = { viewModel.moveAccountBy(account.id, route.appId, 1) },
                            )
                        }
                    } else null,
                )
            }
            item {
                OutlinedButton(
                    onClick = { navController.navigate(AccountEditRoute(route.appId)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Icon(Icons.Outlined.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("新增账号")
                }
            }
        }
    }
    if (menu) {
        BottomSheetFrame(title = "应用操作", onDismiss = { menu = false }) {
            ActionSheetItem(Icons.Outlined.Edit, "编辑") {
                menu = false
                navController.navigate(AppEditRoute(route.companyId, route.appId))
            }
            ActionSheetItem(
                icon = Icons.AutoMirrored.Outlined.DriveFileMove,
                label = "移动到其他企业",
                enabled = state.companies.size > 1,
                onClick = { menu = false; moveDialog = true },
            )
            ActionSheetItem(
                icon = Icons.Outlined.Category,
                label = "保存为预定义项",
                enabled = app != null,
                onClick = {
                    menu = false
                    navController.navigate(
                        CatalogEditRoute(
                            type = CatalogType.APP.name,
                            sourceRecordId = route.appId,
                        ),
                    )
                },
            )
            ActionSheetItem(
                icon = Icons.Outlined.FileDownload,
                label = "导出此应用",
                enabled = app != null,
                onClick = {
                    menu = false
                    navController.navigate(ExportRoute("APPS", route.appId))
                },
            )
            ActionSheetItem(
                icon = Icons.Outlined.Delete,
                label = "删除应用及其全部内容",
                destructive = true,
                onClick = {
                    menu = false
                    viewModel.loadAppDeletionCounts(route.appId) { confirmDelete = it }
                },
            )
        }
    }
    confirmDelete?.let { counts ->
        if (app == null) return@let
        ConfirmDelete(
            "删除应用？",
            "将永久删除“${app.name}”及其 ${counts.accountCount} 个账号、" +
                "${counts.secretItemCount} 个附加密码项，删除后无法恢复。",
            onDismiss = { confirmDelete = null },
            onConfirm = {
                confirmDelete = null
                viewModel.deleteApp(route.appId, route.companyId, counts) { navController.popBackStack() }
            },
        )
    }
    if (moveDialog && app != null) {
        TargetPickerDialog(
            title = "移动应用",
            targets = state.companies
                .filter { it.company.id != route.companyId }
                .map { it.company.id to it.company.name },
            onDismiss = { moveDialog = false },
            onSelected = { target -> moveDialog = false; moveTargetId = target },
        )
    }
    moveTargetId?.let { targetId ->
        val target = state.companies.firstOrNull { it.company.id == targetId }?.company
        if (app != null && target != null) {
            ConfirmMove(
                source = state.companies.firstOrNull { it.company.id == route.companyId }?.company?.name.orEmpty(),
                item = app.name,
                target = target.name,
                onDismiss = { moveTargetId = null },
                onConfirm = {
                    moveTargetId = null
                    viewModel.moveApp(route.appId, route.companyId, targetId) { navController.popBackStack() }
                },
            )
        }
    }
}
