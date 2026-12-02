package com.github.caiheyu.keybook.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import com.github.caiheyu.keybook.core.clipboard.SensitiveClipboard
import com.github.caiheyu.keybook.data.model.AccountDeletionCounts
import com.github.caiheyu.keybook.ui.ActionSheetItem
import com.github.caiheyu.keybook.ui.BottomSheetFrame
import com.github.caiheyu.keybook.ui.ClipboardViewModel
import com.github.caiheyu.keybook.ui.KeyBookUiState
import com.github.caiheyu.keybook.ui.KeyBookViewModel
import com.github.caiheyu.keybook.ui.components.BackButton
import com.github.caiheyu.keybook.ui.components.ConfirmDelete
import com.github.caiheyu.keybook.ui.components.ConfirmMove
import com.github.caiheyu.keybook.ui.components.HierarchyTitle
import com.github.caiheyu.keybook.ui.components.KeyBookCard
import com.github.caiheyu.keybook.ui.components.SecretValueRow
import com.github.caiheyu.keybook.ui.components.SectionHeader
import com.github.caiheyu.keybook.ui.components.SortControls
import com.github.caiheyu.keybook.ui.components.TargetPickerDialog
import com.github.caiheyu.keybook.ui.components.keyBookTopAppBarColors
import com.github.caiheyu.keybook.ui.navigation.AccountEditRoute
import com.github.caiheyu.keybook.ui.navigation.AccountRoute
import com.github.caiheyu.keybook.ui.navigation.SecretEditRoute
import com.github.caiheyu.keybook.ui.theme.LocalKeyBookExtraColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountScreen(
    route: AccountRoute,
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    navController: NavController,
    clipboard: SensitiveClipboard = hiltViewModel<ClipboardViewModel>().clipboard,
) {
    val account = state.account?.takeIf { it.id == route.accountId }
    var passwordVisible by remember { mutableStateOf(false) }
    var visibleSecretIds by remember { mutableStateOf(emptySet<String>()) }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<AccountDeletionCounts?>(null) }
    var secretSorting by remember { mutableStateOf(false) }
    var deleteSecretId by remember { mutableStateOf<String?>(null) }
    var moveDialog by remember { mutableStateOf(false) }
    var moveTargetId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    LaunchedEffect(route.companyId, route.accountId) {
        viewModel.loadApps(route.companyId)
        viewModel.loadAccount(route.accountId)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.loadAccount(route.accountId) }
    LaunchedEffect(route.highlightSecretId, state.secretItems) {
        val index = state.secretItems.indexOfFirst { it.id == route.highlightSecretId }
        if (index >= 0) listState.animateScrollToItem(index + 1)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        passwordVisible = false
        visibleSecretIds = emptySet()
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val companyName = state.companies.firstOrNull { it.company.id == route.companyId }
            ?.company?.name.orEmpty()
        val appName = state.apps.firstOrNull { it.app.id == route.appId }?.app?.name.orEmpty()
        TopAppBar(
            title = {
                HierarchyTitle(
                    account?.name ?: "账号详情",
                    listOf(state.currentWorkspace?.name.orEmpty(), companyName, appName)
                        .filter(String::isNotEmpty).joinToString(" / "),
                )
            },
            colors = keyBookTopAppBarColors(),
            navigationIcon = { BackButton(navController) },
            actions = {
                IconButton(onClick = { secretSorting = !secretSorting }, enabled = state.secretItems.size > 1) {
                    Icon(
                        Icons.Outlined.SwapVert,
                        "调整附加密码项顺序",
                        tint = if (secretSorting) {
                            MaterialTheme.colorScheme.primary
                        } else if (state.secretItems.size > 1) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        },
                    )
                }
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "更多操作") }
            },
        )
        if (account != null) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
                item {
                    KeyBookCard(shape = MaterialTheme.shapes.large) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(account.name, style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(14.dp))
                            Text(
                                "登录账号",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            SecretValueRow(account.login, visible = true, onToggle = null) {
                                clipboard.copy("登录账号", account.login, false)
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "登录密码",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.weight(1f),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                IconButton(
                                    onClick = {
                                        navController.navigate(AccountEditRoute(route.appId, route.accountId))
                                    },
                                ) {
                                    Icon(
                                        Icons.Outlined.Edit,
                                        "编辑登录密码",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            SecretValueRow(
                                account.password,
                                passwordVisible,
                                { passwordVisible = !passwordVisible },
                            ) {
                                clipboard.copy("登录密码", account.password, true)
                            }
                            if (account.note.isNotEmpty()) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                )
                                Text(
                                    "备注",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(top = 4.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    account.note,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    SectionHeader("附加密码项", "${state.secretItems.size} 项", horizontalPadding = 4.dp)
                }
                itemsIndexed(state.secretItems, key = { _, item -> item.id }) { index, item ->
                    val highlighted = item.id == route.highlightSecretId
                    KeyBookCard(
                        modifier = Modifier
                            .padding(vertical = 5.dp)
                            .testTag(if (highlighted) "highlighted-secret:${item.id}" else "secret:${item.id}"),
                        shape = MaterialTheme.shapes.medium,
                        containerColor = if (highlighted) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            LocalKeyBookExtraColors.current.cardContainer
                        },
                        borderColor = if (highlighted) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                        },
                        borderWidth = if (highlighted) 1.5.dp else 1.dp,
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    item.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (highlighted) {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                if (secretSorting) {
                                    SortControls(
                                        index,
                                        state.secretItems.lastIndex,
                                        onMove = { offset ->
                                            viewModel.moveSecretItemBy(item.id, route.accountId, offset)
                                        },
                                        onUp = { viewModel.moveSecretItemBy(item.id, route.accountId, -1) },
                                        onDown = { viewModel.moveSecretItemBy(item.id, route.accountId, 1) },
                                    )
                                }
                                IconButton(
                                    onClick = { navController.navigate(SecretEditRoute(route.accountId, item.id)) },
                                ) {
                                    Icon(Icons.Outlined.Edit, "编辑${item.name}")
                                }
                                IconButton(onClick = { deleteSecretId = item.id }) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        "删除${item.name}",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                            SecretValueRow(
                                item.password,
                                item.id in visibleSecretIds,
                                {
                                    visibleSecretIds = if (item.id in visibleSecretIds) {
                                        visibleSecretIds - item.id
                                    } else {
                                        visibleSecretIds + item.id
                                    }
                                },
                            ) { clipboard.copy(item.name, item.password, true) }
                            if (item.note.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    item.note,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (highlighted) {
                                        MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { navController.navigate(SecretEditRoute(route.accountId)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp)
                            .heightIn(min = 48.dp),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(Icons.Outlined.Add, null)
                        Spacer(Modifier.width(8.dp))
                        Text("新增附加密码项")
                    }
                }
            }
        }
    }
    if (menu) {
        BottomSheetFrame(title = "账号操作", onDismiss = { menu = false }) {
            ActionSheetItem(Icons.Outlined.Edit, "编辑账号") {
                menu = false
                navController.navigate(AccountEditRoute(route.appId, route.accountId))
            }
            ActionSheetItem(Icons.AutoMirrored.Outlined.DriveFileMove, "移动到其他应用") {
                menu = false
                viewModel.loadAllApps()
                moveDialog = true
            }
            ActionSheetItem(
                icon = Icons.Outlined.Delete,
                label = "删除账号及附加密码项",
                destructive = true,
                onClick = {
                    menu = false
                    viewModel.loadAccountDeletionCounts(route.accountId) { confirmDelete = it }
                },
            )
        }
    }
    confirmDelete?.let { counts ->
        if (account == null) return@let
        ConfirmDelete(
            "删除账号？",
            "将永久删除“${account.name}”及其 ${counts.secretItemCount} 个附加密码项，删除后无法恢复。",
            onDismiss = { confirmDelete = null },
            onConfirm = {
                confirmDelete = null
                viewModel.deleteAccount(route.accountId, route.appId, counts) { navController.popBackStack() }
            },
        )
    }
    deleteSecretId?.let { id ->
        val item = state.secretItems.firstOrNull { it.id == id }
        if (item != null) {
            ConfirmDelete(
                title = "删除附加密码项？",
                text = "将永久删除“${item.name}”，删除后无法恢复。",
                onDismiss = { deleteSecretId = null },
                onConfirm = {
                    deleteSecretId = null
                    viewModel.deleteSecretItem(id, route.accountId) {}
                },
            )
        }
    }
    if (moveDialog && account != null) {
        TargetPickerDialog(
            title = "移动账号",
            targets = state.allApps
                .filter { it.id != route.appId }
                .map { target ->
                    val company = state.companies.firstOrNull { it.company.id == target.companyId }?.company?.name
                    target.id to listOfNotNull(company, target.name).joinToString(" / ")
                },
            onDismiss = { moveDialog = false },
            onSelected = { target -> moveDialog = false; moveTargetId = target },
        )
    }
    moveTargetId?.let { targetId ->
        val target = state.allApps.firstOrNull { it.id == targetId }
        if (account != null && target != null) {
            val sourceApp = state.apps.firstOrNull { it.app.id == route.appId }?.app
                ?: state.allApps.firstOrNull { it.id == route.appId }
            val sourceCompanyId = sourceApp?.companyId
            val sourceCompany = state.companies
                .firstOrNull { it.company.id == sourceCompanyId }
                ?.company?.name
            val targetCompany = state.companies
                .firstOrNull { it.company.id == target.companyId }
                ?.company?.name
            ConfirmMove(
                source = listOfNotNull(
                    sourceCompany,
                    sourceApp?.name,
                ).joinToString(" / "),
                item = account.name,
                target = listOfNotNull(targetCompany, target.name).joinToString(" / "),
                onDismiss = { moveTargetId = null },
                onConfirm = {
                    moveTargetId = null
                    viewModel.moveAccount(route.accountId, route.appId, targetId) { navController.popBackStack() }
                },
            )
        }
    }
}
