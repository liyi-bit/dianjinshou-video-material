// Reels Studio 浏览器插件 · 抖音页面 Content Script(E3 真实抓取)
//
// 注入条件:https://www.douyin.com/* + https://v.douyin.com/*
// 抓取策略(三层降级):
//   1. 优先 og:* meta(SPA-friendly,首屏就有)
//   2. fallback structured data: <script type="application/ld+json"> 含 VideoObject
//   3. fallback DOM 选择器:抖音 SSR 注入的 .author / video.xg-video / .video-info
//   4. 全部抓不到 → {error: 'NOT_VIDEO_PAGE'},popup 显示提示
//
// E5 CORS 就绪后,fetch 真实 POST /api/v1/capture/url-import 在 popup 里完成,
// 本 content script 只负责抓取 → 不调任何后端

export interface ExtractMessage {
  type: 'extract'
}

export interface ExtractSuccess {
  ok: true
  url: string
  title: string
  author: string
  cover: string
  /** 哪一层抓取命中,便于线上 debug */
  source: 'og' | 'jsonld' | 'dom' | 'fallback'
}

export interface ExtractFailure {
  ok: false
  error: 'NOT_VIDEO_PAGE' | 'EXTRACTION_FAILED'
  message: string
}

export type ExtractResponse = ExtractSuccess | ExtractFailure

function readMeta(name: string): string {
  // 同时尝试 property="og:xxx" 和 name="xxx" 两种语法
  const el =
    document.querySelector(`meta[property="${name}"]`) ||
    document.querySelector(`meta[name="${name}"]`)
  return el?.getAttribute('content')?.trim() ?? ''
}

function tryExtractFromOg(): ExtractSuccess | null {
  const ogTitle = readMeta('og:title')
  const ogImage = readMeta('og:image')
  if (!ogTitle && !ogImage) return null
  return {
    ok: true,
    url: window.location.href,
    title: ogTitle || document.title,
    author: readMeta('og:site_name') || readMeta('author') || '',
    cover: ogImage,
    source: 'og',
  }
}

function tryExtractFromJsonLd(): ExtractSuccess | null {
  const scripts = document.querySelectorAll<HTMLScriptElement>('script[type="application/ld+json"]')
  for (const s of scripts) {
    const text = s.textContent?.trim()
    if (!text) continue
    try {
      const data = JSON.parse(text) as Record<string, unknown>
      // 抖音 ld+json 通常是 VideoObject 或包含 @graph
      const candidates: Record<string, unknown>[] = []
      if (data['@type'] === 'VideoObject') candidates.push(data)
      const graph = data['@graph']
      if (Array.isArray(graph)) {
        for (const item of graph) {
          if ((item as Record<string, unknown>)['@type'] === 'VideoObject') {
            candidates.push(item as Record<string, unknown>)
          }
        }
      }
      for (const v of candidates) {
        const title = String(v.name ?? v.headline ?? '').trim()
        const cover = String(v.thumbnailUrl ?? v.thumbnail ?? '').trim()
        const author = String(
          (v.author as Record<string, unknown> | undefined)?.name ?? v.creator ?? ''
        ).trim()
        if (title || cover) {
          return {
            ok: true,
            url: window.location.href,
            title: title || document.title,
            author,
            cover,
            source: 'jsonld',
          }
        }
      }
    } catch {
      // 解析失败的 ld+json 跳过,不污染日志
    }
  }
  return null
}

function tryExtractFromDom(): ExtractSuccess | null {
  // 抖音 SSR 选择器是会变的,这里只做尽力而为
  // 命中失败也不致命,popup 用户可以手动改标题
  const titleEl =
    document.querySelector<HTMLHeadingElement>('h1[class*="title"]') ||
    document.querySelector<HTMLDivElement>('div[class*="video-info-detail"] [class*="title"]') ||
    document.querySelector<HTMLDivElement>('[data-e2e="video-desc"]')
  const authorEl =
    document.querySelector<HTMLAnchorElement>('a[class*="author-name"]') ||
    document.querySelector<HTMLDivElement>('[data-e2e="video-author-name"]') ||
    document.querySelector<HTMLDivElement>('[class*="user-name"]')
  const videoEl = document.querySelector<HTMLVideoElement>('video[poster]')

  const title = titleEl?.textContent?.trim() ?? ''
  const author = authorEl?.textContent?.trim() ?? ''
  const cover = videoEl?.getAttribute('poster') ?? ''

  if (!title && !cover) return null
  return {
    ok: true,
    url: window.location.href,
    title: title || document.title,
    author,
    cover,
    source: 'dom',
  }
}

function isVideoUrl(url: string): boolean {
  // 抖音视频页 URL 形态:
  //   https://www.douyin.com/video/{19 位数字 id}
  //   https://www.douyin.com/discover?modal_id={id}
  //   https://www.douyin.com/note/{id}
  //   https://v.douyin.com/{短码}/(短链跳转后才确定,popup 提示用户先打开)
  //   https://www.douyin.com/ · 推荐流首页(视频在变,URL 不变,需从 DOM 提取)
  return (
    /\/video\/\d+/.test(url) ||
    /\/note\/\d+/.test(url) ||
    /modal_id=\d+/.test(url) ||
    /v\.douyin\.com\//.test(url) ||
    /^https?:\/\/(www\.)?douyin\.com\/?(\?.*)?$/.test(url) ||
    /douyin\.com\/(follow|friends|discover|hot)\/?/.test(url)
  )
}

/**
 * 从推荐流页面 DOM 提取当前播放视频的 aweme_id,
 * 并返回规范 URL https://www.douyin.com/video/{aweme_id}。
 * 抖音 SPA 在 .swiper-slide-active / [class*="swiper-slide-active"] 上挂了
 * data-e2e="feed-item" 或 data-aweme-id 属性,也可以从视频容器最近的
 * [data-aweme-id] 取。多种选择器按优先级降级。
 */
function tryExtractFeedVideoId(): string | null {
  // 优先:激活的 swiper 卡片上直接带 data-aweme-id
  const activeSlide =
    document.querySelector('[data-aweme-id][class*="active"]') ||
    document.querySelector('.swiper-slide-active [data-aweme-id]') ||
    document.querySelector('[data-e2e="feed-active-video"]') ||
    document.querySelector('[data-e2e="feed-item"].active') ||
    // fallback:当前播放的 video 标签向上找最近的 [data-aweme-id]
    document.querySelector('video:not([paused])')?.closest('[data-aweme-id]') ||
    document.querySelector('video')?.closest('[data-aweme-id]') ||
    // 最后兜底:页面上第一个出现的 aweme-id
    document.querySelector('[data-aweme-id]')

  if (!activeSlide) return null

  const awemeId =
    activeSlide.getAttribute('data-aweme-id') ||
    (activeSlide as HTMLElement).dataset?.awemeId

  if (!awemeId || !/^\d+$/.test(awemeId)) return null
  return `https://www.douyin.com/video/${awemeId}`
}

function extract(): ExtractResponse {
  if (!isVideoUrl(window.location.href)) {
    return {
      ok: false,
      error: 'NOT_VIDEO_PAGE',
      message: '当前页面不是抖音视频详情页 · 请打开一条具体视频后再试',
    }
  }

  // 推荐流 / 首页:URL 不含视频 id,尝试从 DOM 提取当前播放视频的规范链接
  const isFeedPage = !/\/video\/\d+/.test(window.location.href) &&
    !/\/note\/\d+/.test(window.location.href) &&
    !/modal_id=\d+/.test(window.location.href) &&
    !/v\.douyin\.com\//.test(window.location.href)

  let canonicalUrl = window.location.href
  if (isFeedPage) {
    const feedUrl = tryExtractFeedVideoId()
    if (feedUrl) {
      canonicalUrl = feedUrl
    } else {
      // 推荐流但提取不到视频 id,给出友好提示
      return {
        ok: false,
        error: 'NOT_VIDEO_PAGE',
        message: '推荐流页面未检测到当前播放视频 ID · 请等视频完全加载后重试,或打开单条视频详情页采集',
      }
    }
  }

  // og / jsonld / dom 三层降级抓取 meta
  const result = tryExtractFromOg() ?? tryExtractFromJsonLd() ?? tryExtractFromDom()
  if (result) return { ...result, url: canonicalUrl }

  // 三层全部 miss → 兜底返回规范 URL + title,user 可以手动修改后入库
  return {
    ok: true,
    url: canonicalUrl,
    title: document.title || '未识别标题',
    author: '',
    cover: '',
    source: 'fallback',
  }
}

chrome.runtime.onMessage.addListener(
  (message: ExtractMessage, _sender, sendResponse: (response: ExtractResponse) => void) => {
    if (message.type !== 'extract') return false
    try {
      sendResponse(extract())
    } catch (err) {
      sendResponse({
        ok: false,
        error: 'EXTRACTION_FAILED',
        message: err instanceof Error ? err.message : '未知抓取错误',
      })
    }
    // 同步 sendResponse 不需要 return true,但 chrome 类型要求返回 boolean
    return false
  }
)

console.log('[reels-ext] douyin content script loaded')

export {}
