// Reels Studio · 浏览器插件 · ISOLATED-world content script
//
// 职责:
// 1. 扫描页面 <video>,在每个视频上贴悬浮采集按钮
// 2. 监听 main-world-hook 发来的 RS_VIDEO_DETECTED 消息(带真实直链)
// 3. 把直链按页面 URL 索引,采集时合并进 video payload
// 4. 点击按钮 → 打开 Shadow DOM 选择弹窗(picker-modal)

import { openPicker } from './picker-modal'

const BADGE_CLASS = 'reels-video-badge'
const WRAPPER_CLASS = 'reels-video-wrapper'
const PROCESSED_ATTR = 'data-reels-detected'

interface DirectVideoMeta {
  awemeId?: string
  source?: string
  title?: string
  cover?: string
  duration?: number
  directUrl: string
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

// 按 pageUrl(去掉 hash/fragment 比较)记直链。
// 抖音的 SPA 切视频是改 URL,刷新 pageUrl 时直链会一起更新。
const directByPage = new Map<string, DirectVideoMeta>()
// P3.7 修复:推荐流页面 URL 不会随视频切换变化,改用 awemeId 作为更可靠的 key
const directByAwemeId = new Map<string, DirectVideoMeta>()
let lastDirect: DirectVideoMeta | null = null

function normPageKey(): string {
  return location.origin + location.pathname
}

/** 从抖音 URL 解析 awemeId(/video/<id> 或 /share/video/<id>?...) */
function parseAwemeIdFromUrl(url: string): string | null {
  try {
    const u = new URL(url)
    if (!/douyin\.com|iesdouyin\.com/i.test(u.host)) return null
    const m = u.pathname.match(/\/(?:share\/)?video\/(\d+)/)
    if (m) return m[1]
    // hash router fallback
    const m2 = u.hash.match(/video[\/=](\d+)/)
    if (m2) return m2[1]
  } catch {
    /* ignore */
  }
  return null
}

function metaMatchesAweme(meta: DirectVideoMeta | null | undefined, awemeId: string | null): boolean {
  if (!meta || !awemeId) return true
  return meta.awemeId === awemeId
}

/**
 * P3.7 关键改进:从被点击 video 元素的 DOM 树往上爬,寻找 19 位 awemeId。
 * 抖音/小红书的每个视频卡片都把 aweme_id / note_id 嵌在 data 属性或子元素的 href 里:
 *   <div data-e2e="feed-active-video" data-aweme-id="7596...">
 *   <a href="/video/7596...">
 * 这样推荐流 / 详情页 / 个人主页都能拿到 awemeId,不依赖 URL。
 */
function extractAwemeIdFromDom(video: HTMLVideoElement): string | null {
  const NUM_RE = /\b(\d{18,20})\b/  // 抖音 aweme_id 通常 19 位
  let el: Element | null = video
  let depth = 0
  while (el && el !== document.body && depth < 12) {
    // 1. 看自身 attributes
    for (const attr of Array.from(el.attributes)) {
      const m = attr.value.match(NUM_RE)
      if (m) return m[1]
    }
    // 2. 看子树里的 a[href*="/video/"]
    const link = el.querySelector?.('a[href*="/video/"]') as HTMLAnchorElement | null
    if (link) {
      const m = link.getAttribute('href')?.match(/\/video\/(\d+)/)
      if (m) return m[1]
    }
    el = el.parentElement
    depth++
  }
  return null
}

/** 轮询 directByAwemeId 等待 main-world hook 抓到指定 awemeId 的直链 */
function waitForAwemeId(awemeId: string, maxMs: number): Promise<DirectVideoMeta | null> {
  return new Promise(resolve => {
    const start = Date.now()
    const tick = () => {
      const meta = directByAwemeId.get(awemeId)
      if (meta) return resolve(meta)
      if (Date.now() - start >= maxMs) return resolve(null)
      setTimeout(tick, 80)
    }
    tick()
  })
}

/** 老接口保留:无 awemeId 时的兜底等待(按 pageKey) */
// @ts-expect-error 暂保留兜底实现但尚未启用
function waitForDirect(maxMs: number): Promise<void> {
  return new Promise(resolve => {
    const start = Date.now()
    const tick = () => {
      if (directByPage.has(normPageKey())) return resolve()
      if (Date.now() - start >= maxMs) return resolve()
      setTimeout(tick, 80)
    }
    tick()
  })
}

// 接收 main-world-hook 发来的真实视频直链
window.addEventListener('message', (e: MessageEvent) => {
  if (e.source !== window || !e.data || e.data.type !== 'RS_VIDEO_DETECTED') return
  const v = e.data.video
  if (!v?.directUrl) return
  const awemeId = v.awemeId ? String(v.awemeId) : undefined
  const pageAwemeId = parseAwemeIdFromUrl(location.href)
  const meta: DirectVideoMeta = {
    awemeId,
    source: v.source,
    title: v.title,
    cover: v.cover,
    duration: v.duration,
    directUrl: v.directUrl,
    likeCount: v.likeCount,
    commentCount: v.commentCount,
    shareCount: v.shareCount,
    favoriteCount: v.favoriteCount,
    playCount: v.playCount,
    authorName: v.authorName,
    authorId: v.authorId,
    authorAvatarUrl: v.authorAvatarUrl,
    publishedAt: v.publishedAt,
  }
  const canRepresentCurrentPage = pageAwemeId ? awemeId === pageAwemeId : true
  if (canRepresentCurrentPage) {
    directByPage.set(normPageKey(), meta)
    lastDirect = meta
  }
  // P3.7 · 用 awemeId 作为更可靠的 key(推荐流页面 URL 不变,多视频会冲突)
  if (awemeId) {
    directByAwemeId.set(awemeId, meta)
  }
  // 已经有按钮的话,刷新 data-rs-direct 标记
  if (canRepresentCurrentPage) {
    document.querySelectorAll<HTMLElement>('.' + BADGE_CLASS).forEach(btn => {
      btn.dataset.rsDirect = '1'
    })
  }
  // 同步给 background,便于 popup 展示
  if (canRepresentCurrentPage) {
    try {
      chrome.runtime.sendMessage({ type: 'rs-direct-detected', meta, pageUrl: location.href })
    } catch {/* ignore */}
  }
})

function createBadge(video: HTMLVideoElement): void {
  if (video.getAttribute(PROCESSED_ATTR)) return
  video.setAttribute(PROCESSED_ATTR, 'true')

  const parent = video.parentElement
  if (!parent) return

  if (getComputedStyle(parent).position === 'static') {
    parent.classList.add(WRAPPER_CLASS)
  }

  const badge = document.createElement('button')
  badge.type = 'button'
  badge.className = BADGE_CLASS
  badge.title = '采集到点金手内容岛'
  // 品牌 Logo：胶片 + 播放三角组合图标（SVG 与 span 同行，避免匿名文本节点错行）
  badge.innerHTML = `<svg class="reels-logo" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg"><rect x="2" y="3" width="20" height="18" rx="3" stroke="currentColor" stroke-width="1.6"/><line x1="2" y1="7.5" x2="22" y2="7.5" stroke="currentColor" stroke-width="1.2" opacity="0.5"/><line x1="2" y1="16.5" x2="22" y2="16.5" stroke="currentColor" stroke-width="1.2" opacity="0.5"/><polygon points="10,10 10,18 16.5,14" fill="currentColor" opacity="0.9"/></svg><span class="reels-badge-label">点金手采集</span>`
  if (directByPage.has(normPageKey())) badge.dataset.rsDirect = '1'

  badge.addEventListener('click', async (e) => {
    e.stopPropagation()
    e.preventDefault()
    badge.classList.add('reels-badge-clicked')
    // 临时替换为勾号图标
    const logoSvg = badge.querySelector<SVGElement>('svg.reels-logo')
    const origSvgHTML = logoSvg?.outerHTML || ''
    if (logoSvg) {
      logoSvg.outerHTML = `
        <svg class="reels-logo" viewBox="0 0 24 24" fill="none" xmlns="http://www.w3.org/2000/svg">
          <polyline points="4,12 10,18 20,6" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" fill="none"/>
        </svg>`
    }
    setTimeout(() => {
      badge.classList.remove('reels-badge-clicked')
      const checkSvg = badge.querySelector<SVGElement>('svg.reels-logo')
      if (checkSvg && origSvgHTML) checkSvg.outerHTML = origSvgHTML
    }, 1000)

    // P3.7 关键改进:从被点击的 video 元素 DOM 树往上爬找 awemeId,
    // 不依赖 location.href —— 推荐流 / 个人主页 / 关注页都能拿到具体在播视频的 ID
    let direct: DirectVideoMeta | null = null
    const pageAwemeId = parseAwemeIdFromUrl(location.href)
    const awemeId = pageAwemeId || extractAwemeIdFromDom(video)
    console.log('[reels-ext] click extract awemeId=', awemeId, 'from', location.host)

    if (awemeId) {
      // 先看缓存(可能 main-world hook 已经被动抓到)
      direct = directByAwemeId.get(awemeId) || null
      if (!direct) {
        // 主动 fetch detail 接口,800ms 内回流就用,超时就 null
        console.log('[reels-ext] active fetch detail for awemeId=', awemeId)
        window.postMessage({ type: 'RS_FETCH_DETAIL', awemeId }, '*')
        direct = await waitForAwemeId(awemeId, 1200)
      }
    }

    // 兜底:如果还是没有 awemeId / 没拿到,用 pageKey 缓存(详情页场景)
    if (!direct) {
      const pageDirect = directByPage.get(normPageKey()) || null
      if (pageDirect && metaMatchesAweme(pageDirect, awemeId)) {
        direct = pageDirect
      } else if (!pageAwemeId && lastDirect && metaMatchesAweme(lastDirect, awemeId)) {
        direct = lastDirect
      }
    }

    openPicker({
      source: direct?.source,
      title: direct?.title || document.title,
      cover: direct?.cover || video.poster || undefined,
      duration: direct?.duration,
      directUrl: direct?.directUrl,
      pageUrl: location.href,
      likeCount: direct?.likeCount,
      commentCount: direct?.commentCount,
      shareCount: direct?.shareCount,
      favoriteCount: direct?.favoriteCount,
      playCount: direct?.playCount,
      authorName: direct?.authorName,
      authorId: direct?.authorId,
      authorAvatarUrl: direct?.authorAvatarUrl,
      publishedAt: direct?.publishedAt,
    })
  })

  parent.appendChild(badge)
}

function scanVideos(): void {
  const videos = document.querySelectorAll<HTMLVideoElement>('video')
  for (const video of videos) {
    if (video.getAttribute(PROCESSED_ATTR)) continue
    const rect = video.getBoundingClientRect()
    if (rect.width < 160 || rect.height < 100) continue  // 过滤广告小视频
    createBadge(video)
  }
}

// 初次扫描 + 监听动态加载
scanVideos()
let scanTimer: number | null = null
const observer = new MutationObserver(() => {
  if (scanTimer) return
  scanTimer = window.setTimeout(() => {
    scanTimer = null
    scanVideos()
  }, 400)
})
observer.observe(document.body, { childList: true, subtree: true })

// SPA URL change → 清掉旧标记重扫
let lastHref = location.href
setInterval(() => {
  if (location.href !== lastHref) {
    lastHref = location.href
    // 重新允许扫描(原 video 节点可能换了)
    document.querySelectorAll<HTMLVideoElement>(`video[${PROCESSED_ATTR}]`).forEach(v => {
      // 只清属性,不删 badge — 旧 badge 会被原父容器一起销毁
      v.removeAttribute(PROCESSED_ATTR)
    })
    scanVideos()
  }
}, 800)

console.log('[reels-ext] detector loaded on', location.host)

export {}
