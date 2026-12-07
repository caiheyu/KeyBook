package com.github.caiheyu.keybook.feature.lan

import com.github.caiheyu.keybook.core.validation.InputValidation
import com.github.caiheyu.keybook.data.VaultRepository
import com.github.caiheyu.keybook.data.catalog.BuiltinCatalogRepository
import com.github.caiheyu.keybook.data.catalog.CatalogType
import com.github.caiheyu.keybook.data.model.AccountDeletionCounts
import com.github.caiheyu.keybook.data.model.AccountDraft
import com.github.caiheyu.keybook.data.model.AppDeletionCounts
import com.github.caiheyu.keybook.data.model.AppDraft
import com.github.caiheyu.keybook.data.model.CatalogPresetDraft
import com.github.caiheyu.keybook.data.model.CompanyDraft
import com.github.caiheyu.keybook.data.model.GeneratorPresetDraft
import com.github.caiheyu.keybook.data.model.GeneratorSelection
import com.github.caiheyu.keybook.data.model.GeneratorSelectionKind
import com.github.caiheyu.keybook.data.model.IconDraft
import com.github.caiheyu.keybook.data.model.SecretItemDraft
import com.github.caiheyu.keybook.data.settings.SettingsRepository
import com.github.caiheyu.keybook.feature.generator.BuiltinGeneratorPresets
import com.github.caiheyu.keybook.feature.generator.PasswordGenerator
import com.github.caiheyu.keybook.feature.generator.PasswordRules
import com.github.caiheyu.keybook.feature.icon.IconNormalizer
import com.github.caiheyu.keybook.feature.icon.WebsiteIconFetcher
import com.github.caiheyu.keybook.feature.transfer.AppCompanyTarget
import com.github.caiheyu.keybook.feature.transfer.AppendAppsImport
import com.github.caiheyu.keybook.feature.transfer.AppendCompaniesImport
import com.github.caiheyu.keybook.feature.transfer.BackupImportPlan
import com.github.caiheyu.keybook.feature.transfer.BackupPayload
import com.github.caiheyu.keybook.feature.transfer.BackupScope
import com.github.caiheyu.keybook.feature.transfer.BackupTransferRepository
import com.github.caiheyu.keybook.feature.transfer.CopyWorkspaceImport
import com.github.caiheyu.keybook.feature.transfer.ReplaceWorkspaceImport
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.Base64
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private class PendingImportSession(
    val id: String,
    var rawBytes: ByteArray?,
    val encrypted: Boolean,
    var payload: BackupPayload?,
) {
    fun clear() {
        rawBytes?.fill(0)
        rawBytes = null
        payload = null
    }
}

@Singleton
class LanVaultApiHandler @Inject constructor(
    private val repository: VaultRepository,
    private val settingsRepository: SettingsRepository,
    private val catalogRepository: BuiltinCatalogRepository,
    private val iconNormalizer: IconNormalizer,
    private val websiteIconFetcher: WebsiteIconFetcher,
    private val backupTransferRepository: BackupTransferRepository,
    private val syncBus: LanVaultSyncBus,
) {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }
    private val passwordGenerator = PasswordGenerator()

    @Volatile
    private var pendingImport: PendingImportSession? = null

    @Synchronized
    fun clearPendingImport() {
        pendingImport?.clear()
        pendingImport = null
    }

    internal suspend fun handle(request: LanHttpRequest): LanHttpResponse? {
        val segments = request.path.trim('/').split('/').filter { it.isNotEmpty() }
        if (segments.isEmpty() || segments[0] != "api") return null

        // Ensure vault DB is initialized even if LAN service starts early
        repository.initialize()

        return when {
            // ── Workspaces ─────────────────────────────────────────────
            segments == listOf("api", "workspaces") && request.method == "GET" -> listWorkspaces()
            segments == listOf("api", "workspaces") && request.method == "POST" -> createWorkspace(request)
            segments.size == 3 && segments[1] == "workspaces" && request.method == "PUT" ->
                renameWorkspace(segments[2], request)
            segments.size == 3 && segments[1] == "workspaces" && request.method == "DELETE" ->
                deleteWorkspace(segments[2])
            segments.size == 4 && segments[1] == "workspaces" && segments[3] == "select" && request.method == "POST" ->
                selectWorkspace(segments[2])

            // ── Companies & Tree ───────────────────────────────────────
            segments.size == 4 && segments[1] == "workspaces" && segments[3] == "companies" && request.method == "GET" ->
                listCompaniesTree(segments[2])
            segments.size == 4 && segments[1] == "workspaces" && segments[3] == "companies" && request.method == "POST" ->
                saveCompany(segments[2], null, request)
            segments.size == 5 && segments[1] == "workspaces" && segments[3] == "companies" && request.method == "PUT" ->
                saveCompany(segments[2], segments[4], request)
            segments.size == 5 && segments[1] == "workspaces" && segments[3] == "companies" && request.method == "DELETE" ->
                deleteCompany(segments[2], segments[4])
            segments.size == 6 && segments[1] == "workspaces" && segments[3] == "companies" &&
                segments[5] == "move-order" && request.method == "POST" ->
                moveCompanyOrder(segments[2], segments[4], request)

            // ── Apps ───────────────────────────────────────────────────
            segments.size == 4 && segments[1] == "workspaces" && segments[3] == "apps" && request.method == "GET" ->
                listAllApps(segments[2])
            segments.size == 6 && segments[1] == "workspaces" && segments[3] == "companies" &&
                segments[5] == "apps" && request.method == "POST" ->
                saveApp(segments[2], segments[4], null, request)
            segments.size == 5 && segments[1] == "workspaces" && segments[3] == "apps" && request.method == "PUT" ->
                updateApp(segments[2], segments[4], request)
            segments.size == 6 && segments[1] == "workspaces" && segments[3] == "apps" &&
                segments[5] == "move-order" && request.method == "POST" ->
                moveAppOrder(segments[2], segments[4], request)
            segments.size == 6 && segments[1] == "workspaces" && segments[3] == "apps" &&
                segments[5] == "move" && request.method == "POST" ->
                moveApp(segments[2], segments[4], request)
            segments.size == 6 && segments[1] == "workspaces" && segments[3] == "apps" &&
                segments[5] == "deletion-counts" && request.method == "GET" ->
                appDeletionCounts(segments[2], segments[4])
            segments.size == 5 && segments[1] == "workspaces" && segments[3] == "apps" && request.method == "DELETE" ->
                deleteApp(segments[2], segments[4], request)

            // ── Accounts & Secret Items (on-demand decrypt) ───────────
            segments.size == 6 && segments[1] == "workspaces" && segments[3] == "apps" &&
                segments[5] == "accounts" && request.method == "GET" ->
                listAccounts(segments[2], segments[4])
            segments.size == 6 && segments[1] == "workspaces" && segments[3] == "apps" &&
                segments[5] == "accounts" && request.method == "POST" ->
                saveAccount(segments[2], segments[4], null, request)
            segments.size == 5 && segments[1] == "workspaces" && segments[3] == "accounts" && request.method == "GET" ->
                getAccountDetail(segments[2], segments[4])
            segments.size == 5 && segments[1] == "workspaces" && segments[3] == "accounts" && request.method == "PUT" ->
                updateAccount(segments[2], segments[4], request)
            segments.size == 6 && segments[1] == "workspaces" && segments[3] == "accounts" &&
                segments[5] == "move-order" && request.method == "POST" ->
                moveAccountOrder(segments[2], segments[4], request)
            segments.size == 6 && segments[1] == "workspaces" && segments[3] == "accounts" &&
                segments[5] == "move" && request.method == "POST" ->
                moveAccount(segments[2], segments[4], request)
            segments.size == 6 && segments[1] == "workspaces" && segments[3] == "accounts" &&
                segments[5] == "deletion-counts" && request.method == "GET" ->
                accountDeletionCounts(segments[2], segments[4])
            segments.size == 5 && segments[1] == "workspaces" && segments[3] == "accounts" && request.method == "DELETE" ->
                deleteAccount(segments[2], segments[4], request)

            segments.size == 6 && segments[1] == "workspaces" && segments[3] == "accounts" &&
                segments[5] == "secrets" && request.method == "POST" ->
                saveSecret(segments[2], segments[4], null, request)
            segments.size == 7 && segments[1] == "workspaces" && segments[3] == "accounts" &&
                segments[5] == "secrets" && request.method == "PUT" ->
                saveSecret(segments[2], segments[4], segments[6], request)
            segments.size == 7 && segments[1] == "workspaces" && segments[3] == "accounts" &&
                segments[5] == "secrets" && request.method == "DELETE" ->
                deleteSecret(segments[2], segments[6])
            segments.size == 8 && segments[1] == "workspaces" && segments[3] == "accounts" &&
                segments[5] == "secrets" && segments[7] == "move-order" && request.method == "POST" ->
                moveSecretOrder(segments[2], segments[6], request)

            // ── Search ─────────────────────────────────────────────────
            segments.size == 4 && segments[1] == "workspaces" && segments[3] == "search" && request.method == "GET" ->
                search(segments[2], request.queryParams["q"].orEmpty())

            // ── Icons ──────────────────────────────────────────────────
            segments == listOf("api", "icons", "normalize") && request.method == "POST" ->
                normalizeIcon(request)
            segments == listOf("api", "icons", "fetch-website") && request.method == "POST" ->
                fetchWebsiteIcons(request)

            // ── Password Generator ─────────────────────────────────────
            segments == listOf("api", "generator", "generate") && request.method == "POST" ->
                generatePassword(request)
            segments.size == 4 && segments[1] == "workspaces" && segments[3] == "generator" && request.method == "GET" ->
                getGeneratorConfig(segments[2])
            segments.size == 5 && segments[1] == "workspaces" && segments[3] == "generator" &&
                segments[4] == "presets" && request.method == "POST" ->
                saveGeneratorPreset(segments[2], null, request)
            segments.size == 6 && segments[1] == "workspaces" && segments[3] == "generator" &&
                segments[4] == "presets" && request.method == "PUT" ->
                saveGeneratorPreset(segments[2], segments[5], request)
            segments.size == 6 && segments[1] == "workspaces" && segments[3] == "generator" &&
                segments[4] == "presets" && request.method == "DELETE" ->
                deleteGeneratorPreset(segments[2], segments[5])
            segments.size == 5 && segments[1] == "workspaces" && segments[3] == "generator" &&
                segments[4] == "default" && request.method == "PUT" ->
                setDefaultGenerator(segments[2], request)

            // ── Catalog Presets ────────────────────────────────────────
            segments.size == 4 && segments[1] == "workspaces" && segments[3] == "catalog" && request.method == "GET" ->
                listCatalog(segments[2])
            segments.size == 4 && segments[1] == "workspaces" && segments[3] == "catalog" && request.method == "POST" ->
                saveCatalog(segments[2], null, request)
            segments.size == 5 && segments[1] == "workspaces" && segments[3] == "catalog" && request.method == "PUT" ->
                saveCatalog(segments[2], segments[4], request)
            segments.size == 5 && segments[1] == "workspaces" && segments[3] == "catalog" && request.method == "DELETE" ->
                deleteCatalog(segments[2], segments[4])
            segments.size == 6 && segments[1] == "workspaces" && segments[3] == "catalog" &&
                segments[5] == "restore" && request.method == "POST" ->
                restoreBuiltinCatalog(segments[2], segments[4])

            // ── Backup Transfer (Export & Import) ──────────────────────
            segments == listOf("api", "transfer", "export") && request.method == "POST" ->
                exportBackup(request)
            segments == listOf("api", "transfer", "inspect") && request.method == "POST" ->
                inspectBackup(request)
            segments == listOf("api", "transfer", "decrypt") && request.method == "POST" ->
                decryptBackup(request)
            segments == listOf("api", "transfer", "import") && request.method == "POST" ->
                commitImport(request)

            else -> null
        }
    }

    // ── Workspaces ─────────────────────────────────────────────────────

    private suspend fun listWorkspaces(): LanHttpResponse.Bytes {
        val workspaces = repository.listWorkspaces()
        val currentId = settingsRepository.currentWorkspaceId.first()
            ?.takeIf { id -> workspaces.any { it.id == id } }
            ?: workspaces.firstOrNull()?.id
        val dtos = workspaces.map { ws ->
            val counts = repository.getWorkspaceRecordCounts(ws.id)
            WorkspaceDto(ws.id, ws.name, ws.createdAt, counts.companyCount, counts.accountCount)
        }
        return ok(WorkspacesResponseDto(currentId, syncBus.transferLocked.value, dtos))
    }

    private suspend fun createWorkspace(request: LanHttpRequest): LanHttpResponse.Bytes {
        requireTransferUnlocked()
        val body = decode<WorkspaceNameRequestDto>(request)
        val created = repository.createWorkspace(body.name)
        syncBus.notifyFromWeb(created.id, "workspace")
        val counts = repository.getWorkspaceRecordCounts(created.id)
        return ok(WorkspaceDto(created.id, created.name, created.createdAt, counts.companyCount, counts.accountCount))
    }

    private suspend fun renameWorkspace(workspaceId: String, request: LanHttpRequest): LanHttpResponse.Bytes {
        requireTransferUnlocked()
        val body = decode<WorkspaceNameRequestDto>(request)
        repository.renameWorkspace(workspaceId, body.name)
        syncBus.notifyFromWeb(workspaceId, "workspace")
        return ok(OkResponseDto(ok = true))
    }

    private suspend fun deleteWorkspace(workspaceId: String): LanHttpResponse.Bytes {
        requireTransferUnlocked()
        repository.deleteWorkspace(workspaceId)
        val remaining = repository.listWorkspaces()
        val current = settingsRepository.currentWorkspaceId.first()
        if (current == workspaceId && remaining.isNotEmpty()) {
            settingsRepository.setCurrentWorkspaceId(remaining.first().id)
        }
        syncBus.notifyFromWeb(remaining.firstOrNull()?.id, "workspace")
        return ok(OkResponseDto(ok = true))
    }

    private suspend fun selectWorkspace(workspaceId: String): LanHttpResponse.Bytes {
        requireTransferUnlocked()
        val exists = repository.listWorkspaces().any { it.id == workspaceId }
        require(exists) { "工作空间不存在" }
        settingsRepository.setCurrentWorkspaceId(workspaceId)
        syncBus.notifyFromWeb(workspaceId, "workspace_select")
        return ok(OkWithWorkspaceResponseDto(ok = true, currentWorkspaceId = workspaceId))
    }

    // ── Companies & Apps ───────────────────────────────────────────────

    private suspend fun listCompaniesTree(workspaceId: String): LanHttpResponse.Bytes {
        val companies = repository.listCompanies(workspaceId)
        val iconCache = mutableMapOf<String, String?>()
        suspend fun iconUrl(iconId: String?): String? {
            if (iconId == null) return null
            return iconCache.getOrPut(iconId) {
                repository.getIconAsset(workspaceId, iconId)?.pngBytes?.toPngDataUrl()
            }
        }
        val dtos = companies.map { company ->
            val apps = repository.listApps(workspaceId, company.id)
            val appDtos = apps.map { app ->
                val accCount = repository.listAccounts(workspaceId, app.id).size
                AppDto(
                    id = app.id,
                    workspaceId = app.workspaceId,
                    companyId = app.companyId,
                    name = app.name,
                    note = app.note,
                    websiteUrl = app.websiteUrl,
                    iconAssetId = app.iconAssetId,
                    iconDataUrl = iconUrl(app.iconAssetId),
                    order = app.order,
                    accountCount = accCount,
                    createdAt = app.createdAt,
                    updatedAt = app.updatedAt,
                )
            }
            CompanyDto(
                id = company.id,
                workspaceId = company.workspaceId,
                name = company.name,
                note = company.note,
                websiteUrl = company.websiteUrl,
                iconAssetId = company.iconAssetId,
                iconDataUrl = iconUrl(company.iconAssetId),
                order = company.order,
                appCount = appDtos.size,
                apps = appDtos,
                createdAt = company.createdAt,
                updatedAt = company.updatedAt,
            )
        }
        return ok(CompaniesTreeResponseDto(workspaceId, dtos))
    }

    private suspend fun listAllApps(workspaceId: String): LanHttpResponse.Bytes {
        val apps = repository.listAllApps(workspaceId)
        val dtos = apps.map { app ->
            val accCount = repository.listAccounts(workspaceId, app.id).size
            AppDto(
                id = app.id,
                workspaceId = app.workspaceId,
                companyId = app.companyId,
                name = app.name,
                note = app.note,
                websiteUrl = app.websiteUrl,
                iconAssetId = app.iconAssetId,
                iconDataUrl = app.iconAssetId?.let { repository.getIconAsset(workspaceId, it)?.pngBytes?.toPngDataUrl() },
                order = app.order,
                accountCount = accCount,
                createdAt = app.createdAt,
                updatedAt = app.updatedAt,
            )
        }
        return ok(AllAppsResponseDto(workspaceId, dtos))
    }

    private suspend fun saveCompany(workspaceId: String, id: String?, request: LanHttpRequest): LanHttpResponse.Bytes {
        val body = decode<SaveCompanyRequestDto>(request)
        val saved = repository.saveCompany(
            workspaceId,
            id,
            CompanyDraft(
                name = body.name,
                note = body.note,
                websiteUrl = body.websiteUrl,
                iconAssetId = body.iconAssetId,
                newIcon = body.newIcon?.toIconDraft(),
                removeIcon = body.removeIcon,
            ),
        )
        syncBus.notifyFromWeb(workspaceId, "company")
        return ok(
            CompanyDto(
                id = saved.id,
                workspaceId = saved.workspaceId,
                name = saved.name,
                note = saved.note,
                websiteUrl = saved.websiteUrl,
                iconAssetId = saved.iconAssetId,
                iconDataUrl = saved.iconAssetId?.let { repository.getIconAsset(workspaceId, it)?.pngBytes?.toPngDataUrl() },
                order = saved.order,
                appCount = repository.listApps(workspaceId, saved.id).size,
                createdAt = saved.createdAt,
                updatedAt = saved.updatedAt,
            ),
        )
    }

    private suspend fun deleteCompany(workspaceId: String, id: String): LanHttpResponse.Bytes {
        repository.deleteCompany(workspaceId, id)
        syncBus.notifyFromWeb(workspaceId, "company")
        return ok(OkResponseDto(ok = true))
    }

    private suspend fun moveCompanyOrder(workspaceId: String, id: String, request: LanHttpRequest): LanHttpResponse.Bytes {
        val body = decode<MoveOrderRequestDto>(request)
        repository.moveCompanyBy(workspaceId, id, body.offset)
        syncBus.notifyFromWeb(workspaceId, "company")
        return ok(OkResponseDto(ok = true))
    }

    private suspend fun saveApp(
        workspaceId: String,
        companyId: String,
        id: String?,
        request: LanHttpRequest,
    ): LanHttpResponse.Bytes {
        val body = decode<SaveAppRequestDto>(request)
        val saved = repository.saveApp(
            workspaceId,
            companyId,
            id,
            AppDraft(
                name = body.name,
                note = body.note,
                websiteUrl = body.websiteUrl,
                iconAssetId = body.iconAssetId,
                newIcon = body.newIcon?.toIconDraft(),
                removeIcon = body.removeIcon,
            ),
        )
        syncBus.notifyFromWeb(workspaceId, "app")
        return ok(
            AppDto(
                id = saved.id,
                workspaceId = saved.workspaceId,
                companyId = saved.companyId,
                name = saved.name,
                note = saved.note,
                websiteUrl = saved.websiteUrl,
                iconAssetId = saved.iconAssetId,
                iconDataUrl = saved.iconAssetId?.let { repository.getIconAsset(workspaceId, it)?.pngBytes?.toPngDataUrl() },
                order = saved.order,
                accountCount = repository.listAccounts(workspaceId, saved.id).size,
                createdAt = saved.createdAt,
                updatedAt = saved.updatedAt,
            ),
        )
    }

    private suspend fun updateApp(workspaceId: String, appId: String, request: LanHttpRequest): LanHttpResponse.Bytes {
        val body = decode<SaveAppRequestDto>(request)
        val existing = repository.getApp(workspaceId, appId)
            ?: throw IllegalArgumentException("应用不存在")
        val companyId = body.companyId ?: existing.companyId
        return saveApp(workspaceId, companyId, appId, request)
    }

    private suspend fun moveAppOrder(workspaceId: String, appId: String, request: LanHttpRequest): LanHttpResponse.Bytes {
        val body = decode<MoveOrderRequestDto>(request)
        repository.moveAppBy(workspaceId, appId, body.offset)
        syncBus.notifyFromWeb(workspaceId, "app")
        return ok(OkResponseDto(ok = true))
    }

    private suspend fun moveApp(workspaceId: String, appId: String, request: LanHttpRequest): LanHttpResponse.Bytes {
        val body = decode<MoveAppRequestDto>(request)
        repository.moveApp(workspaceId, appId, body.targetCompanyId)
        syncBus.notifyFromWeb(workspaceId, "app")
        return ok(OkResponseDto(ok = true))
    }

    private suspend fun appDeletionCounts(workspaceId: String, appId: String): LanHttpResponse.Bytes {
        val counts = repository.getAppDeletionCounts(workspaceId, appId)
        return ok(AppDeletionCountsDto(counts.accountCount, counts.secretItemCount))
    }

    private suspend fun deleteApp(workspaceId: String, appId: String, request: LanHttpRequest): LanHttpResponse.Bytes {
        val accCount = request.queryParams["accountCount"]?.toIntOrNull()
        val secCount = request.queryParams["secretItemCount"]?.toIntOrNull()
        val expected = if (accCount != null && secCount != null) AppDeletionCounts(accCount, secCount) else null
        repository.deleteApp(workspaceId, appId, expected)
        syncBus.notifyFromWeb(workspaceId, "app")
        return ok(OkResponseDto(ok = true))
    }

    // ── Accounts & Secret Items ────────────────────────────────────────

    private suspend fun listAccounts(workspaceId: String, appId: String): LanHttpResponse.Bytes {
        val accounts = repository.listAccounts(workspaceId, appId).map {
            AccountSummaryDto(it.id, it.workspaceId, it.appId, it.name, it.login, it.order)
        }
        return ok(AccountSummariesResponseDto(workspaceId, appId, accounts))
    }

    private suspend fun getAccountDetail(workspaceId: String, accountId: String): LanHttpResponse.Bytes {
        val account = repository.getAccount(workspaceId, accountId)
            ?: return LanHttpServer.jsonError(404, "Not Found", "账号不存在")
        val secrets = repository.listSecretItems(workspaceId, accountId).map {
            SecretItemDto(
                it.id, it.workspaceId, it.accountId, it.name, it.password, it.note, it.order, it.createdAt, it.updatedAt,
            )
        }
        return ok(
            AccountDetailResponseDto(
                account = AccountDetailDto(
                    account.id,
                    account.workspaceId,
                    account.appId,
                    account.name,
                    account.login,
                    account.password,
                    account.note,
                    account.order,
                    account.createdAt,
                    account.updatedAt,
                ),
                secretItems = secrets,
            ),
        )
    }

    private suspend fun saveAccount(
        workspaceId: String,
        appId: String,
        id: String?,
        request: LanHttpRequest,
    ): LanHttpResponse.Bytes {
        val body = decode<SaveAccountRequestDto>(request)
        val saved = repository.saveAccount(
            workspaceId,
            appId,
            id,
            AccountDraft(body.name, body.login, body.password, body.note),
        )
        syncBus.notifyFromWeb(workspaceId, "account")
        return ok(
            AccountDetailDto(
                saved.id,
                saved.workspaceId,
                saved.appId,
                saved.name,
                saved.login,
                saved.password,
                saved.note,
                saved.order,
                saved.createdAt,
                saved.updatedAt,
            ),
        )
    }

    private suspend fun updateAccount(workspaceId: String, accountId: String, request: LanHttpRequest): LanHttpResponse.Bytes {
        val body = decode<SaveAccountRequestDto>(request)
        val existing = repository.getAccount(workspaceId, accountId)
            ?: throw IllegalArgumentException("账号不存在")
        val appId = body.appId ?: existing.appId
        return saveAccount(workspaceId, appId, accountId, request)
    }

    private suspend fun moveAccountOrder(workspaceId: String, accountId: String, request: LanHttpRequest): LanHttpResponse.Bytes {
        val body = decode<MoveOrderRequestDto>(request)
        repository.moveAccountBy(workspaceId, accountId, body.offset)
        syncBus.notifyFromWeb(workspaceId, "account")
        return ok(OkResponseDto(ok = true))
    }

    private suspend fun moveAccount(workspaceId: String, accountId: String, request: LanHttpRequest): LanHttpResponse.Bytes {
        val body = decode<MoveAccountRequestDto>(request)
        repository.moveAccount(workspaceId, accountId, body.targetAppId)
        syncBus.notifyFromWeb(workspaceId, "account")
        return ok(OkResponseDto(ok = true))
    }

    private suspend fun accountDeletionCounts(workspaceId: String, accountId: String): LanHttpResponse.Bytes {
        val counts = repository.getAccountDeletionCounts(workspaceId, accountId)
        return ok(AccountDeletionCountsDto(counts.secretItemCount))
    }

    private suspend fun deleteAccount(workspaceId: String, accountId: String, request: LanHttpRequest): LanHttpResponse.Bytes {
        val secCount = request.queryParams["secretItemCount"]?.toIntOrNull()
        val expected = secCount?.let { AccountDeletionCounts(it) }
        repository.deleteAccount(workspaceId, accountId, expected)
        syncBus.notifyFromWeb(workspaceId, "account")
        return ok(OkResponseDto(ok = true))
    }

    private suspend fun saveSecret(
        workspaceId: String,
        accountId: String,
        secretId: String?,
        request: LanHttpRequest,
    ): LanHttpResponse.Bytes {
        val body = decode<SaveSecretRequestDto>(request)
        val saved = repository.saveSecretItem(
            workspaceId,
            accountId,
            secretId,
            SecretItemDraft(body.name, body.password, body.note),
        )
        syncBus.notifyFromWeb(workspaceId, "secret")
        return ok(
            SecretItemDto(
                saved.id,
                saved.workspaceId,
                saved.accountId,
                saved.name,
                saved.password,
                saved.note,
                saved.order,
                saved.createdAt,
                saved.updatedAt,
            ),
        )
    }

    private suspend fun deleteSecret(workspaceId: String, secretId: String): LanHttpResponse.Bytes {
        repository.deleteSecretItem(workspaceId, secretId)
        syncBus.notifyFromWeb(workspaceId, "secret")
        return ok(OkResponseDto(ok = true))
    }

    private suspend fun moveSecretOrder(workspaceId: String, secretId: String, request: LanHttpRequest): LanHttpResponse.Bytes {
        val body = decode<MoveOrderRequestDto>(request)
        repository.moveSecretItemBy(workspaceId, secretId, body.offset)
        syncBus.notifyFromWeb(workspaceId, "secret")
        return ok(OkResponseDto(ok = true))
    }

    // ── Search ─────────────────────────────────────────────────────────

    private suspend fun search(workspaceId: String, query: String): LanHttpResponse.Bytes {
        val results = repository.search(workspaceId, query).map {
            SearchResultDto(it.type.name, it.id, it.title, it.subtitle, it.companyId, it.appId, it.accountId)
        }
        return ok(SearchResponseDto(query, results))
    }

    // ── Icons ──────────────────────────────────────────────────────────

    private fun normalizeIcon(request: LanHttpRequest): LanHttpResponse.Bytes {
        require(request.body.isNotEmpty()) { "未收到图片内容" }
        val normalized = iconNormalizer.normalize(request.body)
        val b64 = Base64.getEncoder().encodeToString(normalized.pngBytes)
        return ok(
            NormalizedIconDto(
                pngBase64 = b64,
                dataUrl = "data:image/png;base64,$b64",
                width = normalized.width,
                height = normalized.height,
            ),
        )
    }

    private suspend fun fetchWebsiteIcons(request: LanHttpRequest): LanHttpResponse.Bytes {
        val body = decode<WebsiteIconFetchRequestDto>(request)
        val candidates = websiteIconFetcher.fetch(body.websiteUrl, body.allowHttp).map { candidate ->
            val b64 = Base64.getEncoder().encodeToString(candidate.icon.pngBytes)
            WebsiteIconCandidateDto(
                source = candidate.source,
                pngBase64 = b64,
                dataUrl = "data:image/png;base64,$b64",
                width = candidate.icon.width,
                height = candidate.icon.height,
            )
        }
        return ok(WebsiteIconCandidatesResponseDto(candidates))
    }

    // ── Password Generator ─────────────────────────────────────────────

    private fun generatePassword(request: LanHttpRequest): LanHttpResponse.Bytes {
        val dto = decode<PasswordRulesDto>(request)
        val generated = passwordGenerator.generate(dto.toDomain())
        return ok(GeneratedPasswordDto(generated))
    }

    private suspend fun getGeneratorConfig(workspaceId: String): LanHttpResponse.Bytes {
        val defaultSelection = repository.getDefaultGenerator(workspaceId)
        val customPresets = repository.listGeneratorPresets(workspaceId)
        val all = buildList {
            BuiltinGeneratorPresets.all.forEach { preset ->
                add(GeneratorPresetDto(preset.id, preset.name, true, preset.rules.toDto()))
            }
            customPresets.forEach { preset ->
                add(GeneratorPresetDto(preset.id, preset.name, false, preset.rules.toDto()))
            }
        }
        return ok(
            GeneratorConfigResponseDto(
                defaultSelection = GeneratorSelectionDto(defaultSelection.kind.name, defaultSelection.id),
                presets = all,
            ),
        )
    }

    private suspend fun saveGeneratorPreset(
        workspaceId: String,
        id: String?,
        request: LanHttpRequest,
    ): LanHttpResponse.Bytes {
        val body = decode<SaveGeneratorPresetRequestDto>(request)
        val saved = repository.saveGeneratorPreset(
            workspaceId,
            id,
            GeneratorPresetDraft(body.name, body.rules.toDomain()),
        )
        syncBus.notifyFromWeb(workspaceId, "generator")
        return ok(GeneratorPresetDto(saved.id, saved.name, false, saved.rules.toDto()))
    }

    private suspend fun deleteGeneratorPreset(workspaceId: String, id: String): LanHttpResponse.Bytes {
        repository.deleteGeneratorPreset(workspaceId, id)
        syncBus.notifyFromWeb(workspaceId, "generator")
        return ok(OkResponseDto(ok = true))
    }

    private suspend fun setDefaultGenerator(workspaceId: String, request: LanHttpRequest): LanHttpResponse.Bytes {
        val body = decode<GeneratorSelectionDto>(request)
        val kind = runCatching { GeneratorSelectionKind.valueOf(body.kind) }
            .getOrElse { throw IllegalArgumentException("无效的预设类型") }
        repository.setDefaultGenerator(workspaceId, GeneratorSelection(kind, body.id))
        syncBus.notifyFromWeb(workspaceId, "generator")
        return ok(OkResponseDto(ok = true))
    }

    // ── Catalog Presets ────────────────────────────────────────────────

    private suspend fun listCatalog(workspaceId: String): LanHttpResponse.Bytes {
        val custom = repository.listCatalogPresets(workspaceId)
        val overrides = repository.listBuiltinCatalogOverrides(workspaceId).associateBy { it.builtinId }
        val iconIds = (custom.mapNotNull { it.iconAssetId } + overrides.values.mapNotNull { it.iconAssetId }).distinct()
        val icons = iconIds.mapNotNull { id -> repository.getIconAsset(workspaceId, id)?.let { id to it } }.toMap()

        val builtinEntries = catalogRepository.entries().map { builtin ->
            val ov = overrides[builtin.id]
            val png = if (ov == null) builtin.iconPng else ov.iconAssetId?.let(icons::get)?.pngBytes
            val width = if (ov == null) builtin.width else ov.iconAssetId?.let(icons::get)?.width ?: 0
            val height = if (ov == null) builtin.height else ov.iconAssetId?.let(icons::get)?.height ?: 0
            val b64 = png?.let { Base64.getEncoder().encodeToString(it) }
            CatalogEntryDto(
                id = builtin.id,
                type = builtin.type.name,
                name = ov?.name ?: builtin.name,
                websiteUrl = ov?.websiteUrl ?: builtin.websiteUrl,
                note = ov?.note ?: builtin.note,
                iconPngBase64 = b64,
                iconDataUrl = b64?.let { "data:image/png;base64,$it" },
                iconWidth = width,
                iconHeight = height,
                isBuiltin = true,
                isModified = ov != null,
            )
        }
        val customEntries = custom.map { preset ->
            val asset = preset.iconAssetId?.let(icons::get)
            val b64 = asset?.pngBytes?.let { Base64.getEncoder().encodeToString(it) }
            CatalogEntryDto(
                id = preset.id,
                type = preset.type.name,
                name = preset.name,
                websiteUrl = preset.websiteUrl,
                note = preset.note,
                iconPngBase64 = b64,
                iconDataUrl = b64?.let { "data:image/png;base64,$it" },
                iconWidth = asset?.width ?: 0,
                iconHeight = asset?.height ?: 0,
                isBuiltin = false,
                isModified = false,
            )
        }
        val sorted = (builtinEntries + customEntries).sortedWith(
            compareBy<CatalogEntryDto> { it.type }.thenBy { it.name }.thenBy { it.id },
        )
        return ok(CatalogListResponseDto(sorted))
    }

    private suspend fun saveCatalog(workspaceId: String, id: String?, request: LanHttpRequest): LanHttpResponse.Bytes {
        val body = decode<SaveCatalogRequestDto>(request)
        val type = runCatching { CatalogType.valueOf(body.type) }
            .getOrElse { throw IllegalArgumentException("无效的预定义项类型") }
        val draft = CatalogPresetDraft(
            type = type,
            name = body.name,
            note = body.note,
            websiteUrl = body.websiteUrl,
            iconAssetId = body.iconAssetId,
            newIcon = body.newIcon?.toIconDraft(),
            removeIcon = body.removeIcon,
        )
        if (body.isBuiltin && id != null) {
            repository.saveBuiltinCatalogOverride(workspaceId, id, draft)
        } else {
            repository.saveCatalogPreset(workspaceId, id, draft)
        }
        syncBus.notifyFromWeb(workspaceId, "catalog")
        return ok(OkResponseDto(ok = true))
    }

    private suspend fun deleteCatalog(workspaceId: String, id: String): LanHttpResponse.Bytes {
        repository.deleteCatalogPreset(workspaceId, id)
        syncBus.notifyFromWeb(workspaceId, "catalog")
        return ok(OkResponseDto(ok = true))
    }

    private suspend fun restoreBuiltinCatalog(workspaceId: String, builtinId: String): LanHttpResponse.Bytes {
        repository.restoreBuiltinCatalogDefault(workspaceId, builtinId)
        syncBus.notifyFromWeb(workspaceId, "catalog")
        return ok(OkResponseDto(ok = true))
    }

    // ── Backup Export & Import ─────────────────────────────────────────

    private suspend fun exportBackup(request: LanHttpRequest): LanHttpResponse.Bytes {
        val body = decode<ExportRequestDto>(request)
        val scope = runCatching { BackupScope.valueOf(body.scope) }
            .getOrElse { throw IllegalArgumentException("无效的导出范围") }
        val password = body.password?.takeIf { it.isNotEmpty() }
        if (password != null) {
            InputValidation.validateRaw(password, 12, 128, "文件密码")
        }
        val bytes = syncBus.transferMutex.withLock {
            syncBus.setTransferLocked(true)
            try {
                backupTransferRepository.export(
                    scope = scope,
                    selectedIds = body.selectedIds.toSet(),
                    currentWorkspaceId = body.currentWorkspaceId,
                    password = password,
                )
            } finally {
                syncBus.setTransferLocked(false)
            }
        }
        val stamp = Instant.now().toString().replace(Regex("[:.]"), "-")
        val filename = if (password == null) {
            "keybook-$stamp-UNENCRYPTED.pmbackup-plain.json"
        } else {
            "keybook-$stamp.pmbackup"
        }
        return LanHttpResponse.Bytes(
            status = 200,
            statusText = "OK",
            contentType = "application/octet-stream",
            body = bytes,
            extraHeaders = mapOf(
                "Cache-Control" to "no-store",
                "Content-Disposition" to "attachment; filename=\"$filename\"",
                "X-Export-Filename" to filename,
            ),
        )
    }

    private fun inspectBackup(request: LanHttpRequest): LanHttpResponse.Bytes {
        require(request.body.isNotEmpty()) { "未收到备份文件" }
        clearPendingImport()
        val encrypted = backupTransferRepository.isEncrypted(request.body)
        val sessionId = UUID.randomUUID().toString()
        if (encrypted) {
            pendingImport = PendingImportSession(
                id = sessionId,
                rawBytes = request.body.copyOf(),
                encrypted = true,
                payload = null,
            )
            return ok(
                ImportInspectResponseDto(
                    importSessionId = sessionId,
                    encrypted = true,
                    decoded = false,
                ),
            )
        }
        val payload = backupTransferRepository.decodeAndValidate(request.body, null)
        pendingImport = PendingImportSession(
            id = sessionId,
            rawBytes = null,
            encrypted = false,
            payload = payload,
        )
        return ok(payload.toInspectDto(sessionId, encrypted = false))
    }

    private fun decryptBackup(request: LanHttpRequest): LanHttpResponse.Bytes {
        val body = decode<ImportDecryptRequestDto>(request)
        val session = pendingImport?.takeIf { it.id == body.importSessionId }
            ?: throw IllegalArgumentException("导入会话已过期，请重新选择备份文件")
        val bytes = session.rawBytes ?: throw IllegalArgumentException("备份文件已解密或已失效")
        InputValidation.validateRaw(body.password, 12, 128, "文件密码")
        val payload = backupTransferRepository.decodeAndValidate(bytes, body.password)
        session.rawBytes?.fill(0)
        session.rawBytes = null
        session.payload = payload
        return ok(payload.toInspectDto(session.id, encrypted = true))
    }

    private suspend fun commitImport(request: LanHttpRequest): LanHttpResponse.Bytes {
        val body = decode<ImportCommitRequestDto>(request)
        val session = pendingImport?.takeIf { it.id == body.importSessionId }
            ?: throw IllegalArgumentException("导入会话已过期，请重新选择备份文件")
        val decoded = session.payload
            ?: throw IllegalArgumentException("备份文件尚未通过校验")
        val plan: BackupImportPlan = when (decoded.scope) {
            BackupScope.WORKSPACES -> if (body.replaceMode) {
                ReplaceWorkspaceImport(body.replaceTargets)
            } else CopyWorkspaceImport
            BackupScope.COMPANIES -> AppendCompaniesImport(
                requireNotNull(body.targetWorkspaceId) { "缺少目标工作空间" },
            )
            BackupScope.APPS -> AppendAppsImport(
                requireNotNull(body.targetWorkspaceId) { "缺少目标工作空间" },
                decoded.workspaces.single().data.companies.associate { company ->
                    val target = body.appTargets[company.id] ?: "new"
                    company.id to if (target == "new") {
                        AppCompanyTarget(newCompanyName = body.newCompanyNames[company.id].orEmpty())
                    } else {
                        AppCompanyTarget(existingCompanyId = target)
                    }
                },
            )
        }
        val result = syncBus.transferMutex.withLock {
            syncBus.setTransferLocked(true)
            try {
                backupTransferRepository.import(decoded, plan)
            } finally {
                clearPendingImport()
                syncBus.setTransferLocked(false)
            }
        }
        syncBus.notifyFromWeb(result.affectedWorkspaceIds.firstOrNull(), "import")
        return ok(ImportCommitResponseDto(ok = true, affectedWorkspaceIds = result.affectedWorkspaceIds))
    }

    // ── Helpers ────────────────────────────────────────────────────────

    private fun requireTransferUnlocked() {
        require(!syncBus.transferLocked.value) { "导入或导出进行中，暂时不能管理工作空间" }
    }

    private inline fun <reified T> decode(request: LanHttpRequest): T = runCatching {
        json.decodeFromString<T>(request.body.toString(Charsets.UTF_8))
    }.getOrElse {
        throw IllegalArgumentException("请求 JSON 格式无效")
    }

    private inline fun <reified T> ok(value: T): LanHttpResponse.Bytes =
        LanHttpServer.jsonResponse(200, "OK", json.encodeToString(value))

    private fun IconInputDto.toIconDraft(): IconDraft = IconDraft(
        pngBytes = Base64.getDecoder().decode(pngBase64),
        width = width,
        height = height,
    )

    private fun ByteArray.toPngDataUrl(): String =
        "data:image/png;base64,${Base64.getEncoder().encodeToString(this)}"

    private fun PasswordRulesDto.toDomain(): PasswordRules = PasswordRules(
        length = length,
        lower = lower,
        upper = upper,
        digits = digits,
        symbols = symbols,
        symbolChars = symbolChars,
        excludeAmbiguous = excludeAmbiguous,
        guaranteeEachCategory = guaranteeEachCategory,
    )

    private fun PasswordRules.toDto(): PasswordRulesDto = PasswordRulesDto(
        length = length,
        lower = lower,
        upper = upper,
        digits = digits,
        symbols = symbols,
        symbolChars = symbolChars,
        excludeAmbiguous = excludeAmbiguous,
        guaranteeEachCategory = guaranteeEachCategory,
    )

    private fun BackupPayload.toInspectDto(sessionId: String, encrypted: Boolean): ImportInspectResponseDto =
        ImportInspectResponseDto(
            importSessionId = sessionId,
            encrypted = encrypted,
            decoded = true,
            scope = scope.name,
            protection = protection.name,
            workspaces = workspaces.map { ws ->
                BackupWorkspaceSummaryDto(
                    id = ws.id,
                    name = ws.name,
                    companyCount = ws.data.companies.size,
                    appCount = ws.data.apps.size,
                    accountCount = ws.data.accounts.size,
                    secretItemCount = ws.data.secretItems.size,
                    companies = ws.data.companies.map { BackupCompanySummaryDto(it.id, it.name) },
                )
            },
        )
}
