import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { api, setOnUnauthorized, setToken, subscribeEvents } from '../api/client'
import { copyToClipboard } from '../utils/clipboard'
import type {
  AccountDetailDto,
  AccountSummaryDto,
  AppDto,
  CatalogEntryDto,
  CompanyDto,
  GeneratorPresetDto,
  GeneratorSelectionDto,
  SearchResultDto,
  SecretItemDto,
  WorkspaceDto,
} from '../api/types'

export interface ToastMessage {
  id: number
  text: string
  isError: boolean
}

export const useVaultStore = defineStore('vault', () => {
  const authenticated = ref(false)
  const logoutReason = ref<string | null>(null)
  const loading = ref(false)
  const darkMode = ref(window.matchMedia?.('(prefers-color-scheme: dark)').matches ?? false)

  const workspaces = ref<WorkspaceDto[]>([])
  const currentWorkspaceId = ref<string | null>(null)
  const transferLocked = ref(false)

  const companies = ref<CompanyDto[]>([])
  const expandedCompanyIds = ref<Set<string>>(new Set())
  const selectedCompanyId = ref<string | null>(null)
  const selectedAppId = ref<string | null>(null)

  const accounts = ref<AccountSummaryDto[]>([])
  const selectedAccountId = ref<string | null>(null)
  const accountDetail = ref<AccountDetailDto | null>(null)
  const secretItems = ref<SecretItemDto[]>([])
  const highlightedSecretId = ref<string | null>(null)

  const searchQuery = ref('')
  const searchResults = ref<SearchResultDto[]>([])

  const generatorPresets = ref<GeneratorPresetDto[]>([])
  const defaultGenerator = ref<GeneratorSelectionDto>({ kind: 'BUILTIN', id: 'standard' })
  const catalogEntries = ref<CatalogEntryDto[]>([])

  const toasts = ref<ToastMessage[]>([])
  let toastSeq = 0
  let unsubscribeSse: (() => void) | null = null
  let syncTimer: number | null = null

  const currentWorkspace = computed(
    () => workspaces.value.find((w) => w.id === currentWorkspaceId.value) ?? null,
  )
  const selectedCompany = computed(
    () => companies.value.find((c) => c.id === selectedCompanyId.value) ?? null,
  )
  const selectedApp = computed<AppDto | null>(() => {
    for (const c of companies.value) {
      const found = c.apps.find((a) => a.id === selectedAppId.value)
      if (found) return found
    }
    return null
  })
  const allApps = computed<AppDto[]>(() => companies.value.flatMap((c) => c.apps))

  function applyTheme() {
    document.documentElement.setAttribute('data-theme', darkMode.value ? 'dark' : 'light')
  }
  applyTheme()

  function toggleTheme() {
    darkMode.value = !darkMode.value
    applyTheme()
  }

  function showToast(text: string, isError = false) {
    const id = ++toastSeq
    toasts.value.push({ id, text, isError })
    window.setTimeout(() => {
      toasts.value = toasts.value.filter((t) => t.id !== id)
    }, 3200)
  }

  async function copyText(label: string, value: string, sensitive = false) {
    const copied = await copyToClipboard(value, sensitive)
    if (copied) {
      showToast(sensitive ? `已复制${label}，60 秒后自动清除` : `已复制${label}`)
    } else {
      showToast('浏览器拒绝剪贴板访问，请手动复制', true)
    }
  }

  function clearSessionState(reason?: string) {
    unsubscribeSse?.()
    unsubscribeSse = null
    setToken(null)
    authenticated.value = false
    logoutReason.value = reason ?? null
    workspaces.value = []
    currentWorkspaceId.value = null
    companies.value = []
    expandedCompanyIds.value = new Set()
    selectedCompanyId.value = null
    selectedAppId.value = null
    accounts.value = []
    selectedAccountId.value = null
    accountDetail.value = null
    secretItems.value = []
    highlightedSecretId.value = null
    searchQuery.value = ''
    searchResults.value = []
    generatorPresets.value = []
    catalogEntries.value = []
  }

  setOnUnauthorized((reason) => {
    clearSessionState(reason)
  })

  async function login(passcode: string) {
    logoutReason.value = null
    await api.login(passcode)
    authenticated.value = true
    await loadAll()
    startSse()
  }

  async function logout() {
    await api.logout()
    clearSessionState('已退出登录')
  }

  function startSse() {
    unsubscribeSse?.()
    unsubscribeSse = subscribeEvents({
      onVaultChanged: () => {
        if (syncTimer) window.clearTimeout(syncTimer)
        syncTimer = window.setTimeout(() => {
          refreshSilently()
        }, 180)
      },
      onRevoked: (reason) => {
        clearSessionState(reason)
      },
    })
  }

  async function loadAll() {
    loading.value = true
    try {
      const wsRes = await api.listWorkspaces()
      workspaces.value = wsRes.workspaces
      transferLocked.value = wsRes.transferLocked
      const wid =
        wsRes.currentWorkspaceId && wsRes.workspaces.some((w) => w.id === wsRes.currentWorkspaceId)
          ? wsRes.currentWorkspaceId
          : (wsRes.workspaces[0]?.id ?? null)
      currentWorkspaceId.value = wid
      if (wid) {
        await loadWorkspaceData(wid)
      }
    } finally {
      loading.value = false
    }
  }

  async function refreshSilently() {
    if (!authenticated.value) return
    try {
      const wsRes = await api.listWorkspaces()
      workspaces.value = wsRes.workspaces
      transferLocked.value = wsRes.transferLocked
      const wid =
        currentWorkspaceId.value && wsRes.workspaces.some((w) => w.id === currentWorkspaceId.value)
          ? currentWorkspaceId.value
          : (wsRes.currentWorkspaceId ?? wsRes.workspaces[0]?.id ?? null)
      const switched = wid !== currentWorkspaceId.value
      currentWorkspaceId.value = wid
      if (!wid) return
      if (switched) {
        resetSelection()
      }
      await loadWorkspaceData(wid, !switched)
      if (searchQuery.value.trim()) {
        await runSearch(searchQuery.value)
      }
    } catch {
      // Unauthorized is already handled globally.
    }
  }

  function resetSelection() {
    selectedCompanyId.value = null
    selectedAppId.value = null
    accounts.value = []
    selectedAccountId.value = null
    accountDetail.value = null
    secretItems.value = []
    highlightedSecretId.value = null
  }

  async function loadWorkspaceData(wid: string, preserveSelection = false) {
    const [tree, gen, cat] = await Promise.all([
      api.listCompaniesTree(wid),
      api.getGeneratorConfig(wid),
      api.listCatalog(wid),
    ])
    companies.value = tree.companies
    generatorPresets.value = gen.presets
    defaultGenerator.value = gen.defaultSelection
    catalogEntries.value = cat.entries

    // Auto-expand first company if none expanded
    if (expandedCompanyIds.value.size === 0 && companies.value.length > 0) {
      expandedCompanyIds.value = new Set([companies.value[0].id])
    }

    if (preserveSelection && selectedAppId.value) {
      const appStillExists = companies.value.some((c) => c.apps.some((a) => a.id === selectedAppId.value))
      if (appStillExists) {
        await loadAccounts(selectedAppId.value, true)
      } else {
        selectedAppId.value = null
        accounts.value = []
        selectedAccountId.value = null
        accountDetail.value = null
        secretItems.value = []
      }
    } else if (!preserveSelection && companies.value.length > 0) {
      const firstCompany = companies.value[0]
      selectedCompanyId.value = firstCompany.id
      expandedCompanyIds.value.add(firstCompany.id)
      if (firstCompany.apps.length > 0) {
        await selectApp(firstCompany.id, firstCompany.apps[0].id)
      } else {
        selectedAppId.value = null
        accounts.value = []
        selectedAccountId.value = null
        accountDetail.value = null
        secretItems.value = []
      }
    }
  }

  async function switchWorkspace(wid: string) {
    if (wid === currentWorkspaceId.value) return
    loading.value = true
    try {
      await api.selectWorkspace(wid)
      currentWorkspaceId.value = wid
      searchQuery.value = ''
      searchResults.value = []
      expandedCompanyIds.value = new Set()
      resetSelection()
      await loadWorkspaceData(wid, false)
    } catch (err: any) {
      // Restore the select element back to the real current workspace.
      showToast(err?.message || '切换工作空间失败', true)
      throw err
    } finally {
      loading.value = false
    }
  }

  function toggleExpandCompany(cid: string) {
    const next = new Set(expandedCompanyIds.value)
    if (next.has(cid)) next.delete(cid)
    else next.add(cid)
    expandedCompanyIds.value = next
    selectedCompanyId.value = cid
  }

  async function selectApp(companyId: string, appId: string) {
    selectedCompanyId.value = companyId
    selectedAppId.value = appId
    expandedCompanyIds.value = new Set([...expandedCompanyIds.value, companyId])
    highlightedSecretId.value = null
    await loadAccounts(appId, false)
  }

  async function loadAccounts(appId: string, preserveAccount: boolean) {
    const wid = currentWorkspaceId.value
    if (!wid) return
    const res = await api.listAccounts(wid, appId)
    accounts.value = res.accounts
    if (preserveAccount && selectedAccountId.value && accounts.value.some((a) => a.id === selectedAccountId.value)) {
      await loadAccountDetail(selectedAccountId.value)
    } else if (!preserveAccount) {
      if (accounts.value.length > 0) {
        await loadAccountDetail(accounts.value[0].id)
      } else {
        selectedAccountId.value = null
        accountDetail.value = null
        secretItems.value = []
      }
    } else {
      selectedAccountId.value = null
      accountDetail.value = null
      secretItems.value = []
    }
  }

  async function loadAccountDetail(accountId: string, highlightSecret: string | null = null) {
    const wid = currentWorkspaceId.value
    if (!wid) return
    selectedAccountId.value = accountId
    highlightedSecretId.value = highlightSecret
    const detail = await api.getAccountDetail(wid, accountId)
    accountDetail.value = detail.account
    secretItems.value = detail.secretItems
  }

  async function runSearch(q: string) {
    searchQuery.value = q
    const wid = currentWorkspaceId.value
    if (!wid || !q.trim()) {
      searchResults.value = []
      return
    }
    const res = await api.search(wid, q.trim())
    if (searchQuery.value === q) {
      searchResults.value = res.results
    }
  }

  async function openSearchResult(item: SearchResultDto) {
    if (item.companyId) {
      selectedCompanyId.value = item.companyId
      expandedCompanyIds.value = new Set([...expandedCompanyIds.value, item.companyId])
    }
    if (item.type === 'COMPANY' && item.companyId) {
      const company = companies.value.find((c) => c.id === item.companyId)
      if (company && company.apps.length > 0) {
        await selectApp(company.id, company.apps[0].id)
      }
      return
    }
    if (item.type === 'APP' && item.companyId && item.appId) {
      await selectApp(item.companyId, item.appId)
      return
    }
    if ((item.type === 'ACCOUNT' || item.type === 'SECRET_ITEM') && item.companyId && item.appId && item.accountId) {
      selectedCompanyId.value = item.companyId
      selectedAppId.value = item.appId
      expandedCompanyIds.value = new Set([...expandedCompanyIds.value, item.companyId])
      const wid = currentWorkspaceId.value
      if (wid) {
        const res = await api.listAccounts(wid, item.appId)
        accounts.value = res.accounts
        await loadAccountDetail(item.accountId, item.type === 'SECRET_ITEM' ? item.id : null)
      }
    }
  }

  return {
    authenticated,
    logoutReason,
    loading,
    darkMode,
    workspaces,
    currentWorkspaceId,
    currentWorkspace,
    transferLocked,
    companies,
    allApps,
    expandedCompanyIds,
    selectedCompanyId,
    selectedCompany,
    selectedAppId,
    selectedApp,
    accounts,
    selectedAccountId,
    accountDetail,
    secretItems,
    highlightedSecretId,
    searchQuery,
    searchResults,
    generatorPresets,
    defaultGenerator,
    catalogEntries,
    toasts,
    toggleTheme,
    showToast,
    copyText,
    login,
    logout,
    loadAll,
    refreshSilently,
    switchWorkspace,
    toggleExpandCompany,
    selectApp,
    loadAccounts,
    loadAccountDetail,
    runSearch,
    openSearchResult,
  }
})
