package com.github.caiheyu.keybook.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.github.caiheyu.keybook.feature.lan.LanServerStatus
import com.github.caiheyu.keybook.ui.ConfirmActionSheet
import com.github.caiheyu.keybook.ui.LanAccessViewModel
import com.github.caiheyu.keybook.ui.components.BackButton
import com.github.caiheyu.keybook.ui.components.KeyBookCard
import com.github.caiheyu.keybook.ui.components.keyBookTopAppBarColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LanAccessScreen(
    navController: NavController,
    lanViewModel: LanAccessViewModel = hiltViewModel(),
) {
    val state by lanViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var portText by remember(state.preferredPort) { mutableStateOf(state.preferredPort.toString()) }
    var confirmResetCert by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        // Service starts regardless of notification permission so LAN access still works.
        lanViewModel.start()
    }

    fun requestStartWithPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            lanViewModel.start()
        }
    }

    LaunchedEffect(state.preferredPort) {
        portText = state.preferredPort.toString()
    }

    val parsedPort = portText.toIntOrNull()
    val portError = if (parsedPort == null || parsedPort !in 1024..65535) {
        "端口须为 1024–65535"
    } else null

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = { Text("局域网访问", style = MaterialTheme.typography.titleLarge) },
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
            // Master toggle card
            KeyBookCard(shape = MaterialTheme.shapes.large) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (state.status == LanServerStatus.RUNNING) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.Wifi,
                            contentDescription = null,
                            tint = if (state.status == LanServerStatus.RUNNING) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("开启局域网桌面访问", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            when (state.status) {
                                LanServerStatus.RUNNING -> "运行中 · 仅监听当前 Wi-Fi 网络"
                                LanServerStatus.WAITING_WIFI -> "等待连接 Wi-Fi 后自动监听"
                                LanServerStatus.ERROR -> state.errorMessage ?: "服务启动失败"
                                LanServerStatus.STOPPED -> "未开启 · 不监听任何网络端口"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.status == LanServerStatus.ERROR) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Switch(
                        checked = state.enabled,
                        onCheckedChange = { enabled ->
                            if (enabled) requestStartWithPermission() else lanViewModel.stop()
                        },
                    )
                }
            }

            state.securityNotice?.let { notice ->
                KeyBookCard(
                    shape = MaterialTheme.shapes.medium,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.6f),
                ) {
                    Text(
                        notice,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            // Access URL & One-time passcode card (visible when enabled)
            if (state.enabled) {
                KeyBookCard(shape = MaterialTheme.shapes.large) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            "电脑浏览器访问地址",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                state.accessUrl ?: "请先连接与电脑相同的 Wi-Fi…",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                                color = if (state.accessUrl != null) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            state.accessUrl?.let { url ->
                                IconButton(onClick = { lanViewModel.clipboard.copy("局域网访问地址", url, false) }) {
                                    Icon(Icons.Outlined.ContentCopy, "复制地址", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "一次性访问密码",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "输错 5 次自动刷新",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                state.passcode ?: "----",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 2.sp,
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            state.passcode?.let { code ->
                                IconButton(onClick = { lanViewModel.clipboard.copy("一次性访问密码", code, true) }) {
                                    Icon(
                                        Icons.Outlined.ContentCopy,
                                        "复制访问密码",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                            IconButton(onClick = lanViewModel::refreshPasscode) {
                                Icon(
                                    Icons.Outlined.Refresh,
                                    "刷新访问密码",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "首次打开浏览器若提示“连接不是私密连接”，因使用本机自签名 HTTPS 证书属正常现象，点「高级 → 继续前往」即可。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Connected client card
                KeyBookCard(shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.Computer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("当前连接设备", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = if (state.connectedClient != null) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                            ) {
                                Text(
                                    if (state.connectedClient != null) "已连接 1 台" else "暂无连接",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (state.connectedClient != null) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                        val client = state.connectedClient
                        if (client != null) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "${client.remoteIp} · ${client.userAgent}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "最近活动：${formatTime(client.lastActiveAtMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = lanViewModel::kickActiveClient,
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Icon(Icons.Outlined.LinkOff, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("断开当前电脑连接")
                            }
                        } else {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "同时仅允许 1 台电脑在线，新设备登录时会自动顶掉旧会话。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Port setting card
            KeyBookCard(shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("监听端口", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (state.enabled) "请先关闭局域网访问后再修改默认端口。如端口被占用会自动顺延。" else "默认 8443，固定端口方便在电脑浏览器收藏书签。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                            label = { Text("端口号") },
                            enabled = !state.enabled,
                            isError = portError != null,
                            supportingText = portError?.let { msg -> { Text(msg) } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { parsedPort?.let(lanViewModel::setPreferredPort) },
                            enabled = !state.enabled && portError == null && parsedPort != state.preferredPort,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("应用")
                        }
                    }
                }
            }

            // TLS certificate card
            KeyBookCard(shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Outlined.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("本机 TLS 证书", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (state.certShortFingerprint != null) {
                            "指纹：${state.certShortFingerprint}"
                        } else {
                            "首次开启局域网访问时自动生成 ECDSA P-256 自签名证书（约 1–2 KB，仅保留单份并复用最近 5 个常用内网 IP）。"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = if (state.certShortFingerprint != null) FontFamily.Monospace else FontFamily.Default,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.certSanIps.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "已覆盖内网 IP（${state.certSanIps.size}/5）：${state.certSanIps.joinToString("、")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { confirmResetCert = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text("重置证书")
                    }
                }
            }

            Text(
                "提示：开启后将在通知栏常驻运行，可随时通过通知栏「停止」按钮关闭。如手机长时间锁屏导致断连，可在系统设置中将密钥册加入电池优化白名单。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(12.dp))
        }
    }

    if (confirmResetCert) {
        ConfirmActionSheet(
            title = "重置本机 TLS 证书？",
            text = "将销毁现有私钥并覆盖生成全新自签名证书。下次电脑浏览器访问时需重新确认证书。",
            confirmLabel = "确认重置",
            onDismiss = { confirmResetCert = false },
            onConfirm = {
                confirmResetCert = false
                lanViewModel.resetCertificate()
            },
        )
    }
}

private fun formatTime(epochMillis: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(epochMillis))
