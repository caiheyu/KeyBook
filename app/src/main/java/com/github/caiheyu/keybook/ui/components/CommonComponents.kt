package com.github.caiheyu.keybook.ui.components

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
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
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.github.caiheyu.keybook.ui.BottomSheetFrame
import com.github.caiheyu.keybook.ui.ConfirmActionSheet
import com.github.caiheyu.keybook.ui.theme.LocalKeyBookExtraColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun keyBookTopAppBarColors(): TopAppBarColors = TopAppBarDefaults.topAppBarColors(
    containerColor = MaterialTheme.colorScheme.background,
    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    titleContentColor = MaterialTheme.colorScheme.onSurface,
    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
internal fun KeyBookCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    containerColor: Color = LocalKeyBookExtraColors.current.cardContainer,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f),
    borderWidth: Dp = 1.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
    ) {
        Column(content = content)
    }
}

@Composable
internal fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    showDivider: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (showDivider) {
        HorizontalDivider(
            modifier = Modifier.padding(start = 66.dp, end = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        )
    }
}

@Composable
internal fun HierarchyTitle(title: String, path: String) {
    Column {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (path.isNotEmpty()) {
            Text(
                path,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun SectionHeader(
    title: String,
    count: String,
    horizontalPadding: Dp = 16.dp,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .padding(top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (count.isNotEmpty()) {
            Text(
                count,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun RecordRow(
    name: String,
    subtitle: String,
    icon: ImageVector? = null,
    iconPng: ByteArray? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp),
        shape = MaterialTheme.shapes.medium,
        color = LocalKeyBookExtraColors.current.cardContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NameAvatar(name, icon, iconPng)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing == null) {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                trailing()
            }
        }
    }
}

@Composable
internal fun SortControls(
    index: Int,
    lastIndex: Int,
    onMove: (Int) -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
) {
    val dragStep = with(LocalDensity.current) { 56.dp.toPx() }
    var dragDistance by remember { mutableStateOf(0f) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
            onClick = {},
            modifier = Modifier.pointerInput(index, lastIndex) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { dragDistance = 0f },
                    onDragCancel = { dragDistance = 0f },
                    onDragEnd = {
                        val offset = (dragDistance / dragStep).roundToInt()
                            .coerceIn(-index, lastIndex - index)
                        dragDistance = 0f
                        if (offset != 0) onMove(offset)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        dragDistance += amount.y
                    },
                )
            },
        ) {
            Icon(Icons.Outlined.DragHandle, "长按并拖动排序")
        }
        IconButton(onClick = onUp, enabled = index > 0) {
            Icon(Icons.Outlined.ArrowUpward, "上移")
        }
        IconButton(onClick = onDown, enabled = index < lastIndex) {
            Icon(Icons.Outlined.ArrowDownward, "下移")
        }
    }
}

@Composable
internal fun TargetPickerDialog(
    title: String,
    targets: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onSelected: (String) -> Unit,
) {
    BottomSheetFrame(
        title = title,
        onDismiss = onDismiss,
        content = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (targets.isEmpty()) {
                    Text(
                        "暂无其他可用目标",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    targets.forEachIndexed { index, (id, label) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onSelected(id) }
                                .padding(horizontal = 8.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Icon(
                                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (index < targets.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                        }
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

@Composable
internal fun ConfirmMove(
    source: String,
    item: String,
    target: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    ConfirmActionSheet(
        title = "确认移动？",
        text = "$source / $item\n→ $target",
        confirmLabel = "移动",
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

@Composable
internal fun NameAvatar(name: String, icon: ImageVector?, iconPng: ByteArray?) {
    val colorScheme = MaterialTheme.colorScheme
    val extraColors = LocalKeyBookExtraColors.current
    val backgrounds = listOf(
        colorScheme.primaryContainer,
        colorScheme.secondaryContainer,
        colorScheme.tertiaryContainer,
        extraColors.quaternaryContainer,
    )
    val foregrounds = listOf(
        colorScheme.onPrimaryContainer,
        colorScheme.onSecondaryContainer,
        colorScheme.onTertiaryContainer,
        extraColors.onQuaternaryContainer,
    )
    val index = placeholderColorIndex(name)
    val bitmap = remember(iconPng) {
        iconPng?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
    }
    val avatarShape = RoundedCornerShape(12.dp)
    val decoration = if (bitmap == null) {
        Modifier.clip(avatarShape).background(backgrounds[index])
    } else {
        Modifier.clip(avatarShape)
    }
    Box(
        Modifier.size(44.dp).then(decoration),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
        } else if (icon != null) {
            Icon(icon, null, tint = foregrounds[index], modifier = Modifier.size(22.dp))
        } else {
            Text(
                name.firstCodePoint(),
                style = MaterialTheme.typography.titleMedium,
                color = foregrounds[index],
            )
        }
    }
}

@Composable
internal fun PngIcon(bytes: ByteArray, modifier: Modifier = Modifier) {
    val bitmap = remember(bytes) {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }
    if (bitmap != null) {
        Image(bitmap, null, modifier = modifier, contentScale = ContentScale.Fit)
    }
}

private fun placeholderColorIndex(name: String): Int {
    var hash = 0u
    var offset = 0
    while (offset < name.length) {
        val codePoint = name.codePointAt(offset)
        hash = hash * 31u + codePoint.toUInt()
        offset += Character.charCount(codePoint)
    }
    return (hash % 4u).toInt()
}

private fun String.firstCodePoint(): String = if (isEmpty()) "?" else {
    val end = Character.charCount(codePointAt(0))
    substring(0, end)
}

@Composable
internal fun SecretValueRow(
    value: String,
    visible: Boolean,
    onToggle: (() -> Unit)?,
    onCopy: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (visible) value else "•".repeat(value.codePointCount(0, value.length).coerceAtMost(16)),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
        )
        if (onToggle != null) {
            IconButton(onClick = onToggle) {
                Icon(
                    if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    if (visible) "隐藏" else "显示",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onCopy) {
            Icon(
                Icons.Outlined.ContentCopy,
                "复制",
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
internal fun BackButton(navController: NavController) {
    IconButton(onClick = { navController.popBackStack() }) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回")
    }
}

@Composable
internal fun ConfirmDelete(
    title: String,
    text: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    ConfirmActionSheet(
        title = title,
        text = text,
        confirmLabel = "永久删除",
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecordFormScaffold(
    title: String,
    navController: NavController,
    isDirty: () -> Boolean,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    content: @Composable () -> Unit,
) {
    var discardConfirm by remember { mutableStateOf(false) }
    val requestBack = {
        if (isDirty()) discardConfirm = true else navController.popBackStack()
        Unit
    }
    BackHandler(onBack = requestBack)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = { Text(title, style = MaterialTheme.typography.titleLarge) },
            colors = keyBookTopAppBarColors(),
            navigationIcon = {
                IconButton(onClick = requestBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "返回")
                }
            },
            actions = { TextButton(onClick = onSave, enabled = saveEnabled) { Text("保存") } },
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            content()
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = requestBack,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text("取消")
                }
                Button(
                    onClick = onSave,
                    enabled = saveEnabled,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Icon(Icons.Outlined.Check, null)
                    Spacer(Modifier.width(8.dp))
                    Text("保存")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    if (discardConfirm) {
        ConfirmActionSheet(
            title = "放弃修改？",
            text = "未保存的内容将丢失。",
            confirmLabel = "放弃修改",
            dismissLabel = "继续编辑",
            onDismiss = { discardConfirm = false },
            onConfirm = { discardConfirm = false; navController.popBackStack() },
        )
    }
}

@Composable
internal fun CommonRecordFields(
    name: String,
    onName: (String) -> Unit,
    website: String,
    onWebsite: (String) -> Unit,
    note: String,
    onNote: (String) -> Unit,
    nameError: String? = null,
    websiteError: String? = null,
    noteError: String? = null,
) {
    OutlinedTextField(
        name,
        onName,
        label = { Text("名称") },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        isError = nameError != null,
        supportingText = nameError?.let { message -> { Text(message) } },
    )
    Spacer(Modifier.height(14.dp))
    OutlinedTextField(
        website,
        onWebsite,
        label = { Text("官网地址（可选）") },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        isError = websiteError != null,
        supportingText = websiteError?.let { message -> { Text(message) } },
    )
    Spacer(Modifier.height(14.dp))
    OutlinedTextField(
        note,
        onNote,
        label = { Text("备注（可选）") },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        minLines = 3,
        isError = noteError != null,
        supportingText = noteError?.let { message -> { Text(message) } },
    )
}

internal inline fun validationError(block: () -> Unit): String? = try {
    block()
    null
} catch (error: IllegalArgumentException) {
    error.message ?: "输入无效"
}
