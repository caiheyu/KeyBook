package com.github.caiheyu.keybook.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.github.caiheyu.keybook.BuildConfig
import com.github.caiheyu.keybook.core.security.RootDetector
import com.github.caiheyu.keybook.core.validation.InputValidation
import com.github.caiheyu.keybook.data.model.Workspace
import com.github.caiheyu.keybook.data.settings.ThemeMode
import com.github.caiheyu.keybook.ui.BottomSheetFrame
import com.github.caiheyu.keybook.ui.ConfirmActionSheet
import com.github.caiheyu.keybook.ui.KeyBookUiState
import com.github.caiheyu.keybook.ui.KeyBookViewModel
import com.github.caiheyu.keybook.ui.UpdatePhase
import com.github.caiheyu.keybook.ui.components.BackButton
import com.github.caiheyu.keybook.ui.components.KeyBookCard
import com.github.caiheyu.keybook.ui.components.SectionHeader
import com.github.caiheyu.keybook.ui.components.SettingRow
import com.github.caiheyu.keybook.ui.components.keyBookTopAppBarColors
import com.github.caiheyu.keybook.ui.components.validationError
import com.github.caiheyu.keybook.ui.navigateRoot
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.github.caiheyu.keybook.feature.lan.LanServerStatus
import com.github.caiheyu.keybook.ui.LanAccessViewModel
import com.github.caiheyu.keybook.ui.navigation.AboutRoute
import com.github.caiheyu.keybook.ui.navigation.CatalogRoute
import com.github.caiheyu.keybook.ui.navigation.ExportRoute
import com.github.caiheyu.keybook.ui.navigation.GeneratorRoute
import com.github.caiheyu.keybook.ui.navigation.ImportRoute
import com.github.caiheyu.keybook.ui.navigation.LanAccessRoute
import com.github.caiheyu.keybook.ui.navigation.SecurityRoute
import kotlinx.coroutines.Job

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    navController: NavController,
    lanViewModel: LanAccessViewModel = hiltViewModel(),
) {
    val theme by viewModel.themeMode.collectAsStateWithLifecycle()
    val lanState by lanViewModel.state.collectAsStateWithLifecycle()
    var workspaceDialog by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = { Text("设置", style = MaterialTheme.typography.titleLarge) },
            colors = keyBookTopAppBarColors(),
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            SectionHeader("外观", "", horizontalPadding = 4.dp)
            KeyBookCard(shape = MaterialTheme.shapes.medium) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val label = when (mode) {
                            ThemeMode.FOLLOW_SYSTEM -> "随系统"
                            ThemeMode.LIGHT -> "浅色"
                            ThemeMode.DARK -> "深色"
                        }
                        if (theme == mode) {
                            Button(
                                onClick = { viewModel.setTheme(mode) },
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.small,
                            ) { Text(label) }
                        } else {
                            OutlinedButton(
                                onClick = { viewModel.setTheme(mode) },
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.small,
                            ) { Text(label) }
                        }
                    }
                }
            }

            SectionHeader("数据与资料", "", horizontalPadding = 4.dp)
            KeyBookCard(shape = MaterialTheme.shapes.medium) {
                SettingRow(Icons.Outlined.Apartment, "工作空间", state.currentWorkspace?.name.orEmpty()) {
                    workspaceDialog = true
                }
                SettingRow(Icons.Outlined.AutoAwesome, "生成器预设", "新建、编辑与设置默认规则") {
                    navController.navigateRoot(GeneratorRoute(openPresetManager = true))
                }
                SettingRow(Icons.Outlined.Category, "预定义项", "企业与应用") {
                    navController.navigate(CatalogRoute)
                }
                SettingRow(Icons.Outlined.FileUpload, "导入数据", "从备份文件恢复") {
                    navController.navigate(ImportRoute)
                }
                SettingRow(
                    Icons.Outlined.FileDownload,
                    "导出数据",
                    "按工作空间、企业或应用选择",
                ) {
                    navController.navigate(ExportRoute())
                }
                SettingRow(
                    Icons.Outlined.Wifi,
                    "局域网访问",
                    when (lanState.status) {
                        LanServerStatus.RUNNING -> "运行中 · ${lanState.accessUrl.orEmpty()}"
                        LanServerStatus.WAITING_WIFI -> "已开启 · 等待 Wi-Fi 连接"
                        LanServerStatus.ERROR -> "服务异常"
                        LanServerStatus.STOPPED -> "未开启 · 电脑浏览器局域网访问"
                    },
                    showDivider = false,
                ) {
                    navController.navigate(LanAccessRoute)
                }
            }

            SectionHeader("安全与关于", "", horizontalPadding = 4.dp)
            KeyBookCard(shape = MaterialTheme.shapes.medium) {
                SettingRow(Icons.Outlined.Shield, "本地数据与安全", "应用锁由手机系统管理") {
                    navController.navigate(SecurityRoute)
                }
                SettingRow(
                    Icons.Outlined.Info,
                    "关于 / 更新",
                    BuildConfig.VERSION_NAME,
                    showDivider = false,
                ) {
                    navController.navigate(AboutRoute)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (workspaceDialog) WorkspaceManager(state, viewModel) { workspaceDialog = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SecurityScreen(navController: NavController) {
    val rootWarning = remember { RootDetector.isLikelyRooted() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = { Text("本地数据与安全", style = MaterialTheme.typography.titleLarge) },
            navigationIcon = { BackButton(navController) },
            colors = keyBookTopAppBarColors(),
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (rootWarning) {
                KeyBookCard(
                    shape = MaterialTheme.shapes.medium,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Text(
                            "设备安全提示",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "检测到常见 Root 迹象。Root、系统被攻陷、恶意输入法或进程注入可能绕过应用隔离。" +
                                "此检测仅供提示，不会请求 Root 权限，也不会阻止继续使用。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            SecurityInfoCard(
                title = "访问保护",
                body = "密钥册不设置主密码、生物识别或自动锁定。启动访问由手机系统的应用锁和设备解锁负责；" +
                    "能打开应用的人可以查看所有工作空间。",
            )

            SecurityInfoCard(
                title = "本地加密",
                body = "记录、图标、预定义项和生成器配置保存在应用私有目录，并按工作空间使用独立密钥加密。" +
                    "数据库仍会暴露记录数量、父子关系和密文长度。敏感窗口禁止截图、录屏和最近任务预览。",
            )

            SecurityInfoCard(
                title = "剪贴板",
                body = "复制的密码会标记为敏感内容。密钥册会在 60 秒后尽力清除仍由本应用写入的同一条内容；" +
                    "系统、输入法或其他应用在此之前仍可能读取剪贴板。",
            )

            SecurityInfoCard(
                title = "备份与恢复",
                body = "系统云备份和设备迁移已关闭。卸载、清除应用数据或设备密钥丢失后，" +
                    "只能通过之前主动导出的备份文件恢复。建议使用文件密码加密备份，并在设备外妥善保存。",
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SecurityInfoCard(title: String, body: String) {
    KeyBookCard(shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutScreen(
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    navController: NavController,
) {
    val context = LocalContext.current
    var updateJob by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { updateJob?.cancel() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        updateJob?.cancel()
        updateJob = null
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = { Text("关于 / 更新", style = MaterialTheme.typography.titleLarge) },
            navigationIcon = { BackButton(navController) },
            colors = keyBookTopAppBarColors(),
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            KeyBookCard(shape = MaterialTheme.shapes.large) {
                Row(
                    Modifier.fillMaxWidth().padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.Key,
                            null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text("密钥册", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                "版本 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }

            KeyBookCard(shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(
                        "项目仓库",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.GITHUB_REPOSITORY_URL)),
                            )
                        },
                    ) {
                        Text(BuildConfig.GITHUB_REPOSITORY_URL)
                    }
                }
            }

            val update = state.update
            KeyBookCard(shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(
                        when (update.phase) {
                            UpdatePhase.IDLE -> "尚未检查更新"
                            UpdatePhase.CHECKING -> "正在检查更新…"
                            UpdatePhase.UP_TO_DATE -> "已是最新版本"
                            UpdatePhase.AVAILABLE -> "发现新版本"
                            UpdatePhase.INCOMPATIBLE -> "发现新版本，但当前系统不兼容"
                            UpdatePhase.DOWNLOADING -> "正在下载并校验 APK…"
                            UpdatePhase.FAILED -> update.message ?: "更新操作失败"
                            UpdatePhase.HANDED_TO_INSTALLER -> "已交给 Android 系统安装器"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (update.phase == UpdatePhase.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    update.manifest?.let { manifest ->
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 12.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        )
                        Column(Modifier.fillMaxWidth()) {
                            Text(
                                "${manifest.versionName}（${manifest.versionCode}）",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                manifest.publishedAt,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (manifest.releaseNotes.isNotEmpty()) {
                                Text(
                                    manifest.releaseNotes,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(top = 10.dp),
                                )
                            }
                        }
                    }
                    if (update.phase == UpdatePhase.AVAILABLE ||
                        update.phase == UpdatePhase.FAILED && update.manifest != null
                    ) {
                        Button(
                            onClick = {
                                updateJob?.cancel()
                                updateJob = viewModel.downloadUpdate { intent -> context.startActivity(intent) }
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 46.dp),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text(if (update.phase == UpdatePhase.FAILED) "重新下载更新" else "下载更新")
                        }
                    }
                    Button(
                        onClick = {
                            updateJob?.cancel()
                            updateJob = viewModel.checkForUpdate()
                        },
                        enabled = update.phase != UpdatePhase.CHECKING && update.phase != UpdatePhase.DOWNLOADING,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 46.dp),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(if (update.phase == UpdatePhase.IDLE) "检查更新" else "重新检查")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
internal fun WorkspaceManager(
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    onDismiss: () -> Unit,
) {
    var editingId by remember { mutableStateOf<String?>(null) }
    var newWorkspace by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<Workspace?>(null) }
    LaunchedEffect(state.workspaces.map { it.id }) {
        viewModel.refreshWorkspaceRecordCounts()
    }
    if (!newWorkspace && editingId == null && pendingDelete == null) {
        BottomSheetFrame(
            title = "工作空间",
            onDismiss = onDismiss,
            content = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    state.workspaces.forEachIndexed { index, workspace ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    workspace.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val counts = state.workspaceRecordCounts[workspace.id]
                                Text(
                                    buildString {
                                        if (workspace.id == state.currentWorkspaceId) append("当前 · ")
                                        if (counts == null) {
                                            append("正在统计…")
                                        } else {
                                            append("${counts.companyCount} 个企业 · ${counts.accountCount} 个账号")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(
                                onClick = { editingId = workspace.id; name = workspace.name },
                                enabled = !state.transferLocked && !state.busy,
                            ) {
                                Icon(Icons.Outlined.Edit, "重命名${workspace.name}")
                            }
                            IconButton(
                                onClick = { pendingDelete = workspace },
                                enabled = state.workspaces.size > 1 && !state.transferLocked && !state.busy,
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    "删除${workspace.name}",
                                    tint = if (state.workspaces.size > 1 && !state.transferLocked && !state.busy) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                    },
                                )
                            }
                        }
                        if (index < state.workspaces.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { newWorkspace = true; name = "" },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !state.transferLocked && !state.busy,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Icon(Icons.Outlined.Add, null)
                        Spacer(Modifier.width(8.dp))
                        Text("新建工作空间")
                    }
                }
            },
            actions = {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                ) { Text("完成") }
            },
        )
    }
    if (newWorkspace || editingId != null) {
        val normalizedName = runCatching { InputValidation.normalizeName(name, 40) }.getOrNull()
        val nameError = validationError { InputValidation.normalizeName(name, 40) }
            ?: if (state.workspaces.any { workspace ->
                    workspace.id != editingId && workspace.name == normalizedName
                }
            ) "工作空间名称不能重复" else null
        BottomSheetFrame(
            title = if (newWorkspace) "新建工作空间" else "重命名工作空间",
            onDismiss = { newWorkspace = false; editingId = null },
            content = {
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text("工作空间名称") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    isError = nameError != null,
                    supportingText = nameError?.let { message -> { Text(message) } },
                )
            },
            actions = {
                OutlinedButton(
                    onClick = { newWorkspace = false; editingId = null },
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small,
                ) { Text("取消") }
                Button(
                    onClick = {
                        val done = { newWorkspace = false; editingId = null }
                        if (newWorkspace) viewModel.createWorkspace(name, done)
                        else viewModel.renameWorkspace(requireNotNull(editingId), name, done)
                    },
                    enabled = nameError == null && !state.transferLocked && !state.busy,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small,
                ) { Text("保存") }
            },
        )
    }
    pendingDelete?.let { workspace ->
        ConfirmActionSheet(
            title = "删除工作空间？",
            text = "将永久删除“${workspace.name}”及其自定义预设、内置预设修改和生成器配置。" +
                "空间内如有企业，删除会被阻止。此操作无法恢复。",
            confirmLabel = "永久删除",
            onDismiss = { pendingDelete = null },
            onConfirm = {
                viewModel.deleteWorkspace(workspace.id) { pendingDelete = null }
            },
            confirmEnabled = !state.transferLocked && !state.busy,
        )
    }
}
