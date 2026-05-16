import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { useQueryClient } from '@tanstack/vue-query'
import { reportAssetDownload } from '@/api/asset'

export type DownloadStatus = 'pending' | 'downloading' | 'done' | 'error' | 'cancelled' | 'external'

export interface DownloadTask {
  id: string
  filename: string
  url: string
  status: DownloadStatus
  progress: number   // 0-100
  loaded: number     // bytes received
  total: number      // bytes total, 0 = unknown
  speed: number      // bytes/s
  /** 素材 DB PK,下载成功后用于上报 download_count +1;undefined=不统计 */
  assetId?: number
  error?: string
}

export const useDownloadManagerStore = defineStore('downloadManager', () => {
  const tasks = ref<DownloadTask[]>([])
  const _controllers = new Map<string, AbortController>()
  const queryClient = useQueryClient()

  // ── 计算属性 ──────────────────────────────────────────────────────────────
  const activeCount = computed(
    () => tasks.value.filter(t => t.status === 'downloading' || t.status === 'pending').length,
  )
  const hasAny = computed(() => tasks.value.length > 0)

  // ── 公开 API ──────────────────────────────────────────────────────────────

  /** 发起单个下载,立即返回任务 id。传入 assetId 会在下载成功后静默 +1 计数。 */
  function startDownload(url: string, filename: string, assetId?: number): string {
    const task = _createTask(url, filename, assetId)
    void _run(task)
    return task.id
  }

  /** 批量发起下载(并发,无需等待)。item.assetId 用于下载成功后上报计数。 */
  function startBatchDownload(
    items: { url: string; filename: string; assetId?: number }[],
  ) {
    for (const item of items) startDownload(item.url, item.filename, item.assetId)
  }

  function cancelDownload(id: string) {
    _controllers.get(id)?.abort()
    _controllers.delete(id)
    const t = _find(id)
    if (t && (t.status === 'downloading' || t.status === 'pending')) t.status = 'cancelled'
  }

  function retryDownload(id: string) {
    const t = _find(id)
    if (!t) return
    t.status = 'pending'
    t.progress = 0
    t.loaded = 0
    t.speed = 0
    t.error = undefined
    void _run(t)
  }

  function clearCompleted() {
    tasks.value = tasks.value.filter(
      t => t.status === 'downloading' || t.status === 'pending',
    )
  }

  function remove(id: string) {
    cancelDownload(id)
    tasks.value = tasks.value.filter(t => t.id !== id)
  }

  // ── 内部实现 ──────────────────────────────────────────────────────────────

  function _createTask(url: string, filename: string, assetId?: number): DownloadTask {
    const task: DownloadTask = {
      id: `dl-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
      filename,
      url,
      assetId,
      status: 'pending',
      progress: 0,
      loaded: 0,
      total: 0,
      speed: 0,
    }
    tasks.value.push(task)
    return task
  }

  function _find(id: string) {
    return tasks.value.find(t => t.id === id)
  }

  async function _run(task: DownloadTask) {
    const ctrl = new AbortController()
    _controllers.set(task.id, ctrl)
    task.status = 'downloading'

    const startTime = Date.now()
    let lastLoaded = 0
    let lastTick = startTime

    // 连接超时:10 秒内没拿到 response headers 就视为失败,走降级。
    // 避免 CORS 预检失败 / URL 被中间代理黑洞吞掉时任务永远停在「下载中」。
    const connectTimeoutId = window.setTimeout(() => {
      if (task.status === 'downloading' && task.loaded === 0) {
        ctrl.abort(new DOMException('Connect timeout', 'AbortError'))
      }
    }, 10_000)

    try {
      const response = await fetch(task.url, { signal: ctrl.signal })
      window.clearTimeout(connectTimeoutId)

      if (!response.ok) throw new Error(`HTTP ${response.status}`)
      if (!response.body) throw new Error('empty body')

      const cl = response.headers.get('Content-Length')
      task.total = cl ? parseInt(cl, 10) : 0

      const reader = response.body.getReader()
      const chunks: Uint8Array<ArrayBuffer>[] = []

      for (;;) {
        const { done, value } = await reader.read()
        if (done) break

        chunks.push(value)
        task.loaded += value.length

        if (task.total > 0) {
          task.progress = Math.min(99, Math.round((task.loaded / task.total) * 100))
        }

        // 每 200ms 刷新一次速度（更快响应）
        const now = Date.now()
        const elapsed = now - lastTick
        if (elapsed >= 200) {
          task.speed = Math.round(((task.loaded - lastLoaded) / elapsed) * 1000)
          lastLoaded = task.loaded
          lastTick = now
        }
      }

      // 下载完成后计算平均速度（适合快速小文件）
      const totalElapsed = Date.now() - startTime
      if (totalElapsed > 0 && task.loaded > 0) {
        task.speed = Math.round((task.loaded / totalElapsed) * 1000)
      }

      // 拼 Blob → 创建对象 URL → 触发系统"另存为"
      const blob = new Blob(chunks)
      const blobUrl = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = blobUrl
      a.download = _safeFilename(task.filename)
      document.body.appendChild(a)
      a.click()
      document.body.removeChild(a)
      setTimeout(() => URL.revokeObjectURL(blobUrl), 30_000)

      task.status = 'done'
      task.progress = 100

      // fetch 成功 + blob 已落盘到 body → 后端视为一次有效下载,上报计数
      // (CORS 降级走 status='external' 分支,不经过这里,符合口径)
      if (task.assetId != null) {
        reportAssetDownload(task.assetId)
          .then(() => {
            // 计数刷新到 UI:列表卡片 + 侧栏详情
            queryClient.invalidateQueries({ queryKey: ['assets'] })
            queryClient.invalidateQueries({ queryKey: ['sidebar-asset-detail'] })
          })
          .catch(() => {
            // 上报失败静默吞 —— 下载体验不受影响,代价是计数少计,可接受
          })
      }
    } catch (e: any) {
      _controllers.delete(task.id)
      window.clearTimeout(connectTimeoutId)

      // 用户主动取消 → 不降级
      if (e?.name === 'AbortError') {
        return
      }

      // fetch 下载失败的典型原因:
      //   - HTTP(非 HTTPS)环境下 CORS 策略阻止跨源读 body
      //   - 连接超时(由上面 setTimeout 触发 AbortError)
      //   - MinIO presigned URL 签名过期 / 签名 host 不匹配
      //   - 非直链(抖音播放页 sourceUrl 等)
      //
      // 判断:看这个 URL 是不是 http(s) 直链,是 → 降级到浏览器原生下载(<a download>);
      // 否则保持错误状态。
      const canFallback = /^https?:\/\//i.test(task.url)

      if (canFallback) {
        try {
          const a = document.createElement('a')
          a.href = task.url
          a.download = _safeFilename(task.filename)
          a.target = '_blank'        // 防止覆盖当前页;带 Content-Disposition 的响应仍会触发下载
          a.rel = 'noopener'
          document.body.appendChild(a)
          a.click()
          document.body.removeChild(a)
          task.status = 'external'   // 浏览器原生接管(进度条不可见是已知局限)
          task.progress = 100
          task.error = undefined

          // 仍上报下载计数(用户触发了一次下载意图,统计口径一致)
          if (task.assetId != null) {
            reportAssetDownload(task.assetId)
              .then(() => {
                queryClient.invalidateQueries({ queryKey: ['assets'] })
                queryClient.invalidateQueries({ queryKey: ['sidebar-asset-detail'] })
              })
              .catch(() => { /* silent */ })
          }
          return
        } catch {
          // 降级也失败(极罕见),走下面的 error 分支
        }
      }

      task.status = 'error'
      task.error = e?.message || '下载失败'
    } finally {
      _controllers.delete(task.id)
      window.clearTimeout(connectTimeoutId)
    }
  }

  /** 给文件名去掉非法字符，避免浏览器截断 */
  function _safeFilename(name: string): string {
    const ext = name.includes('.') ? '' : '.mp4'
    return name.replace(/[/\\:*?"<>|]/g, '_') + ext
  }

  return {
    tasks,
    activeCount,
    hasAny,
    startDownload,
    startBatchDownload,
    cancelDownload,
    retryDownload,
    clearCompleted,
    remove,
  }
})

// ── 格式化工具（供组件使用） ──────────────────────────────────────────────────

export function formatBytes(bytes: number): string {
  if (bytes <= 0) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB']
  const i = Math.min(Math.floor(Math.log(bytes) / Math.log(1024)), units.length - 1)
  return `${(bytes / Math.pow(1024, i)).toFixed(i === 0 ? 0 : 1)} ${units[i]}`
}

export function formatSpeed(bps: number): string {
  return `${formatBytes(bps)}/s`
}
