// Reels Studio · 在页面内注入的「采集到哪里」选择弹窗
//
// 用 Shadow DOM 完全隔离宿主页面的 CSS,避免抖音/小红书的样式污染。
// 弹窗结构:工作区下拉 → 素材库下拉 → 文件夹树 → 标题/描述 → 采集按钮
// 数据通过 background SW 中转(直接在 content script 里 fetch 8080 也行,
// 但走 background 可以共用 token 缓存)。

interface VideoPayload {
  source?: string
  title?: string
  cover?: string
  duration?: number
  /** 真实可下载的 mp4/m3u8 直链(由 main-world hook 抓到) */
  directUrl?: string
  /** 页面 URL,作为 sourceUrl 落库 */
  pageUrl: string
  // P3.7 · 社交指标 + 作者元数据
  likeCount?: number
  commentCount?: number
  shareCount?: number
  favoriteCount?: number
  playCount?: number
  authorName?: string
  authorId?: string
  authorAvatarUrl?: string
  publishedAt?: string
}

interface Workspace { id: number; name: string; orgName?: string }
interface Library { id: number; name: string }
interface FolderNode { id: number; parentId: number | null; name: string; children?: FolderNode[] }

interface ApiEnvelope<T> { code: number; message: string; data: T }

interface ImportRequest {
  url: string
  libraryId: number
  folderId?: number | null
  directUrl?: string
  title?: string
  thumbnailUrl?: string
  // P3.7
  likeCount?: number
  commentCount?: number
  shareCount?: number
  favoriteCount?: number
  playCount?: number
  authorName?: string
  authorId?: string
  authorAvatarUrl?: string
  publishedAt?: string
}

let modalHost: HTMLDivElement | null = null
let shadow: ShadowRoot | null = null

// 浮层卡片(原型 15-A · 单条采集 Overlay)。不是全屏遮罩,贴右上角 24px。
const MODAL_HTML = `
<div class="rs-popover" role="dialog" aria-modal="false" aria-labelledby="rs-title">
  <header class="rs-head">
    <div class="rs-logo">R</div>
    <span id="rs-title" class="rs-title">采集到点金手内容岛</span>
    <button class="rs-close" type="button" aria-label="关闭" data-rs-action="close">
      <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
        <line x1="18" y1="6" x2="6" y2="18"/>
        <line x1="6" y1="6" x2="18" y2="18"/>
      </svg>
    </button>
  </header>

  <div class="rs-body">
    <!-- Preview -->
    <div class="rs-preview">
      <div class="rs-thumb" data-rs="thumb"></div>
      <div class="rs-meta">
        <div class="rs-title-line">
          <input type="text" class="rs-title-input" data-rs="title-input" placeholder="为这条素材起个标题" maxlength="120" />
        </div>
        <div class="rs-meta-line">
          <span class="rs-badge" data-rs="source-badge">通用</span>
          <span class="rs-dot">·</span>
          <span data-rs="duration-text">--</span>
          <span class="rs-dot" data-rs="direct-sep" hidden>·</span>
          <span class="rs-direct-pill" data-rs="direct-pill" hidden>已抓到直链</span>
        </div>
        <div class="rs-page-host" data-rs="page-host"></div>
      </div>
    </div>

    <!-- 三级选择(用户硬性需求:工作区 / 素材库 / 文件夹) -->
    <div class="rs-section">
      <label class="rs-field">
        <span class="rs-label">工作区</span>
        <div class="rs-select-wrap">
          <select class="rs-select" data-rs="workspace-select"></select>
        </div>
      </label>
      <label class="rs-field">
        <span class="rs-label">素材库</span>
        <div class="rs-select-wrap">
          <select class="rs-select" data-rs="library-select"></select>
        </div>
      </label>
      <label class="rs-field">
        <span class="rs-label">文件夹</span>
        <div class="rs-select-wrap">
          <select class="rs-select" data-rs="folder-select">
            <option value="">根目录</option>
          </select>
        </div>
      </label>
    </div>

    <div class="rs-hint">💡 采集后可在素材库中手动触发 AI 解析</div>

    <div class="rs-status" data-rs="status" hidden></div>
  </div>

  <footer class="rs-foot">
    <button class="rs-btn rs-btn-primary" type="button" data-rs-action="submit" data-rs="submit-btn">
      <span data-rs="submit-label">确认采集</span>
    </button>
    <button class="rs-btn rs-btn-ghost" type="button" data-rs-action="close">取消</button>
  </footer>
</div>
`

// 浮层 CSS,对齐原型 15-A 的样式 token + 圆角 + 阴影
const MODAL_CSS = `
:host {
  all: initial;
  --c-surface: #FFFFFF;
  --c-surface-2: #FBF9F3;
  --c-border: #E8E2D0;
  --c-border-2: #D6CDB0;
  --c-text: #1C1A15;
  --c-text-2: #6E6654;
  --c-text-3: #9C9480;
  --c-primary: #D4AF37;
  --c-primary-hover: #E6C558;
  --c-primary-deep: #A8862B;
  --c-primary-bg: #FBF3D9;
  --c-success: #2FA95A;
  --c-success-bg: rgba(47, 169, 90, 0.10);
  --c-danger: #D93B30;
  --c-danger-bg: rgba(217, 59, 48, 0.08);
  --r-sm: 6px;
  --r-md: 10px;
  --r-lg: 14px;
  --fs-11: 11px;
  --fs-12: 12px;
  --fs-13: 13px;
  --sh-pop: 0 12px 40px rgba(70, 50, 20, 0.22), 0 2px 6px rgba(70, 50, 20, 0.10);
  font-family: -apple-system, "SF Pro Display", "PingFang SC", "Microsoft YaHei", sans-serif;
  font-size: var(--fs-13);
  line-height: 1.5;
  color: var(--c-text);
  -webkit-font-smoothing: antialiased;
}
* { box-sizing: border-box; }
button { font-family: inherit; }

@keyframes rs-pop {
  from { opacity: 0; transform: translate(-50%, -50%) scale(0.96); }
  to   { opacity: 1; transform: translate(-50%, -50%) scale(1); }
}

/* 居中浮层卡片(无遮罩,不挡视频背景仍可见) */
.rs-popover {
  position: fixed;
  top: 50%;
  left: 50%;
  transform: translate(-50%, -50%);
  width: 380px;
  max-height: calc(100vh - 48px);
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-pop);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  pointer-events: auto;
  animation: rs-pop 0.22s cubic-bezier(0.16, 1, 0.3, 1);
}

.rs-head {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 12px 14px;
  border-bottom: 1px solid var(--c-border);
}
.rs-logo {
  width: 24px; height: 24px;
  border-radius: 6px;
  background: var(--c-primary);
  color: #fff;
  font-weight: 700;
  font-size: var(--fs-12);
  display: flex; align-items: center; justify-content: center;
  flex-shrink: 0;
}
.rs-title {
  flex: 1;
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
  letter-spacing: -0.01em;
}
.rs-close {
  width: 24px; height: 24px;
  border: none;
  background: transparent;
  border-radius: 6px;
  color: var(--c-text-3);
  cursor: pointer;
  display: flex; align-items: center; justify-content: center;
}
.rs-close:hover { background: var(--c-surface-2); color: var(--c-text); }

.rs-body {
  padding: 12px 14px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

/* Preview · 9:12 竖屏缩略图(适配抖音/小红书) */
.rs-preview {
  display: flex;
  gap: 10px;
}
.rs-thumb {
  width: 64px;
  height: 86px;
  border-radius: var(--r-sm);
  background: linear-gradient(135deg, #1a1a2e, #0f3460) center/cover no-repeat;
  flex-shrink: 0;
  position: relative;
  overflow: hidden;
}
.rs-thumb::after {
  content: "▶";
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  color: rgba(255, 255, 255, 0.55);
}
.rs-thumb[data-has-img="1"]::after { display: none; }

.rs-meta {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
  justify-content: space-between;
  padding: 1px 0;
}
.rs-title-line { width: 100%; }
.rs-title-input {
  width: 100%;
  padding: 4px 6px;
  border: 1px solid transparent;
  background: transparent;
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-text);
  border-radius: 4px;
  font-family: inherit;
  outline: none;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}
.rs-title-input:hover { background: var(--c-surface-2); }
.rs-title-input:focus {
  background: var(--c-surface-2);
  border-color: var(--c-primary);
  box-shadow: 0 0 0 2px var(--c-primary-bg);
}
.rs-meta-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px;
  font-size: var(--fs-11);
  color: var(--c-text-3);
  padding: 0 6px;
}
.rs-dot { opacity: 0.55; }
.rs-badge {
  padding: 1px 7px;
  background: var(--c-primary-bg);
  color: var(--c-primary);
  border-radius: 999px;
  font-weight: 600;
  font-size: 10px;
  letter-spacing: 0.02em;
  text-transform: uppercase;
}
.rs-direct-pill {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 1px 7px;
  background: var(--c-success-bg);
  color: var(--c-success);
  border-radius: 999px;
  font-weight: 600;
  font-size: 10px;
}
.rs-direct-pill::before { content: "●"; font-size: 7px; }
.rs-page-host {
  font-size: 10px;
  color: var(--c-text-3);
  padding: 0 6px;
  font-family: ui-monospace, "SF Mono", Menlo, monospace;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* 三级选择 */
.rs-section {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.rs-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.rs-label {
  font-size: var(--fs-11);
  font-weight: 500;
  color: var(--c-text-2);
  padding-left: 2px;
}
.rs-select-wrap { position: relative; }
.rs-select-wrap::after {
  content: "";
  position: absolute;
  right: 12px;
  top: 50%;
  width: 7px; height: 7px;
  border-right: 1.5px solid var(--c-text-3);
  border-bottom: 1.5px solid var(--c-text-3);
  transform: translateY(-70%) rotate(45deg);
  pointer-events: none;
}
.rs-select {
  width: 100%;
  padding: 7px 30px 7px 12px;
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  font-size: var(--fs-12);
  font-family: inherit;
  color: var(--c-text);
  appearance: none;
  -webkit-appearance: none;
  cursor: pointer;
  transition: all 0.15s;
}
.rs-select:hover { border-color: var(--c-border-2); background: var(--c-surface); }
.rs-select:focus {
  outline: none;
  border-color: var(--c-primary);
  background: var(--c-surface);
  box-shadow: 0 0 0 2px var(--c-primary-bg);
}
.rs-select:disabled {
  color: var(--c-text-3);
  cursor: not-allowed;
}

.rs-hint {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  padding: 6px 8px;
  background: var(--c-surface-2);
  border-radius: var(--r-sm);
}

.rs-status {
  padding: 8px 10px;
  border-radius: var(--r-sm);
  font-size: var(--fs-11);
  display: flex;
  align-items: center;
  gap: 6px;
  word-break: break-word;
}
.rs-status[data-kind="error"]   { background: var(--c-danger-bg);  color: var(--c-danger); }
.rs-status[data-kind="success"] { background: var(--c-success-bg); color: var(--c-success); }
.rs-status[data-kind="info"]    { background: var(--c-primary-bg); color: var(--c-primary); }

.rs-foot {
  display: flex;
  gap: 8px;
  padding: 10px 14px 12px;
  border-top: 1px solid var(--c-border);
  background: var(--c-surface);
}
.rs-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 8px 14px;
  border-radius: var(--r-sm);
  border: 1px solid transparent;
  font-size: var(--fs-12);
  font-weight: 600;
  cursor: pointer;
  transition: all 0.15s;
}
.rs-btn-primary {
  flex: 1;
  background: var(--c-primary);
  color: #fff;
}
.rs-btn-primary:hover { background: var(--c-primary-hover); }
.rs-btn-ghost {
  background: var(--c-surface);
  border-color: var(--c-border);
  color: var(--c-text-2);
}
.rs-btn-ghost:hover { background: var(--c-surface-2); color: var(--c-text); }
.rs-btn-primary:disabled, .rs-btn-ghost:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}
`

// ── 状态 ─────────────────────────────────────────────
let currentVideo: VideoPayload | null = null
let workspaces: Workspace[] = []
let libraries: Library[] = []
let folderTree: FolderNode[] = []
let token: string | null = null
let pickerOpen = false
let bootstrapping = false
let storageListenerRegistered = false

// ── 偏好记忆 ─────────────────────────────────────────
interface PickerPrefs {
  workspaceId?: number
  libraryId?: number
  folderId?: number | null
}
const PREFS_KEY = 'ext-picker-prefs'

async function loadPrefs(): Promise<PickerPrefs> {
  try {
    const result = await chrome.storage.local.get(PREFS_KEY)
    return (result[PREFS_KEY] as PickerPrefs) || {}
  } catch {
    return {}
  }
}

async function savePrefs(patch: Partial<PickerPrefs>): Promise<void> {
  try {
    const current = await loadPrefs()
    await chrome.storage.local.set({ [PREFS_KEY]: { ...current, ...patch } })
  } catch {
    // 忽略存储失败,偏好记忆是非关键功能
  }
}

// ── 工具 ─────────────────────────────────────────────
function $$<T extends HTMLElement = HTMLElement>(attr: string): T | null {
  return (shadow?.querySelector(`[data-rs="${attr}"]`) as T) || null
}

function setStatus(kind: 'info' | 'success' | 'error' | null, msg: string): void {
  const el = $$('status')
  if (!el) return
  if (!kind) {
    el.hidden = true
    el.textContent = ''
    el.innerHTML = ''
    return
  }
  el.hidden = false
  el.dataset.kind = kind
  el.textContent = msg
}

/** 需要登录的错误态:提示在插件弹窗中登录 + 「重试」 */
function setAuthRequired(): void {
  const el = $$('status')
  if (!el) return
  el.hidden = false
  el.dataset.kind = 'error'
  el.innerHTML = `
    <div style="display:flex; align-items:center; gap:8px; flex-wrap:wrap;">
      <span>请点击浏览器右上角插件图标，在插件窗口中登录后重试</span>
      <button type="button" data-rs-action="auth-retry"
              style="background:var(--c-primary); color:#fff; border:none; border-radius:6px;
                     padding:4px 10px; font-size:var(--fs-12); cursor:pointer;">
        已登录 · 重试
      </button>
    </div>
  `
}

function fmtDuration(sec?: number): string {
  if (!sec || sec <= 0) return '--'
  const m = Math.floor(sec / 60)
  const s = sec % 60
  return `${m}:${String(s).padStart(2, '0')}`
}

function flattenFolders(nodes: FolderNode[], depth = 0, out: { id: number; label: string }[] = []): { id: number; label: string }[] {
  for (const n of nodes) {
    out.push({ id: n.id, label: '　'.repeat(depth) + n.name })
    if (n.children?.length) flattenFolders(n.children, depth + 1, out)
  }
  return out
}

// 接口返回的是扁平 list,前端拼成树再展开
function buildTree(flat: any[]): FolderNode[] {
  const map = new Map<number, FolderNode>()
  for (const f of flat) {
    map.set(f.id, { id: f.id, parentId: f.parentId, name: f.name, children: [] })
  }
  const roots: FolderNode[] = []
  for (const node of map.values()) {
    if (node.parentId == null) roots.push(node)
    else map.get(node.parentId)?.children!.push(node)
  }
  return roots
}

// ── 数据加载 ─────────────────────────────────────────
//
// content script 直接 fetch localhost:8080 会被宿主页面的 CORS 拦
// (origin = 抖音/小红书/...,不是 chrome-extension://),所以全部走 background
// service worker 代理 —— SW 的 fetch origin 是 chrome-extension://...,
// host_permissions 覆盖 localhost:8080 → 完全绕过 CORS。
/** 从 background 重新取一次 token(bg 会自动从主站 tab 同步最新登录) */
async function refreshToken(): Promise<string | null> {
  try {
    const res = await chrome.runtime.sendMessage({ type: 'rs-get-token' })
    token = res?.token || null
    return token
  } catch {
    return null
  }
}

async function api<T>(
  path: string,
  init?: { method?: string; body?: string },
  _retry = false,
): Promise<T> {
  if (!token) {
    // 首次调用缺 token:主动去 bg 拉一次(会自动从主站 tab 同步)
    await refreshToken()
    if (!token) throw new Error('AUTH_REQUIRED')
  }
  let bodyJson: any = undefined
  if (init?.body) {
    try { bodyJson = JSON.parse(init.body) } catch { bodyJson = init.body }
  }
  let resp: any
  try {
    // 检测扩展上下文是否还有效:重载扩展后旧 content script 会失联
    if (!chrome?.runtime?.id) {
      throw new Error('CONTEXT_INVALIDATED')
    }
    resp = await chrome.runtime.sendMessage({
      type: 'rs-api',
      req: { path, method: init?.method || 'GET', body: bodyJson, token },
    })
  } catch (e: any) {
    const msg = String(e?.message || e || '')
    console.error('[reels-ext] sw bridge err', path, msg)
    if (msg.includes('Extension context invalidated')
        || msg.includes('CONTEXT_INVALIDATED')
        || msg.includes('Receiving end does not exist')) {
      throw new Error('扩展已重新加载,请按 F5 刷新当前页面后重新打开采集弹窗')
    }
    throw new Error('插件后台离线: ' + msg)
  }
  if (!resp?.ok) {
    console.error('[reels-ext] proxy err', path, resp)
    if (resp?.status === 401) {
      // 旧 token 无效:bg 已经清了,尝试重新从主站 tab 同步一次并重试一次
      token = null
      if (!_retry) {
        const fresh = await refreshToken()
        if (fresh) {
          return api<T>(path, init, true)
        }
      }
      throw new Error('AUTH_REQUIRED')
    }
    throw new Error(resp?.err || `请求失败 (HTTP ${resp?.status || 0})`)
  }
  const env = resp.body as ApiEnvelope<T>
  if (!env || env.code !== 0) {
    console.error('[reels-ext] api code err', path, env)
    throw new Error(`${env?.message || '接口错误'} (code=${env?.code})`)
  }
  return env.data
}

async function loadWorkspaces(): Promise<void> {
  workspaces = await api<Workspace[]>('/api/v1/workspaces')
  const sel = $$<HTMLSelectElement>('workspace-select')!
  if (!workspaces.length) {
    sel.innerHTML = '<option value="">无可用工作区</option>'
    return
  }
  sel.innerHTML = workspaces
    .map(w => `<option value="${w.id}">${escapeHtml(w.orgName ? w.orgName + ' / ' : '')}${escapeHtml(w.name)}</option>`)
    .join('')
}

/**
 * 列当前 session 所在 workspace 的素材库。/libraries 控制器从 TenantContext
 * 取 workspaceId,所以这里不需要也不能传 query 参数。
 */
async function loadLibrariesCurrent(): Promise<void> {
  libraries = await api<Library[]>('/api/v1/libraries')
  const sel = $$<HTMLSelectElement>('library-select')!
  if (!libraries.length) {
    sel.innerHTML = '<option value="">该工作区无素材库</option>'
    folderTree = []
    $$<HTMLSelectElement>('folder-select')!.innerHTML = '<option value="">根目录</option>'
    return
  }
  sel.innerHTML = libraries.map(l => `<option value="${l.id}">${escapeHtml(l.name)}</option>`).join('')
  await loadFolders(libraries[0].id)
}

/**
 * 切到指定 workspace 并把新 token 替换进本地缓存,然后重载 libraries。
 * Sa-Token 的 switchWorkspace 会签发新 token + 写新 session,旧 token 仍有效但
 * 还是带旧的 workspaceId,所以这里必须用新 token 后续才能命中新租户。
 */
async function switchAndReload(workspaceId: number): Promise<void> {
  // BG SW 在 apiProxy 内部已经把 switch-workspace 返回的新 token 写回 chrome.storage,
  // 所以这里不再手动写,只把本地 token 同步成新的即可
  const data = await api<{ token: string }>('/api/v1/auth/switch-workspace', {
    method: 'POST',
    body: JSON.stringify({ workspaceId }),
  })
  if (data?.token) token = data.token
  await loadLibrariesCurrent()
}

async function loadFolders(libraryId: number): Promise<void> {
  const flat = await api<any[]>(`/api/v1/folders/tree?libraryId=${libraryId}`)
  folderTree = buildTree(flat || [])
  const sel = $$<HTMLSelectElement>('folder-select')!
  const opts = ['<option value="">根目录</option>']
  for (const f of flattenFolders(folderTree)) {
    opts.push(`<option value="${f.id}">${escapeHtml(f.label)}</option>`)
  }
  sel.innerHTML = opts.join('')
}

function escapeHtml(s: string): string {
  return s.replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]!))
}

// ── 提交 ─────────────────────────────────────────────
async function submit(): Promise<void> {
  if (!currentVideo) return
  const libSel = $$<HTMLSelectElement>('library-select')!
  const folderSel = $$<HTMLSelectElement>('folder-select')!
  const titleInput = $$<HTMLInputElement>('title-input')!
  const submitBtn = $$<HTMLButtonElement>('submit-btn')!
  const submitLabel = $$<HTMLSpanElement>('submit-label')!

  if (!libSel.value) {
    setStatus('error', '请选择素材库')
    return
  }
  submitBtn.disabled = true
  submitLabel.textContent = '采集中…'
  setStatus('info', '正在提交…')

  const req: ImportRequest = {
    url: currentVideo.pageUrl,
    libraryId: Number(libSel.value),
    folderId: folderSel.value ? Number(folderSel.value) : null,
    directUrl: currentVideo.directUrl,
    title: titleInput.value || currentVideo.title,
    thumbnailUrl: currentVideo.cover,
    // P3.7 · 透传社交指标 + 作者
    likeCount: currentVideo.likeCount,
    commentCount: currentVideo.commentCount,
    shareCount: currentVideo.shareCount,
    favoriteCount: currentVideo.favoriteCount,
    playCount: currentVideo.playCount,
    authorName: currentVideo.authorName,
    authorId: currentVideo.authorId,
    authorAvatarUrl: currentVideo.authorAvatarUrl,
    publishedAt: currentVideo.publishedAt,
  }

  try {
    await api<{ assetId: string; id: number; analyzeTaskId?: string }>('/api/v1/capture/url-import', {
      method: 'POST',
      body: JSON.stringify(req),
    })
    // 入队成功 → 展示成功状态 1.5s 后自动关闭,方便继续浏览下一个视频
    setStatus('success', `✓ 已入队 · 正在采集中`)
    submitLabel.textContent = '已入队 ✓'
    submitBtn.disabled = true
    setTimeout(() => close(), 1500)
  } catch (e: any) {
    if (e?.message === 'AUTH_REQUIRED') {
      setAuthRequired()
    } else {
      setStatus('error', e?.message || '采集失败')
    }
    submitBtn.disabled = false
    submitLabel.textContent = '重试'
  }
}

/**
 * 拉 token + 加载工作区 / 素材库 / 文件夹。
 * 可以在 openPicker 初次调用,也可以在用户点「重试」或监听到 storage 里
 * sa-token 发生变化时再次调用(实现「重新登录不用刷新页面」)
 */
async function bootstrapPicker(): Promise<void> {
  if (bootstrapping) return
  bootstrapping = true
  // 每次都重置,避免切账号后残留旧工作区/素材库
  workspaces = []
  libraries = []
  folderTree = []
  token = null

  // 清空下拉,给用户一个「正在加载」的视觉反馈
  const wsSel = $$<HTMLSelectElement>('workspace-select')
  const libSel = $$<HTMLSelectElement>('library-select')
  const folderSel = $$<HTMLSelectElement>('folder-select')
  if (wsSel) wsSel.innerHTML = '<option value="">加载中…</option>'
  if (libSel) libSel.innerHTML = '<option value="">加载中…</option>'
  if (folderSel) folderSel.innerHTML = '<option value="">根目录</option>'

  try {
    await refreshToken()
    if (!token) {
      setAuthRequired()
      return
    }
    setStatus('info', '加载工作区…')
    await loadWorkspaces()

    // 恢复上次选择的工作区
    const prefs = await loadPrefs()
    if (prefs.workspaceId && workspaces.some(w => w.id === prefs.workspaceId)) {
      const wsSel = $$<HTMLSelectElement>('workspace-select')
      if (wsSel) wsSel.value = String(prefs.workspaceId)
      // 切换到该工作区(获取对应 token + 素材库列表)
      await switchAndReload(prefs.workspaceId)
    } else {
      setStatus('info', '加载素材库…')
      await loadLibrariesCurrent()
    }

    // 恢复上次选择的素材库
    if (prefs.libraryId) {
      const libSel = $$<HTMLSelectElement>('library-select')
      if (libSel && Array.from(libSel.options).some(o => Number(o.value) === prefs.libraryId)) {
        libSel.value = String(prefs.libraryId)
        await loadFolders(prefs.libraryId)
      }
    }

    // 恢复上次选择的文件夹
    if (prefs.folderId) {
      const folderSel = $$<HTMLSelectElement>('folder-select')
      if (folderSel && Array.from(folderSel.options).some(o => Number(o.value) === prefs.folderId)) {
        folderSel.value = String(prefs.folderId)
      }
    }

    setStatus(null, '')
  } catch (e: any) {
    if (e?.message === 'AUTH_REQUIRED') {
      setAuthRequired()
      return
    }
    console.error('[reels-ext] bootstrap failed', e)
    setStatus('error', e?.message || '加载失败')
  } finally {
    bootstrapping = false
  }
}

/** 主站 tab 登录状态变了时,自动重刷当前已打开的采集弹窗 */
function ensureStorageListener(): void {
  if (storageListenerRegistered) return
  try {
    chrome.storage.onChanged.addListener((changes, area) => {
      if (area !== 'local' || !changes['sa-token']) return
      if (!pickerOpen) return
      const newVal = changes['sa-token'].newValue
      if (newVal) {
        // 有了新 token(无论是 popup 同步的还是用户重新登录的)→ 自动重载
        void bootstrapPicker()
      } else {
        // token 被清(401 触发) → 显示登录入口
        token = null
        setAuthRequired()
      }
    })
    storageListenerRegistered = true
  } catch { /* 某些宿主页面可能禁用 chrome.* 访问,忽略 */ }
}

// ── 打开/关闭 ────────────────────────────────────────
export async function openPicker(video: VideoPayload): Promise<void> {
  currentVideo = video
  pickerOpen = true
  ensureStorageListener()

  if (!modalHost) {
    modalHost = document.createElement('div')
    modalHost.id = 'reels-studio-picker-host'
    // 浮层只占右上角一小片,不拦截页面其它区域的点击
    modalHost.style.cssText = 'position: fixed; top: 0; right: 0; bottom: 0; width: 0; z-index: 2147483647; pointer-events: none;'
    shadow = modalHost.attachShadow({ mode: 'open' })
    const style = document.createElement('style')
    style.textContent = MODAL_CSS
    shadow.appendChild(style)
    const wrap = document.createElement('div')
    wrap.innerHTML = MODAL_HTML
    shadow.appendChild(wrap)

    // 事件
    shadow.addEventListener('click', (e: Event) => {
      const t = e.target as HTMLElement
      const action = t.closest('[data-rs-action]')?.getAttribute('data-rs-action')
      if (action === 'close') close()
      else if (action === 'submit') submit()
      else if (action === 'auth-retry') {
        setStatus('info', '重新检测登录状态…')
        void bootstrapPicker()
      }
    })

    shadow.querySelector('[data-rs="workspace-select"]')!
      .addEventListener('change', async (e: any) => {
        const id = Number(e.target.value)
        if (!id) return
        setStatus('info', '切换工作区…')
        try {
          await switchAndReload(id)
          setStatus(null, '')
          void savePrefs({ workspaceId: id, libraryId: undefined, folderId: undefined })
        } catch (err: any) {
          setStatus('error', err.message || '切换工作区失败')
        }
      })
    shadow.querySelector('[data-rs="library-select"]')!
      .addEventListener('change', async (e: any) => {
        const id = Number(e.target.value)
        if (!id) return
        try {
          await loadFolders(id)
          void savePrefs({ libraryId: id, folderId: undefined })
        } catch (err: any) { setStatus('error', err.message) }
      })
    shadow.querySelector('[data-rs="folder-select"]')!
      .addEventListener('change', (e: any) => {
        const id = e.target.value ? Number(e.target.value) : null
        void savePrefs({ folderId: id })
      })

    document.documentElement.appendChild(modalHost)
  }

  // 渲染当前视频
  $$('page-host')!.textContent = video.pageUrl.replace(/^https?:\/\//, '').slice(0, 64)
  $$<HTMLInputElement>('title-input')!.value = video.title || ''
  $$('source-badge')!.textContent = video.source ? video.source.toUpperCase() : '通用视频'
  $$('duration-text')!.textContent = fmtDuration(video.duration)
  const directSep = $$('direct-sep')
  const directPill = $$('direct-pill')
  if (video.directUrl) {
    directSep!.hidden = false
    directPill!.hidden = false
  } else {
    directSep!.hidden = true
    directPill!.hidden = true
  }
  const thumb = $$('thumb')!
  if (video.cover) {
    thumb.style.backgroundImage = `url("${video.cover}")`
    thumb.dataset.hasImg = '1'
  } else {
    thumb.style.backgroundImage = ''
    delete thumb.dataset.hasImg
  }
  setStatus(null, '')
  const submitBtn = $$<HTMLButtonElement>('submit-btn')!
  const submitLabel = $$<HTMLSpanElement>('submit-label')!
  submitBtn.disabled = false
  submitLabel.textContent = '确认采集'

  // 软警告:没抓到直链时仍然允许提交,但顶部显眼提示。
  // 后端 fetcher 现在有 Content-Type 检测,失败时会给出清晰原因,任务面板可见。
  if (!video.directUrl) {
    setStatus('info',
      '⚠ 未识别到视频直链 · 后端会尝试 yt-dlp 解析或直接 GET。如果是 feed 流首页/推荐页,' +
      '建议先打开单条视频(URL 含 /video/xxxxx),让插件 hook 抓到真实地址再采集成功率更高。',
    )
  }

  // 每次打开都重新 bootstrap(token / workspaces / libraries / folders),
  // 这样用户在主站重新登录或切账号后,不需要刷新页面,直接重开采集弹窗即可生效
  await bootstrapPicker()
}

export function close(): void {
  if (modalHost?.parentElement) modalHost.parentElement.removeChild(modalHost)
  modalHost = null
  shadow = null
  currentVideo = null
  pickerOpen = false
}
