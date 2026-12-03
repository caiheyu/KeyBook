<script setup lang="ts">
import { ref } from 'vue'
import ModalFrame from './ModalFrame.vue'

const props = defineProps<{
  title: string
  sourceLabel: string
  itemName: string
  targets: { id: string; label: string }[]
  onConfirmMove: (targetId: string) => Promise<void>
}>()

const emit = defineEmits<{ close: [] }>()
const selectedId = ref<string | null>(null)
const selectedLabel = ref('')
const busy = ref(false)
const error = ref<string | null>(null)

function pick(t: { id: string; label: string }) {
  selectedId.value = t.id
  selectedLabel.value = t.label
  error.value = null
}

async function confirm() {
  if (!selectedId.value || busy.value) return
  busy.value = true
  error.value = null
  try {
    await props.onConfirmMove(selectedId.value)
    emit('close')
  } catch (err: any) {
    error.value = err?.message || '移动失败'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <ModalFrame :title="selectedId ? '确认移动？' : title" @close="emit('close')">
    <template v-if="!selectedId">
      <div v-if="targets.length === 0" class="empty-state">暂无其他可用目标</div>
      <div v-else style="display: flex; flex-direction: column; gap: 6px">
        <div
          v-for="t in targets"
          :key="t.id"
          class="list-card"
          style="margin: 0; justify-content: space-between"
          @click="pick(t)"
        >
          <span>{{ t.label }}</span>
          <span style="color: var(--muted)">→</span>
        </div>
      </div>
    </template>
    <template v-else>
      <div style="padding: 12px; border-radius: 10px; background: var(--surface-low); line-height: 1.8">
        <div><strong>{{ sourceLabel }} / {{ itemName }}</strong></div>
        <div style="color: var(--primary)">→ {{ selectedLabel }}</div>
      </div>
      <div v-if="error" class="field-error" style="margin-top: 10px">{{ error }}</div>
    </template>

    <template #footer>
      <button v-if="selectedId" class="btn btn-outline" type="button" @click="selectedId = null">上一步</button>
      <button class="btn btn-outline" type="button" @click="emit('close')">取消</button>
      <button v-if="selectedId" class="btn btn-primary" type="button" :disabled="busy" @click="confirm">
        {{ busy ? '移动中…' : '确认移动' }}
      </button>
    </template>
  </ModalFrame>
</template>
