import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'
import { fileURLToPath, URL } from 'node:url'

export default defineConfig({
  plugins: [react()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  build: {
    outDir: 'dist',
    emptyOutDir: true,
    rollupOptions: {
      // R1' 合表：管理台并入主 SPA（/admin 前端路由），双入口退役——单入口 index.html
      input: 'index.html',
      output: {
        // 拆出稳定的第三方依赖块，利于浏览器缓存并降低首屏主包体积
        manualChunks: {
          react: ['react', 'react-dom', 'react-router-dom'],
          mui: ['@mui/material', '@mui/icons-material', '@emotion/react', '@emotion/styled'],
          charts: ['apexcharts', 'react-apexcharts']
        }
      }
    }
  },
  server: {
    port: 9879,
    proxy: {
      '/admin-api': {
        target: process.env.MOCKX_API_ORIGIN || 'http://10.7.30.48:9890',
        changeOrigin: true,
        headers: { origin: '' }
      },
      '/api': {
        // 默认指向 WSL 完整栈（当前运行环境）；本地后端时设 MOCKX_API_ORIGIN 覆盖。
        // changeOrigin 改写 Host；再剥掉跨源 Origin——后端 CsrfOriginGuardFilter 对无 Origin 请求放行
        target: process.env.MOCKX_API_ORIGIN || 'http://10.7.30.48:9890',
        changeOrigin: true,
        headers: { origin: '' }
      },
    }
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    css: false
  }
})
