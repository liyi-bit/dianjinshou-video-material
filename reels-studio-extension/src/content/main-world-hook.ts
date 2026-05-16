// Reels Studio · MAIN-world fetch / XHR 拦截器
//
// 跑在页面 JS 上下文(world: MAIN, run_at: document_start),在抖音/小红书/B站
// 自家 fetch 之前给 window.fetch 和 XMLHttpRequest.prototype.send 装钩子,
// 拿到带签名的接口响应 JSON,再用 window.postMessage 通知 ISOLATED 世界
// 的 detector.ts。
//
// 设计原则:
// - 只读不写,不改变原 fetch 返回值
// - 失败静默,任何异常都不能影响宿主页面
// - 命中的视频通过 RS_VIDEO_DETECTED 消息一次性吐出去,detector 缓存

const TAG = '[reels-mw]'

interface CapturedVideo {
  source: 'douyin' | 'xiaohongshu' | 'bilibili' | 'tiktok'
  awemeId?: string
  title?: string
  cover?: string
  duration?: number
  directUrl: string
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
  /** ISO8601 字符串 */
  publishedAt?: string
}

function post(video: CapturedVideo): void {
  try {
    window.postMessage({ type: 'RS_VIDEO_DETECTED', video }, '*')
  } catch {
    /* ignore */
  }
}

/** 把任意值转 number,失败/null/NaN 返回 undefined(让后端走 DB 默认 0) */
function numOrUndef(v: any): number | undefined {
  if (v == null) return undefined
  const n = Number(v)
  return Number.isFinite(n) ? n : undefined
}

// ── 抖音 / TikTok ──────────────────────────────────────
// 接口示例:
//   /aweme/v1/web/aweme/detail/?aweme_id=...
//   /aweme/v1/web/aweme/post/?...
// 响应里 aweme_detail.video.play_addr.url_list[0] 是带签名的真实 mp4
function parseDouyinResponse(_url: string, json: any): void {
  try {
    const items: any[] = []
    if (json?.aweme_detail) items.push(json.aweme_detail)
    if (Array.isArray(json?.aweme_list)) items.push(...json.aweme_list)
    if (Array.isArray(json?.item_list)) items.push(...json.item_list)
    for (const it of items) {
      const playAddr = it?.video?.play_addr ?? it?.video?.playAddr
      const urlList: string[] | undefined = playAddr?.url_list || playAddr?.urlList
      if (!urlList?.length) continue
      // 优先选 https + mp4
      const direct = urlList.find(u => u.startsWith('https://') && /\.mp4|\.flv/i.test(u)) || urlList[0]
      if (!direct) continue
      const cover: string | undefined =
        it?.video?.cover?.url_list?.[0] ||
        it?.video?.origin_cover?.url_list?.[0] ||
        it?.video?.dynamic_cover?.url_list?.[0]
      // P3.7 · 社交指标 + 作者
      const stats = it?.statistics || {}
      const author = it?.author || {}
      const avatarList: string[] | undefined =
        author?.avatar_thumb?.url_list || author?.avatar_medium?.url_list || author?.avatar_larger?.url_list
      post({
        source: location.host.includes('tiktok') ? 'tiktok' : 'douyin',
        awemeId: String(it?.aweme_id ?? it?.awemeId ?? ''),
        title: it?.desc || it?.title,
        cover,
        duration: typeof it?.duration === 'number' ? Math.round(it.duration / 1000) : undefined,
        directUrl: direct,
        pageUrl: location.href,
        likeCount: numOrUndef(stats.digg_count),
        commentCount: numOrUndef(stats.comment_count),
        shareCount: numOrUndef(stats.share_count),
        favoriteCount: numOrUndef(stats.collect_count),
        playCount: numOrUndef(stats.play_count),
        authorName: author?.nickname || undefined,
        authorId: String(author?.sec_uid || author?.uid || '') || undefined,
        authorAvatarUrl: avatarList?.[0],
        publishedAt: it?.create_time
          ? new Date(Number(it.create_time) * 1000).toISOString()
          : undefined,
      })
    }
  } catch (e) {
    console.warn(TAG, 'parse douyin err', e)
  }
}

// ── 小红书 ─────────────────────────────────────────────
// /api/sns/web/v1/feed → items[*].note_card.video.media.stream.{h264|h265|av1}[0].master_url
function parseXhsResponse(_url: string, json: any): void {
  try {
    const items: any[] = json?.data?.items || []
    for (const it of items) {
      const v = it?.note_card?.video
      if (!v) continue
      const streams = v?.media?.stream || {}
      const all: string[] = []
      for (const codec of ['h264', 'h265', 'av1', 'h266']) {
        const arr = streams[codec]
        if (Array.isArray(arr)) for (const s of arr) {
          if (s?.master_url) all.push(s.master_url)
          if (s?.backup_urls) all.push(...s.backup_urls)
        }
      }
      const direct = all.find(u => u.startsWith('https://')) || all[0]
      if (!direct) continue
      const cover = v?.image?.first_frame || v?.image?.thumbnail || it?.note_card?.cover?.url_default
      // P3.7 · 社交指标 + 作者
      const ii = it?.note_card?.interact_info || {}
      const user = it?.note_card?.user || {}
      const xhsTime = it?.note_card?.time
      post({
        source: 'xiaohongshu',
        awemeId: it?.id,
        title: it?.note_card?.display_title || it?.note_card?.title,
        cover,
        duration: v?.capa?.duration,
        directUrl: direct,
        pageUrl: location.href,
        likeCount: numOrUndef(ii.liked_count),
        commentCount: numOrUndef(ii.comment_count),
        shareCount: numOrUndef(ii.share_count),
        favoriteCount: numOrUndef(ii.collected_count),
        playCount: numOrUndef(ii.view_count),
        authorName: user?.nickname || undefined,
        authorId: String(user?.user_id || user?.userid || '') || undefined,
        authorAvatarUrl: user?.avatar || undefined,
        // 小红书 time 是毫秒(epoch ms)
        publishedAt: xhsTime ? new Date(Number(xhsTime)).toISOString() : undefined,
      })
    }
  } catch (e) {
    console.warn(TAG, 'parse xhs err', e)
  }
}

// ── B站 ────────────────────────────────────────────────
// /x/player/wbi/playurl 或 /x/player/playurl → durl[0].url 是 mp4 / flv 直链
// (DASH 模式下走 dash.video[0].baseUrl,但 dash 是分轨,服务端用 yt-dlp 兜底)
function parseBilibiliResponse(_url: string, json: any): void {
  try {
    const data = json?.data || json?.result
    if (!data) return
    const durl: any[] = data?.durl || []
    if (durl.length && durl[0]?.url) {
      post({
        source: 'bilibili',
        directUrl: durl[0].url,
        pageUrl: location.href,
      })
      return
    }
    // DASH:不直接给单一 url,放弃 main-world 抓,让后端 yt-dlp 处理
  } catch (e) {
    console.warn(TAG, 'parse bili err', e)
  }
}

// 诊断:计数器 + 对感兴趣的 URL 做日志
let fetchCount = 0
function dispatch(url: string, body: string): void {
  try {
    fetchCount++
    // 命中关键词的 URL 单独 log,便于 DevTools 排查
    if (/aweme|xiaohongshu|playurl|bilibili|sns\/web/i.test(url)) {
      console.log(TAG, '[interest]', url.slice(0, 200))
    }
    if (!body) return
    const trimmed = body.trim()
    if (trimmed.length === 0 || (trimmed[0] !== '{' && trimmed[0] !== '[')) return
    const json = JSON.parse(trimmed)
    if (/aweme\/v\d+\/web\/aweme\/(detail|post|favorite|mix|related|search)/i.test(url)) {
      parseDouyinResponse(url, json)
    } else if (/aweme\/v\d+\/web\//i.test(url) && (json?.aweme_detail || json?.aweme_list || json?.item_list)) {
      // 兜底:URL 不在白名单,但 body 长得像 aweme detail 结构
      parseDouyinResponse(url, json)
    } else if (/api\/sns\/web\/v\d+\/(feed|note)/i.test(url)) {
      parseXhsResponse(url, json)
    } else if (/api\.bilibili\.com\/x\/player\/.*playurl/i.test(url)) {
      parseBilibiliResponse(url, json)
    }
  } catch {
    /* not json, skip silently */
  }
}

// SSR JSON fallback:抖音 / 小红书的视频详情页通常把数据嵌在 window 全局变量里,
// document_idle 时尝试一次,作为 hook 抓不到时的兜底。
function tryParseSsr(): void {
  try {
    if (location.host.includes('douyin.com')) {
      // 抖音 SSR 数据塞在 window._ROUTER_DATA
      const data = (window as any)._ROUTER_DATA
      if (data?.loaderData) {
        const json = JSON.stringify(data.loaderData)
        if (json.includes('play_addr') || json.includes('playAddr')) {
          // 复用 parseDouyinResponse 的递归识别能力
          for (const k of Object.keys(data.loaderData)) {
            const v = data.loaderData[k]
            if (v?.aweme_detail || v?.videoInfoRes || v?.itemInfo) {
              parseDouyinResponse('ssr://_ROUTER_DATA/' + k, v?.videoInfoRes || v?.itemInfo || v)
            }
          }
        }
      }
    }
  } catch (e) {
    console.warn(TAG, 'ssr parse err', e)
  }
}

// 在 DOM idle 后再跑一次 SSR 解析(SPA navigation 也会触发 popstate)
if (document.readyState === 'complete' || document.readyState === 'interactive') {
  setTimeout(tryParseSsr, 500)
} else {
  document.addEventListener('DOMContentLoaded', () => setTimeout(tryParseSsr, 500))
}
window.addEventListener('popstate', () => setTimeout(tryParseSsr, 800))

// ── 主动拉取 (RS_FETCH_DETAIL) ─────────────────────────
// 关键改进:用户点采集时,detector 通过 postMessage 让 MAIN world 主动调
// 抖音 detail 接口。因为我们在 MAIN world,用页面已被签名包装的 fetch,
// X-Bogus / a_bogus / msToken 全自动带上,几乎 100% 成功。
//
// 兜底两层:命中 hook 自动 dispatch / 直接解析响应再 post。
window.addEventListener('message', (e: MessageEvent) => {
  if (e.source !== window || !e.data || e.data.type !== 'RS_FETCH_DETAIL') return
  const awemeId = e.data.awemeId
  if (!awemeId) return
  const url = `https://www.douyin.com/aweme/v1/web/aweme/detail/?aweme_id=${awemeId}`
  console.log(TAG, '[active-fetch]', url)
  // 走 patchedFetch,响应会被 hook 自动 parse → postMessage RS_VIDEO_DETECTED
  // 同时这里再手动 parse 一次,确保即使 hook 解析失败也能兜底
  fetch(url, { credentials: 'include' })
    .then(r => r.json())
    .then(json => {
      try {
        parseDouyinResponse(url, json)
      } catch (err) {
        console.warn(TAG, 'active-fetch parse err', err)
      }
    })
    .catch(err => console.warn(TAG, 'active-fetch err', err))
})

// ── 安装 fetch hook ────────────────────────────────────
const origFetch = window.fetch
window.fetch = function patchedFetch(...args: Parameters<typeof fetch>) {
  const promise = origFetch.apply(this, args as any)
  promise
    .then(async resp => {
      try {
        const url = typeof args[0] === 'string' ? args[0] : (args[0] as Request).url
        // clone 一份读 body,不影响原调用
        const clone = resp.clone()
        const text = await clone.text()
        dispatch(url, text)
      } catch {
        /* ignore */
      }
    })
    .catch(() => {/* ignore */})
  return promise
}

// ── 安装 XHR hook ──────────────────────────────────────
const origOpen = XMLHttpRequest.prototype.open
const origSend = XMLHttpRequest.prototype.send
XMLHttpRequest.prototype.open = function patchedOpen(
  this: XMLHttpRequest & { __rsUrl?: string },
  method: string,
  url: string,
  ...rest: any[]
) {
  this.__rsUrl = typeof url === 'string' ? url : String(url)
  return origOpen.apply(this, [method, url, ...rest] as any)
}
XMLHttpRequest.prototype.send = function patchedSend(
  this: XMLHttpRequest & { __rsUrl?: string },
  body?: any
) {
  this.addEventListener('load', () => {
    try {
      const url = this.__rsUrl || ''
      // 只处理文本类型响应
      const ct = this.getResponseHeader?.('content-type') || ''
      if (this.responseType && (this.responseType as string) !== '' && this.responseType !== 'text') return
      if (ct && !/json|text/i.test(ct)) return
      dispatch(url, this.responseText || '')
    } catch {
      /* ignore */
    }
  })
  return origSend.apply(this, [body] as any)
}

console.log(TAG, 'fetch + XHR hooked on', location.host)

export {}
