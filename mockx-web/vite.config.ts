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
      '/api': {
        // 默认指向 WSL 完整栈（当前运行环境）；本地后端时设 MOCKX_API_ORIGIN 覆盖。
        // changeOrigin 改写 Host；再剥掉跨源 Origin——后端 CsrfOriginGuardFilter 对无 Origin 请求放行
        target: process.env.MOCKX_API_ORIGIN || 'http://10.7.30.48:9890',
        changeOrigin: true,
        headers: { origin: '' }
      },
      // SSO 登录入口与 OIDC 回调同属后端（Spring Security oauth2Login）
      '/oauth2': { target: process.env.MOCKX_API_ORIGIN || 'http://10.7.30.48:9890', changeOrigin: true },
      '/login/oauth2': { target: process.env.MOCKX_API_ORIGIN || 'http://10.7.30.48:9890', changeOrigin: true }
    }
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    css: false
  }
})
