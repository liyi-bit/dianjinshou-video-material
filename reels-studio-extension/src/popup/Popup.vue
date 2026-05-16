<script setup lang="ts">
import { ref, onMounted, computed } from 'vue'

const loading = ref(true)
const loggedIn = ref(false)
const displayName = ref('')
const syncing = ref(false)
const loginEmail = ref('')
const loginPassword = ref('')
const loginError = ref('')
const loginLoading = ref(false)

const mainSiteUrl = import.meta.env.VITE_MAIN_SITE as string
const backendBaseUrl = import.meta.env.VITE_BACKEND_BASE as string
const localMainSitePorts = new Set(['5174', '5173', '4777'])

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

const mainSiteUrls = [
  ...localUrlVariants(mainSiteUrl),
  'http://localhost:5174',
  'http://127.0.0.1:5174',
  'http://localhost:5173',
  'http://127.0.0.1:5173',
  'http://localhost:4777',
  'http://127.0.0.1:4777',
].filter((url, index, arr) => arr.indexOf(url) === index)

const backendBaseUrls = [
  ...localUrlVariants(backendBaseUrl),
  'http://localhost:8080',
  'http://127.0.0.1:8080',
  'http://localhost:4778',
  'http://127.0.0.1:4778',
].filter((url, index, arr) => arr.indexOf(url) === index)

function isMainSiteTabUrl(tabUrl?: string): boolean {
  if (!tabUrl) return false
  try {
    const u = new URL(tabUrl)
    if (mainSiteUrls.includes(u.origin)) return true
    return (u.hostname === 'localhost' || u.hostname === '127.0.0.1')
      && localMainSitePorts.has(u.port)
  } catch {
    return false
  }
}

async function findMainSiteTabs(): Promise<chrome.tabs.Tab[]> {
  const tabs = await chrome.tabs.query({})
  return tabs.filter(tab => isMainSiteTabUrl(tab.url))
}

interface DetectedVideo {
  url: string
  title: string
  thumbnail: string
  width: number
  height: number
  pageUrl: string
  pageTitle: string
  detectedAt?: number
}

interface VideoItem extends DetectedVideo {
  status: 'idle' | 'importing' | 'success' | 'error'
  message: string
}

const videos = ref<VideoItem[]>([])

// ── Auth ──

interface MainSiteAuth {
  token: string | null
  displayName: string | null
}

function readMainSiteAuth(): MainSiteAuth {
  try {
    const token = localStorage.getItem('sa-token')
    const userJson = localStorage.getItem('reels-user')
    let name: string | null = null
    if (userJson) {
      try {
        const u = JSON.parse(userJson) as { displayName?: string }
        name = u.displayName ?? null
      } catch { /* ignore */ }
    }
    return { token, displayName: name }
  } catch {
    return { token: null, displayName: null }
  }
}

/** 从主站 tab 读最新 token 写进 extension storage,返回是否有 token */
async function pullTokenFromMainSite(): Promise<MainSiteAuth | null> {
  try {
    const tabs = await findMainSiteTabs()
    for (const tab of tabs) {
      if (tab.id == null) continue
      try {
        const results = await chrome.scripting.executeScript({
          target: { tabId: tab.id },
          func: readMainSiteAuth,
        })
        const auth = results[0]?.result as MainSiteAuth | undefined
        if (!auth?.token) continue
        await chrome.storage.local.set({
          'sa-token': auth.token,
          'display-name': auth.displayName ?? '用户',
        })
        return auth
      } catch { /* 尝试下一个主站标签 */ }
    }
    return null
  } catch {
    return null
  }
}

/** 调用一个需要鉴权的轻量接口,验证 token 是否过期 */
async function validateToken(token: string): Promise<boolean> {
  for (const baseUrl of backendBaseUrls) {
    try {
      const res = await fetch(`${baseUrl}/api/v1/workspaces`, {
        headers: { Authorization: `Bearer ${token}` },
      })
      if (res.status === 401) continue
      if (!res.ok) continue
      const body = await res.json().catch(() => null)
      if (body?.code === 0) {
        await chrome.storage.local.set({ 'backend-base': baseUrl })
        return true
      }
    } catch { /* 尝试下一个后端地址 */ }
  }
  return false
}

/** 手动点「同步登录」按钮的入口 */
async function syncToken(): Promise<boolean> {
  if (syncing.value) return false
  syncing.value = true
  loginError.value = ''
  try {
    // 先检查是否有主站 tab
    const tabs = await findMainSiteTabs().catch(() => [])
    if (!tabs.length) {
      loginError.value = `未找到已打开的网站标签页，请确认地址是 localhost/127.0.0.1:5174 后再同步`
      return false
    }
    const ok = await ensureLogin()
    if (!ok) {
      loginError.value = '同步失败：主站未登录或 token 已过期，请在网站重新登录'
    }
    return ok
  } finally {
    syncing.value = false
  }
}

/**
 * 进入 popup 时调用:
 * 1. 先从主站 tab 取最新 token(覆盖 storage 里的旧 token)
 * 2. 取不到就退回 storage 里的老 token
 * 3. 任一 token 都要验证一次,过期直接当未登录处理
 * 成功 → loggedIn=true;失败 → 清 storage 并 loggedIn=false
 */
async function ensureLogin(): Promise<boolean> {
  const fresh = await pullTokenFromMainSite()
  let token: string | null = fresh?.token ?? null
  let name: string | null = fresh?.displayName ?? null

  if (!token) {
    const stored = await chrome.storage.local.get(['sa-token', 'display-name'])
    token = (stored['sa-token'] as string | undefined) ?? null
    name = (stored['display-name'] as string | undefined) ?? null
  }

  if (!token) {
    await chrome.storage.local.remove(['sa-token', 'display-name'])
    loggedIn.value = false
    displayName.value = ''
    videos.value = []
    return false
  }

  const valid = await validateToken(token)
  if (!valid) {
    await chrome.storage.local.remove(['sa-token', 'display-name'])
    loggedIn.value = false
    displayName.value = ''
    videos.value = []
    return false
  }

  loggedIn.value = true
  displayName.value = name ?? '用户'
  return true
}

async function logout() {
  await chrome.storage.local.remove(['sa-token', 'display-name'])
  loggedIn.value = false
  displayName.value = ''
}

// ── Video list ──

async function loadVideos() {
  try {
    // 从当前 tab 的 content script 获取
    const [tab] = await chrome.tabs.query({ active: true, currentWindow: true })
    if (tab?.id) {
      try {
        const res = await chrome.tabs.sendMessage(tab.id, { type: 'get-detected-videos' })
        if (res?.videos?.length) {
          for (const v of res.videos as DetectedVideo[]) {
            if (!videos.value.find(x => x.url === v.url)) {
              videos.value.push({ ...v, status: 'idle', message: '' })
            }
          }
        }
      } catch { /* content script 可能未加载 */ }
    }

    // 也从 background 获取之前检测到的
    const bgRes = await chrome.runtime.sendMessage({ type: 'get-recent-videos' })
    if (bgRes?.videos?.length) {
      for (const v of bgRes.videos as DetectedVideo[]) {
        if (!videos.value.find(x => x.url === v.url)) {
          videos.value.push({ ...v, status: 'idle', message: '' })
        }
      }
    }
  } catch (err) {
    console.warn('[reels-ext] loadVideos failed', err)
  }
}

// ── Import ──

const DEFAULT_LIBRARY_ID = 1

async function importVideo(item: VideoItem) {
  if (item.status === 'importing') return
  item.status = 'importing'
  item.message = ''

  try {
    const stored = await chrome.storage.local.get(['sa-token', 'backend-base'])
    const token = stored['sa-token'] as string | undefined
    const backendBase = (stored['backend-base'] as string | undefined) ?? backendBaseUrl
    if (!token) {
      item.status = 'error'
      item.message = '未登录'
      loggedIn.value = false
      return
    }

    const res = await fetch(`${backendBase}/api/v1/capture/url-import`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${token}`,
      },
      body: JSON.stringify({
        url: item.url,
        libraryId: DEFAULT_LIBRARY_ID,
      }),
    })

    if (res.status === 401) {
      await chrome.storage.local.remove(['sa-token'])
      loggedIn.value = false
      item.status = 'error'
      item.message = '登录过期'
      return
    }

    const body = await res.json()
    if (body.code !== 0) {
      item.status = 'error'
      item.message = body.message || '入库失败'
      return
    }

    item.status = 'success'
    item.message = `已入库 · ${body.data.assetId}`
  } catch (err) {
    item.status = 'error'
    item.message = err instanceof Error ? err.message : '网络错误'
  }
}

async function importAll() {
  const pending = videos.value.filter(v => v.status === 'idle')
  for (const v of pending) {
    await importVideo(v)
  }
}

// ── Init ──

onMounted(async () => {
  try {
    const ok = await ensureLogin()
    if (ok) {
      await loadVideos()
    }
  } catch { /* ignore */ }
  loading.value = false
})

const idleCount = computed(() => videos.value.filter(v => v.status === 'idle').length)
const successCount = computed(() => videos.value.filter(v => v.status === 'success').length)

async function doLogin() {
  if (loginLoading.value) return
  loginError.value = ''
  loginLoading.value = true
  try {
    const res = await fetch(`${backendBaseUrl}/api/v1/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: loginEmail.value, password: loginPassword.value }),
    })

    // 先读文本，再解析 JSON，避免空体时报 "Unexpected end of JSON input"
    const text = await res.text()
    if (!text) {
      loginError.value = `服务器无响应 (HTTP ${res.status})，请检查网络或服务状态`
      return
    }
    let body: any
    try {
      body = JSON.parse(text)
    } catch {
      loginError.value = `响应格式异常 (HTTP ${res.status}): ${text.slice(0, 80)}`
      return
    }
    if (!res.ok || body.code !== 0) {
      loginError.value = body.message || `登录失败 (HTTP ${res.status})`
      return
    }
    const { token, user } = body.data
    await chrome.storage.local.set({
      'sa-token': token,
      'display-name': user?.displayName ?? '用户',
    })
    loggedIn.value = true
    displayName.value = user?.displayName ?? '用户'
    loginEmail.value = ''
    loginPassword.value = ''
    await loadVideos()
  } catch (e) {
    loginError.value = e instanceof Error ? e.message : '网络错误'
  } finally {
    loginLoading.value = false
  }
}

function statusIcon(s: VideoItem['status']): string {
  switch (s) {
    case 'importing': return '⏳'
    case 'success': return '✓'
    case 'error': return '✗'
    default: return ''
  }
}
</script>

<template>
  <div class="ext">
    <header class="ext-head">
      <div class="ext-logo">
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none">
          <rect x="2" y="3" width="20" height="18" rx="3" stroke="currentColor" stroke-width="1.8"/>
          <line x1="2" y1="7.5" x2="22" y2="7.5" stroke="currentColor" stroke-width="1.2" opacity="0.7"/>
          <line x1="2" y1="16.5" x2="22" y2="16.5" stroke="currentColor" stroke-width="1.2" opacity="0.7"/>
          <polygon points="10,10 10,18 17,14" fill="currentColor" opacity="0.9"/>
        </svg>
      </div>
      <div class="ext-brand">
        <strong>点金手内容岛</strong>
        <span>视频采集助手</span>
      </div>
      <template v-if="loggedIn">
        <button class="ext-logout" @click="logout">退出</button>
      </template>
    </header>

    <div v-if="loading" class="ext-empty">加载中…</div>

    <!-- 未登录 -->
    <div v-else-if="!loggedIn" class="ext-auth">
      <form class="ext-login-form" @submit.prevent="doLogin">
        <input
          v-model="loginEmail"
          type="email"
          placeholder="邮箱"
          class="ext-input"
          :disabled="loginLoading"
          autocomplete="email"
          required
        />
        <input
          v-model="loginPassword"
          type="password"
          placeholder="密码"
          class="ext-input"
          :disabled="loginLoading"
          autocomplete="current-password"
          required
        />
        <p v-if="loginError" class="ext-login-error">{{ loginError }}</p>
        <button type="submit" class="ext-btn ext-btn-primary" :disabled="loginLoading">
          {{ loginLoading ? '登录中…' : '登录' }}
        </button>
      </form>
      <div class="ext-auth-divider"><span>或</span></div>
      <button class="ext-btn ext-btn-secondary" :disabled="syncing" @click="syncToken">
        {{ syncing ? '同步中…' : '从已登录的网页同步' }}
      </button>
    </div>

    <!-- 已登录 -->
    <template v-else>
      <div class="ext-user">
        <div class="ext-avatar">{{ (displayName[0] ?? '?').toUpperCase() }}</div>
        <span class="ext-username">{{ displayName }}</span>
      </div>

      <!-- 视频列表 -->
      <div v-if="videos.length === 0" class="ext-empty">
        <p>当前页面未检测到视频</p>
        <p class="ext-hint">浏览含视频的网页时，视频上会出现点金手采集标志</p>
      </div>

      <div v-else class="ext-list">
        <div class="ext-list-head">
          <span>检测到 {{ videos.length }} 个视频</span>
          <button
            v-if="idleCount > 0"
            class="ext-btn-text"
            @click="importAll"
          >
            全部入库（{{ idleCount }}）
          </button>
        </div>

        <div
          v-for="v in videos"
          :key="v.url"
          class="ext-video"
          :class="`ext-video--${v.status}`"
        >
          <div class="ext-video-thumb">
            <img v-if="v.thumbnail" :src="v.thumbnail" alt="" />
            <div v-else class="ext-video-thumb-empty">▶</div>
          </div>
          <div class="ext-video-info">
            <div class="ext-video-title">{{ v.pageTitle || v.title || '未知视频' }}</div>
            <div class="ext-video-url" :title="v.url">{{ v.url }}</div>
            <div v-if="v.message" class="ext-video-msg" :class="{ 'is-err': v.status === 'error' }">
              {{ v.message }}
            </div>
          </div>
          <button
            v-if="v.status === 'idle'"
            class="ext-btn ext-btn-primary ext-btn-sm"
            @click="importVideo(v)"
          >
            入库
          </button>
          <span v-else class="ext-video-status" :class="`ext-status--${v.status}`">
            {{ statusIcon(v.status) }}
          </span>
        </div>
      </div>

      <div v-if="successCount > 0" class="ext-success-hint">
        {{ successCount }} 个视频已入库，可在点金手内容岛网页端查看进度
      </div>
    </template>

    <footer class="ext-foot">v0.3.1 · 任意网页视频一键采集</footer>
  </div>
</template>

<style scoped>
/* ── 整体容器 ── */
.ext {
  width: 360px;
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
  padding: var(--s-4);
  font-family: -apple-system, BlinkMacSystemFont, "SF Pro Text", "Helvetica Neue", "PingFang SC", sans-serif;
  background: var(--c-surface);
}

/* ── 顶部 Header ── */
.ext-head {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  padding-bottom: var(--s-3);
  border-bottom: 1px solid var(--c-border);
}

.ext-logo {
  width: 36px;
  height: 36px;
  border-radius: var(--r-md);   /* 10px，对齐前端弹窗图标风格 */
  background: var(--grad-gold-metal);
  color: var(--c-ink);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  box-shadow: var(--sh-logo-glow);
}

.ext-brand {
  display: flex;
  flex-direction: column;
  flex: 1;
  gap: 2px;
}
.ext-brand strong {
  font-size: 14px;
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.02em;
  line-height: 1.2;
}
.ext-brand span {
  font-size: 11px;
  color: var(--c-text-3);
  line-height: 1.2;
}

.ext-logout {
  padding: 4px 10px;
  font-size: 11px;
  font-weight: 500;
  color: var(--c-text-2);
  background: transparent;
  border: 1px solid var(--c-border-2);
  border-radius: var(--r-md);
  cursor: pointer;
  font-family: inherit;
  transition: all 0.15s;
  white-space: nowrap;
}
.ext-logout:hover {
  border-color: var(--c-danger);
  color: var(--c-danger);
  background: var(--c-danger-bg);
}

/* ── 用户行 ── */
.ext-user {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-1) 0;
}
.ext-avatar {
  width: 28px; height: 28px;
  border-radius: 50%;
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-size: 12px; font-weight: 600;
  display: flex; align-items: center; justify-content: center;
  flex-shrink: 0;
}
.ext-username { font-size: 13px; color: var(--c-text); font-weight: 500; }

/* ── 登录区 ── */
.ext-auth {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  padding: var(--s-1) 0;
}

.ext-login-form {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
}

.ext-input {
  width: 100%;
  box-sizing: border-box;
  padding: 9px 12px;
  border: 1px solid var(--c-border-2);
  border-radius: var(--r-md);
  font-size: 13px;
  font-family: inherit;
  color: var(--c-text);
  background: var(--c-surface-2);
  outline: none;
  transition: border-color 0.15s, box-shadow 0.15s;
}
.ext-input:focus {
  border-color: var(--c-primary);
  box-shadow: var(--sh-focus);
}
.ext-input:disabled { opacity: 0.5; }

.ext-login-error {
  margin: 0;
  font-size: 11px;
  color: var(--c-danger);
  line-height: 1.4;
}

.ext-auth-divider {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  color: var(--c-text-3);
  font-size: 11px;
}
.ext-auth-divider::before,
.ext-auth-divider::after {
  content: '';
  flex: 1;
  height: 1px;
  background: var(--c-border);
}

/* ── 空态 ── */
.ext-empty {
  text-align: center;
  padding: var(--s-6) 0 var(--s-5);
  font-size: 13px;
  font-weight: 500;
  color: var(--c-text-2);
}
.ext-hint {
  font-size: 11px;
  font-weight: 400;
  color: var(--c-text-3);
  margin-top: var(--s-1);
}

/* ── 视频列表 ── */
.ext-list {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  max-height: 320px;
  overflow-y: auto;
}
.ext-list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 11px;
  color: var(--c-text-3);
  font-weight: 500;
}

.ext-btn-text {
  font-size: 11px;
  color: var(--c-primary);
  background: none;
  border: none;
  cursor: pointer;
  font-family: inherit;
  font-weight: 500;
  padding: 2px 6px;
  border-radius: var(--r-sm);
}
.ext-btn-text:hover { background: var(--c-primary-bg); }

.ext-video {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-2) var(--s-3);
  background: var(--c-surface-2);
  border-radius: var(--r-md);
  border: 1px solid var(--c-border);
  transition: background 0.12s;
}
.ext-video:hover { background: var(--c-bg); }
.ext-video--success { background: var(--c-success-bg); border-color: rgba(47, 169, 90, 0.25); }
.ext-video--error   { background: var(--c-danger-bg);  border-color: rgba(217, 59, 48, 0.18); }

.ext-video-thumb {
  width: 54px; height: 40px;
  border-radius: var(--r-sm);
  overflow: hidden;
  flex-shrink: 0;
  background: #e5e5ea;
}
.ext-video-thumb img { width: 100%; height: 100%; object-fit: cover; }
.ext-video-thumb-empty {
  width: 100%; height: 100%;
  display: flex; align-items: center; justify-content: center;
  font-size: 14px; color: var(--c-text-3);
}

.ext-video-info { flex: 1; min-width: 0; }
.ext-video-title {
  font-size: 12px; font-weight: 500; color: var(--c-text);
  white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
}
.ext-video-url {
  font-size: 10px; color: var(--c-text-3);
  white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
  font-family: monospace;
  margin-top: 2px;
}
.ext-video-msg {
  font-size: 10px; color: var(--c-success); margin-top: 2px;
}
.ext-video-msg.is-err { color: var(--c-danger); }

.ext-video-status {
  flex-shrink: 0;
  width: 26px; height: 26px;
  display: flex; align-items: center; justify-content: center;
  font-size: 13px; font-weight: 600;
  border-radius: 50%;
}
.ext-status--success  { color: var(--c-success); background: var(--c-success-bg); }
.ext-status--error    { color: var(--c-danger);  background: var(--c-danger-bg); }
.ext-status--importing { color: var(--c-primary); }

/* ── 成功提示条 ── */
.ext-success-hint {
  padding: var(--s-2) var(--s-3);
  font-size: 11px;
  color: var(--c-success);
  background: var(--c-success-bg);
  border-radius: var(--r-md);
  text-align: center;
  border: 1px solid rgba(47, 169, 90, 0.2);
}

/* ── 按钮基础 ── */
.ext-btn {
  width: 100%;
  padding: 8px 14px;
  border: none;
  border-radius: var(--r-md);
  font-size: 13px;
  font-weight: 600;
  font-family: inherit;
  cursor: pointer;
  transition: all 0.15s;
}

.ext-btn-primary {
  background: var(--grad-gold-metal);
  color: var(--c-ink);
  box-shadow: 0 2px 8px rgba(212, 175, 55, 0.35);
}
.ext-btn-primary:hover:not(:disabled) {
  background: var(--grad-gold-metal);
  box-shadow: var(--sh-primary-glow);
  transform: translateY(-1px);
}
.ext-btn-primary:active:not(:disabled) { transform: translateY(0); }
.ext-btn-primary:disabled { background: var(--c-text-3); box-shadow: none; cursor: not-allowed; color: var(--c-surface); }

.ext-btn-secondary {
  background: var(--c-surface-2);
  color: var(--c-text);
  border: 1px solid var(--c-border-2);
}
.ext-btn-secondary:hover:not(:disabled) {
  border-color: var(--c-primary);
  color: var(--c-primary);
  background: var(--c-primary-bg);
}

.ext-btn-sm {
  width: auto;
  padding: 5px 12px;
  font-size: 12px;
  font-weight: 500;
}

/* ── 底部 ── */
.ext-foot {
  padding-top: var(--s-2);
  border-top: 1px solid var(--c-border);
  font-size: 10px;
  color: var(--c-text-3);
  text-align: center;
  letter-spacing: 0.01em;
}
</style>
