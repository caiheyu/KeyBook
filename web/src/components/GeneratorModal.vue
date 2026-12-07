<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { api } from '../api/client'
import type { GeneratorPresetDto, GeneratorSelectionDto, PasswordRulesDto } from '../api/types'
import { useVaultStore } from '../stores/vault'
import ModalFrame from './ModalFrame.vue'

const emit = defineEmits<{ close: [] }>()
const store = useVaultStore()

const defaultRules: PasswordRulesDto = {
  length: 16,
  lower: true,
  upper: true,
  digits: true,
  symbols: true,
  symbolChars: '!@#$%^&*-_=+?',
  excludeAmbiguous: false,
  guaranteeEachCategory: true,
}

const rules = ref<PasswordRulesDto>({ ...defaultRules })
const lengthText = ref('16')
const selected = ref<GeneratorSelectionDto | null>(null)
const result = ref('')
const visible = ref(false)
const rulesExpanded = ref(false)
const error = ref<string | null>(null)

const managing = ref(false)
const editingPreset = ref<{ id: string | null; name: string; rules: PasswordRulesDto } | null>(null)
const presetName = ref('')
const presetBusy = ref(false)
const presetError = ref<string | null>(null)

const sortedPresets = computed(() =>
  [...store.generatorPresets].sort((a, b) => {
    const aDef = isDefault(a) ? 1 : 0
    const bDef = isDefault(b) ? 1 : 0
    if (aDef !== bDef) return bDef - aDef
    return (b.builtin ? 1 : 0) - (a.builtin ? 1 : 0)
  }),
)

const selectedPreset = computed<GeneratorPresetDto | null>(() => {
  if (!selected.value) return null
  return (
    store.generatorPresets.find(
      (p) => (p.builtin ? 'BUILTIN' : 'CUSTOM') === selected.value?.kind && p.id === selected.value?.id,
    ) ?? null
  )
})

const summaryText = computed(() => {
  const parts = [`${rules.value.length} 位`]
  if (rules.value.lower) parts.push('a–z')
  if (rules.value.upper) parts.push('A–Z')
  if (rules.value.digits) parts.push('0–9')
  if (rules.value.symbols) parts.push('符号')
  if (rules.value.excludeAmbiguous) parts.push('排除易混')
  if (rules.value.guaranteeEachCategory) parts.push('全类覆盖')
  return parts.join(' · ')
})

const lengthError = computed(() => {
  const n = Number(lengthText.value)
  if (!Number.isInteger(n) || n < 4 || n > 128) return '密码长度须为 4–128'
  return null
})

function isDefault(p: GeneratorPresetDto): boolean {
  const kind = p.builtin ? 'BUILTIN' : 'CUSTOM'
  return store.defaultGenerator.kind === kind && store.defaultGenerator.id === p.id
}

function isSelected(p: GeneratorPresetDto): boolean {
  if (!selected.value) return false
  const kind = p.builtin ? 'BUILTIN' : 'CUSTOM'
  return selected.value.kind === kind && selected.value.id === p.id
}

async function regenerate(targetRules: PasswordRulesDto = rules.value) {
  error.value = null
  try {
    const res = await api.generatePassword(targetRules)
    result.value = res.password
  } catch (err: any) {
    error.value = err?.message || '规则无效'
  }
}

function pickPreset(p: GeneratorPresetDto) {
  selected.value = { kind: p.builtin ? 'BUILTIN' : 'CUSTOM', id: p.id }
  rules.value = { ...p.rules }
  lengthText.value = String(p.rules.length)
  regenerate(p.rules)
}

function updateCustomRules(next: PasswordRulesDto, syncLength = false) {
  rules.value = next
  if (syncLength) lengthText.value = String(next.length)
  selected.value = null
  if (next.length >= 4 && next.length <= 128) {
    regenerate(next)
  }
}

function onLengthInput(e: Event) {
  const val = (e.target as HTMLInputElement).value
  lengthText.value = val
  const num = Number(val)
  if (Number.isInteger(num) && num >= 4 && num <= 128) {
    updateCustomRules({ ...rules.value, length: num })
  }
}

function openPresetEditor(id: string | null, name: string, presetRules: PasswordRulesDto) {
  editingPreset.value = { id, name, rules: { ...presetRules } }
  presetName.value = name
  presetError.value = null
}

async function savePreset() {
  const wid = store.currentWorkspaceId
  const editing = editingPreset.value
  if (!wid || !editing) return
  presetBusy.value = true
  presetError.value = null
  try {
    const saved = await api.saveGeneratorPreset(wid, editing.id, presetName.value, editing.rules)
    await store.refreshSilently()
    if (editing.id && selected.value?.id === editing.id) {
      rules.value = { ...saved.rules }
      lengthText.value = String(saved.rules.length)
      regenerate(saved.rules)
    }
    editingPreset.value = null
    store.showToast(editing.id ? '已更新生成器预设' : '已保存为新预设')
  } catch (err: any) {
    presetError.value = err?.message || '保存预设失败'
  } finally {
    presetBusy.value = false
  }
}

async function removePreset(p: GeneratorPresetDto) {
  const wid = store.currentWorkspaceId
  if (!wid) return
  if (!window.confirm(`确定永久删除生成器预设“${p.name}”吗？已保存的密码不会改变。`)) return
  try {
    await api.deleteGeneratorPreset(wid, p.id)
    await store.refreshSilently()
    store.showToast('已删除预设')
  } catch (err: any) {
    store.showToast(err?.message || '删除失败', true)
  }
}

async function setAsDefault(p: GeneratorPresetDto) {
  const wid = store.currentWorkspaceId
  if (!wid) return
  try {
    await api.setDefaultGenerator(wid, { kind: p.builtin ? 'BUILTIN' : 'CUSTOM', id: p.id })
    await store.refreshSilently()
    store.showToast(`已将“${p.name}”设为默认预设`)
  } catch (err: any) {
    store.showToast(err?.message || '设置失败', true)
  }
}

onMounted(() => {
  const def = store.generatorPresets.find(isDefault) ?? store.generatorPresets[0]
  if (def) {
    pickPreset(def)
  } else {
    regenerate()
  }
})
</script>

<template>
  <ModalFrame title="密码生成器" wide @close="emit('close')">
    <!-- Sub-view: Preset Editor -->
    <template v-if="editingPreset">
      <div class="field">
        <label>预设名称</label>
        <input v-model="presetName" class="input" placeholder="最多 40 个字符" maxlength="40" autofocus />
      </div>
      <div class="field">
        <label>密码长度：{{ editingPreset.rules.length }} 位</label>
        <input
          v-model.number="editingPreset.rules.length"
          type="range"
          min="4"
          max="128"
          style="width: 100%"
        />
      </div>
      <div style="display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 12px">
        <button
          type="button"
          class="chip"
          :class="{ active: editingPreset.rules.lower }"
          @click="editingPreset.rules.lower = !editingPreset.rules.lower"
        >小写 a–z</button>
        <button
          type="button"
          class="chip"
          :class="{ active: editingPreset.rules.upper }"
          @click="editingPreset.rules.upper = !editingPreset.rules.upper"
        >大写 A–Z</button>
        <button
          type="button"
          class="chip"
          :class="{ active: editingPreset.rules.digits }"
          @click="editingPreset.rules.digits = !editingPreset.rules.digits"
        >数字 0–9</button>
        <button
          type="button"
          class="chip"
          :class="{ active: editingPreset.rules.symbols }"
          @click="editingPreset.rules.symbols = !editingPreset.rules.symbols"
        >符号 !@#</button>
      </div>
      <div v-if="editingPreset.rules.symbols" class="field">
        <label>符号集</label>
        <input v-model="editingPreset.rules.symbolChars" class="input mono" />
      </div>
      <label style="display: flex; align-items: center; gap: 8px; margin-bottom: 8px; cursor: pointer">
        <input v-model="editingPreset.rules.excludeAmbiguous" type="checkbox" /> 排除易混字符
      </label>
      <label style="display: flex; align-items: center; gap: 8px; margin-bottom: 10px; cursor: pointer">
        <input v-model="editingPreset.rules.guaranteeEachCategory" type="checkbox" /> 保证每类至少一个
      </label>
      <div v-if="presetError" class="field-error">{{ presetError }}</div>
      <div style="display: flex; justify-content: flex-end; gap: 8px; margin-top: 14px">
        <button class="btn btn-outline" type="button" @click="editingPreset = null">返回</button>
        <button class="btn btn-primary" type="button" :disabled="presetBusy" @click="savePreset">
          {{ presetBusy ? '保存中…' : '保存预设' }}
        </button>
      </div>
    </template>

    <!-- Sub-view: Preset Manager -->
    <template v-else-if="managing">
      <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px">
        <strong>管理生成器预设</strong>
        <button class="btn btn-outline btn-sm" type="button" @click="managing = false">返回生成器</button>
      </div>
      <div
        v-for="p in sortedPresets"
        :key="`${p.builtin}:${p.id}`"
        class="list-card"
        style="cursor: default"
      >
        <div style="flex: 1; min-width: 0">
          <div style="font-weight: 600">
            {{ p.name }}
            <span v-if="isDefault(p)" class="badge" style="margin-left: 6px">默认</span>
          </div>
          <div style="font-size: 12px; color: var(--muted)">
            {{ p.builtin ? '内置' : '自定义' }} · {{ p.rules.length }} 位
          </div>
        </div>
        <div class="row-actions">
          <button
            class="btn btn-ghost btn-sm"
            type="button"
            :disabled="isDefault(p)"
            @click="setAsDefault(p)"
          >设为默认</button>
          <button
            v-if="p.builtin"
            class="btn btn-outline btn-sm"
            type="button"
            @click="openPresetEditor(null, '', p.rules)"
          >基于此新建</button>
          <template v-else>
            <button
              class="btn btn-outline btn-sm"
              type="button"
              @click="openPresetEditor(p.id, p.name, p.rules)"
            >编辑</button>
            <button
              class="btn btn-danger-outline btn-sm"
              type="button"
              @click="removePreset(p)"
            >删除</button>
          </template>
        </div>
      </div>
    </template>

    <!-- Main Generator view -->
    <template v-else>
      <div class="card" style="padding: 16px; margin-bottom: 14px">
        <div style="display: flex; align-items: center; justify-content: space-between; margin-bottom: 10px">
          <span style="font-size: 13px; color: var(--muted); font-weight: 600">
            {{ selectedPreset ? selectedPreset.name : '本次自定义' }}
          </span>
          <span class="badge">{{ rules.length }} 位</span>
        </div>

        <div class="secret-row" style="padding: 12px 14px">
          <div class="secret-value mono" style="font-size: 16px">
            {{ visible ? result : '•'.repeat(Math.min(result.length, 24)) }}
          </div>
          <button class="btn btn-ghost btn-sm" type="button" @click="visible = !visible">
            {{ visible ? '隐藏' : '显示' }}
          </button>
        </div>

        <div style="display: flex; gap: 10px; margin-top: 12px">
          <button
            class="btn btn-outline"
            style="flex: 1"
            type="button"
            :disabled="!!lengthError"
            @click="regenerate()"
          >
            重新生成
          </button>
          <button
            class="btn btn-primary"
            style="flex: 1"
            type="button"
            :disabled="!result || !!lengthError || !!error"
            @click="store.copyText('生成的密码', result, true)"
          >
            复制密码
          </button>
        </div>
        <div v-if="lengthError || error" class="field-error" style="margin-top: 8px">
          {{ lengthError || error }}
        </div>
      </div>

      <!-- Quick presets strip -->
      <div style="display: flex; align-items: center; justify-content: space-between; margin-bottom: 8px">
        <span style="font-size: 12.5px; color: var(--muted); font-weight: 600">快速预设</span>
        <div style="display: flex; gap: 6px">
          <button
            v-if="!selected && !lengthError && !error"
            class="btn btn-ghost btn-sm"
            type="button"
            @click="openPresetEditor(null, '', rules)"
          >另存为预设</button>
          <button
            v-if="selectedPreset && !selectedPreset.builtin"
            class="btn btn-ghost btn-sm"
            type="button"
            @click="openPresetEditor(selectedPreset.id, selectedPreset.name, selectedPreset.rules)"
          >编辑预设</button>
          <button class="btn btn-ghost btn-sm" type="button" @click="managing = true">管理预设</button>
        </div>
      </div>
      <div style="display: flex; flex-wrap: wrap; gap: 8px; margin-bottom: 14px">
        <button
          v-for="p in sortedPresets"
          :key="`${p.builtin}:${p.id}`"
          type="button"
          class="chip"
          :class="{ active: isSelected(p) }"
          @click="pickPreset(p)"
        >
          <span v-if="isDefault(p)">★</span>
          {{ p.name }}
        </button>
      </div>

      <!-- Collapsible custom rules card -->
      <div class="card">
        <div
          style="
            padding: 12px 14px;
            display: flex;
            align-items: center;
            justify-content: space-between;
            cursor: pointer;
          "
          @click="rulesExpanded = !rulesExpanded"
        >
          <div>
            <div style="font-weight: 600">自定义规则</div>
            <div style="font-size: 12px; color: var(--muted)">{{ summaryText }}</div>
          </div>
          <span style="color: var(--muted)">{{ rulesExpanded ? '▲ 收起' : '▼ 展开' }}</span>
        </div>

        <div
          v-if="rulesExpanded"
          style="padding: 14px; border-top: 1px solid var(--outline-variant)"
        >
          <div style="display: flex; align-items: center; gap: 12px; margin-bottom: 8px">
            <span style="flex: 1; font-weight: 500">密码长度</span>
            <input
              :value="lengthText"
              class="input mono"
              style="width: 84px; text-align: center"
              @input="onLengthInput"
            />
          </div>
          <input
            :value="rules.length"
            type="range"
            min="4"
            max="128"
            style="width: 100%; margin-bottom: 12px"
            @input="updateCustomRules({ ...rules, length: Number(($event.target as HTMLInputElement).value) }, true)"
          />
          <div style="display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin-bottom: 10px">
            <button
              type="button"
              class="chip"
              :class="{ active: rules.lower }"
              @click="updateCustomRules({ ...rules, lower: !rules.lower })"
            >小写 a–z</button>
            <button
              type="button"
              class="chip"
              :class="{ active: rules.upper }"
              @click="updateCustomRules({ ...rules, upper: !rules.upper })"
            >大写 A–Z</button>
            <button
              type="button"
              class="chip"
              :class="{ active: rules.digits }"
              @click="updateCustomRules({ ...rules, digits: !rules.digits })"
            >数字 0–9</button>
            <button
              type="button"
              class="chip"
              :class="{ active: rules.symbols }"
              @click="updateCustomRules({ ...rules, symbols: !rules.symbols })"
            >符号 !@#</button>
          </div>
          <div v-if="rules.symbols" class="field">
            <label>符号集</label>
            <input
              :value="rules.symbolChars"
              class="input mono"
              @input="updateCustomRules({ ...rules, symbolChars: ($event.target as HTMLInputElement).value })"
            />
          </div>
          <label style="display: flex; align-items: center; gap: 8px; margin-bottom: 8px; cursor: pointer">
            <input
              :checked="rules.excludeAmbiguous"
              type="checkbox"
              @change="updateCustomRules({ ...rules, excludeAmbiguous: ($event.target as HTMLInputElement).checked })"
            />
            排除易混字符
          </label>
          <label style="display: flex; align-items: center; gap: 8px; margin-bottom: 12px; cursor: pointer">
            <input
              :checked="rules.guaranteeEachCategory"
              type="checkbox"
              @change="updateCustomRules({ ...rules, guaranteeEachCategory: ($event.target as HTMLInputElement).checked })"
            />
            保证每类至少一个
          </label>
          <button
            class="btn btn-outline"
            style="width: 100%"
            type="button"
            :disabled="!!lengthError || !!error"
            @click="openPresetEditor(null, '', rules)"
          >
            另存为预设
          </button>
        </div>
      </div>
    </template>

    <template #footer>
      <button class="btn btn-primary" type="button" @click="emit('close')">完成</button>
    </template>
  </ModalFrame>
</template>
