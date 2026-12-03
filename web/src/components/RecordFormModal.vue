<script setup lang="ts">
import { computed, ref } from 'vue'
import { api } from '../api/client'
import type { CatalogEntryDto, CatalogType, IconInputDto, WebsiteIconCandidateDto } from '../api/types'
import { useVaultStore } from '../stores/vault'
import ModalFrame from './ModalFrame.vue'
import NameAvatar from './NameAvatar.vue'

const props = defineProps<{
  mode: 'company' | 'app' | 'catalog'
  title: string
  catalogType: CatalogType
  initialName?: string
  initialWebsite?: string
  initialNote?: string
  initialIconDataUrl?: string | null
  initialNewIcon?: IconInputDto | null
  showTemplatePicker?: boolean
  onSubmit: (data: {
    name: string
    websiteUrl: string
    note: string
    newIcon: IconInputDto | null
    removeIcon: boolean
  }) => Promise<void>
}>()

const emit = defineEmits<{ close: [] }>()
const store = useVaultStore()

const name = ref(props.initialName ?? '')
const websiteUrl = ref(props.initialWebsite ?? '')
const note = ref(props.initialNote ?? '')
const previewDataUrl = ref<string | null>(props.initialIconDataUrl ?? null)
const newIcon = ref<IconInputDto | null>(props.initialNewIcon ?? null)
const removeIcon = ref(false)

const busy = ref(false)
const iconBusy = ref(false)
const error = ref<string | null>(null)
const templatePickerOpen = ref(false)
const httpConfirmOpen = ref(false)
const candidates = ref<WebsiteIconCandidateDto[]>([])

const templates = computed<CatalogEntryDto[]>(() =>
  store.catalogEntries.filter((e) => e.type === props.catalogType),
)

const canSave = computed(() => name.value.trim().length > 0 && !busy.value && !iconBusy.value)

function applyTemplate(entry: CatalogEntryDto) {
  name.value = entry.name
  websiteUrl.value = entry.websiteUrl
  note.value = entry.note
  if (entry.iconPngBase64 && entry.iconDataUrl) {
    previewDataUrl.value = entry.iconDataUrl
    newIcon.value = {
      pngBase64: entry.iconPngBase64,
      width: entry.iconWidth,
      height: entry.iconHeight,
    }
    removeIcon.value = false
  } else {
    previewDataUrl.value = null
    newIcon.value = null
    removeIcon.value = true
  }
  templatePickerOpen.value = false
}

async function onFileSelected(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  iconBusy.value = true
  error.value = null
  try {
    const buffer = await file.arrayBuffer()
    const normalized = await api.normalizeIcon(buffer)
    previewDataUrl.value = normalized.dataUrl
    newIcon.value = {
      pngBase64: normalized.pngBase64,
      width: normalized.width,
      height: normalized.height,
    }
    removeIcon.value = false
  } catch (err: any) {
    error.value = err?.message || '处理图标失败'
  } finally {
    iconBusy.value = false
  }
}

function triggerWebsiteFetch() {
  if (!websiteUrl.value.trim()) {
    error.value = '请先填写官网地址'
    return
  }
  if (websiteUrl.value.trim().toLowerCase().startsWith('http://')) {
    httpConfirmOpen.value = true
  } else {
    doWebsiteFetch(false)
  }
}

async function doWebsiteFetch(allowHttp: boolean) {
  httpConfirmOpen.value = false
  iconBusy.value = true
  error.value = null
  try {
    const res = await api.fetchWebsiteIcons(websiteUrl.value.trim(), allowHttp)
    if (res.candidates.length === 0) {
      error.value = '未找到可用官网图标'
    } else {
      candidates.value = res.candidates
    }
  } catch (err: any) {
    error.value = err?.message || '从官网获取图标失败'
  } finally {
    iconBusy.value = false
  }
}

function pickCandidate(c: WebsiteIconCandidateDto) {
  previewDataUrl.value = c.dataUrl
  newIcon.value = { pngBase64: c.pngBase64, width: c.width, height: c.height }
  removeIcon.value = false
  candidates.value = []
}

function clearIcon() {
  previewDataUrl.value = null
  newIcon.value = null
  removeIcon.value = true
}

async function submit() {
  if (!canSave.value) return
  busy.value = true
  error.value = null
  try {
    await props.onSubmit({
      name: name.value,
      websiteUrl: websiteUrl.value,
      note: note.value,
      newIcon: newIcon.value,
      removeIcon: removeIcon.value,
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
    <div v-if="showTemplatePicker && templates.length > 0" style="margin-bottom: 14px">
      <button
        class="btn btn-outline"
        style="width: 100%"
        type="button"
        @click="templatePickerOpen = !templatePickerOpen"
      >
        {{ templatePickerOpen ? '收起预定义项列表' : '从预定义项快速填充' }}
      </button>
      <div
        v-if="templatePickerOpen"
        class="card"
        style="max-height: 200px; overflow-y: auto; margin-top: 8px; padding: 6px"
      >
        <div
          v-for="entry in templates"
          :key="entry.id"
          class="list-card"
          style="margin-bottom: 4px; padding: 7px 10px"
          @click="applyTemplate(entry)"
        >
          <NameAvatar :name="entry.name" :icon-data-url="entry.iconDataUrl" :size="28" />
          <div class="truncate" style="flex: 1; font-weight: 500">{{ entry.name }}</div>
          <span class="badge badge-muted">{{ entry.isBuiltin ? '内置' : '自定义' }}</span>
        </div>
      </div>
    </div>

    <!-- Icon editor block -->
    <div class="card" style="padding: 14px; margin-bottom: 14px; background: var(--surface-low)">
      <div style="display: flex; align-items: center; gap: 14px">
        <NameAvatar :name="name || '?'" :icon-data-url="previewDataUrl" :size="52" />
        <div style="flex: 1; display: flex; flex-wrap: wrap; gap: 8px">
          <label class="btn btn-outline btn-sm" style="cursor: pointer">
            {{ previewDataUrl ? '替换图片' : '上传图片' }}
            <input type="file" accept="image/*,.ico,.svg" hidden :disabled="iconBusy" @change="onFileSelected" />
          </label>
          <button
            class="btn btn-outline btn-sm"
            type="button"
            :disabled="iconBusy"
            @click="triggerWebsiteFetch"
          >
            {{ iconBusy ? '处理中…' : '从官网获取图标' }}
          </button>
          <button
            v-if="previewDataUrl"
            class="btn btn-danger-outline btn-sm"
            type="button"
            :disabled="iconBusy"
            @click="clearIcon"
          >
            移除图标
          </button>
        </div>
      </div>

      <!-- Website icon candidates -->
      <div v-if="candidates.length > 0" style="margin-top: 12px; padding-top: 10px; border-top: 1px solid var(--outline-variant)">
        <div style="font-size: 12px; color: var(--muted); margin-bottom: 8px">点击选择一个官网图标：</div>
        <div style="display: flex; flex-direction: column; gap: 6px; max-height: 180px; overflow-y: auto">
          <div
            v-for="(c, idx) in candidates"
            :key="idx"
            class="list-card"
            style="margin: 0; padding: 8px 10px"
            @click="pickCandidate(c)"
          >
            <img :src="c.dataUrl" alt="" style="width: 34px; height: 34px; object-fit: contain; border-radius: 6px" />
            <div class="truncate" style="flex: 1; font-size: 12.5px">{{ c.source }}</div>
            <span class="badge badge-muted">{{ c.width }}×{{ c.height }}</span>
          </div>
        </div>
      </div>

      <!-- HTTP warning confirm -->
      <div
        v-if="httpConfirmOpen"
        style="
          margin-top: 10px;
          padding: 10px 12px;
          border-radius: 10px;
          background: var(--tertiary-container);
          color: var(--on-tertiary-container);
          font-size: 12.5px;
        "
      >
        <div>
          HTTP 不会加密传输，网站地址、网页和图标可能被监视或篡改。密钥册不会发送账号、密码或备注。是否仍要继续？
        </div>
        <div style="display: flex; gap: 8px; margin-top: 8px">
          <button class="btn btn-outline btn-sm" type="button" @click="httpConfirmOpen = false">取消</button>
          <button class="btn btn-primary btn-sm" type="button" @click="doWebsiteFetch(true)">仍要获取</button>
        </div>
      </div>
    </div>

    <div class="field">
      <label>名称</label>
      <input v-model="name" class="input" placeholder="必填，最多 80 个字符" maxlength="80" autofocus />
    </div>
    <div class="field">
      <label>官网地址（可选）</label>
      <input v-model="websiteUrl" class="input" placeholder="https://example.com" />
    </div>
    <div class="field">
      <label>备注（可选）</label>
      <textarea v-model="note" class="textarea" placeholder="补充说明"></textarea>
    </div>

    <div v-if="error" class="field-error" style="margin-top: 6px">{{ error }}</div>

    <template #footer>
      <button class="btn btn-outline" type="button" @click="emit('close')">取消</button>
      <button class="btn btn-primary" type="button" :disabled="!canSave" @click="submit">
        {{ busy ? '保存中…' : '保存' }}
      </button>
    </template>
  </ModalFrame>
</template>
