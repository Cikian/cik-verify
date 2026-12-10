import { fileURLToPath, URL } from 'node:url'
import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'

// 客户门户只允许同源访问：
// - 开发期由 Vite 把 /portal 与 /api/captcha 代理到本地业务端口 8088（避免浏览器 CORS）
// - 生产期由 Nginx 同源反代到业务端口（门户接口不设置 CORS）
export default defineConfig(({ mode }) => {
  // 读取 .env / .env.[mode] / .env.local，允许通过 VITE_PORTAL_PROXY_TARGET 覆盖代理目标
  const env = loadEnv(mode, process.cwd(), '')
  const portalTarget =
    env.VITE_PORTAL_PROXY_TARGET || process.env.VITE_PORTAL_PROXY_TARGET || 'http://127.0.0.1:8088'

  return {
    plugins: [vue()],
    resolve: {
      alias: {
        '@': fileURLToPath(new URL('./src', import.meta.url)),
      },
    },
    server: {
      host: '127.0.0.1',
      port: 5175,
      strictPort: false,
      proxy: {
        // 门户 API（登录会话 Cookie 同源）
        '/portal': {
          target: portalTarget,
          changeOrigin: false,
        },
        // 线上验证码代理（captcha-client 自动注册）
        '/api/captcha': {
          target: portalTarget,
          changeOrigin: false,
        },
      },
    },
    preview: {
      host: '127.0.0.1',
      port: 4175,
    },
    build: {
      outDir: 'dist',
      sourcemap: false,
      target: 'es2020',
      chunkSizeWarningLimit: 900,
    },
  }
})
