import { fileURLToPath, URL } from 'node:url'
import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

// 管理端只允许同源访问：
// - 开发期由 Vite 把 /admin 代理到本地管理端口 8089（避免浏览器 CORS）
// - 生产期由 Nginx 同源反代到管理端口
export default defineConfig(({ mode }) => {
  // 读取 .env / .env.[mode] / .env.local，允许通过 VITE_ADMIN_PROXY_TARGET 覆盖代理目标
  const env = loadEnv(mode, process.cwd(), '')
  const adminTarget =
    env.VITE_ADMIN_PROXY_TARGET || process.env.VITE_ADMIN_PROXY_TARGET || 'http://127.0.0.1:8089'

  return {
    plugins: [vue()],
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url)),
      },
    },
    server: {
      host: '127.0.0.1',
      port: 5174,
      strictPort: false,
      proxy: {
        '/admin': {
          target: adminTarget,
          changeOrigin: false,
        },
      },
    },
    preview: {
      host: '127.0.0.1',
      port: 4174,
    },
    build: {
      outDir: 'dist',
      sourcemap: false,
      target: 'es2020',
      chunkSizeWarningLimit: 900,
    },
  }
})
