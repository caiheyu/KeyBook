<script setup lang="ts">
import { ref } from 'vue'
import { api } from '../api/client'
import type { WorkspaceDto } from '../api/types'
import { useVaultStore } from '../stores/vault'
import ModalFrame from './ModalFrame.vue'

const emit = defineEmits<{ close: [] }>()
const store = useVaultStore()

const editing = ref<{ id: string | null; name: string } | null>(null)
const pendingDelete = ref<WorkspaceDto | null>(null)
const busy = ref(false)
const error = ref<string | null>(null)

async function saveWorkspace() {
  if (!editing.value || !editing.value.name.trim() || busy.value) return
  busy.value = true
  error.value = null
  try {
    if (editing.value.id) {
      await api.renameWorkspace(editing.value.id, editing.value.name)
      store.showToast('已重命名工作空间')
    } else {
      const created = await api.createWorkspace(editing.value.name)
      await store.switchWorkspace(created.id)
      store.showToast('已创建并切换到新工作空间')
    }
    editing.value = null
    await store.refreshSilently()
  } catch (err: any) {
    error.value = err?.message || '保存失败'
  } finally {
    busy.value = false
  }
}

async function confirmDelete() {
  const ws = pendingDelete.value
  if (!ws || busy.value) return
  busy.value = true
  error.value = null
  try {
    await api.deleteWorkspace(ws.id)
    pendingDelete.value = null
    await store.refreshSilently()
    store.showToast(`已永久删除工作空间“${ws.name}”`)
  } catch (err: any) {
    error.value = err?.message || '删除失败'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <ModalFrame title="管理工作空间" @close="emit('close')">
    <template v-if="editing">
      <div class="field">
        <label>{{ editing.id ? '重命名工作空间' : '新建工作空间名称' }}</label>
        <input v-model="editing.name" class="input" maxlength="40" placeholder="最多 40 个字符" autofocus />
      </div>
      <div v-if="error" class="field-error">{{ error }}</div>
      <div style="display: flex; justify-content: flex-end; gap: 8px; margin-top: 12px">
        <button class="btn btn-outline" type="button" @click="editing = null; error = null">取消</button>
        <button class="btn btn-primary" type="button" :disabled="busy || !editing.name.trim()" @click="saveWorkspace">
          保存
        </button>
      </div>
    </template>

    <template v-else-if="pendingDelete">
      <div style="line-height: 1.7">
        将永久删除“<strong>{{ pendingDelete.name }}</strong>”及其自定义预设、内置预设修改和生成器配置。空间内如有企业，删除会被阻止。此操作无法恢复。
      </div>
      <div v-if="error" class="field-error" style="margin-top: 10px">{{ error }}</div>
      <div style="display: flex; justify-content: flex-end; gap: 8px; margin-top: 16px">
        <button class="btn btn-outline" type="button" @click="pendingDelete = null; error = null">取消</button>
        <button class="btn btn-danger" type="button" :disabled="busy" @click="confirmDelete">永久删除</button>
      </div>
    </template>

    <template v-else>
      <div style="display: flex; flex-direction: column; gap: 8px; margin-bottom: 14px">
        <div
          v-for="ws in store.workspaces"
          :key="ws.id"
          class="list-card"
          style="margin: 0; cursor: default"
        >
          <div style="flex: 1; min-width: 0">
            <div style="font-weight: 600">
              {{ ws.name }}
              <span v-if="ws.id === store.currentWorkspaceId" class="badge" style="margin-left: 6px">当前</span>
            </div>
            <div style="font-size: 12px; color: var(--muted)">
              {{ ws.companyCount }} 个企业 · {{ ws.accountCount }} 个账号
            </div>
          </div>
          <div class="row-actions">
            <button
              v-if="ws.id !== store.currentWorkspaceId"
              class="btn btn-tonal btn-sm"
              type="button"
              :disabled="store.transferLocked"
              @click="store.switchWorkspace(ws.id)"
            >切换</button>
            <button
              class="btn btn-outline btn-sm"
              type="button"
              :disabled="store.transferLocked"
              @click="editing = { id: ws.id, name: ws.name }; error = null"
            >重命名</button>
            <button
              class="btn btn-danger-outline btn-sm"
              type="button"
              :disabled="store.workspaces.length <= 1 || store.transferLocked"
              @click="pendingDelete = ws; error = null"
            >删除</button>
          </div>
        </div>
      </div>
      <button
        class="btn btn-outline"
        style="width: 100%"
        type="button"
        :disabled="store.transferLocked"
        @click="editing = { id: null, name: '' }; error = null"
      >+ 新建工作空间</button>
    </template>

    <template #footer>
      <button class="btn btn-primary" type="button" @click="emit('close')">完成</button>
    </template>
  </ModalFrame>
</template>
