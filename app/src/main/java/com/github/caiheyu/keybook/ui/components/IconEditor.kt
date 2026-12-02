package com.github.caiheyu.keybook.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.github.caiheyu.keybook.data.model.IconDraft
import com.github.caiheyu.keybook.feature.icon.WebsiteIconCandidate
import com.github.caiheyu.keybook.ui.BottomSheetFrame
import com.github.caiheyu.keybook.ui.CatalogEntryUi
import com.github.caiheyu.keybook.ui.ConfirmActionSheet
import com.github.caiheyu.keybook.ui.KeyBookViewModel
import kotlinx.coroutines.Job

@Composable
internal fun IconEditor(
    iconBytes: ByteArray?,
    viewModel: KeyBookViewModel,
    onIcon: (IconDraft) -> Unit,
    onRemove: () -> Unit,
    websiteUrl: String,
    busy: Boolean,
) {
    val context = LocalContext.current
    var httpConfirm by remember { mutableStateOf(false) }
    var candidates by remember { mutableStateOf<List<WebsiteIconCandidate>>(emptyList()) }
    var operationJob by remember { mutableStateOf<Job?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            operationJob?.cancel()
            operationJob = viewModel.normalizeIcon(context.contentResolver, it, onIcon)
        }
    }
    DisposableEffect(Unit) {
        onDispose { operationJob?.cancel() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        operationJob?.cancel()
        operationJob = null
        candidates = emptyList()
        httpConfirm = false
    }
    val fetch: (Boolean) -> Unit = { allowHttp ->
        operationJob?.cancel()
        operationJob = viewModel.fetchWebsiteIcons(websiteUrl, allowHttp) { candidates = it }
    }
    KeyBookCard(
        modifier = Modifier.padding(vertical = 12.dp),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (iconBytes != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.padding(bottom = 14.dp),
                ) {
                    Box(Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                        PngIcon(iconBytes, Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)))
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { launcher.launch(arrayOf("image/*", "application/octet-stream")) },
                    modifier = Modifier.weight(1f),
                    enabled = !busy,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (iconBytes == null) "选择图片" else "替换图片")
                }
                if (iconBytes != null) {
                    IconButton(onClick = onRemove, enabled = !busy) {
                        Icon(
                            Icons.Outlined.Delete,
                            "移除图标",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    if (websiteUrl.trim().startsWith("http://", ignoreCase = true)) httpConfirm = true
                    else fetch(false)
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy,
                shape = MaterialTheme.shapes.small,
            ) {
                Icon(Icons.Outlined.Language, null)
                Spacer(Modifier.width(8.dp))
                Text("从官网获取图标")
            }
        }
    }
    if (httpConfirm) {
        ConfirmActionSheet(
            title = "继续使用 HTTP？",
            text = "HTTP 不会加密传输，网站地址、网页和图标可能被监视或篡改。" +
                "密钥册不会发送账号、密码或备注。是否仍要继续？",
            confirmLabel = "仍要获取",
            onDismiss = { httpConfirm = false },
            onConfirm = { httpConfirm = false; fetch(true) },
        )
    }
    if (candidates.isNotEmpty()) {
        BottomSheetFrame(
            title = "选择官网图标",
            onDismiss = { candidates = emptyList() },
            content = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                    candidates.forEachIndexed { index, candidate ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable {
                                    onIcon(candidate.icon)
                                    candidates = emptyList()
                                }
                                .padding(horizontal = 4.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PngIcon(candidate.icon.pngBytes, Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                candidate.source,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                            )
                        }
                        if (index < candidates.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                        }
                    }
                }
            },
            actions = {
                OutlinedButton(
                    onClick = { candidates = emptyList() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                ) { Text("取消") }
            },
        )
    }
}

@Composable
internal fun CatalogTemplatePicker(
    entries: List<CatalogEntryUi>,
    onDismiss: () -> Unit,
    onSelect: (CatalogEntryUi) -> Unit,
) {
    BottomSheetFrame(
        title = "选择预定义项",
        onDismiss = onDismiss,
        content = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                entries.forEachIndexed { index, entry ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onSelect(entry) }
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NameAvatar(entry.name, null, entry.iconPng)
                        Spacer(Modifier.width(12.dp))
                        Text(entry.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    }
                    if (index < entries.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                    }
                }
            }
        },
        actions = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
            ) { Text("取消") }
        },
    )
}
