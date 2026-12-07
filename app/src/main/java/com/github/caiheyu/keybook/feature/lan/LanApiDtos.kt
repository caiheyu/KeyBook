package com.github.caiheyu.keybook.feature.lan

import kotlinx.serialization.Serializable

@Serializable
internal data class WorkspaceDto(
    val id: String,
    val name: String,
    val createdAt: Long,
    val companyCount: Int,
    val accountCount: Int,
)

@Serializable
internal data class WorkspacesResponseDto(
    val currentWorkspaceId: String?,
    val transferLocked: Boolean,
    val workspaces: List<WorkspaceDto>,
)

@Serializable
internal data class WorkspaceNameRequestDto(val name: String)

@Serializable
internal data class AppDto(
    val id: String,
    val workspaceId: String,
    val companyId: String,
    val name: String,
    val note: String,
    val websiteUrl: String,
    val iconAssetId: String?,
    val iconDataUrl: String? = null,
    val order: Int,
    val accountCount: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
internal data class CompanyDto(
    val id: String,
    val workspaceId: String,
    val name: String,
    val note: String,
    val websiteUrl: String,
    val iconAssetId: String?,
    val iconDataUrl: String? = null,
    val order: Int,
    val appCount: Int,
    val apps: List<AppDto> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
internal data class CompaniesTreeResponseDto(
    val workspaceId: String,
    val companies: List<CompanyDto>,
)

@Serializable
internal data class AllAppsResponseDto(
    val workspaceId: String,
    val apps: List<AppDto>,
)

@Serializable
internal data class IconInputDto(
    val pngBase64: String,
    val width: Int,
    val height: Int,
)

@Serializable
internal data class SaveCompanyRequestDto(
    val name: String,
    val websiteUrl: String = "",
    val note: String = "",
    val iconAssetId: String? = null,
    val newIcon: IconInputDto? = null,
    val removeIcon: Boolean = false,
)

@Serializable
internal data class SaveAppRequestDto(
    val companyId: String? = null,
    val name: String,
    val websiteUrl: String = "",
    val note: String = "",
    val iconAssetId: String? = null,
    val newIcon: IconInputDto? = null,
    val removeIcon: Boolean = false,
)

@Serializable
internal data class MoveOrderRequestDto(val offset: Int)

@Serializable
internal data class MoveAppRequestDto(val targetCompanyId: String)

@Serializable
internal data class MoveAccountRequestDto(val targetAppId: String)

@Serializable
internal data class AppDeletionCountsDto(
    val accountCount: Int,
    val secretItemCount: Int,
)

@Serializable
internal data class AccountDeletionCountsDto(
    val secretItemCount: Int,
)

@Serializable
internal data class AccountSummaryDto(
    val id: String,
    val workspaceId: String,
    val appId: String,
    val name: String,
    val login: String,
    val order: Int,
)

@Serializable
internal data class AccountSummariesResponseDto(
    val workspaceId: String,
    val appId: String,
    val accounts: List<AccountSummaryDto>,
)

@Serializable
internal data class SecretItemDto(
    val id: String,
    val workspaceId: String,
    val accountId: String,
    val name: String,
    val password: String,
    val note: String,
    val order: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
internal data class AccountDetailDto(
    val id: String,
    val workspaceId: String,
    val appId: String,
    val name: String,
    val login: String,
    val password: String,
    val note: String,
    val order: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
internal data class AccountDetailResponseDto(
    val account: AccountDetailDto,
    val secretItems: List<SecretItemDto>,
)

@Serializable
internal data class SaveAccountRequestDto(
    val appId: String? = null,
    val name: String,
    val login: String,
    val password: String,
    val note: String = "",
)

@Serializable
internal data class SaveSecretRequestDto(
    val name: String,
    val password: String,
    val note: String = "",
)

@Serializable
internal data class SearchResultDto(
    val type: String,
    val id: String,
    val title: String,
    val subtitle: String,
    val companyId: String? = null,
    val appId: String? = null,
    val accountId: String? = null,
)

@Serializable
internal data class SearchResponseDto(
    val query: String,
    val results: List<SearchResultDto>,
)

@Serializable
internal data class NormalizedIconDto(
    val pngBase64: String,
    val dataUrl: String,
    val width: Int,
    val height: Int,
)

@Serializable
internal data class WebsiteIconFetchRequestDto(
    val websiteUrl: String,
    val allowHttp: Boolean = false,
)

@Serializable
internal data class WebsiteIconCandidateDto(
    val source: String,
    val pngBase64: String,
    val dataUrl: String,
    val width: Int,
    val height: Int,
)

@Serializable
internal data class WebsiteIconCandidatesResponseDto(
    val candidates: List<WebsiteIconCandidateDto>,
)

@Serializable
internal data class PasswordRulesDto(
    val length: Int = 16,
    val lower: Boolean = true,
    val upper: Boolean = true,
    val digits: Boolean = true,
    val symbols: Boolean = true,
    val symbolChars: String = "!@#\$%^&*-_=+?",
    val excludeAmbiguous: Boolean = false,
    val guaranteeEachCategory: Boolean = true,
)

@Serializable
internal data class GeneratorPresetDto(
    val id: String,
    val name: String,
    val builtin: Boolean,
    val rules: PasswordRulesDto,
)

@Serializable
internal data class GeneratorSelectionDto(
    val kind: String,
    val id: String,
)

@Serializable
internal data class GeneratorConfigResponseDto(
    val defaultSelection: GeneratorSelectionDto,
    val presets: List<GeneratorPresetDto>,
)

@Serializable
internal data class SaveGeneratorPresetRequestDto(
    val name: String,
    val rules: PasswordRulesDto,
)

@Serializable
internal data class GeneratedPasswordDto(val password: String)

@Serializable
internal data class CatalogEntryDto(
    val id: String,
    val type: String,
    val name: String,
    val websiteUrl: String,
    val note: String,
    val iconPngBase64: String? = null,
    val iconDataUrl: String? = null,
    val iconWidth: Int = 0,
    val iconHeight: Int = 0,
    val isBuiltin: Boolean,
    val isModified: Boolean,
)

@Serializable
internal data class CatalogListResponseDto(
    val entries: List<CatalogEntryDto>,
)

@Serializable
internal data class SaveCatalogRequestDto(
    val type: String,
    val name: String,
    val websiteUrl: String = "",
    val note: String = "",
    val iconAssetId: String? = null,
    val newIcon: IconInputDto? = null,
    val removeIcon: Boolean = false,
    val isBuiltin: Boolean = false,
)

@Serializable
internal data class ExportRequestDto(
    val scope: String,
    val selectedIds: List<String>,
    val currentWorkspaceId: String? = null,
    val password: String? = null,
)

@Serializable
internal data class BackupCompanySummaryDto(
    val id: String,
    val name: String,
)

@Serializable
internal data class BackupWorkspaceSummaryDto(
    val id: String,
    val name: String,
    val companyCount: Int,
    val appCount: Int,
    val accountCount: Int,
    val secretItemCount: Int,
    val companies: List<BackupCompanySummaryDto>,
)

@Serializable
internal data class ImportInspectResponseDto(
    val importSessionId: String,
    val encrypted: Boolean,
    val decoded: Boolean,
    val scope: String? = null,
    val protection: String? = null,
    val workspaces: List<BackupWorkspaceSummaryDto> = emptyList(),
)

@Serializable
internal data class ImportDecryptRequestDto(
    val importSessionId: String,
    val password: String,
)

@Serializable
internal data class ImportCommitRequestDto(
    val importSessionId: String,
    val replaceMode: Boolean = false,
    val targetWorkspaceId: String? = null,
    val replaceTargets: Map<String, String> = emptyMap(),
    val appTargets: Map<String, String> = emptyMap(),
    val newCompanyNames: Map<String, String> = emptyMap(),
)

@Serializable
internal data class ImportCommitResponseDto(
    val ok: Boolean,
    val affectedWorkspaceIds: List<String>,
)

@Serializable
internal data class OkResponseDto(val ok: Boolean)

@Serializable
internal data class OkWithWorkspaceResponseDto(
    val ok: Boolean,
    val currentWorkspaceId: String,
)
