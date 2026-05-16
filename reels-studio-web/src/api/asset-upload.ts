import http, { type ApiResult } from './http'
import { computeFileHash } from '@/utils/file-md5'

export interface UploadChunkResult {
  uploadId: string
  chunkIndex: number
  received: boolean
}

export interface UploadCompletePayload {
  uploadId: string
  libraryId: number
  folderId?: number | null
  totalChunks: number
  fileName: string
  fileSize: number
  fileMd5?: string
  title?: string
  description?: string
  /** @deprecated 调整 4 反转(M1-019)· 服务端已忽略,新代码不要再传。AI 解析改为详情面板手动触发 */
  autoAnalyze?: boolean
}

export interface DuplicateInfo {
  assetId: string
  id: number
  title: string
  libraryName: string
  folderPath: string | null
  fileName: string
}

export interface UploadCompleteResult {
  assetId: string
  id: number
  fileName: string
  fileSize: number
  status: string
  analyzeTaskId: string
  duplicate?: DuplicateInfo | null
}

export interface UrlImportPayload {
  url: string
  libraryId: number
  folderId?: number | null
  /** @deprecated 调整 4 反转(M1-019)· 服务端已忽略,新代码不要再传 */
  autoAnalyze?: boolean
}

export interface UrlImportResult {
  assetId: string
  id: number
  status: string
  sourceUrl: string
  analyzeTaskId: string
}

interface ChunkUploadParams {
  chunk: Blob
  chunkIndex: number
  totalChunks: number
  uploadId: string
  libraryId: number
  folderId?: number | null
  fileName?: string
  fileSize?: number
  fileMd5?: string
}

// 上传单个分片。onProgress 接收 0-1 百分比(仅本分片)
export function uploadChunk(params: ChunkUploadParams, onProgress?: (ratio: number) => void) {
  const form = new FormData()
  form.append('file', params.chunk)
  form.append('chunkIndex', String(params.chunkIndex))
  form.append('totalChunks', String(params.totalChunks))
  form.append('uploadId', params.uploadId)
  form.append('libraryId', String(params.libraryId))
  if (params.folderId != null) form.append('folderId', String(params.folderId))
  if (params.fileName) form.append('fileName', params.fileName)
  if (params.fileSize != null) form.append('fileSize', String(params.fileSize))
  if (params.fileMd5) form.append('fileMd5', params.fileMd5)

  return http.post<ApiResult<UploadChunkResult>>('/v1/assets/upload', form, {
    timeout: 0, // 上传可能很慢,禁用默认 15s 超时
    onUploadProgress: (e) => {
      if (!onProgress) return
      // e.total 可能为 0 或 undefined（代理/浏览器兼容），此时用分片大小兜底
      const total = (e.total && e.total > 0) ? e.total : params.chunk.size
      onProgress(Math.min(1, e.loaded / total))
    },
  })
}

export function completeUpload(payload: UploadCompletePayload) {
  return http.post<ApiResult<UploadCompleteResult>>(
    '/v1/assets/upload/complete',
    payload,
    { timeout: 60000 }
  )
}

export function importUrl(payload: UrlImportPayload) {
  return http.post<ApiResult<UrlImportResult>>('/v1/capture/url-import', payload, {
    timeout: 30000,
  })
}

export const CHUNK_SIZE = 5 * 1024 * 1024 // 5 MiB · 对齐后端 composeObject 最小分片要求

export function genUploadId(): string {
  const now = new Date()
  const y = now.getFullYear()
  const m = String(now.getMonth() + 1).padStart(2, '0')
  const d = String(now.getDate()).padStart(2, '0')
  const rand = Math.random().toString(36).slice(2, 10)
  return `UP-${y}-${m}-${d}-${rand}`
}

export interface UploadFileOptions {
  libraryId: number
  folderId?: number | null
  onProgress?: (ratio: number) => void
  onChunk?: (index: number, total: number) => void
  onCompleting?: () => void
}

// 高阶:拆片 → 顺序上传 → complete,返回最终入库 DTO
export async function uploadFile(file: File, opts: UploadFileOptions): Promise<UploadCompleteResult> {
  const uploadId = genUploadId()
  const totalChunks = Math.max(1, Math.ceil(file.size / CHUNK_SIZE))

  // 并行计算文件哈希(用于上传去重)
  const hashPromise = computeFileHash(file).catch(() => undefined)

  for (let i = 0; i < totalChunks; i++) {
    const start = i * CHUNK_SIZE
    const end = Math.min(file.size, start + CHUNK_SIZE)
    const chunk = file.slice(start, end)

    await uploadChunk(
      {
        chunk,
        chunkIndex: i,
        totalChunks,
        uploadId,
        libraryId: opts.libraryId,
        folderId: opts.folderId ?? undefined,
        fileName: i === 0 ? file.name : undefined,
        fileSize: i === 0 ? file.size : undefined,
      },
      (chunkRatio) => {
        if (!opts.onProgress) return
        const overall = (i + chunkRatio) / totalChunks
        opts.onProgress(Math.min(1, overall))
      }
    )
    opts.onChunk?.(i + 1, totalChunks)
  }

  const fileHash = await hashPromise

  opts.onCompleting?.()

  const res = await completeUpload({
    uploadId,
    libraryId: opts.libraryId,
    folderId: opts.folderId ?? undefined,
    totalChunks,
    fileName: file.name,
    fileSize: file.size,
    fileMd5: fileHash,
  })
  return res.data.data
}
