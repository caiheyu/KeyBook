package com.github.caiheyu.keybook.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.github.caiheyu.keybook.core.clipboard.SensitiveClipboard
import com.github.caiheyu.keybook.core.validation.InputValidation
import com.github.caiheyu.keybook.data.model.GeneratorPresetDraft
import com.github.caiheyu.keybook.data.model.GeneratorSelection
import com.github.caiheyu.keybook.data.model.GeneratorSelectionKind
import com.github.caiheyu.keybook.feature.generator.BuiltinGeneratorPresets
import com.github.caiheyu.keybook.feature.generator.PasswordGenerator
import com.github.caiheyu.keybook.feature.generator.PasswordRules
import com.github.caiheyu.keybook.ui.BottomSheetFrame
import com.github.caiheyu.keybook.ui.ClipboardViewModel
import com.github.caiheyu.keybook.ui.ConfirmActionSheet
import com.github.caiheyu.keybook.ui.KeyBookUiState
import com.github.caiheyu.keybook.ui.KeyBookViewModel
import com.github.caiheyu.keybook.ui.components.ConfirmDelete
import com.github.caiheyu.keybook.ui.components.KeyBookCard
import com.github.caiheyu.keybook.ui.components.keyBookTopAppBarColors
import com.github.caiheyu.keybook.ui.components.validationError
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PasswordEditor(
    label: String,
    value: String,
    onValue: (String) -> Unit,
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    error: String? = null,
) {
    var visible by remember { mutableStateOf(false) }
    var replaceConfirm by remember { mutableStateOf(false) }
    var generated by remember { mutableStateOf("") }
    var generatorSheet by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        visible = false
        generatorSheet = false
        replaceConfirm = false
        generated = ""
    }
    val acceptGenerated: (String) -> Unit = { candidate ->
        generated = candidate
        if (value.isEmpty()) {
            onValue(candidate)
            generated = ""
        } else {
            replaceConfirm = true
        }
    }
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
        isError = error != null,
        supportingText = error?.let { message -> { Text(message) } },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            autoCorrectEnabled = false,
        ),
        trailingIcon = {
            Row {
                IconButton(onClick = { visible = !visible }) {
                    Icon(
                        if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        if (visible) "隐藏密码" else "显示密码",
                    )
                }
                IconButton(onClick = { generatorSheet = true }) {
                    Icon(
                        Icons.Outlined.AutoAwesome,
                        "生成密码",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
    )
    if (replaceConfirm) {
        ConfirmActionSheet(
            title = "替换当前密码？",
            text = "当前字段已有内容，确认后才会替换草稿。",
            confirmLabel = "替换",
            onDismiss = { replaceConfirm = false; generated = "" },
            onConfirm = { onValue(generated); generated = ""; replaceConfirm = false },
        )
    }
    if (generatorSheet) {
        QuickGeneratorSheet(
            state = state,
            viewModel = viewModel,
            onDismiss = { generatorSheet = false },
            onGenerated = {
                generatorSheet = false
                acceptGenerated(it)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickGeneratorSheet(
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    onDismiss: () -> Unit,
    onGenerated: (String) -> Unit,
) {
    val generator = remember { PasswordGenerator() }
    val defaultRules = remember(state.defaultGenerator, state.generatorPresets) {
        when (state.defaultGenerator?.kind) {
            GeneratorSelectionKind.CUSTOM -> state.generatorPresets
                .firstOrNull { it.id == state.defaultGenerator.id }?.rules
            GeneratorSelectionKind.BUILTIN -> BuiltinGeneratorPresets.all
                .firstOrNull { it.id == state.defaultGenerator.id }?.rules
            null -> null
        } ?: BuiltinGeneratorPresets.standard.rules
    }
    var rules by remember(defaultRules) { mutableStateOf(defaultRules) }
    var lengthText by remember(defaultRules) { mutableStateOf(defaultRules.length.toString()) }
    var preview by remember { mutableStateOf(runCatching { generator.generate(defaultRules) }.getOrDefault("")) }
    var error by remember { mutableStateOf<String?>(null) }
    var saveName by remember { mutableStateOf<String?>(null) }
    var manager by remember { mutableStateOf(false) }
    var editor by remember { mutableStateOf<GeneratorEditorState?>(null) }
    var deleteId by remember { mutableStateOf<String?>(null) }
    val lengthError = if (lengthText.toIntOrNull() in 4..128) {
        null
    } else {
        "密码长度须为 4–128"
    }
    val rulesError = lengthError ?: validationError { generator.validate(rules) }
    val options = remember(state.generatorPresets, state.defaultGenerator) {
        buildList {
            BuiltinGeneratorPresets.all.forEach { preset ->
                add(
                    GeneratorOption(
                        GeneratorSelection(GeneratorSelectionKind.BUILTIN, preset.id),
                        preset.name,
                        preset.rules,
                        true,
                    ),
                )
            }
            state.generatorPresets.forEach { preset ->
                add(
                    GeneratorOption(
                        GeneratorSelection(GeneratorSelectionKind.CUSTOM, preset.id),
                        preset.name,
                        preset.rules,
                        false,
                    ),
                )
            }
        }.sortedWith(
            compareByDescending<GeneratorOption> { it.selection == state.defaultGenerator }
                .thenByDescending { it.builtin },
        )
    }
    fun regenerate() {
        runCatching { generator.generate(rules) }
            .onSuccess { preview = it; error = null }
            .onFailure { error = it.message }
    }
    val scrollState = rememberScrollState()
    val upwardFlingBoundary = remember {
        object : NestedScrollConnection {
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                // The scrollable form has reached its end. Do not let its remaining upward
                // velocity settle the sheet again; downward velocity may still dismiss it.
                return if (available.y < 0f) Velocity(0f, available.y) else Velocity.Zero
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("quickGeneratorSheet"),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .nestedScroll(upwardFlingBoundary)
                .verticalScroll(scrollState, overscrollEffect = null)
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            Text("生成密码", style = MaterialTheme.typography.titleLarge)
            Text(
                "选择预设",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
            )
            KeyBookCard(shape = MaterialTheme.shapes.medium) {
                options.forEachIndexed { index, option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                runCatching { generator.generate(option.rules) }
                                    .onSuccess(onGenerated)
                                    .onFailure { error = it.message }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(option.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (option.selection == state.defaultGenerator) {
                            Icon(
                                Icons.Outlined.Star,
                                "默认预设",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            "${option.rules.length} 位",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (index < options.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        )
                    }
                }
            }
            Text(
                "本次自定义",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("密码长度", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                OutlinedTextField(
                    lengthText,
                    {
                        lengthText = it
                        it.toIntOrNull()?.takeIf { value -> value in 4..128 }?.let { value ->
                            rules = rules.copy(length = value)
                        }
                    },
                    modifier = Modifier.width(88.dp),
                    shape = MaterialTheme.shapes.small,
                    isError = lengthError != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
            }
            Slider(
                value = rules.length.toFloat(),
                onValueChange = {
                    val length = it.toInt()
                    rules = rules.copy(length = length)
                    lengthText = length.toString()
                },
                valueRange = 4f..128f,
                steps = 123,
            )
            RuleSwitch("小写字母 a–z", rules.lower) { rules = rules.copy(lower = it) }
            RuleSwitch("大写字母 A–Z", rules.upper) { rules = rules.copy(upper = it) }
            RuleSwitch("数字 0–9", rules.digits) { rules = rules.copy(digits = it) }
            RuleSwitch("符号", rules.symbols) { rules = rules.copy(symbols = it) }
            if (rules.symbols) {
                OutlinedTextField(
                    rules.symbolChars,
                    { rules = rules.copy(symbolChars = it) },
                    label = { Text("符号集") },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    shape = MaterialTheme.shapes.small,
                )
            }
            RuleSwitch("排除易混字符", rules.excludeAmbiguous) { rules = rules.copy(excludeAmbiguous = it) }
            RuleSwitch("保证每类至少一个", rules.guaranteeEachCategory, showDivider = false) {
                rules = rules.copy(guaranteeEachCategory = it)
            }
            if (preview.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                ) {
                    Text(
                        "•".repeat(preview.length.coerceAtMost(24)),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                    )
                }
            }
            (rulesError ?: error)?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = ::regenerate,
                    enabled = rulesError == null,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small,
                ) { Text("重新生成") }
                Button(
                    onClick = {
                        runCatching { generator.generate(rules) }
                            .onSuccess {
                                preview = it
                                error = null
                                onGenerated(it)
                            }
                            .onFailure { error = it.message }
                    },
                    enabled = rulesError == null,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small,
                ) { Text("应用") }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { saveName = "" },
                    enabled = rulesError == null,
                    modifier = Modifier.weight(1f),
                ) { Text("另存为预设") }
                TextButton(onClick = { manager = true }, modifier = Modifier.weight(1f)) {
                    Text("管理预设")
                }
            }
        }
    }
    saveName?.let { current ->
        val normalizedName = runCatching { InputValidation.normalizeName(current, 40) }.getOrNull()
        val nameError = validationError { InputValidation.normalizeName(current, 40) }
            ?: if (state.generatorPresets.any {
                    it.name.lowercase(Locale.ROOT) == normalizedName?.lowercase(Locale.ROOT)
                } || BuiltinGeneratorPresets.all.any {
                    it.name.lowercase(Locale.ROOT) == normalizedName?.lowercase(Locale.ROOT)
                }
            ) {
                "预设名称不能重复"
            } else if (state.generatorPresets.size >= 100) {
                "最多保存 100 个自定义预设"
            } else null
        val saveRulesError = validationError { generator.validate(rules) }
        BottomSheetFrame(
            title = "另存为预设",
            onDismiss = { saveName = null },
            content = {
                OutlinedTextField(
                    current,
                    { saveName = it },
                    label = { Text("预设名称") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    isError = nameError != null,
                    supportingText = nameError?.let { message -> { Text(message) } },
                )
                saveRulesError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            },
            actions = {
                OutlinedButton(
                    onClick = { saveName = null },
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text("取消")
                }
                Button(
                    onClick = {
                        viewModel.saveGeneratorPreset(null, GeneratorPresetDraft(current, rules)) {
                            saveName = null
                        }
                    },
                    enabled = nameError == null && saveRulesError == null && !state.busy,
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small,
                ) { Text("保存") }
            },
        )
    }
    if (manager) {
        GeneratorPresetManagerSheet(
            options = options,
            defaultGenerator = state.defaultGenerator,
            onDismiss = { manager = false },
            onSetDefault = viewModel::setDefaultGenerator,
            onCopyFromBuiltin = { option ->
                manager = false
                editor = GeneratorEditorState(null, "", option.rules)
            },
            onEditCustom = { option ->
                manager = false
                editor = GeneratorEditorState(option.selection.id, option.name, option.rules)
            },
            onDeleteCustom = { option ->
                manager = false
                deleteId = option.selection.id
            },
        )
    }
    editor?.let { editing ->
        GeneratorPresetEditorDialog(
            initial = editing,
            existingPresets = state.generatorPresets.map { it.id to it.name },
            customPresetCount = state.generatorPresets.size,
            busy = state.busy,
            onDismiss = { editor = null },
            onSave = { id, name, presetRules ->
                viewModel.saveGeneratorPreset(id, GeneratorPresetDraft(name, presetRules)) {
                    editor = null
                }
            },
        )
    }
    deleteId?.let { id ->
        val name = state.generatorPresets.firstOrNull { it.id == id }?.name.orEmpty()
        ConfirmDelete(
            "删除生成器预设？",
            "将删除“$name”，已生成或已保存的密码不会改变。",
            onDismiss = { deleteId = null },
            onConfirm = {
                deleteId = null
                viewModel.deleteGeneratorPreset(id)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GeneratorScreen(
    openPresetManager: Boolean,
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    clipboard: SensitiveClipboard = hiltViewModel<ClipboardViewModel>().clipboard,
) {
    val generator = remember { PasswordGenerator() }
    var rules by remember { mutableStateOf(BuiltinGeneratorPresets.standard.rules) }
    var lengthText by remember { mutableStateOf(BuiltinGeneratorPresets.standard.rules.length.toString()) }
    var result by remember { mutableStateOf(generator.generate(rules)) }
    var visible by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var rulesExpanded by remember { mutableStateOf(false) }
    var manager by remember(openPresetManager) { mutableStateOf(openPresetManager) }
    var editor by remember { mutableStateOf<GeneratorEditorState?>(null) }
    var deleteId by remember { mutableStateOf<String?>(null) }
    var appliedWorkspace by remember { mutableStateOf<String?>(null) }
    val options = remember(state.generatorPresets, state.defaultGenerator) {
        buildList {
            BuiltinGeneratorPresets.all.forEach { preset ->
                add(
                    GeneratorOption(
                        GeneratorSelection(GeneratorSelectionKind.BUILTIN, preset.id),
                        preset.name,
                        preset.rules,
                        true,
                    ),
                )
            }
            state.generatorPresets.forEach { preset ->
                add(
                    GeneratorOption(
                        GeneratorSelection(GeneratorSelectionKind.CUSTOM, preset.id),
                        preset.name,
                        preset.rules,
                        false,
                    ),
                )
            }
        }.sortedWith(
            compareByDescending<GeneratorOption> { it.selection == state.defaultGenerator }
                .thenByDescending { it.builtin },
        )
    }
    var selected by remember {
        mutableStateOf<GeneratorSelection?>(
            state.defaultGenerator ?: GeneratorSelection(
                GeneratorSelectionKind.BUILTIN,
                BuiltinGeneratorPresets.standard.id,
            ),
        )
    }
    val lengthError = if (lengthText.toIntOrNull() in 4..128) {
        null
    } else {
        "密码长度须为 4–128"
    }
    val rulesError = lengthError ?: validationError { generator.validate(rules) }
    fun regenerate(targetRules: PasswordRules = rules) {
        runCatching { generator.generate(targetRules) }
            .onSuccess { result = it; error = null }
            .onFailure { error = it.message }
    }
    fun updateCustomRules(next: PasswordRules, syncLengthText: Boolean = false) {
        rules = next
        if (syncLengthText) lengthText = next.length.toString()
        selected = null
        if (next.length in 4..128) {
            regenerate(next)
        }
    }
    LaunchedEffect(state.currentWorkspaceId, state.defaultGenerator, options) {
        if (appliedWorkspace != state.currentWorkspaceId && state.defaultGenerator != null) {
            appliedWorkspace = state.currentWorkspaceId
            selected = state.defaultGenerator
            options.firstOrNull { it.selection == selected }?.let {
                rules = it.rules
                lengthText = it.rules.length.toString()
                result = generator.generate(it.rules)
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        visible = false
        result = ""
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (result.isEmpty()) regenerate()
    }
    val activePresetName = options.firstOrNull { it.selection == selected }?.name ?: "本次自定义"
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = { Text("密码生成器", style = MaterialTheme.typography.titleLarge) },
            colors = keyBookTopAppBarColors(),
            actions = {
                TextButton(onClick = { manager = true }) {
                    Text("管理预设")
                }
            },
        )
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Password result card
            KeyBookCard(shape = MaterialTheme.shapes.large) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            activePresetName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                "${rules.length} 位",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (visible) result else "•".repeat(result.length.coerceAtMost(24)),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                        )
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                if (visible) "隐藏生成结果" else "显示生成结果",
                                tint = if (visible) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { regenerate() },
                            enabled = rulesError == null,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("重新生成")
                        }
                        Button(
                            onClick = { clipboard.copy("生成的密码", result, true) },
                            enabled = result.isNotEmpty() && rulesError == null,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("复制密码")
                        }
                    }
                    (rulesError ?: error)?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }

            // Quick preset bar
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "快速预设",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    val selectedOption = options.firstOrNull { it.selection == selected }
                    when {
                        selected == null && rulesError == null -> TextButton(
                            onClick = { editor = GeneratorEditorState(null, "", rules) },
                        ) {
                            Text("另存为预设")
                        }
                        selectedOption != null && !selectedOption.builtin -> TextButton(
                            onClick = {
                                editor = GeneratorEditorState(
                                    selectedOption.selection.id,
                                    selectedOption.name,
                                    selectedOption.rules,
                                )
                            },
                        ) {
                            Text("编辑预设")
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    options.forEach { option ->
                        val isSelected = option.selection == selected
                        val isDefault = option.selection == state.defaultGenerator
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selected = option.selection
                                rules = option.rules
                                lengthText = option.rules.length.toString()
                                regenerate(option.rules)
                            },
                            label = {
                                Text(
                                    option.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = if (isDefault) {
                                {
                                    Icon(
                                        Icons.Outlined.Star,
                                        "默认预设",
                                        tint = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.tertiary
                                        },
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else null,
                            shape = MaterialTheme.shapes.small,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            }

            // Collapsible custom rules card (collapsed by default with concise summary)
            KeyBookCard(shape = MaterialTheme.shapes.medium) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { rulesExpanded = !rulesExpanded }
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
                            Icons.Outlined.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("自定义规则", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            rules.summaryText(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        if (rulesExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                        contentDescription = if (rulesExpanded) "收起自定义规则" else "展开自定义规则",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                AnimatedVisibility(
                    visible = rulesExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                        HorizontalDivider(
                            modifier = Modifier.padding(bottom = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("密码长度", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            OutlinedTextField(
                                value = lengthText,
                                onValueChange = { value ->
                                    lengthText = value
                                    value.toIntOrNull()?.takeIf { it in 4..128 }?.let { validLength ->
                                        updateCustomRules(rules.copy(length = validLength))
                                    }
                                },
                                modifier = Modifier.width(88.dp),
                                shape = MaterialTheme.shapes.small,
                                isError = lengthError != null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                            )
                        }
                        Slider(
                            value = rules.length.toFloat(),
                            onValueChange = {
                                updateCustomRules(rules.copy(length = it.toInt()), syncLengthText = true)
                            },
                            valueRange = 4f..128f,
                            steps = 123,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "包含字符",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CharCategoryChip(
                                label = "小写 a–z",
                                selected = rules.lower,
                                modifier = Modifier.weight(1f),
                            ) { updateCustomRules(rules.copy(lower = !rules.lower)) }
                            CharCategoryChip(
                                label = "大写 A–Z",
                                selected = rules.upper,
                                modifier = Modifier.weight(1f),
                            ) { updateCustomRules(rules.copy(upper = !rules.upper)) }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CharCategoryChip(
                                label = "数字 0–9",
                                selected = rules.digits,
                                modifier = Modifier.weight(1f),
                            ) { updateCustomRules(rules.copy(digits = !rules.digits)) }
                            CharCategoryChip(
                                label = "符号 !@#",
                                selected = rules.symbols,
                                modifier = Modifier.weight(1f),
                            ) { updateCustomRules(rules.copy(symbols = !rules.symbols)) }
                        }
                        if (rules.symbols) {
                            OutlinedTextField(
                                rules.symbolChars,
                                { updateCustomRules(rules.copy(symbolChars = it)) },
                                label = { Text("符号集") },
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
                                shape = MaterialTheme.shapes.small,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                        RuleSwitch("排除易混字符", rules.excludeAmbiguous) {
                            updateCustomRules(rules.copy(excludeAmbiguous = it))
                        }
                        RuleSwitch("保证每类至少一个", rules.guaranteeEachCategory, showDivider = false) {
                            updateCustomRules(rules.copy(guaranteeEachCategory = it))
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { editor = GeneratorEditorState(null, "", rules) },
                            enabled = rulesError == null,
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text("另存为预设")
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    if (manager) {
        GeneratorPresetManagerSheet(
            options = options,
            defaultGenerator = state.defaultGenerator,
            onDismiss = { manager = false },
            onSetDefault = viewModel::setDefaultGenerator,
            onCopyFromBuiltin = { option ->
                manager = false
                editor = GeneratorEditorState(null, "", option.rules)
            },
            onEditCustom = { option ->
                manager = false
                editor = GeneratorEditorState(option.selection.id, option.name, option.rules)
            },
            onDeleteCustom = { option ->
                manager = false
                deleteId = option.selection.id
            },
        )
    }
    editor?.let { editing ->
        GeneratorPresetEditorDialog(
            initial = editing,
            existingPresets = state.generatorPresets.map { it.id to it.name },
            customPresetCount = state.generatorPresets.size,
            busy = state.busy,
            onDismiss = { editor = null },
            onSave = { id, name, presetRules ->
                viewModel.saveGeneratorPreset(id, GeneratorPresetDraft(name, presetRules)) {
                    editor = null
                    // If the saved preset is the one currently in use, switch to its saved
                    // rules immediately so the result never lags behind the preset.
                    if (id != null && selected?.id == id) {
                        rules = presetRules
                        lengthText = presetRules.length.toString()
                        regenerate(presetRules)
                    }
                }
            },
        )
    }
    deleteId?.let { id ->
        val name = state.generatorPresets.firstOrNull { it.id == id }?.name.orEmpty()
        ConfirmDelete(
            "删除生成器预设？",
            "将删除“$name”，已生成或已保存的密码不会改变。",
            onDismiss = { deleteId = null },
            onConfirm = {
                deleteId = null
                viewModel.deleteGeneratorPreset(id)
            },
        )
    }
}

@Composable
private fun GeneratorPresetManagerSheet(
    options: List<GeneratorOption>,
    defaultGenerator: GeneratorSelection?,
    onDismiss: () -> Unit,
    onSetDefault: (GeneratorSelection) -> Unit,
    onCopyFromBuiltin: (GeneratorOption) -> Unit,
    onEditCustom: (GeneratorOption) -> Unit,
    onDeleteCustom: (GeneratorOption) -> Unit,
) {
    BottomSheetFrame(
        title = "管理生成器预设",
        onDismiss = onDismiss,
        content = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                options.forEachIndexed { index, option ->
                    val isDefault = option.selection == defaultGenerator
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(option.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (option.builtin) "内置 · ${option.rules.length} 位" else "自定义 · ${option.rules.length} 位",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { onSetDefault(option.selection) },
                            enabled = !isDefault,
                        ) {
                            Icon(
                                if (isDefault) Icons.Outlined.Star else Icons.Outlined.StarOutline,
                                if (isDefault) "当前默认预设" else "设为默认预设",
                                tint = if (isDefault) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (option.builtin) {
                            IconButton(onClick = { onCopyFromBuiltin(option) }) {
                                Icon(Icons.Outlined.Add, "基于此新建")
                            }
                        } else {
                            IconButton(onClick = { onEditCustom(option) }) {
                                Icon(Icons.Outlined.Edit, "编辑${option.name}")
                            }
                            IconButton(onClick = { onDeleteCustom(option) }) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    "删除${option.name}",
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                    if (index < options.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                    }
                }
            }
        },
        actions = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
            ) {
                Text("完成")
            }
        },
    )
}

private data class GeneratorOption(
    val selection: GeneratorSelection,
    val name: String,
    val rules: PasswordRules,
    val builtin: Boolean,
)

private data class GeneratorEditorState(
    val id: String?,
    val name: String,
    val rules: PasswordRules,
)

@Composable
private fun GeneratorPresetEditorDialog(
    initial: GeneratorEditorState,
    existingPresets: List<Pair<String, String>>,
    customPresetCount: Int,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String?, String, PasswordRules) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial.name) }
    var rules by remember(initial) { mutableStateOf(initial.rules) }
    var lengthText by remember(initial) { mutableStateOf(initial.rules.length.toString()) }
    val generator = remember { PasswordGenerator() }
    val normalizedName = runCatching { InputValidation.normalizeName(name, 40) }.getOrNull()
    val nameError = validationError { InputValidation.normalizeName(name, 40) }
        ?: if (existingPresets.any { (id, existingName) ->
                id != initial.id && existingName.lowercase(Locale.ROOT) ==
                    normalizedName?.lowercase(Locale.ROOT)
            } || BuiltinGeneratorPresets.all.any {
                it.name.lowercase(Locale.ROOT) == normalizedName?.lowercase(Locale.ROOT)
            }
        ) {
            "预设名称不能重复"
        } else if (initial.id == null && customPresetCount >= 100) {
            "最多保存 100 个自定义预设"
        } else null
    val lengthError = if (lengthText.toIntOrNull() in 4..128) {
        null
    } else {
        "密码长度须为 4–128"
    }
    val rulesError = lengthError ?: validationError { generator.validate(rules) }
    BottomSheetFrame(
        title = if (initial.id == null) "新建生成器预设" else "编辑生成器预设",
        onDismiss = onDismiss,
        content = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text("预设名称") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    singleLine = true,
                    isError = nameError != null,
                    supportingText = nameError?.let { message -> { Text(message) } },
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("密码长度", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        lengthText,
                        {
                            lengthText = it
                            it.toIntOrNull()?.takeIf { value -> value in 4..128 }?.let { value ->
                                rules = rules.copy(length = value)
                            }
                        },
                        modifier = Modifier.width(88.dp),
                        shape = MaterialTheme.shapes.small,
                        isError = lengthError != null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                }
                Slider(
                    value = rules.length.toFloat(),
                    onValueChange = {
                        val length = it.toInt()
                        rules = rules.copy(length = length)
                        lengthText = length.toString()
                    },
                    valueRange = 4f..128f,
                    steps = 123,
                )
                RuleSwitch("小写字母 a–z", rules.lower) { rules = rules.copy(lower = it) }
                RuleSwitch("大写字母 A–Z", rules.upper) { rules = rules.copy(upper = it) }
                RuleSwitch("数字 0–9", rules.digits) { rules = rules.copy(digits = it) }
                RuleSwitch("符号", rules.symbols) { rules = rules.copy(symbols = it) }
                if (rules.symbols) {
                    OutlinedTextField(
                        rules.symbolChars,
                        { rules = rules.copy(symbolChars = it) },
                        label = { Text("符号集") },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        shape = MaterialTheme.shapes.small,
                    )
                }
                RuleSwitch("排除易混字符", rules.excludeAmbiguous) { rules = rules.copy(excludeAmbiguous = it) }
                RuleSwitch("保证每类至少一个", rules.guaranteeEachCategory, showDivider = false) {
                    rules = rules.copy(guaranteeEachCategory = it)
                }
                rulesError?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        actions = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.small,
            ) {
                Text("取消")
            }
            Button(
                onClick = { onSave(initial.id, name, rules) },
                enabled = nameError == null && rulesError == null && !busy,
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.small,
            ) { Text("保存") }
        },
    )
}

@Composable
internal fun RuleSwitch(
    label: String,
    checked: Boolean,
    showDivider: Boolean = true,
    onChecked: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(MaterialTheme.shapes.extraSmall)
            .clickable { onChecked(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Checkbox(checked, onCheckedChange = onChecked)
    }
    if (showDivider) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    }
}

@Composable
private fun CharCategoryChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        label = {
            Text(
                label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = if (selected) {
            {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else null,
        shape = MaterialTheme.shapes.small,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    )
}

private fun PasswordRules.summaryText(): String = buildList {
    add("${length} 位")
    if (lower) add("a–z")
    if (upper) add("A–Z")
    if (digits) add("0–9")
    if (symbols) add("符号")
    if (excludeAmbiguous) add("排除易混")
    if (guaranteeEachCategory) add("全类覆盖")
}.joinToString(" · ")

