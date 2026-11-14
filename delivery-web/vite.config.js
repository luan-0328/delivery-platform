import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      // 代码里 import '@/xxx' 就是 src/xxx，不用写一堆 ../../
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  server: {
    // Windows 上 localhost 可能只监听 IPv6 的 ::1，有的浏览器走 127.0.0.1 就连不上，显式指定 IPv4
    host: '127.0.0.1',
    port: 5173,
    // 开发代理：浏览器请求 http://localhost:5173/api/xxx，
    // 由 Vite 的 Node 进程转发到网关 http://localhost:8080/xxx。
    // 浏览器眼里始终是同一个域名，所以不存在跨域，网关也就不用配 CORS。
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api/, '')
      }
    }
  }
})
