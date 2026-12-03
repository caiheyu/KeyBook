export interface WorkspaceDto {
  id: string
  name: string
  createdAt: number
  companyCount: number
  accountCount: number
}

export interface WorkspacesResponse {
  currentWorkspaceId: string | null
  transferLocked: boolean
  workspaces: WorkspaceDto[]
}

export interface AppDto {
  id: string
  workspaceId: string
  companyId: string
  name: string
  note: string
  websiteUrl: string
  iconAssetId: string | null
  iconDataUrl: string | null
  order: number
  accountCount: number
  createdAt: number
  updatedAt: number
}

export interface CompanyDto {
  id: string
  workspaceId: string
  name: string
  note: string
  websiteUrl: string
  iconAssetId: string | null
  iconDataUrl: string | null
  order: number
  appCount: number
  apps: AppDto[]
  createdAt: number
  updatedAt: number
}

export interface CompaniesTreeResponse {
  workspaceId: string
  companies: CompanyDto[]
}

export interface AllAppsResponse {
  workspaceId: string
  apps: AppDto[]
}

export interface IconInputDto {
  pngBase64: string
  width: number
  height: number
}

export interface AccountSummaryDto {
  id: string
  workspaceId: string
  appId: string
  name: string
  login: string
  order: number
}

export interface SecretItemDto {
  id: string
  workspaceId: string
  accountId: string
  name: string
  password: string
  note: string
  order: number
  createdAt: number
  updatedAt: number
}

export interface AccountDetailDto {
  id: string
  workspaceId: string
  appId: string
  name: string
  login: string
  password: string
  note: string
  order: number
  createdAt: number
  updatedAt: number
}

export interface AccountDetailResponse {
  account: AccountDetailDto
  secretItems: SecretItemDto[]
}

export type SearchResultType = 'COMPANY' | 'APP' | 'ACCOUNT' | 'SECRET_ITEM'

export interface SearchResultDto {
  type: SearchResultType
  id: string
  title: string
  subtitle: string
  companyId: string | null
  appId: string | null
  accountId: string | null
}

export interface NormalizedIconDto {
  pngBase64: string
  dataUrl: string
  width: number
  height: number
}

export interface WebsiteIconCandidateDto {
  source: string
  pngBase64: string
  dataUrl: string
  width: number
  height: number
}

export interface PasswordRulesDto {
  length: number
  lower: boolean
  upper: boolean
  digits: boolean
  symbols: boolean
  symbolChars: string
  excludeAmbiguous: boolean
  guaranteeEachCategory: boolean
}

export interface GeneratorPresetDto {
  id: string
  name: string
  builtin: boolean
  rules: PasswordRulesDto
}

export interface GeneratorSelectionDto {
  kind: 'BUILTIN' | 'CUSTOM'
  id: string
}

export interface GeneratorConfigResponse {
  defaultSelection: GeneratorSelectionDto
  presets: GeneratorPresetDto[]
}

export type CatalogType = 'COMPANY' | 'APP'

export interface CatalogEntryDto {
  id: string
  type: CatalogType
  name: string
  websiteUrl: string
  note: string
  iconPngBase64: string | null
  iconDataUrl: string | null
  iconWidth: number
  iconHeight: number
  isBuiltin: boolean
  isModified: boolean
}

export interface BackupCompanySummaryDto {
  id: string
  name: string
}

export interface BackupWorkspaceSummaryDto {
  id: string
  name: string
  companyCount: number
  appCount: number
  accountCount: number
  secretItemCount: number
  companies: BackupCompanySummaryDto[]
}

export interface ImportInspectResponse {
  importSessionId: string
  encrypted: boolean
  decoded: boolean
  scope: 'WORKSPACES' | 'COMPANIES' | 'APPS' | null
  protection: 'NONE' | 'AES_256_GCM' | null
  workspaces: BackupWorkspaceSummaryDto[]
}
