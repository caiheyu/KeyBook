<script setup lang="ts">
import { ref } from 'vue'
import { ApiError } from '../api/client'
import { useVaultStore } from '../stores/vault'

const store = useVaultStore()
const passcode = ref('')
const submitting = ref(false)
const errorText = ref<string | null>(null)
const rotatedHint = ref(false)

function onInput(e: Event) {
  const raw = (e.target as HTMLInputElement).value
    .toUpperCase()
    .replace(/[^A-Z0-9]/g, '')
    .slice(0, 8)
  passcode.value = raw.length > 4 ? `${raw.slice(0, 4)}-${raw.slice(4)}` : raw
}

async function submit() {
  if (!passcode.value.trim() || submitting.value) return
  submitting.value = true
  errorText.value = null
  rotatedHint.value = false
  try {
    await store.login(passcode.value)
  } catch (err) {
    if (err instanceof ApiError) {
      errorText.value = err.message
      rotatedHint.value = Boolean(err.passcodeRotated)
      if (err.passcodeRotated) passcode.value = ''
    } else {
      errorText.value = '无法连接到手机服务，请确认局域网访问已开启'
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="login-shell">
    <div class="card login-card">
      <div style="display: flex; align-items: center; gap: 14px; margin-bottom: 22px">
        <div class="brand-mark">K</div>
        <div>
          <h2 style="margin: 0; font-size: 20px">密钥册 · 局域网桌面端</h2>
          <div style="color: var(--muted); font-size: 13px; margin-top: 2px">
            TLS 加密连接 · 仅当前页面内存会话
          </div>
        </div>
      </div>

      <div
        v-if="store.logoutReason"
        style="
          padding: 10px 12px;
          border-radius: 10px;
          background: var(--tertiary-container);
          color: var(--on-tertiary-container);
          font-size: 13px;
          margin-bottom: 16px;
        "
      >
        {{ store.logoutReason }}
      </div>

      <form @submit.prevent="submit">
        <div class="field">
          <label for="passcode-input">手机上显示的一次性访问密码</label>
          <input
            id="passcode-input"
            :value="passcode"
            class="input mono"
            :class="{ error: !!errorText }"
            style="font-size: 20px; letter-spacing: 3px; text-align: center; padding: 12px"
            placeholder="XXXX-XXXX"
            autocomplete="off"
            autofocus
            @input="onInput"
          />
          <div v-if="errorText" class="field-error">{{ errorText }}</div>
          <div v-else class="field-hint">
            请在手机「设置 → 局域网访问」查看当前 8 位随机短密码（连续输错 5 次将自动刷新）
          </div>
        </div>

        <button
          class="btn btn-primary"
          type="submit"
          style="width: 100%; padding: 11px; font-size: 15px"
          :disabled="submitting || passcode.replace('-', '').length < 8"
        >
          {{ submitting ? '正在验证…' : '解锁进入密钥册' }}
        </button>
      </form>

      <div
        style="
          margin-top: 20px;
          padding-top: 14px;
          border-top: 1px solid var(--outline-variant);
          font-size: 12px;
          color: var(--muted);
          display: flex;
          justify-content: space-between;
          align-items: center;
        "
      >
        <span>关闭或刷新本页即自动退出登录</span>
        <button class="btn btn-ghost btn-sm" type="button" @click="store.toggleTheme">
          {{ store.darkMode ? '切换浅色' : '切换深色' }}
        </button>
      </div>
    </div>
  </div>
</template>
