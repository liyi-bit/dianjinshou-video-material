import { defineConfig, loadEnv } from 'vite'
import vue from '@vitejs/plugin-vue'
import { crx } from '@crxjs/vite-plugin'
import baseManifest from './manifest.json' with { type: 'json' }

export default defineConfig(({ mode }) => {
  // 根据当前模式加载对应 .env 文件
  // dev → .env（localhost）
  // build → .env.production（生产 IP）
  // build --mode quanyu → .env.quanyu（全域域名）
  const env = loadEnv(mode, process.cwd(), 'VITE_')

  const mainSite = env.VITE_MAIN_SITE ?? 'http://localhost:5174'
  const backendBase = env.VITE_BACKEND_BASE ?? 'http://localhost:8080'

  function localUrlVariants(rawUrl: string): string[] {
    const urls = new Set<string>()
    try {
      const u = new URL(rawUrl)
      urls.add(u.origin)
      if (u.hostname === 'localhost') {
        u.hostname = '127.0.0.1'
        urls.add(u.origin)
      } else if (u.hostname === '127.0.0.1') {
        u.hostname = 'localhost'
        urls.add(u.origin)
      }
    } catch { /* 无效 URL，跳过 */ }
    return Array.from(urls)
  }

  // 从两个 URL 提取 origin，生成精确的 host_permissions
  const specificPerms: string[] = []
  for (const rawUrl of [...localUrlVariants(mainSite), ...localUrlVariants(backendBase)]) {
    try {
      const { origin } = new URL(rawUrl)
      const perm = `${origin}/*`
      if (!specificPerms.includes(perm)) specificPerms.push(perm)
    } catch { /* 无效 URL，跳过 */ }
  }

  const manifest = {
    ...baseManifest,
    host_permissions: ['<all_urls>', ...specificPerms],
  }

  return {
    plugins: [vue(), crx({ manifest })],
    server: {
      port: 5180,
      strictPort: true,
      hmr: { port: 5181 },
    },
  }
})
