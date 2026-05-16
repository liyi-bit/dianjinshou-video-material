import type { UserDTO } from './auth'

// D6:AI 自动分析状态使用 analysisStatus,**禁止 analyzeStatus**
// 调整 4 反转(M1-019/020):新默认值 not_parsed,Worker 入队后变 running,
// pending 仅历史遗留(V10 存量已清空,新数据不会再出现)
export type AnalysisStatus = 'not_parsed' | 'pending' | 'analyzing' | 'running' | 'done' | 'failed'

// D6:人工拉片状态使用 reviewStatus
export type ReviewStatus = 'not_analyzed' | 'analyzing' | 'analyzed' | 'highlight'

export type AssetSourceType = 'upload' | 'plugin' | 'url' | 'watch_dir'

export interface AssetListItemDTO {
  id: number
  assetId: string
  title: string
  description: string | null
  thumbnailUrl: string | null
  duration: number | null
  resolution: string
  fileSize: number
  format: string | null
  rating: number
  tags: string[]
  analysisStatus: AnalysisStatus
  /** V28:口播稿(P1) 独立状态，与 analysisStatus 解耦 */
  transcriptStatus?: AnalysisStatus
  reviewStatus: ReviewStatus
  sourceType: AssetSourceType
  sourceUrl: string | null
  createdBy: Pick<UserDTO, 'id'> & { name: string }
  createdAt: string
  // P3.7 · 列表卡片轻量社交指标(完整字段在 Detail DTO)
  likeCount?: number
  commentCount?: number
  authorName?: string | null
  /** 累计下载次数(后端 DEFAULT 0,保证非 null) */
  downloadCount: number
}

export interface AssetFolderRef {
  id: number
  name: string
  path: string
}

// TASK-M1-010 详情契约(asset.http 章节 3,M1-010 fe→be 请求 2026-04-11 stable)
export interface AssetDetailDTO extends AssetListItemDTO {
  updatedAt: string
  notes: string | null
  width: number
  height: number
  mimeType: string
  playbackUrl: string | null
  folderIds: number[]
  folders: AssetFolderRef[]
  // TASK-M1-012 · AI 三级分析(V6 schema F3 调整 2)
  /** 当前已完成到哪一级(null=未开始 / 'P0' / 'P1' / 'P2'),与 analysisStatus 组合判断 */
  analysisLevel: 'P0' | 'P1' | 'P2' | null
  /** Whisper 语音转写 SRT 文本(P1 完成后非 null) */
  srtContent: string | null
  /** P2 千问 VL 生成的标签 */
  visionTags: string[] | null
  /** P2 千问 VL 生成的视频摘要 */
  visionSummary: string | null
  /** P2 原始 JSON */
  visionRaw: string | null
  /** P2 FFmpeg 提取的关键帧 MinIO URL 列表(5 张),供前端做关键帧时间轴。 */
  keyframeUrls?: string[] | null
  // ── P3.7 · 浏览器插件采集回填的社交指标 + 作者元数据 ──
  /** 点赞数 */
  likeCount?: number
  /** 评论数 */
  commentCount?: number
  /** 分享数 */
  shareCount?: number
  /** 收藏数(后端字段 favoriteCount,经 @JsonProperty 映射到 bookmarkCount) */
  bookmarkCount?: number
  /** 播放数 */
  playCount?: number
  /** 原作者昵称 */
  authorName?: string | null
  /** 原作者唯一 ID */
  authorId?: string | null
  /** 原作者头像 URL */
  authorAvatarUrl?: string | null
  /** 原视频发布时间 ISO8601 */
  publishedAt?: string | null
  /** 累计下载次数 */
  downloadCount: number
}

export type AssetSortField = 'createdAt' | 'rating' | 'duration' | 'fileSize'
export type AssetSortOrder = 'asc' | 'desc'

export interface AssetListQuery {
  libraryId: number
  folderId?: number | null
  page?: number
  size?: number
  sort?: `${AssetSortField}:${AssetSortOrder}`
  tags?: string[]
  ratingMin?: number
  quickFilter?: AssetQuickFilter
  keyword?: string
}

/** 快捷筛选各项计数 */
export interface FilterCountsDTO {
  all: number
  untagged: number
  pendingReview: number
  reviewed: number
  highlight: number
  recent: number
  trash: number
}

export type AssetViewMode = 'grid' | 'waterfall' | 'list'

// 快捷筛选(F2 限定当前 library 范围)
export type AssetQuickFilter =
  | 'all'
  | 'untagged'
  | 'pending_review'
  | 'reviewed'
  | 'highlight'
  | 'recent'
  | 'trash'
