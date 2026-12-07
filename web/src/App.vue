<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { api } from './api/client'
import type { AppDto, CompanyDto, IconInputDto, SecretItemDto } from './api/types'
import AccountFormModal from './components/AccountFormModal.vue'
import CatalogModal from './components/CatalogModal.vue'
import GeneratorModal from './components/GeneratorModal.vue'
import LoginView from './components/LoginView.vue'
import ModalFrame from './components/ModalFrame.vue'
import MoveModal from './components/MoveModal.vue'
import NameAvatar from './components/NameAvatar.vue'
import RecordFormModal from './components/RecordFormModal.vue'
import TransferModal from './components/TransferModal.vue'
import WorkspaceModal from './components/WorkspaceModal.vue'
import { useVaultStore } from './stores/vault'

const store = useVaultStore()

// Local UI state
const DEFAULT_LEFT_WIDTH = 320
const DEFAULT_MIDDLE_WIDTH = 310
const leftPaneWidth = ref(DEFAULT_LEFT_WIDTH)
const middlePaneWidth = ref(DEFAULT_MIDDLE_WIDTH)
const draggingDivider = ref<'left' | 'middle' | null>(null)

type TreeMenuState =
  | { kind: 'company'; company: CompanyDto; x: number; y: number }
  | { kind: 'app'; app: AppDto; x: number; y: number }
const treeMenu = ref<TreeMenuState | null>(null)

const treeSorting = ref(false)
const accountSorting = ref(false)
const secretSorting = ref(false)
const showAccountPassword = ref(false)
const visibleSecretIds = ref<Set<string>>(new Set())

let resizeStartX = 0
let resizeStartWidth = 0

function startResize(which: 'left' | 'middle', event: MouseEvent) {
  event.preventDefault()
  closeTreeMenu()
  draggingDivider.value = which
  resizeStartX = event.clientX
  resizeStartWidth = which === 'left' ? leftPaneWidth.value : middlePaneWidth.value
  document.body.style.cursor = 'col-resize'
  document.body.style.userSelect = 'none'
  window.addEventListener('mousemove', onResizeMove)
  window.addEventListener('mouseup', stopResize)
}

function onResizeMove(event: MouseEvent) {
  const delta = event.clientX - resizeStartX
  const maxRightReserve = 300
  if (draggingDivider.value === 'left') {
    const maxByWindow = Math.max(240, window.innerWidth - middlePaneWidth.value - maxRightReserve)
    const upper = Math.min(560, maxByWindow)
    leftPaneWidth.value = Math.min(upper, Math.max(240, resizeStartWidth + delta))
  } else if (draggingDivider.value === 'middle') {
    const maxByWindow = Math.max(240, window.innerWidth - leftPaneWidth.value - maxRightReserve)
    const upper = Math.min(520, maxByWindow)
    middlePaneWidth.value = Math.min(upper, Math.max(240, resizeStartWidth + delta))
  }
}

function stopResize() {
  draggingDivider.value = null
  document.body.style.cursor = ''
  document.body.style.userSelect = ''
  window.removeEventListener('mousemove', onResizeMove)
  window.removeEventListener('mouseup', stopResize)
}

function resetPaneWidth(which: 'left' | 'middle') {
  if (which === 'left') leftPaneWidth.value = DEFAULT_LEFT_WIDTH
  else middlePaneWidth.value = DEFAULT_MIDDLE_WIDTH
}

function computeMenuPos(event: MouseEvent, itemCount: number, fromContextMenu: boolean) {
  const menuWidth = 176
  const estimatedHeight = itemCount * 36 + 22
  if (fromContextMenu) {
    const x = Math.max(8, Math.min(event.clientX, window.innerWidth - menuWidth - 8))
    const y =
      event.clientY + estimatedHeight > window.innerHeight - 10
        ? Math.max(8, event.clientY - estimatedHeight)
        : event.clientY
    return { x, y }
  }
  const rect = (event.currentTarget as HTMLElement).getBoundingClientRect()
  const x = Math.max(8, Math.min(rect.right - menuWidth, window.innerWidth - menuWidth - 8))
  const y =
    rect.bottom + 4 + estimatedHeight > window.innerHeight - 10
      ? Math.max(8, rect.top - estimatedHeight - 4)
      : rect.bottom + 4
  return { x, y }
}

function openCompanyMenu(company: CompanyDto, event: MouseEvent, fromContextMenu = false) {
  if (
    !fromContextMenu &&
    treeMenu.value?.kind === 'company' &&
    treeMenu.value.company.id === company.id
  ) {
    treeMenu.value = null
    return
  }
  const { x, y } = computeMenuPos(event, 4, fromContextMenu)
  treeMenu.value = { kind: 'company', company, x, y }
}

function openAppMenu(app: AppDto, event: MouseEvent, fromContextMenu = false) {
  if (!fromContextMenu && treeMenu.value?.kind === 'app' && treeMenu.value.app.id === app.id) {
    treeMenu.value = null
    return
  }
  const itemCount = store.companies.length > 1 ? 5 : 4
  const { x, y } = computeMenuPos(event, itemCount, fromContextMenu)
  treeMenu.value = { kind: 'app', app, x, y }
}

function closeTreeMenu() {
  treeMenu.value = null
}

function onCompanyMenuAction(fn: (company: CompanyDto) => void) {
  const menu = treeMenu.value
  closeTreeMenu()
  if (menu?.kind === 'company') fn(menu.company)
}

function onAppMenuAction(fn: (app: AppDto) => void) {
  const menu = treeMenu.value
  closeTreeMenu()
  if (menu?.kind === 'app') fn(menu.app)
}

function onGlobalKeyDown(event: KeyboardEvent) {
  if (event.key === 'Escape' && treeMenu.value) {
    closeTreeMenu()
  }
}

onMounted(() => {
  window.addEventListener('click', closeTreeMenu)
  window.addEventListener('keydown', onGlobalKeyDown)
})

onBeforeUnmount(() => {
  stopResize()
  window.removeEventListener('click', closeTreeMenu)
  window.removeEventListener('keydown', onGlobalKeyDown)
})

// Modals
const generatorOpen = ref(false)
const catalogOpen = ref(false)
const workspaceOpen = ref(false)
const transferModal = ref<{ tab: 'export' | 'import'; appId: string | null } | null>(null)

const recordModal = ref<{
  mode: 'company' | 'app' | 'catalog'
  title: string
  catalogType: 'COMPANY' | 'APP'
  targetId: string | null
  parentCompanyId: string | null
  initialName: string
  initialWebsite: string
  initialNote: string
  initialIconAssetId: string | null
  initialIconDataUrl: string | null
  initialNewIcon: IconInputDto | null
  showTemplatePicker: boolean
} | null>(null)

const accountModal = ref<{
  mode: 'account' | 'secret'
  title: string
  targetId: string | null
  initialName: string
  initialLogin: string
  initialPassword: string
  initialNote: string
} | null>(null)

const moveModal = ref<{
  kind: 'app' | 'account'
  id: string
  title: string
  sourceLabel: string
  itemName: string
  targets: { id: string; label: string }[]
} | null>(null)

const confirmDialog = ref<{
  title: string
  text: string
  confirmLabel: string
  danger?: boolean
  onConfirm: () => Promise<void>
} | null>(null)
const confirmBusy = ref(false)

// Reset password visibility when switching accounts
watch(
  () => store.selectedAccountId,
  () => {
    showAccountPassword.value = false
    visibleSecretIds.value = new Set()
  },
)

const isSearching = computed(() => store.searchQuery.trim().length > 0)

let searchDebounce: number | null = null
function onSearchInput(e: Event) {
  const val = (e.target as HTMLInputElement).value
  store.searchQuery = val
  if (searchDebounce) window.clearTimeout(searchDebounce)
  if (!val.trim()) {
    store.searchResults = []
    return
  }
  searchDebounce = window.setTimeout(() => {
    store.runSearch(val)
  }, 150)
}

function clearSearch() {
  store.searchQuery = ''
  store.searchResults = []
}

function toggleSecretVisible(id: string) {
  const next = new Set(visibleSecretIds.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  visibleSecretIds.value = next
}

// ── Company & App actions ────────────────────────────────────────────

function openNewCompany() {
  recordModal.value = {
    mode: 'company',
    title: '新增企业',
    catalogType: 'COMPANY',
    targetId: null,
    parentCompanyId: null,
    initialName: '',
    initialWebsite: '',
    initialNote: '',
    initialIconAssetId: null,
    initialIconDataUrl: null,
    initialNewIcon: null,
    showTemplatePicker: true,
  }
}

function openEditCompany(company: CompanyDto) {
  recordModal.value = {
    mode: 'company',
    title: '编辑企业',
    catalogType: 'COMPANY',
    targetId: company.id,
    parentCompanyId: null,
    initialName: company.name,
    initialWebsite: company.websiteUrl,
    initialNote: company.note,
    initialIconAssetId: company.iconAssetId,
    initialIconDataUrl: company.iconDataUrl,
    initialNewIcon: null,
    showTemplatePicker: true,
  }
}

function openNewApp(company: CompanyDto) {
  recordModal.value = {
    mode: 'app',
    title: `新增应用（${company.name}）`,
    catalogType: 'APP',
    targetId: null,
    parentCompanyId: company.id,
    initialName: '',
    initialWebsite: '',
    initialNote: '',
    initialIconAssetId: null,
    initialIconDataUrl: null,
    initialNewIcon: null,
    showTemplatePicker: true,
  }
}

function openEditApp(app: AppDto) {
  recordModal.value = {
    mode: 'app',
    title: '编辑应用',
    catalogType: 'APP',
    targetId: app.id,
    parentCompanyId: app.companyId,
    initialName: app.name,
    initialWebsite: app.websiteUrl,
    initialNote: app.note,
    initialIconAssetId: app.iconAssetId,
    initialIconDataUrl: app.iconDataUrl,
    initialNewIcon: null,
    showTemplatePicker: true,
  }
}

function openSaveAsCatalog(
  type: 'COMPANY' | 'APP',
  item: { name: string; websiteUrl: string; note: string; iconAssetId: string | null; iconDataUrl: string | null },
) {
  recordModal.value = {
    mode: 'catalog',
    title: '保存为预定义项',
    catalogType: type,
    targetId: null,
    parentCompanyId: null,
    initialName: item.name,
    initialWebsite: item.websiteUrl,
    initialNote: item.note,
    initialIconAssetId: item.iconAssetId,
    initialIconDataUrl: item.iconDataUrl,
    initialNewIcon: null,
    showTemplatePicker: false,
  }
}

async function handleRecordSubmit(data: {
  name: string
  websiteUrl: string
  note: string
  newIcon: IconInputDto | null
  removeIcon: boolean
}) {
  const wid = store.currentWorkspaceId
  const modal = recordModal.value
  if (!wid || !modal) return
  if (modal.mode === 'company') {
    const saved = await api.saveCompany(wid, modal.targetId, data)
    await store.refreshSilently()
    store.selectedCompanyId = saved.id
    store.expandedCompanyIds = new Set([...store.expandedCompanyIds, saved.id])
    store.showToast(modal.targetId ? '已更新企业' : '已新增企业')
  } else if (modal.mode === 'app' && modal.parentCompanyId) {
    const saved = await api.saveApp(wid, modal.parentCompanyId, modal.targetId, data)
    await store.refreshSilently()
    await store.selectApp(saved.companyId, saved.id)
    store.showToast(modal.targetId ? '已更新应用' : '已新增应用')
  } else if (modal.mode === 'catalog') {
    await api.saveCatalog(wid, null, {
      type: modal.catalogType,
      name: data.name,
      websiteUrl: data.websiteUrl,
      note: data.note,
      iconAssetId: data.removeIcon || data.newIcon ? null : modal.initialIconAssetId,
      newIcon: data.newIcon,
      removeIcon: data.removeIcon,
      isBuiltin: false,
    })
    await store.refreshSilently()
    store.showToast('已保存为预定义项')
  }
}

async function moveCompany(companyId: string, offset: number) {
  const wid = store.currentWorkspaceId
  if (!wid) return
  try {
    await api.moveCompanyOrder(wid, companyId, offset)
    await store.refreshSilently()
  } catch (err: any) {
    store.showToast(err?.message || '排序失败', true)
  }
}

async function moveAppOrder(appId: string, offset: number) {
  const wid = store.currentWorkspaceId
  if (!wid) return
  try {
    await api.moveAppOrder(wid, appId, offset)
    await store.refreshSilently()
  } catch (err: any) {
    store.showToast(err?.message || '排序失败', true)
  }
}

function requestDeleteCompany(company: CompanyDto) {
  if (company.appCount > 0) {
    store.showToast('企业下还有应用，请先删除或移走应用', true)
    return
  }
  confirmDialog.value = {
    title: '删除企业？',
    text: `将永久删除“${company.name}”，删除后无法恢复。`,
    confirmLabel: '永久删除',
    danger: true,
    onConfirm: async () => {
      const wid = store.currentWorkspaceId
      if (!wid) return
      await api.deleteCompany(wid, company.id)
      await store.refreshSilently()
      store.showToast(`已删除企业“${company.name}”`)
    },
  }
}

async function requestDeleteApp(app: AppDto) {
  const wid = store.currentWorkspaceId
  if (!wid) return
  try {
    const counts = await api.getAppDeletionCounts(wid, app.id)
    confirmDialog.value = {
      title: '删除应用？',
      text: `将永久删除“${app.name}”及其 ${counts.accountCount} 个账号、${counts.secretItemCount} 个附加密码项，删除后无法恢复。`,
      confirmLabel: '永久删除',
      danger: true,
      onConfirm: async () => {
        await api.deleteApp(wid, app.id, counts)
        await store.refreshSilently()
        store.showToast(`已删除应用“${app.name}”`)
      },
    }
  } catch (err: any) {
    store.showToast(err?.message || '读取删除统计失败', true)
  }
}

function openMoveApp(app: AppDto) {
  const sourceCompany = store.companies.find((c) => c.id === app.companyId)?.name ?? ''
  const targets = store.companies
    .filter((c) => c.id !== app.companyId)
    .map((c) => ({ id: c.id, label: c.name }))
  moveModal.value = {
    kind: 'app',
    id: app.id,
    title: '移动应用到其他企业',
    sourceLabel: sourceCompany,
    itemName: app.name,
    targets,
  }
}

// ── Account & Secret actions ─────────────────────────────────────────

function openNewAccount() {
  if (!store.selectedApp) return
  accountModal.value = {
    mode: 'account',
    title: '新增账号',
    targetId: null,
    initialName: '',
    initialLogin: '',
    initialPassword: '',
    initialNote: '',
  }
}

function openEditAccount() {
  const acc = store.accountDetail
  if (!acc) return
  accountModal.value = {
    mode: 'account',
    title: '编辑账号',
    targetId: acc.id,
    initialName: acc.name,
    initialLogin: acc.login,
    initialPassword: acc.password,
    initialNote: acc.note,
  }
}

function openNewSecret() {
  if (!store.accountDetail) return
  accountModal.value = {
    mode: 'secret',
    title: '新增附加密码项',
    targetId: null,
    initialName: '',
    initialLogin: '',
    initialPassword: '',
    initialNote: '',
  }
}

function openEditSecret(item: SecretItemDto) {
  accountModal.value = {
    mode: 'secret',
    title: '编辑附加密码项',
    targetId: item.id,
    initialName: item.name,
    initialLogin: '',
    initialPassword: item.password,
    initialNote: item.note,
  }
}

async function handleAccountSubmit(data: { name: string; login: string; password: string; note: string }) {
  const wid = store.currentWorkspaceId
  const modal = accountModal.value
  if (!wid || !modal) return
  if (modal.mode === 'account') {
    const appId = store.selectedAppId ?? store.accountDetail?.appId
    if (!appId) return
    const saved = await api.saveAccount(wid, appId, modal.targetId, data)
    await store.refreshSilently()
    await store.loadAccountDetail(saved.id)
    store.showToast(modal.targetId ? '已更新账号' : '已新增账号')
  } else {
    const accountId = store.accountDetail?.id
    if (!accountId) return
    await api.saveSecret(wid, accountId, modal.targetId, {
      name: data.name,
      password: data.password,
      note: data.note,
    })
    await store.loadAccountDetail(accountId, store.highlightedSecretId)
    store.showToast(modal.targetId ? '已更新附加密码项' : '已新增附加密码项')
  }
}

async function moveAccountOrder(accountId: string, offset: number) {
  const wid = store.currentWorkspaceId
  if (!wid) return
  try {
    await api.moveAccountOrder(wid, accountId, offset)
    await store.refreshSilently()
  } catch (err: any) {
    store.showToast(err?.message || '排序失败', true)
  }
}

function openMoveAccount() {
  const acc = store.accountDetail
  if (!acc) return
  const sourceApp = store.allApps.find((a) => a.id === acc.appId)
  const sourceCompany = store.companies.find((c) => c.id === sourceApp?.companyId)?.name
  const targets = store.allApps
    .filter((a) => a.id !== acc.appId)
    .map((a) => {
      const comp = store.companies.find((c) => c.id === a.companyId)?.name
      return { id: a.id, label: [comp, a.name].filter(Boolean).join(' / ') }
    })
  moveModal.value = {
    kind: 'account',
    id: acc.id,
    title: '移动账号到其他应用',
    sourceLabel: [sourceCompany, sourceApp?.name].filter(Boolean).join(' / '),
    itemName: acc.name,
    targets,
  }
}

async function handleConfirmMove(targetId: string) {
  const wid = store.currentWorkspaceId
  const m = moveModal.value
  if (!wid || !m) return
  if (m.kind === 'app') {
    await api.moveApp(wid, m.id, targetId)
    await store.refreshSilently()
    await store.selectApp(targetId, m.id)
    store.showToast('已移动应用')
  } else {
    await api.moveAccount(wid, m.id, targetId)
    await store.refreshSilently()
    const targetApp = store.allApps.find((a) => a.id === targetId)
    if (targetApp) {
      await store.selectApp(targetApp.companyId, targetApp.id)
      await store.loadAccountDetail(m.id)
    }
    store.showToast('已移动账号')
  }
}

async function requestDeleteAccount() {
  const wid = store.currentWorkspaceId
  const acc = store.accountDetail
  if (!wid || !acc) return
  try {
    const counts = await api.getAccountDeletionCounts(wid, acc.id)
    confirmDialog.value = {
      title: '删除账号？',
      text: `将永久删除“${acc.name}”及其 ${counts.secretItemCount} 个附加密码项，删除后无法恢复。`,
      confirmLabel: '永久删除',
      danger: true,
      onConfirm: async () => {
        await api.deleteAccount(wid, acc.id, counts.secretItemCount)
        await store.refreshSilently()
        store.showToast(`已删除账号“${acc.name}”`)
      },
    }
  } catch (err: any) {
    store.showToast(err?.message || '读取删除统计失败', true)
  }
}

async function moveSecretOrder(secretId: string, offset: number) {
  const wid = store.currentWorkspaceId
  const accId = store.accountDetail?.id
  if (!wid || !accId) return
  try {
    await api.moveSecretOrder(wid, accId, secretId, offset)
    await store.loadAccountDetail(accId, store.highlightedSecretId)
  } catch (err: any) {
    store.showToast(err?.message || '排序失败', true)
  }
}

function requestDeleteSecret(item: SecretItemDto) {
  confirmDialog.value = {
    title: '删除附加密码项？',
    text: `将永久删除“${item.name}”，删除后无法恢复。`,
    confirmLabel: '永久删除',
    danger: true,
    onConfirm: async () => {
      const wid = store.currentWorkspaceId
      const accId = store.accountDetail?.id
      if (!wid || !accId) return
      await api.deleteSecret(wid, accId, item.id)
      await store.loadAccountDetail(accId)
      store.showToast(`已删除“${item.name}”`)
    },
  }
}

async function executeConfirm() {
  if (!confirmDialog.value || confirmBusy.value) return
  confirmBusy.value = true
  try {
    await confirmDialog.value.onConfirm()
    confirmDialog.value = null
  } catch (err: any) {
    store.showToast(err?.message || '操作失败', true)
  } finally {
    confirmBusy.value = false
  }
}

const currentBreadcrumb = computed(() => {
  const acc = store.accountDetail
  if (!acc) return ''
  const app = store.allApps.find((a) => a.id === acc.appId)
  const company = store.companies.find((c) => c.id === app?.companyId)
  return [store.currentWorkspace?.name, company?.name, app?.name].filter(Boolean).join(' / ')
})
</script>

<template>
  <LoginView v-if="!store.authenticated" />

  <div v-else class="app-shell">
    <!-- Top Bar -->
    <header class="topbar">
      <div class="topbar-brand">
        <span class="topbar-logo">K</span>
        <span>密钥册</span>
      </div>

      <select
        class="select"
        style="width: auto; max-width: 180px; padding: 6px 10px"
        :value="store.currentWorkspaceId ?? ''"
        :disabled="store.transferLocked"
        @change="store.switchWorkspace(($event.target as HTMLSelectElement).value).catch(() => {})"
      >
        <option v-for="ws in store.workspaces" :key="ws.id" :value="ws.id">
          {{ ws.name }}
        </option>
      </select>
      <button class="btn btn-ghost btn-sm" type="button" @click="workspaceOpen = true">空间管理</button>

      <div class="search-box">
        <input
          :value="store.searchQuery"
          class="search-input"
          placeholder="搜索企业、应用、账号或附加项…"
          @input="onSearchInput"
        />
        <button
          v-if="store.searchQuery"
          class="btn btn-ghost btn-icon search-clear"
          type="button"
          title="清空搜索"
          @click="clearSearch"
        >✕</button>
      </div>

      <div class="topbar-actions">
        <button class="btn btn-tonal btn-sm" type="button" @click="generatorOpen = true">密码生成器</button>
        <button class="btn btn-outline btn-sm" type="button" @click="catalogOpen = true">预定义项</button>
        <button
          class="btn btn-outline btn-sm"
          type="button"
          @click="transferModal = { tab: 'export', appId: null }"
        >导入 / 导出</button>
        <button class="btn btn-ghost btn-sm" type="button" @click="store.toggleTheme">
          {{ store.darkMode ? '浅色' : '深色' }}
        </button>
        <button class="btn btn-danger-outline btn-sm" type="button" @click="store.logout">退出</button>
      </div>
    </header>

    <!-- 3-Pane Workspace -->
    <div class="panes">
      <!-- LEFT PANE: Companies & Apps Tree -->
      <section class="pane pane-left" :style="{ width: leftPaneWidth + 'px' }">
        <div class="pane-header">
          <div class="pane-title">
            <span class="truncate">企业与应用</span>
            <span class="badge badge-muted">{{ store.companies.length }}</span>
          </div>
          <div class="row-actions">
            <button
              class="btn btn-ghost btn-sm"
              :style="treeSorting ? 'color: var(--primary); font-weight: 700' : ''"
              type="button"
              @click="treeSorting = !treeSorting"
            >排序</button>
            <button class="btn btn-primary btn-sm" type="button" @click="openNewCompany">+ 企业</button>
          </div>
        </div>

        <div class="pane-scroll" @scroll="closeTreeMenu">
          <div v-if="store.companies.length === 0" class="empty-state">
            <div>暂无企业</div>
            <button class="btn btn-outline btn-sm" style="margin-top: 12px" type="button" @click="openNewCompany">
              + 新增第一个企业
            </button>
          </div>

          <div v-for="(company, cIndex) in store.companies" :key="company.id" class="tree-company">
            <div
              class="tree-company-row"
              :class="{ selected: store.selectedCompanyId === company.id && !store.selectedAppId }"
              @click="store.toggleExpandCompany(company.id)"
              @contextmenu.prevent="openCompanyMenu(company, $event, true)"
            >
              <span class="tree-arrow">
                {{ store.expandedCompanyIds.has(company.id) ? '▼' : '▶' }}
              </span>
              <NameAvatar :name="company.name" :icon-data-url="company.iconDataUrl" :size="30" />
              <div class="tree-meta">
                <div class="truncate" style="font-weight: 600" :title="company.name">{{ company.name }}</div>
                <div class="truncate tree-sub">{{ company.appCount }} 个应用</div>
              </div>
              <div class="row-actions" @click.stop>
                <template v-if="treeSorting">
                  <button
                    class="btn btn-ghost btn-icon"
                    type="button"
                    title="上移"
                    :disabled="cIndex === 0"
                    @click="moveCompany(company.id, -1)"
                  >↑</button>
                  <button
                    class="btn btn-ghost btn-icon"
                    type="button"
                    title="下移"
                    :disabled="cIndex === store.companies.length - 1"
                    @click="moveCompany(company.id, 1)"
                  >↓</button>
                </template>
                <button
                  v-else
                  class="btn btn-ghost btn-more"
                  :class="{ active: treeMenu?.kind === 'company' && treeMenu.company.id === company.id }"
                  type="button"
                  title="更多操作"
                  @click="openCompanyMenu(company, $event)"
                >⋯</button>
              </div>
            </div>

            <div v-if="store.expandedCompanyIds.has(company.id)" class="tree-apps">
              <div v-if="company.apps.length === 0" style="padding: 8px; font-size: 12px; color: var(--muted)">
                暂无应用
                <button class="btn btn-ghost btn-sm" type="button" @click="openNewApp(company)">+ 新增应用</button>
              </div>
              <div
                v-for="(app, aIndex) in company.apps"
                :key="app.id"
                class="tree-app-row"
                :class="{ selected: store.selectedAppId === app.id }"
                @click="store.selectApp(company.id, app.id)"
                @contextmenu.prevent="openAppMenu(app, $event, true)"
              >
                <NameAvatar :name="app.name" :icon-data-url="app.iconDataUrl" :size="26" />
                <div class="tree-meta">
                  <div class="truncate" style="font-size: 13.5px" :title="app.name">{{ app.name }}</div>
                  <div class="truncate tree-sub" style="font-size: 11px">{{ app.accountCount }} 个账号</div>
                </div>
                <div class="row-actions" @click.stop>
                  <template v-if="treeSorting">
                    <button
                      class="btn btn-ghost btn-icon"
                      type="button"
                      title="上移"
                      :disabled="aIndex === 0"
                      @click="moveAppOrder(app.id, -1)"
                    >↑</button>
                    <button
                      class="btn btn-ghost btn-icon"
                      type="button"
                      title="下移"
                      :disabled="aIndex === company.apps.length - 1"
                      @click="moveAppOrder(app.id, 1)"
                    >↓</button>
                  </template>
                  <button
                    v-else
                    class="btn btn-ghost btn-more"
                    :class="{ active: treeMenu?.kind === 'app' && treeMenu.app.id === app.id }"
                    type="button"
                    title="更多操作"
                    @click="openAppMenu(app, $event)"
                  >⋯</button>
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      <div
        class="pane-resizer"
        :class="{ dragging: draggingDivider === 'left' }"
        title="拖动调整列宽，双击恢复默认"
        @mousedown="startResize('left', $event)"
        @dblclick="resetPaneWidth('left')"
      ></div>

      <!-- MIDDLE PANE: Accounts List OR Search Results -->
      <section class="pane pane-middle" :style="{ width: middlePaneWidth + 'px' }">
        <template v-if="isSearching">
          <div class="pane-header">
            <div class="pane-title">
              <span>搜索结果</span>
              <span class="badge">{{ store.searchResults.length }}</span>
            </div>
            <button class="btn btn-ghost btn-sm" type="button" @click="clearSearch">退出搜索</button>
          </div>
          <div class="pane-scroll">
            <div v-if="store.searchResults.length === 0" class="empty-state">没有找到匹配记录</div>
            <div
              v-for="res in store.searchResults"
              :key="`${res.type}:${res.id}`"
              class="list-card"
              @click="store.openSearchResult(res)"
            >
              <NameAvatar :name="res.title" :size="32" />
              <div style="flex: 1; min-width: 0">
                <div class="truncate" style="font-weight: 600">{{ res.title }}</div>
                <div class="truncate" style="font-size: 12px; color: var(--muted)">{{ res.subtitle }}</div>
              </div>
              <span class="badge badge-muted">
                {{
                  res.type === 'COMPANY'
                    ? '企业'
                    : res.type === 'APP'
                      ? '应用'
                      : res.type === 'ACCOUNT'
                        ? '账号'
                        : '附加项'
                }}
              </span>
            </div>
          </div>
        </template>

        <template v-else>
          <div class="pane-header">
            <div class="pane-title truncate">
              <span class="truncate">{{ store.selectedApp?.name ?? '账号列表' }}</span>
              <span v-if="store.selectedApp" class="badge badge-muted">{{ store.accounts.length }}</span>
            </div>
            <div v-if="store.selectedApp" class="row-actions">
              <button
                v-if="store.accounts.length > 1"
                class="btn btn-ghost btn-sm"
                :style="accountSorting ? 'color: var(--primary); font-weight: 700' : ''"
                type="button"
                @click="accountSorting = !accountSorting"
              >排序</button>
              <button class="btn btn-primary btn-sm" type="button" @click="openNewAccount">+ 账号</button>
            </div>
          </div>

          <div class="pane-scroll">
            <div v-if="!store.selectedApp" class="empty-state">
              请在左侧选择一个应用
            </div>
            <div v-else-if="store.accounts.length === 0" class="empty-state">
              <div>该应用下暂无账号</div>
              <button class="btn btn-outline btn-sm" style="margin-top: 12px" type="button" @click="openNewAccount">
                + 新增账号
              </button>
            </div>
            <div
              v-for="(acc, idx) in store.accounts"
              :key="acc.id"
              class="list-card"
              :class="{ selected: store.selectedAccountId === acc.id }"
              @click="store.loadAccountDetail(acc.id)"
            >
              <NameAvatar :name="acc.name" :size="34" />
              <div style="flex: 1; min-width: 0">
                <div class="truncate" style="font-weight: 600">{{ acc.name }}</div>
                <div class="truncate mono" style="font-size: 12.5px; color: var(--muted)">{{ acc.login }}</div>
              </div>
              <div v-if="accountSorting" class="row-actions" @click.stop>
                <button
                  class="btn btn-ghost btn-icon"
                  type="button"
                  :disabled="idx === 0"
                  @click="moveAccountOrder(acc.id, -1)"
                >↑</button>
                <button
                  class="btn btn-ghost btn-icon"
                  type="button"
                  :disabled="idx === store.accounts.length - 1"
                  @click="moveAccountOrder(acc.id, 1)"
                >↓</button>
              </div>
            </div>
          </div>
        </template>
      </section>

      <div
        class="pane-resizer"
        :class="{ dragging: draggingDivider === 'middle' }"
        title="拖动调整列宽，双击恢复默认"
        @mousedown="startResize('middle', $event)"
        @dblclick="resetPaneWidth('middle')"
      ></div>

      <!-- RIGHT PANE: Account Detail & Secret Items -->
      <section class="pane pane-right">
        <div class="pane-header">
          <div class="pane-title truncate">
            <span class="truncate">{{ currentBreadcrumb || '账号详情' }}</span>
          </div>
          <div v-if="store.accountDetail" class="row-actions">
            <button class="btn btn-outline btn-sm" type="button" @click="openEditAccount">编辑账号</button>
            <button
              v-if="store.allApps.length > 1"
              class="btn btn-outline btn-sm"
              type="button"
              @click="openMoveAccount"
            >移动</button>
            <button class="btn btn-danger-outline btn-sm" type="button" @click="requestDeleteAccount">删除</button>
          </div>
        </div>

        <div class="pane-scroll">
          <div v-if="!store.accountDetail" class="empty-state" style="margin-top: 40px">
            <div style="font-size: 15px; font-weight: 600; margin-bottom: 6px">选择一个账号查看详情</div>
            <div style="font-size: 13px">密码默认掩码，点击账号后按需从手机端解密</div>
          </div>

          <div v-else class="detail-container">
            <!-- Primary Login Credentials Card -->
            <div class="card" style="padding: 20px; margin-bottom: 20px">
              <div style="display: flex; align-items: center; justify-content: space-between; margin-bottom: 16px">
                <h2 style="margin: 0; font-size: 20px">{{ store.accountDetail.name }}</h2>
                <button class="btn btn-ghost btn-sm" type="button" @click="openEditAccount">✎ 编辑</button>
              </div>

              <div style="font-size: 12px; font-weight: 600; color: var(--muted)">登录账号</div>
              <div class="secret-row">
                <div class="secret-value mono">{{ store.accountDetail.login }}</div>
                <button
                  class="btn btn-tonal btn-sm"
                  type="button"
                  @click="store.copyText('登录账号', store.accountDetail.login)"
                >复制</button>
              </div>

              <div class="divider"></div>

              <div style="font-size: 12px; font-weight: 600; color: var(--muted)">登录密码</div>
              <div class="secret-row">
                <div class="secret-value mono">
                  {{
                    showAccountPassword
                      ? store.accountDetail.password
                      : '•'.repeat(Math.min(store.accountDetail.password.length, 16))
                  }}
                </div>
                <button
                  class="btn btn-ghost btn-sm"
                  type="button"
                  @click="showAccountPassword = !showAccountPassword"
                >
                  {{ showAccountPassword ? '隐藏' : '显示' }}
                </button>
                <button
                  class="btn btn-primary btn-sm"
                  type="button"
                  @click="store.copyText('登录密码', store.accountDetail.password, true)"
                >复制</button>
              </div>

              <template v-if="store.accountDetail.note">
                <div class="divider"></div>
                <div style="font-size: 12px; font-weight: 600; color: var(--muted); margin-bottom: 6px">备注</div>
                <div style="white-space: pre-wrap; font-size: 14px">{{ store.accountDetail.note }}</div>
              </template>
            </div>

            <!-- Secret Items Section -->
            <div style="display: flex; align-items: center; justify-content: space-between; margin-bottom: 10px">
              <div style="display: flex; align-items: center; gap: 8px">
                <span style="font-size: 13.5px; font-weight: 700; color: var(--muted)">附加密码项</span>
                <span class="badge badge-muted">{{ store.secretItems.length }} 项</span>
              </div>
              <div class="row-actions">
                <button
                  v-if="store.secretItems.length > 1"
                  class="btn btn-ghost btn-sm"
                  :style="secretSorting ? 'color: var(--primary); font-weight: 700' : ''"
                  type="button"
                  @click="secretSorting = !secretSorting"
                >排序</button>
                <button class="btn btn-outline btn-sm" type="button" @click="openNewSecret">+ 新增附加密码项</button>
              </div>
            </div>

            <div
              v-if="store.secretItems.length === 0"
              class="card empty-state"
              style="padding: 24px"
            >
              暂无附加密码项（可保存二次验证恢复码、支付密码、API Token 等）
            </div>

            <div
              v-for="(item, idx) in store.secretItems"
              :key="item.id"
              class="secret-card"
              :class="{ highlighted: store.highlightedSecretId === item.id }"
            >
              <div style="display: flex; align-items: center; justify-content: space-between; gap: 8px">
                <div style="font-weight: 600; font-size: 15px">{{ item.name }}</div>
                <div class="row-actions">
                  <template v-if="secretSorting">
                    <button
                      class="btn btn-ghost btn-icon"
                      type="button"
                      :disabled="idx === 0"
                      @click="moveSecretOrder(item.id, -1)"
                    >↑</button>
                    <button
                      class="btn btn-ghost btn-icon"
                      type="button"
                      :disabled="idx === store.secretItems.length - 1"
                      @click="moveSecretOrder(item.id, 1)"
                    >↓</button>
                  </template>
                  <button class="btn btn-ghost btn-sm" type="button" @click="openEditSecret(item)">编辑</button>
                  <button class="btn btn-danger-outline btn-sm" type="button" @click="requestDeleteSecret(item)">删除</button>
                </div>
              </div>

              <div class="secret-row">
                <div class="secret-value mono">
                  {{
                    visibleSecretIds.has(item.id)
                      ? item.password
                      : '•'.repeat(Math.min(item.password.length, 16))
                  }}
                </div>
                <button class="btn btn-ghost btn-sm" type="button" @click="toggleSecretVisible(item.id)">
                  {{ visibleSecretIds.has(item.id) ? '隐藏' : '显示' }}
                </button>
                <button class="btn btn-tonal btn-sm" type="button" @click="store.copyText(item.name, item.password, true)">
                  复制
                </button>
              </div>

              <div
                v-if="item.note"
                style="margin-top: 8px; font-size: 13px; color: var(--muted); white-space: pre-wrap"
              >
                {{ item.note }}
              </div>
            </div>
          </div>
        </div>
      </section>
    </div>
  </div>

  <!-- Tree Row Popover Menu -->
  <div
    v-if="treeMenu"
    class="context-menu"
    :style="{ left: treeMenu.x + 'px', top: treeMenu.y + 'px' }"
    @click.stop
  >
    <template v-if="treeMenu.kind === 'company'">
      <button class="context-menu-item" type="button" @click="onCompanyMenuAction(openNewApp)">
        <span>＋</span>
        <span>新增应用</span>
      </button>
      <button class="context-menu-item" type="button" @click="onCompanyMenuAction(openEditCompany)">
        <span>✎</span>
        <span>编辑企业</span>
      </button>
      <button
        class="context-menu-item"
        type="button"
        @click="onCompanyMenuAction((c) => openSaveAsCatalog('COMPANY', c))"
      >
        <span>★</span>
        <span>保存为预定义项</span>
      </button>
      <div class="context-menu-sep"></div>
      <button
        class="context-menu-item danger"
        type="button"
        @click="onCompanyMenuAction(requestDeleteCompany)"
      >
        <span>🗑</span>
        <span>删除企业</span>
      </button>
    </template>
    <template v-else>
      <button class="context-menu-item" type="button" @click="onAppMenuAction(openEditApp)">
        <span>✎</span>
        <span>编辑应用</span>
      </button>
      <button
        v-if="store.companies.length > 1"
        class="context-menu-item"
        type="button"
        @click="onAppMenuAction(openMoveApp)"
      >
        <span>⇄</span>
        <span>移动到其他企业</span>
      </button>
      <button
        class="context-menu-item"
        type="button"
        @click="onAppMenuAction((a) => { transferModal = { tab: 'export', appId: a.id } })"
      >
        <span>⇩</span>
        <span>导出此应用</span>
      </button>
      <button
        class="context-menu-item"
        type="button"
        @click="onAppMenuAction((a) => openSaveAsCatalog('APP', a))"
      >
        <span>★</span>
        <span>保存为预定义项</span>
      </button>
      <div class="context-menu-sep"></div>
      <button
        class="context-menu-item danger"
        type="button"
        @click="onAppMenuAction(requestDeleteApp)"
      >
        <span>🗑</span>
        <span>删除应用</span>
      </button>
    </template>
  </div>

  <!-- Modals -->
  <RecordFormModal
    v-if="recordModal"
    :mode="recordModal.mode"
    :title="recordModal.title"
    :catalog-type="recordModal.catalogType"
    :initial-name="recordModal.initialName"
    :initial-website="recordModal.initialWebsite"
    :initial-note="recordModal.initialNote"
    :initial-icon-data-url="recordModal.initialIconDataUrl"
    :initial-new-icon="recordModal.initialNewIcon"
    :show-template-picker="recordModal.showTemplatePicker"
    :on-submit="handleRecordSubmit"
    @close="recordModal = null"
  />

  <AccountFormModal
    v-if="accountModal"
    :mode="accountModal.mode"
    :title="accountModal.title"
    :initial-name="accountModal.initialName"
    :initial-login="accountModal.initialLogin"
    :initial-password="accountModal.initialPassword"
    :initial-note="accountModal.initialNote"
    :on-submit="handleAccountSubmit"
    @close="accountModal = null"
  />

  <MoveModal
    v-if="moveModal"
    :title="moveModal.title"
    :source-label="moveModal.sourceLabel"
    :item-name="moveModal.itemName"
    :targets="moveModal.targets"
    :on-confirm-move="handleConfirmMove"
    @close="moveModal = null"
  />

  <GeneratorModal v-if="generatorOpen" @close="generatorOpen = false" />
  <CatalogModal v-if="catalogOpen" @close="catalogOpen = false" />
  <WorkspaceModal v-if="workspaceOpen" @close="workspaceOpen = false" />
  <TransferModal
    v-if="transferModal"
    :initial-tab="transferModal.tab"
    :preselected-app-id="transferModal.appId"
    @close="transferModal = null"
  />

  <ModalFrame v-if="confirmDialog" :title="confirmDialog.title" @close="confirmDialog = null">
    <div style="line-height: 1.7">{{ confirmDialog.text }}</div>
    <template #footer>
      <button class="btn btn-outline" type="button" @click="confirmDialog = null">取消</button>
      <button
        class="btn"
        :class="confirmDialog.danger ? 'btn-danger' : 'btn-primary'"
        type="button"
        :disabled="confirmBusy"
        @click="executeConfirm"
      >
        {{ confirmBusy ? '处理中…' : confirmDialog.confirmLabel }}
      </button>
    </template>
  </ModalFrame>

  <!-- Toast Stack -->
  <div class="toast-container">
    <div v-for="t in store.toasts" :key="t.id" class="toast" :class="{ error: t.isError }">
      {{ t.text }}
    </div>
  </div>
</template>
