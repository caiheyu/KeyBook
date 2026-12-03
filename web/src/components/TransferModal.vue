<script setup lang="ts">
import { computed, ref } from 'vue'
import { api } from '../api/client'
import type { ImportInspectResponse } from '../api/types'
import { useVaultStore } from '../stores/vault'
import ModalFrame from './ModalFrame.vue'

const props = withDefaults(
  defineProps<{
    initialTab?: 'export' | 'import'
    preselectedAppId?: string | null
  }>(),
  { initialTab: 'export', preselectedAppId: null },
)

const emit = defineEmits<{ close: [] }>()
const store = useVaultStore()

const tab = ref<'export' | 'import'>(props.initialTab)
const busy = ref(false)
const error = ref<string | null>(null)

// ── Export state ─────────────────────────────────────────────────────
const exportScope = ref<'WORKSPACES' | 'COMPANIES' | 'APPS'>(
  props.preselectedAppId ? 'APPS' : 'WORKSPACES',
)
const exportQuery = ref('')
const selectedIds = ref<Set<string>>(
  new Set(
    props.preselectedAppId
      ? [props.preselectedAppId]
      : store.currentWorkspaceId
        ? [store.currentWorkspaceId]
        : [],
  ),
)
const exportEncrypted = ref(true)
const exportPassword = ref('')
const exportRepeat = ref('')
const confirmPlainExport = ref(false)

const exportOptions = computed(() => {
  if (exportScope.value === 'WORKSPACES') {
    return store.workspaces.map((w) => ({
      id: w.id,
      title: w.name,
      subtitle: `${w.companyCount} 个企业 · ${w.accountCount} 个账号`,
    }))
  }
  if (exportScope.value === 'COMPANIES') {
    return store.companies.map((c) => ({
      id: c.id,
      title: c.name,
      subtitle: `${c.appCount} 个应用`,
    }))
  }
  return store.allApps.map((a) => {
    const company = store.companies.find((c) => c.id === a.companyId)?.name ?? ''
    return { id: a.id, title: a.name, subtitle: company }
  })
})

const filteredExportOptions = computed(() => {
  const q = exportQuery.value.trim().toLowerCase()
  if (!q) return exportOptions.value
  return exportOptions.value.filter(
    (o) => o.title.toLowerCase().includes(q) || o.subtitle.toLowerCase().includes(q),
  )
})

const exportPwdError = computed(() => {
  if (!exportEncrypted.value || !exportPassword.value) return null
  if (exportPassword.value.length < 12 || exportPassword.value.length > 128) {
    return '文件密码须为 12–128 个字符'
  }
  return null
})

const exportRepeatError = computed(() => {
  if (!exportEncrypted.value || !exportRepeat.value) return null
  if (exportPassword.value !== exportRepeat.value) return '两次输入的文件密码不一致'
  return null
})

const canExport = computed(() => {
  if (busy.value || selectedIds.value.size === 0) return false
  if (!exportEncrypted.value) return true
  return (
    exportPassword.value.length >= 12 &&
    exportPassword.value.length <= 128 &&
    exportPassword.value === exportRepeat.value
  )
})

function switchScope(next: 'WORKSPACES' | 'COMPANIES' | 'APPS') {
  exportScope.value = next
  selectedIds.value = new Set()
  exportQuery.value = ''
}

function toggleExportId(id: string) {
  const next = new Set(selectedIds.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  selectedIds.value = next
}

function toggleAllVisible() {
  const vis = filteredExportOptions.value
  const allSelected = vis.length > 0 && vis.every((v) => selectedIds.value.has(v.id))
  const next = new Set(selectedIds.value)
  if (allSelected) vis.forEach((v) => next.delete(v.id))
  else vis.forEach((v) => next.add(v.id))
  selectedIds.value = next
}

function triggerExport() {
  if (!canExport.value) return
  if (!exportEncrypted.value) {
    confirmPlainExport.value = true
  } else {
    runExport()
  }
}

async function runExport() {
  confirmPlainExport.value = false
  busy.value = true
  error.value = null
  try {
    const { blob, filename } = await api.exportBackup({
      scope: exportScope.value,
      selectedIds: Array.from(selectedIds.value),
      currentWorkspaceId: store.currentWorkspaceId,
      password: exportEncrypted.value ? exportPassword.value : null,
    })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = filename
    document.body.appendChild(a)
    a.click()
    a.remove()
    URL.revokeObjectURL(url)
    exportPassword.value = ''
    exportRepeat.value = ''
    store.showToast(`备份文件已下载：${filename}`)
  } catch (err: any) {
    error.value = err?.message || '导出失败'
  } finally {
    busy.value = false
  }
}

// ── Import state ─────────────────────────────────────────────────────
const inspected = ref<ImportInspectResponse | null>(null)
const importPassword = ref('')
const replaceMode = ref(false)
const replaceTargets = ref<Record<string, string>>({})
const appTargets = ref<Record<string, string>>({})
const newCompanyNames = ref<Record<string, string>>({})
const confirmReplace = ref(false)

function resetImport() {
  inspected.value = null
  importPassword.value = ''
  replaceMode.value = false
  replaceTargets.value = {}
  appTargets.value = {}
  newCompanyNames.value = {}
  confirmReplace.value = false
  error.value = null
}

function initImportMappings(res: ImportInspectResponse) {
  replaceMode.value = false
  replaceTargets.value = {}
  const firstCompanies = res.workspaces[0]?.companies ?? []
  const targets: Record<string, string> = {}
  const names: Record<string, string> = {}
  for (const c of firstCompanies) {
    targets[c.id] = 'new'
    names[c.id] = c.name
  }
  appTargets.value = targets
  newCompanyNames.value = names
}

async function onBackupFilePicked(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  resetImport()
  busy.value = true
  try {
    const bytes = await file.arrayBuffer()
    const res = await api.inspectBackup(bytes)
    inspected.value = res
    if (res.decoded) initImportMappings(res)
  } catch (err: any) {
    error.value = err?.message || '读取或校验备份文件失败'
  } finally {
    busy.value = false
  }
}

async function decryptSelectedBackup() {
  if (!inspected.value || busy.value) return
  busy.value = true
  error.value = null
  try {
    const res = await api.decryptBackup(inspected.value.importSessionId, importPassword.value)
    importPassword.value = ''
    inspected.value = res
    initImportMappings(res)
  } catch (err: any) {
    error.value = err?.message || '解密失败，请检查文件密码'
  } finally {
    busy.value = false
  }
}

const mappingComplete = computed(() => {
  const res = inspected.value
  if (!res || !res.decoded) return false
  if (res.scope === 'WORKSPACES') {
    if (!replaceMode.value) return true
    const ids = res.workspaces.map((w) => w.id)
    const vals = ids.map((id) => replaceTargets.value[id]).filter(Boolean)
    return vals.length === ids.length && new Set(vals).size === vals.length
  }
  if (res.scope === 'APPS') {
    const comps = res.workspaces[0]?.companies ?? []
    return comps.every((c) => {
      const target = appTargets.value[c.id]
      if (!target) return false
      return target !== 'new' || Boolean(newCompanyNames.value[c.id]?.trim())
    })
  }
  return true
})

function triggerImportCommit() {
  if (!mappingComplete.value || !inspected.value) return
  if (inspected.value.scope === 'WORKSPACES' && replaceMode.value) {
    confirmReplace.value = true
  } else {
    runImportCommit()
  }
}

async function runImportCommit() {
  if (!inspected.value || busy.value) return
  confirmReplace.value = false
  busy.value = true
  error.value = null
  try {
    await api.commitImport({
      importSessionId: inspected.value.importSessionId,
      replaceMode: replaceMode.value,
      targetWorkspaceId: store.currentWorkspaceId,
      replaceTargets: replaceTargets.value,
      appTargets: appTargets.value,
      newCompanyNames: newCompanyNames.value,
    })
    resetImport()
    await store.refreshSilently()
    store.showToast('备份已作为一次事务成功恢复')
    emit('close')
  } catch (err: any) {
    error.value = err?.message || '导入失败'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <ModalFrame title="备份导入与导出" wide @close="emit('close')">
    <div style="display: flex; gap: 8px; margin-bottom: 14px">
      <button
        type="button"
        class="chip"
        :class="{ active: tab === 'export' }"
        @click="tab = 'export'; error = null"
      >导出数据</button>
      <button
        type="button"
        class="chip"
        :class="{ active: tab === 'import' }"
        @click="tab = 'import'; error = null"
      >导入数据</button>
    </div>

    <!-- EXPORT TAB -->
    <template v-if="tab === 'export'">
      <div style="display: flex; gap: 6px; margin-bottom: 8px">
        <button
          type="button"
          class="chip"
          :class="{ active: exportScope === 'WORKSPACES' }"
          @click="switchScope('WORKSPACES')"
        >工作空间</button>
        <button
          type="button"
          class="chip"
          :class="{ active: exportScope === 'COMPANIES' }"
          @click="switchScope('COMPANIES')"
        >企业</button>
        <button
          type="button"
          class="chip"
          :class="{ active: exportScope === 'APPS' }"
          @click="switchScope('APPS')"
        >应用</button>
      </div>
      <div class="field-hint" style="margin-bottom: 10px">
        {{
          exportScope === 'WORKSPACES'
            ? '包含所选空间的全部记录、预定义项与生成器配置。'
            : '仅导出当前工作空间，不包含预定义项和生成器配置。'
        }}
      </div>

      <div style="display: flex; gap: 8px; margin-bottom: 8px">
        <input v-model="exportQuery" class="input" placeholder="筛选名称" style="flex: 1" />
        <button class="btn btn-outline btn-sm" type="button" @click="toggleAllVisible">全选/反选</button>
      </div>

      <div class="card" style="max-height: 180px; overflow-y: auto; padding: 6px; margin-bottom: 14px">
        <div v-if="filteredExportOptions.length === 0" class="empty-state" style="padding: 16px">无可选项</div>
        <label
          v-for="opt in filteredExportOptions"
          :key="opt.id"
          style="
            display: flex;
            align-items: center;
            gap: 10px;
            padding: 7px 10px;
            border-radius: 8px;
            cursor: pointer;
          "
        >
          <input
            type="checkbox"
            :checked="selectedIds.has(opt.id)"
            @change="toggleExportId(opt.id)"
          />
          <div style="flex: 1; min-width: 0">
            <div class="truncate" style="font-weight: 500">{{ opt.title }}</div>
            <div class="truncate" style="font-size: 12px; color: var(--muted)">{{ opt.subtitle }}</div>
          </div>
        </label>
      </div>

      <label style="display: flex; align-items: center; gap: 8px; margin-bottom: 10px; cursor: pointer; font-weight: 600">
        <input v-model="exportEncrypted" type="checkbox" /> 使用文件密码加密（AES-256-GCM，推荐）
      </label>

      <template v-if="exportEncrypted">
        <div class="field">
          <label>文件密码（12–128 个字符）</label>
          <input v-model="exportPassword" type="password" class="input mono" autocomplete="new-password" />
          <div v-if="exportPwdError" class="field-error">{{ exportPwdError }}</div>
        </div>
        <div class="field">
          <label>确认文件密码</label>
          <input v-model="exportRepeat" type="password" class="input mono" autocomplete="new-password" />
          <div v-if="exportRepeatError" class="field-error">{{ exportRepeatError }}</div>
        </div>
      </template>
      <div
        v-else
        style="
          padding: 10px 12px;
          border-radius: 10px;
          background: var(--error-container);
          color: var(--on-error-container);
          font-size: 13px;
          margin-bottom: 12px;
        "
      >
        此文件不会加密，获得文件的人可以读取其中的账号、密码和全部导出资料。
      </div>

      <div
        v-if="confirmPlainExport"
        style="
          padding: 12px;
          border-radius: 10px;
          background: var(--tertiary-container);
          color: var(--on-tertiary-container);
          margin-bottom: 12px;
        "
      >
        <div><strong>确认明文导出？</strong> 获得文件的人可以读取账号、密码和全部导出资料。</div>
        <div style="display: flex; gap: 8px; margin-top: 8px">
          <button class="btn btn-outline btn-sm" type="button" @click="confirmPlainExport = false">取消</button>
          <button class="btn btn-danger btn-sm" type="button" @click="runExport">继续明文导出</button>
        </div>
      </div>

      <div v-if="error" class="field-error">{{ error }}</div>
      <div style="display: flex; justify-content: space-between; align-items: center; margin-top: 10px">
        <span style="font-size: 13px; color: var(--muted)">已选 {{ selectedIds.size }} 项</span>
        <button class="btn btn-primary" type="button" :disabled="!canExport" @click="triggerExport">
          {{ busy ? '导出中…' : '生成并下载备份文件' }}
        </button>
      </div>
    </template>

    <!-- IMPORT TAB -->
    <template v-else>
      <template v-if="!inspected">
        <div class="card" style="padding: 24px; text-align: center; background: var(--surface-low)">
          <div style="margin-bottom: 8px; font-weight: 600">选择密钥册 v2 备份文件</div>
          <div style="font-size: 13px; color: var(--muted); margin-bottom: 16px">
            应用会按文件内容自动识别是否加密；企业和应用备份将追加到当前空间“{{ store.currentWorkspace?.name }}”。
          </div>
          <label class="btn btn-primary" style="cursor: pointer">
            {{ busy ? '正在读取校验…' : '选择备份文件 (.pmbackup / .json)' }}
            <input type="file" hidden :disabled="busy" @change="onBackupFilePicked" />
          </label>
        </div>
      </template>

      <template v-else-if="inspected.encrypted && !inspected.decoded">
        <div style="margin-bottom: 12px; font-size: 13.5px">
          此备份已加密。只有 GCM 认证和全部结构校验通过后才会显示摘要。
        </div>
        <div class="field">
          <label>文件密码</label>
          <input v-model="importPassword" type="password" class="input mono" autofocus />
        </div>
        <div style="display: flex; gap: 8px; justify-content: flex-end">
          <button class="btn btn-outline" type="button" @click="resetImport">重新选文件</button>
          <button
            class="btn btn-primary"
            type="button"
            :disabled="busy || importPassword.length < 12"
            @click="decryptSelectedBackup"
          >
            {{ busy ? '解密校验中…' : '解密并校验' }}
          </button>
        </div>
      </template>

      <template v-else>
        <div
          v-if="inspected.protection === 'NONE'"
          style="
            padding: 10px 12px;
            border-radius: 10px;
            background: var(--error-container);
            color: var(--on-error-container);
            font-size: 13px;
            margin-bottom: 12px;
          "
        >
          这是明文备份，结构校验不能证明内容未经修改。
        </div>

        <div style="font-weight: 600; margin-bottom: 8px">备份摘要</div>
        <div style="display: flex; flex-direction: column; gap: 6px; margin-bottom: 14px">
          <div v-for="ws in inspected.workspaces" :key="ws.id" class="card" style="padding: 10px 12px">
            <div style="font-weight: 600">{{ ws.name }}</div>
            <div style="font-size: 12.5px; color: var(--muted)">
              企业 {{ ws.companyCount }} · 应用 {{ ws.appCount }} · 账号 {{ ws.accountCount }} · 附加项 {{ ws.secretItemCount }}
            </div>
          </div>
        </div>

        <!-- Workspace import mode -->
        <template v-if="inspected.scope === 'WORKSPACES'">
          <div style="display: flex; gap: 8px; margin-bottom: 10px">
            <button type="button" class="chip" :class="{ active: !replaceMode }" @click="replaceMode = false">
              新建副本
            </button>
            <button type="button" class="chip" :class="{ active: replaceMode }" @click="replaceMode = true">
              替换现有空间
            </button>
          </div>
          <div class="field-hint" style="margin-bottom: 10px">
            {{ replaceMode ? '必须为每个源空间选择不同的现有目标。' : '同名空间会自动添加“（导入）”序号。' }}
          </div>
          <template v-if="replaceMode">
            <div v-for="ws in inspected.workspaces" :key="ws.id" class="field">
              <label>{{ ws.name }} → 替换目标</label>
              <select v-model="replaceTargets[ws.id]" class="select">
                <option value="">请选择目标空间</option>
                <option v-for="target in store.workspaces" :key="target.id" :value="target.id">
                  {{ target.name }}
                </option>
              </select>
            </div>
          </template>
        </template>

        <!-- Apps import mapping -->
        <template v-else-if="inspected.scope === 'APPS'">
          <div
            v-for="comp in inspected.workspaces[0]?.companies ?? []"
            :key="comp.id"
            class="card"
            style="padding: 12px; margin-bottom: 10px"
          >
            <div class="field" style="margin-bottom: 8px">
              <label>{{ comp.name }} 的应用 → 目标企业</label>
              <select v-model="appTargets[comp.id]" class="select">
                <option value="new">新建企业</option>
                <option v-for="c in store.companies" :key="c.id" :value="c.id">{{ c.name }}</option>
              </select>
            </div>
            <div v-if="appTargets[comp.id] === 'new'" class="field" style="margin-bottom: 0">
              <label>新建企业名称</label>
              <input v-model="newCompanyNames[comp.id]" class="input" />
            </div>
          </div>
        </template>

        <div v-else class="field-hint" style="margin-bottom: 12px">
          将追加到当前空间“{{ store.currentWorkspace?.name }}”，不按名称合并。
        </div>

        <div
          v-if="confirmReplace"
          style="
            padding: 12px;
            border-radius: 10px;
            background: var(--error-container);
            color: var(--on-error-container);
            margin-bottom: 12px;
          "
        >
          <div><strong>确认替换指定空间？</strong> 目标空间原有记录和配置将被替换，无法撤销。</div>
          <div style="display: flex; gap: 8px; margin-top: 8px">
            <button class="btn btn-outline btn-sm" type="button" @click="confirmReplace = false">取消</button>
            <button class="btn btn-danger btn-sm" type="button" @click="runImportCommit">确认替换</button>
          </div>
        </div>

        <div style="display: flex; justify-content: flex-end; gap: 8px">
          <button class="btn btn-outline" type="button" @click="resetImport">重新选文件</button>
          <button
            class="btn btn-primary"
            type="button"
            :disabled="busy || !mappingComplete"
            @click="triggerImportCommit"
          >
            {{ busy ? '导入中…' : '确认导入' }}
          </button>
        </div>
      </template>

      <div v-if="error" class="field-error" style="margin-top: 10px">{{ error }}</div>
    </template>

    <template #footer>
      <button class="btn btn-outline" type="button" @click="emit('close')">关闭</button>
    </template>
  </ModalFrame>
</template>
