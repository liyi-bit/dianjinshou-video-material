// Reels Studio · 浏览器插件 · Service Worker(MV3 background)
//
// 职责:
// 1. 缓存最近 main-world hook 抓到的真实直链(供 popup 展示)
// 2. content script 请求 token 时,先读 chrome.storage,空则查 5174 主站 tab
//    的 localStorage 自动取回,实现「主站已登录 → 插件零交互可用」
// 3. 工具栏 badge 数字 = 当前页面已抓到直链的视频数

const MAIN_SITE = import.meta.env.VITE_MAIN_SITE as string
const BACKEND_BASE = import.meta.env.VITE_BACKEND_BASE as string
const LOCAL_MAIN_SITE_PORTS = new Set(['5174', '5173', '4777'])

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
  } catch {
    if (rawUrl) urls.add(rawUrl.replace(/\/$/, ''))
  }
  return Array.from(urls)
}

const MAIN_SITE_URLS = localUrlVariants(MAIN_SITE)
  .concat([
    'http://localhost:5174',
    'http://127.0.0.1:5174',
    'http://localhost:5173',
    'http://127.0.0.1:5173',
    'http://localhost:4777',
    'http://127.0.0.1:4777',
  ])
  .filter((url, index, arr) => arr.indexOf(url) === index)

const BACKEND_BASE_URLS = localUrlVariants(BACKEND_BASE)
  .concat([
    'http://localhost:8080',
    'http://127.0.0.1:8080',
    'http://localhost:4778',
    'http://127.0.0.1:4778',
  ])
  .filter((url, index, arr) => arr.indexOf(url) === index)

function isMainSiteTabUrl(tabUrl?: string): boolean {
  if (!tabUrl) return false
  try {
    const u = new URL(tabUrl)
    if (MAIN_SITE_URLS.includes(u.origin)) return true
    return (u.hostname === 'localhost' || u.hostname === '127.0.0.1')
      && LOCAL_MAIN_SITE_PORTS.has(u.port)
  } catch {
    return false
  }
}

async function findMainSiteTabs(): Promise<chrome.tabs.Tab[]> {
  const tabs = await chrome.tabs.query({})
  return tabs.filter(tab => isMainSiteTabUrl(tab.url))
}

interface DirectMeta {
  source?: string
  title?: string
  cover?: string
  duration?: number
  directUrl: string
}

interface RecentEntry extends DirectMeta {
  pageUrl: string
  detectedAt: number
}

const recent = new Map<string, RecentEntry>()

// ── token 自动同步 ──
async function syncTokenFromMainSite(): Promise<string | null> {
  try {
    const tabs = await findMainSiteTabs()
    for (const tab of tabs) {
      if (tab.id == null) continue
      try {
        const results = await chrome.scripting.executeScript({
          target: { tabId: tab.id },
          func: () => {
            try {
              const t = localStorage.getItem('sa-token')
              const u = localStorage.getItem('reels-user')
              let name: string | null = null
              if (u) {
                try { name = JSON.parse(u)?.displayName ?? null } catch {/* ignore */}
              }
              return { token: t, displayName: name }
            } catch { return { token: null, displayName: null } }
          }
        })
        const auth = results[0]?.result as { token?: string; displayName?: string } | undefined
        if (!auth?.token) continue
        await chrome.storage.local.set({
          'sa-token': auth.token,
          'display-name': auth.displayName ?? '用户',
        })
        return auth.token
      } catch { /* 尝试下一个主站标签 */ }
    }
    return null
  } catch (e) {
    console.warn('[reels-ext-bg] sync token failed', e)
    return null
  }
}

async function getToken(): Promise<string | null> {
  const stored = await chrome.storage.local.get(['sa-token'])
  if (stored['sa-token']) return stored['sa-token'] as string
  return await syncTokenFromMainSite()
}

/**
 * 后端 API 代理。content script 直接 fetch localhost 会被宿主页面的 CORS 拦
 * (origin = douyin.com),而 SW 的 fetch origin = chrome-extension://...,
 * host_permissions 覆盖 localhost:8080 → 完全绕过 CORS。
 */
interface ApiProxyReq {
  path: string
  method?: string
  body?: any
  /** 切到指定 token,空则用 storage 里的 sa-token */
  token?: string | null
}
interface ApiProxyResp {
  ok: boolean
  status: number
  body?: any
  err?: string
}

async function apiProxy(req: ApiProxyReq): Promise<ApiProxyResp> {
  const token = req.token ?? (await getToken())
  if (!token) return { ok: false, status: 401, err: '未登录' }
  let sawUnauthorized = false
  let lastErr = 'network'
  for (const baseUrl of BACKEND_BASE_URLS) {
    try {
      const resp = await fetch(`${baseUrl}${req.path}`, {
        method: req.method || 'GET',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
        },
        body: req.body != null ? JSON.stringify(req.body) : undefined,
      })
      let body: any = null
      try { body = await resp.json() } catch {/* not json */}
      if (resp.status === 401) {
        sawUnauthorized = true
        continue
      }
      await chrome.storage.local.set({ 'backend-base': baseUrl })
      // 切 workspace 成功时,把新 token 写回 storage,供后续调用复用
      if (req.path === '/api/v1/auth/switch-workspace' && body?.code === 0 && body?.data?.token) {
        await chrome.storage.local.set({ 'sa-token': body.data.token })
      }
      return { ok: resp.ok, status: resp.status, body }
    } catch (e: any) {
      lastErr = e?.message || 'network'
    }
  }
  if (sawUnauthorized) {
    await chrome.storage.local.remove(['sa-token'])
    return { ok: false, status: 401, err: '登录过期' }
  }
  return { ok: false, status: 0, err: lastErr }
}

// ── 消息路由 ──
chrome.runtime.onInstalled.addListener((details) => {
  console.log('[reels-ext-bg] installed', details.reason)
  chrome.action.setBadgeBackgroundColor({ color: '#D4AF37' })
})

chrome.runtime.onMessage.addListener((msg, _sender, sendResponse) => {
  if (msg?.type === 'rs-get-token') {
    getToken().then(token => sendResponse({ token })).catch(() => sendResponse({ token: null }))
    return true
  }

  if (msg?.type === 'rs-api') {
    apiProxy(msg.req as ApiProxyReq).then(sendResponse).catch(e => {
      sendResponse({ ok: false, status: 0, err: e?.message || 'unknown' })
    })
    return true
  }

  if (msg?.type === 'rs-direct-detected') {
    const entry: RecentEntry = {
      ...(msg.meta as DirectMeta),
      pageUrl: msg.pageUrl,
      detectedAt: Date.now(),
    }
    recent.set(entry.pageUrl, entry)
    chrome.action.setBadgeText({ text: String(recent.size) })
    sendResponse({ ok: true })
    return true
  }

  if (msg?.type === 'rs-get-recent') {
    const list = Array.from(recent.values()).sort((a, b) => b.detectedAt - a.detectedAt)
    sendResponse({ list })
    return true
  }

  if (msg?.type === 'rs-clear-recent') {
    recent.clear()
    chrome.action.setBadgeText({ text: '' })
    sendResponse({ ok: true })
    return true
  }

  // 兼容旧 popup 协议
  if (msg?.type === 'get-recent-videos') {
    sendResponse({ videos: [] })
    return true
  }

  return false
})

export {}
