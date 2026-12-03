<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    name: string
    iconDataUrl?: string | null
    size?: number
  }>(),
  {
    iconDataUrl: null,
    size: 34,
  },
)

const paletteIndex = computed(() => {
  let hash = 0
  for (const ch of props.name) {
    hash = (Math.imul(hash, 31) + (ch.codePointAt(0) ?? 0)) >>> 0
  }
  return hash % 4
})

const initialChar = computed(() => {
  const first = Array.from(props.name.trim())[0]
  return first ?? '?'
})

const paletteStyle = computed(() => {
  const pairs = [
    { bg: 'var(--primary-container)', fg: 'var(--on-primary-container)' },
    { bg: 'var(--secondary-container)', fg: 'var(--on-secondary-container)' },
    { bg: 'var(--tertiary-container)', fg: 'var(--on-tertiary-container)' },
    { bg: 'var(--quaternary-container)', fg: 'var(--on-quaternary-container)' },
  ]
  const p = pairs[paletteIndex.value]
  return {
    width: `${props.size}px`,
    height: `${props.size}px`,
    background: props.iconDataUrl ? 'transparent' : p.bg,
    color: p.fg,
    fontSize: `${Math.round(props.size * 0.44)}px`,
  }
})
</script>

<template>
  <div class="avatar" :style="paletteStyle">
    <img v-if="iconDataUrl" :src="iconDataUrl" alt="" />
    <span v-else>{{ initialChar }}</span>
  </div>
</template>

<style scoped>
.avatar {
  border-radius: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-weight: 600;
  flex-shrink: 0;
  overflow: hidden;
  user-select: none;
}
.avatar img {
  width: 100%;
  height: 100%;
  object-fit: contain;
}
</style>
