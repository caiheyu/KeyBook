<script setup lang="ts">
import { computed, ref } from 'vue'
import { api } from '../api/client'
import type { PasswordRulesDto } from '../api/types'
import { useVaultStore } from '../stores/vault'
import ModalFrame from './ModalFrame.vue'

const props = defineProps<{
  mode: 'account' | 'secret'
  title: string
  initialName?: string
  initialLogin?: string
  initialPassword?: string
  initialNote?: string
  onSubmit: (data: { name: string; login: string; password: string; note: string }) => Promise<void>
}>()

const emit = defineEmits<{ close: [] }>()
const store = useVaultStore()

const name = ref(props.initialName ?? '')
const login = ref(props.initialLogin ?? '')
const password = ref(props.initialPassword ?? '')
const note = ref(props.initialNote ?? '')
const showPwd = ref(false)
const busy = ref(false)
const error = ref<string | null>(null)

const quickGenOpen = ref(false)
const pendingReplace = ref<string | null>(null)

const canSave = computed(() => {
  if (busy.value) return false
  if (!name.value.trim() || !password.value) return false
  if (props.mode === 'account' && !login.value) return false
  return true
})

async function generateWithRules(rules: PasswordRulesDto) {
  error.value = null
  try {
    const res = await api.generatePassword(rules)
    if (!password.value) {
      password.value = res.password
      quickGenOpen.value = false
    } else {
      pendingReplace.value = res.password
    }
  } catch (err: any) {
    error.value = err?.message || '生成密码失败'
  }
}

function confirmReplace() {
  if (pendingReplace.value !== null) {
    password.value = pendingReplace.value
    pendingReplace.value = null
    quickGenOpen.value = false
  }
}

async function submit() {
  if (!canSave.value) return
  busy.value = true
  error.value = null
  try {
    await props.onSubmit({
      name: name.value,
      login: login.value,
      password: password.value,
      note: note.value,
    })
    emit('close')
  } catch (err: any) {
    error.value = err?.message || '保存失败'
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <ModalFrame :title="title" @close="emit('close')">
    <div class="field">
      <label>{{ mode === 'account' ? '账号名称' : '自定义名称' }}</label>
      <input v-model="name" class="input" placeholder="如：主账号 / 恢复码 / 支付密码" autofocus />
    </div>

    <div v-if="mode === 'account'" class="field">
      <label>登录账号</label>
      <input v-model="login" class="input mono" placeholder="用户名 / 邮箱 / 手机号" />
    </div>

    <div class="field">
      <label>{{ mode === 'account' ? '登录密码' : '密码' }}</label>
      <div style="display: flex; gap: 6px">
        <input
          v-model="password"
          :type="showPwd ? 'text' : 'password'"
          class="input mono"
          autocomplete="new-password"
          placeholder="输入或点击右侧生成"
        />
        <button class="btn btn-outline btn-sm" type="button" @click="showPwd = !showPwd">
          {{ showPwd ? '隐藏' : '显示' }}
        </button>
        <button class="btn btn-tonal btn-sm" type="button" @click="quickGenOpen = !quickGenOpen">
          生成
        </button>
      </div>

      <div
        v-if="quickGenOpen"
        class="card"
        style="padding: 10px; margin-top: 8px; background: var(--surface-low)"
      >
        <div style="font-size: 12px; color: var(--muted); margin-bottom: 8px">点击预设快速生成密码：</div>
        <div style="display: flex; flex-wrap: wrap; gap: 6px">
          <button
            v-for="p in store.generatorPresets"
            :key="`${p.builtin}:${p.id}`"
            class="chip"
            type="button"
            @click="generateWithRules(p.rules)"
          >
            {{ p.name }} · {{ p.rules.length }}位
          </button>
        </div>

        <div
          v-if="pendingReplace !== null"
          style="
            margin-top: 10px;
            padding: 10px;
            border-radius: 8px;
            background: var(--tertiary-container);
            color: var(--on-tertiary-container);
            font-size: 12.5px;
          "
        >
          <div>当前密码字段已有内容，确认后才会替换。</div>
          <div style="display: flex; gap: 8px; margin-top: 8px">
            <button class="btn btn-outline btn-sm" type="button" @click="pendingReplace = null">取消</button>
            <button class="btn btn-primary btn-sm" type="button" @click="confirmReplace">确认替换</button>
          </div>
        </div>
      </div>
    </div>

    <div class="field">
      <label>备注（可选）</label>
      <textarea v-model="note" class="textarea" placeholder="补充说明"></textarea>
    </div>

    <div v-if="error" class="field-error">{{ error }}</div>

    <template #footer>
      <button class="btn btn-outline" type="button" @click="emit('close')">取消</button>
      <button class="btn btn-primary" type="button" :disabled="!canSave" @click="submit">
        {{ busy ? '保存中…' : '保存' }}
      </button>
    </template>
  </ModalFrame>
</template>
