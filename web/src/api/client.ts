import type {
  AccountDetailDto,
  AccountDetailResponse,
  AccountSummaryDto,
  AllAppsResponse,
  AppDto,
  CatalogEntryDto,
  CatalogType,
  CompaniesTreeResponse,
  CompanyDto,
  GeneratorConfigResponse,
  GeneratorPresetDto,
  GeneratorSelectionDto,
  IconInputDto,
  ImportInspectResponse,
  NormalizedIconDto,
  PasswordRulesDto,
  SearchResultDto,
  SecretItemDto,
  WebsiteIconCandidateDto,
  WorkspaceDto,
  WorkspacesResponse,
} from './types'

// Session token is kept strictly in memory: refresh / close tab clears it automatically.
let sessionToken: string | null = null
let onUnauthorizedCallback: ((reason?: string) => void) | null = null

export class ApiError extends Error {
  status: number
  remainingAttempts?: number
  passcodeRotated?: boolean

  constructor(status: number, message: string, remainingAttempts?: number, passcodeRotated?: boolean) {
    super(message)
    this.status = status
    this.remainingAttempts = remainingAttempts
    this.passcodeRotated = passcodeRotated
  }
}

export function setOnUnauthorized(cb: (reason?: string) => void) {
  onUnauthorizedCallback = cb
}

export function getToken(): string | null {
  return sessionToken
}

export function setToken(token: string | null) {
  sessionToken = token
}

async function requestJson<T>(
  method: string,
  url: string,
  body?: unknown,
  opts: { auth?: boolean } = { auth: true },
): Promise<T> {
  const headers: Record<string, string> = {}
  if (opts.auth !== false && sessionToken) {
    headers['Authorization'] = `Bearer ${sessionToken}`
  }
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }
  const resp = await fetch(url, {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
    cache: 'no-store',
  })
  const text = await resp.text()
  const parsed = text ? safeJsonParse(text) : null
  if (!resp.ok) {
    if (resp.status === 401 && opts.auth !== false) {
      sessionToken = null
      onUnauthorizedCallback?.('会话已失效或被其他设备顶掉，请重新输入访问密码')
    }
    throw new ApiError(
      resp.status,
      parsed?.error || `请求失败 (${resp.status})`,
      parsed?.remainingAttempts,
      parsed?.passcodeRotated,
    )
  }
  return parsed as T
}

async function requestBinaryUpload<T>(url: string, data: ArrayBuffer | Uint8Array): Promise<T> {
  const headers: Record<string, string> = {
    'Content-Type': 'application/octet-stream',
  }
  if (sessionToken) {
    headers['Authorization'] = `Bearer ${sessionToken}`
  }
  const resp = await fetch(url, {
    method: 'POST',
    headers,
    body: data as BodyInit,
    cache: 'no-store',
  })
  const text = await resp.text()
  const parsed = text ? safeJsonParse(text) : null
  if (!resp.ok) {
    if (resp.status === 401) {
      sessionToken = null
      onUnauthorizedCallback?.('会话已失效，请重新登录')
    }
    throw new ApiError(resp.status, parsed?.error || `上传失败 (${resp.status})`)
  }
  return parsed as T
}

function safeJsonParse(text: string): any {
  try {
    return JSON.parse(text)
  } catch {
    return null
  }
}

export const api = {
  // Auth
  async login(passcode: string): Promise<{ token: string; sessionId: string }> {
    const res = await requestJson<{ token: string; sessionId: string }>(
      'POST',
      '/api/auth/login',
      { passcode },
      { auth: false },
    )
    sessionToken = res.token
    return res
  },

  async logout(): Promise<void> {
    if (sessionToken) {
      await requestJson('POST', '/api/auth/logout').catch(() => {})
    }
    sessionToken = null
  },

  // Workspaces
  listWorkspaces: () => requestJson<WorkspacesResponse>('GET', '/api/workspaces'),
  createWorkspace: (name: string) => requestJson<WorkspaceDto>('POST', '/api/workspaces', { name }),
  renameWorkspace: (id: string, name: string) => requestJson('PUT', `/api/workspaces/${enc(id)}`, { name }),
  deleteWorkspace: (id: string) => requestJson('DELETE', `/api/workspaces/${enc(id)}`),
  selectWorkspace: (id: string) => requestJson('POST', `/api/workspaces/${enc(id)}/select`),

  // Companies & Apps
  listCompaniesTree: (wid: string) =>
    requestJson<CompaniesTreeResponse>('GET', `/api/workspaces/${enc(wid)}/companies`),
  listAllApps: (wid: string) => requestJson<AllAppsResponse>('GET', `/api/workspaces/${enc(wid)}/apps`),
  saveCompany: (
    wid: string,
    id: string | null,
    payload: {
      name: string
      websiteUrl: string
      note: string
      newIcon?: IconInputDto | null
      removeIcon?: boolean
    },
  ) =>
    id
      ? requestJson<CompanyDto>('PUT', `/api/workspaces/${enc(wid)}/companies/${enc(id)}`, payload)
      : requestJson<CompanyDto>('POST', `/api/workspaces/${enc(wid)}/companies`, payload),
  deleteCompany: (wid: string, id: string) =>
    requestJson('DELETE', `/api/workspaces/${enc(wid)}/companies/${enc(id)}`),
  moveCompanyOrder: (wid: string, id: string, offset: number) =>
    requestJson('POST', `/api/workspaces/${enc(wid)}/companies/${enc(id)}/move-order`, { offset }),

  saveApp: (
    wid: string,
    companyId: string,
    appId: string | null,
    payload: {
      name: string
      websiteUrl: string
      note: string
      newIcon?: IconInputDto | null
      removeIcon?: boolean
    },
  ) =>
    appId
      ? requestJson<AppDto>('PUT', `/api/workspaces/${enc(wid)}/apps/${enc(appId)}`, {
          ...payload,
          companyId,
        })
      : requestJson<AppDto>('POST', `/api/workspaces/${enc(wid)}/companies/${enc(companyId)}/apps`, payload),
  moveAppOrder: (wid: string, appId: string, offset: number) =>
    requestJson('POST', `/api/workspaces/${enc(wid)}/apps/${enc(appId)}/move-order`, { offset }),
  moveApp: (wid: string, appId: string, targetCompanyId: string) =>
    requestJson('POST', `/api/workspaces/${enc(wid)}/apps/${enc(appId)}/move`, { targetCompanyId }),
  getAppDeletionCounts: (wid: string, appId: string) =>
    requestJson<{ accountCount: number; secretItemCount: number }>(
      'GET',
      `/api/workspaces/${enc(wid)}/apps/${enc(appId)}/deletion-counts`,
    ),
  deleteApp: (wid: string, appId: string, counts: { accountCount: number; secretItemCount: number }) =>
    requestJson(
      'DELETE',
      `/api/workspaces/${enc(wid)}/apps/${enc(appId)}?accountCount=${counts.accountCount}&secretItemCount=${counts.secretItemCount}`,
    ),

  // Accounts & Secrets
  listAccounts: (wid: string, appId: string) =>
    requestJson<{ accounts: AccountSummaryDto[] }>(
      'GET',
      `/api/workspaces/${enc(wid)}/apps/${enc(appId)}/accounts`,
    ),
  getAccountDetail: (wid: string, accountId: string) =>
    requestJson<AccountDetailResponse>('GET', `/api/workspaces/${enc(wid)}/accounts/${enc(accountId)}`),
  saveAccount: (
    wid: string,
    appId: string,
    accountId: string | null,
    payload: { name: string; login: string; password: string; note: string },
  ) =>
    accountId
      ? requestJson<AccountDetailDto>('PUT', `/api/workspaces/${enc(wid)}/accounts/${enc(accountId)}`, {
          ...payload,
          appId,
        })
      : requestJson<AccountDetailDto>('POST', `/api/workspaces/${enc(wid)}/apps/${enc(appId)}/accounts`, payload),
  moveAccountOrder: (wid: string, accountId: string, offset: number) =>
    requestJson('POST', `/api/workspaces/${enc(wid)}/accounts/${enc(accountId)}/move-order`, { offset }),
  moveAccount: (wid: string, accountId: string, targetAppId: string) =>
    requestJson('POST', `/api/workspaces/${enc(wid)}/accounts/${enc(accountId)}/move`, { targetAppId }),
  getAccountDeletionCounts: (wid: string, accountId: string) =>
    requestJson<{ secretItemCount: number }>(
      'GET',
      `/api/workspaces/${enc(wid)}/accounts/${enc(accountId)}/deletion-counts`,
    ),
  deleteAccount: (wid: string, accountId: string, secretItemCount: number) =>
    requestJson(
      'DELETE',
      `/api/workspaces/${enc(wid)}/accounts/${enc(accountId)}?secretItemCount=${secretItemCount}`,
    ),

  saveSecret: (
    wid: string,
    accountId: string,
    secretId: string | null,
    payload: { name: string; password: string; note: string },
  ) =>
    secretId
      ? requestJson<SecretItemDto>(
          'PUT',
          `/api/workspaces/${enc(wid)}/accounts/${enc(accountId)}/secrets/${enc(secretId)}`,
          payload,
        )
      : requestJson<SecretItemDto>(
          'POST',
          `/api/workspaces/${enc(wid)}/accounts/${enc(accountId)}/secrets`,
          payload,
        ),
  deleteSecret: (wid: string, accountId: string, secretId: string) =>
    requestJson('DELETE', `/api/workspaces/${enc(wid)}/accounts/${enc(accountId)}/secrets/${enc(secretId)}`),
  moveSecretOrder: (wid: string, accountId: string, secretId: string, offset: number) =>
    requestJson(
      'POST',
      `/api/workspaces/${enc(wid)}/accounts/${enc(accountId)}/secrets/${enc(secretId)}/move-order`,
      { offset },
    ),

  // Search
  search: (wid: string, query: string) =>
    requestJson<{ query: string; results: SearchResultDto[] }>(
      'GET',
      `/api/workspaces/${enc(wid)}/search?q=${encodeURIComponent(query)}`,
    ),

  // Icons
  normalizeIcon: (bytes: ArrayBuffer) => requestBinaryUpload<NormalizedIconDto>('/api/icons/normalize', bytes),
  fetchWebsiteIcons: (websiteUrl: string, allowHttp: boolean) =>
    requestJson<{ candidates: WebsiteIconCandidateDto[] }>('POST', '/api/icons/fetch-website', {
      websiteUrl,
      allowHttp,
    }),

  // Generator
  getGeneratorConfig: (wid: string) =>
    requestJson<GeneratorConfigResponse>('GET', `/api/workspaces/${enc(wid)}/generator`),
  generatePassword: (rules: PasswordRulesDto) =>
    requestJson<{ password: string }>('POST', '/api/generator/generate', rules),
  saveGeneratorPreset: (wid: string, id: string | null, name: string, rules: PasswordRulesDto) =>
    id
      ? requestJson<GeneratorPresetDto>('PUT', `/api/workspaces/${enc(wid)}/generator/presets/${enc(id)}`, {
          name,
          rules,
        })
      : requestJson<GeneratorPresetDto>('POST', `/api/workspaces/${enc(wid)}/generator/presets`, { name, rules }),
  deleteGeneratorPreset: (wid: string, id: string) =>
    requestJson('DELETE', `/api/workspaces/${enc(wid)}/generator/presets/${enc(id)}`),
  setDefaultGenerator: (wid: string, selection: GeneratorSelectionDto) =>
    requestJson('PUT', `/api/workspaces/${enc(wid)}/generator/default`, selection),

  // Catalog
  listCatalog: (wid: string) =>
    requestJson<{ entries: CatalogEntryDto[] }>('GET', `/api/workspaces/${enc(wid)}/catalog`),
  saveCatalog: (
    wid: string,
    id: string | null,
    payload: {
      type: CatalogType
      name: string
      websiteUrl: string
      note: string
      iconAssetId?: string | null
      newIcon?: IconInputDto | null
      removeIcon?: boolean
      isBuiltin?: boolean
    },
  ) =>
    id
      ? requestJson('PUT', `/api/workspaces/${enc(wid)}/catalog/${enc(id)}`, payload)
      : requestJson('POST', `/api/workspaces/${enc(wid)}/catalog`, payload),
  deleteCatalog: (wid: string, id: string) =>
    requestJson('DELETE', `/api/workspaces/${enc(wid)}/catalog/${enc(id)}`),
  restoreBuiltinCatalog: (wid: string, builtinId: string) =>
    requestJson('POST', `/api/workspaces/${enc(wid)}/catalog/${enc(builtinId)}/restore`),

  // Backup Export / Import
  async exportBackup(payload: {
    scope: 'WORKSPACES' | 'COMPANIES' | 'APPS'
    selectedIds: string[]
    currentWorkspaceId: string | null
    password: string | null
  }): Promise<{ blob: Blob; filename: string }> {
    const headers: Record<string, string> = { 'Content-Type': 'application/json' }
    if (sessionToken) headers['Authorization'] = `Bearer ${sessionToken}`
    const resp = await fetch('/api/transfer/export', {
      method: 'POST',
      headers,
      body: JSON.stringify(payload),
      cache: 'no-store',
    })
    if (!resp.ok) {
      const text = await resp.text()
      const parsed = safeJsonParse(text)
      if (resp.status === 401) {
        sessionToken = null
        onUnauthorizedCallback?.('会话已失效，请重新登录')
      }
      throw new ApiError(resp.status, parsed?.error || `导出失败 (${resp.status})`)
    }
    const filename = resp.headers.get('X-Export-Filename') || 'keybook-backup.pmbackup'
    const blob = await resp.blob()
    return { blob, filename }
  },

  inspectBackup: (bytes: ArrayBuffer) =>
    requestBinaryUpload<ImportInspectResponse>('/api/transfer/inspect', bytes),
  decryptBackup: (importSessionId: string, password: string) =>
    requestJson<ImportInspectResponse>('POST', '/api/transfer/decrypt', { importSessionId, password }),
  commitImport: (payload: {
    importSessionId: string
    replaceMode: boolean
    targetWorkspaceId: string | null
    replaceTargets: Record<string, string>
    appTargets: Record<string, string>
    newCompanyNames: Record<string, string>
  }) => requestJson<{ ok: boolean; affectedWorkspaceIds: string[] }>('POST', '/api/transfer/import', payload),
}

export function subscribeEvents(handlers: {
  onVaultChanged: () => void
  onRevoked: (reason: string) => void
}): () => void {
  if (!sessionToken) return () => {}
  const source = new EventSource(`/api/events?token=${encodeURIComponent(sessionToken)}`)
  source.addEventListener('vault_changed', () => {
    handlers.onVaultChanged()
  })
  source.addEventListener('session_revoked', (event: MessageEvent) => {
    const data = safeJsonParse(event.data)
    source.close()
    sessionToken = null
    const reason =
      data?.reason === 'replaced'
        ? '另一台设备已登录，当前会话已退出'
        : data?.reason === 'kicked'
          ? '手机端已断开当前连接'
          : '手机端已关闭局域网访问'
    handlers.onRevoked(reason)
  })
  return () => {
    source.close()
  }
}

function enc(value: string): string {
  return encodeURIComponent(value)
}
