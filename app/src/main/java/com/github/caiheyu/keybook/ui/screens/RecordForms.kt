package com.github.caiheyu.keybook.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import com.github.caiheyu.keybook.core.validation.InputValidation
import com.github.caiheyu.keybook.data.catalog.CatalogType
import com.github.caiheyu.keybook.data.model.AccountDraft
import com.github.caiheyu.keybook.data.model.AppDraft
import com.github.caiheyu.keybook.data.model.CompanyDraft
import com.github.caiheyu.keybook.data.model.IconDraft
import com.github.caiheyu.keybook.data.model.SecretItemDraft
import com.github.caiheyu.keybook.ui.KeyBookUiState
import com.github.caiheyu.keybook.ui.KeyBookViewModel
import com.github.caiheyu.keybook.ui.components.CatalogTemplatePicker
import com.github.caiheyu.keybook.ui.components.CommonRecordFields
import com.github.caiheyu.keybook.ui.components.IconEditor
import com.github.caiheyu.keybook.ui.components.RecordFormScaffold
import com.github.caiheyu.keybook.ui.components.validationError
import com.github.caiheyu.keybook.ui.navigation.AccountEditRoute
import com.github.caiheyu.keybook.ui.navigation.AppEditRoute
import com.github.caiheyu.keybook.ui.navigation.CompanyEditRoute
import com.github.caiheyu.keybook.ui.navigation.SecretEditRoute

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CompanyForm(
    route: CompanyEditRoute,
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    navController: NavController,
) {
    val existing = state.companies.firstOrNull { it.company.id == route.companyId }?.company
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var website by remember { mutableStateOf(existing?.websiteUrl.orEmpty()) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var templatePicker by remember { mutableStateOf(false) }
    var newIcon by remember { mutableStateOf<IconDraft?>(null) }
    var removeIcon by remember { mutableStateOf(false) }
    // The company list is loaded asynchronously. Populate an edit form when its row
    // arrives, while preserving any edits the user has already started making.
    LaunchedEffect(existing?.id) {
        if (existing != null && name.isEmpty() && website.isEmpty() && note.isEmpty() &&
            newIcon == null && !removeIcon
        ) {
            name = existing.name
            website = existing.websiteUrl
            note = existing.note
        }
    }
    val nameError = validationError { InputValidation.normalizeName(name) }
    val websiteError = validationError { InputValidation.validateWebsite(website) }
    val noteError = validationError { InputValidation.normalizeNote(note) }
    RecordFormScaffold(
        title = if (route.companyId == null) "新增企业" else "编辑企业",
        navController = navController,
        isDirty = {
            name != existing?.name.orEmpty() || website != existing?.websiteUrl.orEmpty() ||
                note != existing?.note.orEmpty() || newIcon != null || removeIcon
        },
        saveEnabled = nameError == null && websiteError == null && noteError == null && !state.busy,
        onSave = {
            viewModel.saveCompany(
                route.companyId,
                CompanyDraft(name, note, website, newIcon = newIcon, removeIcon = removeIcon),
            ) {
                navController.popBackStack()
            }
        },
    ) {
        OutlinedButton(
            onClick = { templatePicker = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
            shape = MaterialTheme.shapes.small,
        ) {
            Icon(Icons.Outlined.Category, null)
            Spacer(Modifier.width(8.dp))
            Text("从预定义项选择")
        }
        IconEditor(
            iconBytes = newIcon?.pngBytes ?: existing?.iconAssetId
                ?.takeUnless { removeIcon }
                ?.let(state.icons::get)?.pngBytes,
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
    if (templatePicker) {
        CatalogTemplatePicker(
            entries = state.catalogEntries.filter { it.type == CatalogType.COMPANY },
            onDismiss = { templatePicker = false },
            onSelect = { entry ->
                name = entry.name
                website = entry.websiteUrl
                note = entry.note
                newIcon = entry.iconPng?.let { IconDraft(it, entry.iconWidth, entry.iconHeight) }
                removeIcon = entry.iconPng == null
                templatePicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppForm(
    route: AppEditRoute,
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    navController: NavController,
) {
    val existing = state.apps.firstOrNull { it.app.id == route.appId }?.app
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var website by remember { mutableStateOf(existing?.websiteUrl.orEmpty()) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    var templatePicker by remember { mutableStateOf(false) }
    var newIcon by remember { mutableStateOf<IconDraft?>(null) }
    var removeIcon by remember { mutableStateOf(false) }
    LaunchedEffect(route.companyId) { viewModel.loadApps(route.companyId) }
    LaunchedEffect(existing?.id) {
        if (existing != null && name.isEmpty() && website.isEmpty() && note.isEmpty() && newIcon == null && !removeIcon) {
            name = existing.name
            website = existing.websiteUrl
            note = existing.note
        }
    }
    val nameError = validationError { InputValidation.normalizeName(name) }
    val websiteError = validationError { InputValidation.validateWebsite(website) }
    val noteError = validationError { InputValidation.normalizeNote(note) }
    RecordFormScaffold(
        title = if (route.appId == null) "新增应用" else "编辑应用",
        navController = navController,
        isDirty = {
            name != existing?.name.orEmpty() || website != existing?.websiteUrl.orEmpty() ||
                note != existing?.note.orEmpty() || newIcon != null || removeIcon
        },
        saveEnabled = nameError == null && websiteError == null && noteError == null && !state.busy,
        onSave = {
            viewModel.saveApp(
                route.companyId,
                route.appId,
                AppDraft(name, note, website, newIcon = newIcon, removeIcon = removeIcon),
            ) {
                navController.popBackStack()
            }
        },
    ) {
        OutlinedButton(
            onClick = { templatePicker = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
            shape = MaterialTheme.shapes.small,
        ) {
            Icon(Icons.Outlined.Category, null)
            Spacer(Modifier.width(8.dp))
            Text("从预定义项选择")
        }
        IconEditor(
            iconBytes = newIcon?.pngBytes ?: existing?.iconAssetId
                ?.takeUnless { removeIcon }
                ?.let(state.icons::get)?.pngBytes,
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
    if (templatePicker) {
        CatalogTemplatePicker(
            entries = state.catalogEntries.filter { it.type == CatalogType.APP },
            onDismiss = { templatePicker = false },
            onSelect = { entry ->
                name = entry.name
                website = entry.websiteUrl
                note = entry.note
                newIcon = entry.iconPng?.let { IconDraft(it, entry.iconWidth, entry.iconHeight) }
                removeIcon = entry.iconPng == null
                templatePicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccountForm(
    route: AccountEditRoute,
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    navController: NavController,
) {
    val existing = state.account?.takeIf { it.id == route.accountId }
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var login by remember { mutableStateOf(existing?.login.orEmpty()) }
    var password by remember { mutableStateOf(existing?.password.orEmpty()) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    LaunchedEffect(route.accountId) { route.accountId?.let(viewModel::loadAccount) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { route.accountId?.let(viewModel::loadAccount) }
    LaunchedEffect(existing?.id) {
        if (existing != null && name.isEmpty() && login.isEmpty() && password.isEmpty()) {
            name = existing.name
            login = existing.login
            password = existing.password
            note = existing.note
        }
    }
    val nameError = validationError { InputValidation.normalizeName(name) }
    val loginError = validationError { InputValidation.validateRaw(login, 1, 320, "登录账号") }
    val passwordError = validationError { InputValidation.validateRaw(password, 1, 1024, "登录密码") }
    val noteError = validationError { InputValidation.normalizeNote(note) }
    RecordFormScaffold(
        title = if (route.accountId == null) "新增账号" else "编辑账号",
        navController = navController,
        isDirty = {
            name != existing?.name.orEmpty() || login != existing?.login.orEmpty() ||
                password != existing?.password.orEmpty() || note != existing?.note.orEmpty()
        },
        saveEnabled = nameError == null && loginError == null && passwordError == null &&
            noteError == null && !state.busy,
        onSave = {
            viewModel.saveAccount(route.appId, route.accountId, AccountDraft(name, login, password, note)) {
                navController.popBackStack()
            }
        },
    ) {
        OutlinedTextField(
            name,
            { name = it },
            label = { Text("账号名称") },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            isError = nameError != null,
            supportingText = nameError?.let { message -> { Text(message) } },
        )
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            login,
            { login = it },
            label = { Text("登录账号") },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            isError = loginError != null,
            supportingText = loginError?.let { message -> { Text(message) } },
        )
        Spacer(Modifier.height(14.dp))
        PasswordEditor("登录密码", password, { password = it }, state, viewModel, passwordError)
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            note,
            { note = it },
            label = { Text("备注（可选）") },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            minLines = 3,
            isError = noteError != null,
            supportingText = noteError?.let { message -> { Text(message) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SecretForm(
    route: SecretEditRoute,
    state: KeyBookUiState,
    viewModel: KeyBookViewModel,
    navController: NavController,
) {
    val existing = state.secretItems.firstOrNull { it.id == route.secretId }
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var password by remember { mutableStateOf(existing?.password.orEmpty()) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    LaunchedEffect(route.accountId) { viewModel.loadAccount(route.accountId) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.loadAccount(route.accountId) }
    LaunchedEffect(existing?.id) {
        if (existing != null && name.isEmpty() && password.isEmpty()) {
            name = existing.name
            password = existing.password
            note = existing.note
        }
    }
    val nameError = validationError { InputValidation.normalizeName(name) }
    val passwordError = validationError { InputValidation.validateRaw(password, 1, 1024, "密码") }
    val noteError = validationError { InputValidation.normalizeNote(note) }
    RecordFormScaffold(
        title = if (route.secretId == null) "新增附加密码项" else "编辑附加密码项",
        navController = navController,
        isDirty = {
            name != existing?.name.orEmpty() || password != existing?.password.orEmpty() ||
                note != existing?.note.orEmpty()
        },
        saveEnabled = nameError == null && passwordError == null && noteError == null && !state.busy,
        onSave = {
            viewModel.saveSecretItem(route.accountId, route.secretId, SecretItemDraft(name, password, note)) {
                navController.popBackStack()
            }
        },
    ) {
        OutlinedTextField(
            name,
            { name = it },
            label = { Text("自定义名称") },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            isError = nameError != null,
            supportingText = nameError?.let { message -> { Text(message) } },
        )
        Spacer(Modifier.height(14.dp))
        PasswordEditor("密码", password, { password = it }, state, viewModel, passwordError)
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            note,
            { note = it },
            label = { Text("备注（可选）") },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            minLines = 3,
            isError = noteError != null,
            supportingText = noteError?.let { message -> { Text(message) } },
        )
    }
}
