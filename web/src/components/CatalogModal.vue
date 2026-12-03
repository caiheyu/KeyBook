<script setup lang="ts">
import { computed, ref } from 'vue'
import { api } from '../api/client'
import type { CatalogEntryDto, CatalogType, IconInputDto } from '../api/types'
import { useVaultStore } from '../stores/vault'
import ModalFrame from './ModalFrame.vue'
import NameAvatar from './NameAvatar.vue'
import RecordFormModal from './RecordFormModal.vue'

const emit = defineEmits<{ close: [] }>()
const store = useVaultStore()

const activeType = ref<CatalogType>('COMPANY')
const editorState = ref<{
  id: string | null
  title: string
  type: CatalogType
  isBuiltin: boolean
  name: string
  websiteUrl: string
  note: string
  iconDataUrl: string | null
  initialNewIcon: IconInputDto | null
} | null>(null)

const entries = computed(() => store.catalogEntries.filter((e) => e.type === activeType.value))

function openCreate() {
  editorState.value = {
    id: null,
    title: `新建${activeType.value === 'COMPANY' ? '企业' : '应用'}预定义项`,
    type: activeType.value,
    isBuiltin: false,
    name: '',
    websiteUrl: '',
    note: '',
    iconDataUrl: null,
    initialNewIcon: null,
  }
}

function openEdit(entry: CatalogEntryDto) {
  editorState.value = {
    id: entry.id,
    title: entry.isBuiltin ? '编辑内置配置' : '编辑预定义项',
    type: entry.type,
    isBuiltin: entry.isBuiltin,
    name: entry.name,
    websiteUrl: entry.websiteUrl,
    note: entry.note,
    iconDataUrl: entry.iconDataUrl,
    initialNewIcon:
      entry.isBuiltin && !entry.isModified && entry.iconPngBase64
        ? { pngBase64: entry.iconPngBase64, width: entry.iconWidth, height: entry.iconHeight }
        : null,
  }
}

function openCopy(entry: CatalogEntryDto) {
  editorState.value = {
    id: null,
    title: '基于内置项新建',
    type: entry.type,
    isBuiltin: false,
    name: entry.name,
    websiteUrl: entry.websiteUrl,
    note: entry.note,
    iconDataUrl: entry.iconDataUrl,
    initialNewIcon: entry.iconPngBase64
      ? { pngBase64: entry.iconPngBase64, width: entry.iconWidth, height: entry.iconHeight }
      : null,
  }
}

async function handleSave(data: {
  name: string
  websiteUrl: string
  note: string
  newIcon: IconInputDto | null
  removeIcon: boolean
}) {
  const wid = store.currentWorkspaceId
  const ed = editorState.value
  if (!wid || !ed) return
  await api.saveCatalog(wid, ed.id, {
    type: ed.type,
    name: data.name,
    websiteUrl: data.websiteUrl,
    note: data.note,
    newIcon: data.newIcon,
    removeIcon: data.removeIcon,
    isBuiltin: ed.isBuiltin,
  })
  await store.refreshSilently()
  store.showToast('预定义项已保存')
}

async function removeEntry(entry: CatalogEntryDto) {
  const wid = store.currentWorkspaceId
  if (!wid) return
  if (!window.confirm(`确定删除预定义项“${entry.name}”吗？已创建的实际记录不会改变。`)) return
  try {
    await api.deleteCatalog(wid, entry.id)
    await store.refreshSilently()
    store.showToast('已删除预定义项')
  } catch (err: any) {
    store.showToast(err?.message || '删除失败', true)
  }
}

async function restoreEntry(entry: CatalogEntryDto) {
  const wid = store.currentWorkspaceId
  if (!wid) return
  if (!window.confirm(`将移除“${entry.name}”在当前空间的本地修改，恢复内置默认值。确定继续？`)) return
  try {
    await api.restoreBuiltinCatalog(wid, entry.id)
    await store.refreshSilently()
    store.showToast('已恢复内置默认配置')
  } catch (err: any) {
    store.showToast(err?.message || '恢复失败', true)
  }
}
</script>

<template>
  <ModalFrame title="预定义项管理" wide @close="emit('close')">
    <div style="display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px; gap: 8px">
      <div style="display: flex; gap: 6px">
        <button
          type="button"
          class="chip"
          :class="{ active: activeType === 'COMPANY' }"
          @click="activeType = 'COMPANY'"
        >企业预定义项</button>
        <button
          type="button"
          class="chip"
          :class="{ active: activeType === 'APP' }"
          @click="activeType = 'APP'"
        >应用预定义项</button>
      </div>
      <button class="btn btn-primary btn-sm" type="button" @click="openCreate">+ 新建预定义项</button>
    </div>

    <div v-if="entries.length === 0" class="empty-state">暂无预定义项</div>
    <div v-else style="display: flex; flex-direction: column; gap: 6px">
      <div v-for="entry in entries" :key="entry.id" class="list-card" style="margin: 0; cursor: default">
        <NameAvatar :name="entry.name" :icon-data-url="entry.iconDataUrl" :size="36" />
        <div style="flex: 1; min-width: 0">
          <div class="truncate" style="font-weight: 600">{{ entry.name }}</div>
          <div class="truncate" style="font-size: 12px; color: var(--muted)">
            {{ entry.isBuiltin ? (entry.isModified ? '内置 · 已修改' : '内置') : '自定义' }}
            <template v-if="entry.websiteUrl"> · {{ entry.websiteUrl }}</template>
          </div>
        </div>
        <div class="row-actions">
          <button class="btn btn-outline btn-sm" type="button" @click="openEdit(entry)">编辑</button>
          <button v-if="entry.isBuiltin" class="btn btn-ghost btn-sm" type="button" @click="openCopy(entry)">
            复制新建
          </button>
          <button
            v-if="entry.isBuiltin && entry.isModified"
            class="btn btn-ghost btn-sm"
            type="button"
            @click="restoreEntry(entry)"
          >恢复默认</button>
          <button
            v-if="!entry.isBuiltin"
            class="btn btn-danger-outline btn-sm"
            type="button"
            @click="removeEntry(entry)"
          >删除</button>
        </div>
      </div>
    </div>

    <template #footer>
      <button class="btn btn-primary" type="button" @click="emit('close')">完成</button>
    </template>
  </ModalFrame>

  <RecordFormModal
    v-if="editorState"
    mode="catalog"
    :title="editorState.title"
    :catalog-type="editorState.type"
    :initial-name="editorState.name"
    :initial-website="editorState.websiteUrl"
    :initial-note="editorState.note"
    :initial-icon-data-url="editorState.iconDataUrl"
    :initial-new-icon="editorState.initialNewIcon"
    :show-template-picker="false"
    :on-submit="handleSave"
    @close="editorState = null"
  />
</template>
