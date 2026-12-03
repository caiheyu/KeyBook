import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { resolve } from 'path'

export default defineConfig({
  plugins: [vue()],
  base: './',
  build: {
    outDir: resolve(__dirname, '../app/src/main/assets/web'),
    emptyOutDir: true,
    sourcemap: false,
    target: 'es2020',
  },
})
