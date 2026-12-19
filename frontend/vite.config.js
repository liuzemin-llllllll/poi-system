import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

const apiProxy = {
  '/api': {
    target: process.env.VITE_DEV_API_TARGET || 'http://127.0.0.1:8080',
    changeOrigin: true
  }
}

export default defineConfig({
  plugins: [vue()],
  server: {
    host: '0.0.0.0',
    port: 5173,
    proxy: apiProxy
  },
  preview: {
    host: '0.0.0.0',
    port: 4173,
    proxy: apiProxy
  },
  optimizeDeps: {
    noDiscovery: true,
    include: ['vue', 'axios', 'element-plus', '@amap/amap-jsapi-loader']
  },
  build: {
    sourcemap: false,
    chunkSizeWarningLimit: 1400
  }
})

