<script setup lang="ts">
/**
 * 素材详情页 V3 · 内联组件 + CreatiBi 样板
 *
 * 不再作为弹窗,而是在 LibraryPage 主区内联替换素材列表。
 * 左侧:视频(无 AI 居中 / 有 AI 平滑过渡到左靠)
 * 右侧:创作策略 / 素材解析 顶部 tabs + 素材解析内部 section 左导航
 * 底部:文件信息 spec sheet 始终可见
 */
import { computed, nextTick, onBeforeUnmount, ref, shallowRef, watch } from 'vue'
import { useRouter } from 'vue-router'

import { useQuery, useQueryClient } from '@tanstack/vue-query'
import type Player from 'video.js/dist/types/player'

type VideoJsModule = typeof import('video.js')
let videojsModulePromise: Promise<VideoJsModule> | null = null
function loadVideoJs(): Promise<VideoJsModule> {
  if (!videojsModulePromise) {
    videojsModulePromise = Promise.all([
      import('video.js'),
      import('video.js/dist/video-js.css'),
    ]).then(([m]) => m)
  }
  return videojsModulePromise
}

import {
  ArrowLeft,
  Download,
  Trash2,
  Pencil,
  Star,
  Sparkles,
  Loader2,
  CheckCircle2,
  AlertCircle,
  Film,
  Play,
  Lightbulb,
  Mic,
  ArrowUpRight,
  X,
  Plus,
} from 'lucide-vue-next'

import type { AssetListItemDTO, AssetDetailDTO } from '@/types/asset'
import { getAssetDetail } from '@/api/asset'
import { triggerAiParse } from '@/api/asset-ai-parse'
import { listHotspots, type HotspotVo } from '@/api/breakdown'
import { updateAssetTags, batchAddTags } from '@/api/tag'
import type { BackendError } from '@/api/http'
import { useTaskCenterStore } from '@/stores/taskCenter'
import { useDownloadManagerStore } from '@/stores/downloadManager'
import AiGenerateScriptDialog from '@/views/script/AiGenerateScriptDialog.vue'
import { AppDialog } from '@/components/primitives'
import MarkdownRenderer from '@/components/MarkdownRenderer.vue'
import TagPicker from '@/components/library/TagPicker.vue'
import { parseSrt, formatSrtTime, type SrtLine } from '@/utils/srt'

const props = defineProps<{
  asset: AssetListItemDTO | null
  /** 从脚本生成 Dialog 引导跳转过来时的自动触发级别(P1=口播稿/P2=视觉解析) */
  triggerOnMount?: 'P1' | 'P2' | null
}>()

const emit = defineEmits<{
  (e: 'back'): void
  (e: 'delete', asset: AssetListItemDTO): void
  (e: 'rename', asset: AssetListItemDTO): void
}>()

const queryClient = useQueryClient()
const taskCenter = useTaskCenterStore()
const downloadManager = useDownloadManagerStore()
const router = useRouter()
const showScriptGenDialog = ref(false)
const tagPickerOpen = ref(false)
const pickedNewTags = ref<string[]>([])
const pickerInitialTags = ref<string[]>([])
const tagUpdating = ref(false)

function openTagPicker() {
  pickedNewTags.value = [...(detailQuery.data.value?.tags ?? [])]
  pickerInitialTags.value = [...(detailQuery.data.value?.tags ?? [])]
  tagPickerOpen.value = true
}

async function onTagAdded(_tags: string[]) {
  const id = props.asset?.id
  if (id == null) return
  // 只处理新增的标签，忽略取消选中（取消选中通过标签 chip 上的 X 按钮处理）
  const initialSet = new Set(pickerInitialTags.value)
  const newlyAdded = _tags.filter(t => !initialSet.has(t))
  if (newlyAdded.length === 0) return
  tagUpdating.value = true
  try {
    await batchAddTags([id], newlyAdded)
    await detailQuery.refetch()
    pickerInitialTags.value = [...(detailQuery.data.value?.tags ?? _tags)]
    tagPickerOpen.value = false
  } finally {
    tagUpdating.value = false
  }
}

async function removeTag(tag: string) {
  const id = props.asset?.id
  if (id == null || tagUpdating.value) return
  const current = detailQuery.data.value?.tags ?? []
  tagUpdating.value = true
  try {
    await updateAssetTags(id, current.filter(t => t !== tag))
    await detailQuery.refetch()
  } finally {
    tagUpdating.value = false
  }
}

function goBreakdown() {
  const id = props.asset?.id
  if (id == null) return
  router.push({ name: 'breakdown', params: { assetId: String(id) } })
}

// ===== 数据获取 =====
// V28 + P1/P2 解耦:analysisStatus 只跟 P2 走;P1(口播稿)用独立 transcriptStatus。
// 任一管线处于 pending/analyzing/running 都要轮询刷新。
const POLLING_STATUSES = ['pending', 'analyzing', 'running']

const detailQuery = useQuery({
  queryKey: ['asset-detail', computed(() => props.asset?.id ?? null)] as const,
  enabled: computed(() => props.asset?.id != null),
  queryFn: async () => {
    const id = props.asset!.id
    const res = await getAssetDetail(id)
    return res.data.data
  },
  staleTime: 30_000,
  refetchInterval: (query) => {
    const data = query.state.data as
      | { analysisStatus?: string; transcriptStatus?: string }
      | undefined
    const analysisStatus = data?.analysisStatus ?? props.asset?.analysisStatus
    const transcriptStatus = data?.transcriptStatus ?? props.asset?.transcriptStatus
    const p2Busy = POLLING_STATUSES.includes(analysisStatus ?? '')
    const p1Busy = POLLING_STATUSES.includes(transcriptStatus ?? '')
    return p2Busy || p1Busy ? 2000 : false
  },
})

const displayAsset = computed<AssetListItemDTO | AssetDetailDTO | null>(
  () => detailQuery.data.value ?? props.asset,
)

function hasDetail(a: AssetListItemDTO | AssetDetailDTO | null): a is AssetDetailDTO {
  return !!a && 'playbackUrl' in a
}

function onBack() {
  emit('back')
}

function onDelete() {
  const a = props.asset
  if (a) emit('delete', a)
}

function onRename() {
  const a = props.asset
  if (a) emit('rename', a)
}

// ===== 基础 computed =====
type AiPillTone = 'neutral' | 'pulse' | 'done' | 'danger'
const aiHeadPill = computed<{ label: string; tone: AiPillTone } | null>(() => {
  const s = displayAsset.value?.analysisStatus
  if (!s) return null
  switch (s) {
    case 'not_parsed': return { label: 'AI · 未解析', tone: 'neutral' }
    case 'pending':
    case 'analyzing':
    case 'running':    return { label: 'AI · 解析中', tone: 'pulse' }
    case 'done':       return { label: 'AI · 已解析', tone: 'done' }
    case 'failed':     return { label: 'AI · 解析失败', tone: 'danger' }
    default:           return null
  }
})

const ratingFilled = computed(() => {
  const r = displayAsset.value?.rating ?? 0
  return Array.from({ length: 5 }, (_, i) => i < Math.round(Number(r)))
})

/** P2 视觉结果是否存在 */
const hasVisionResult = computed(() => {
  const a = displayAsset.value
  if (!hasDetail(a)) return false
  return !!(a.visionSummary || (a.visionTags?.length ?? 0) > 0 || a.visionRaw)
})

// ===== AI 爆款解析(只读展示) =====
const hotspotsQuery = useQuery({
  queryKey: ['asset-hotspots', computed(() => props.asset?.id ?? null)] as const,
  enabled: computed(() => props.asset?.id != null),
  queryFn: async () => {
    const id = props.asset!.id
    const res = await listHotspots(id)
    return res.data.data ?? []
  },
  staleTime: 30_000,
})
const hotspots = computed<HotspotVo[]>(() => hotspotsQuery.data.value ?? [])
const hasHotspots = computed(() => hotspots.value.length > 0)

// ===== 字幕 =====
const parsedTranscript = computed<SrtLine[]>(() => {
  const a = displayAsset.value
  if (!hasDetail(a) || !a.srtContent) return []
  return parseSrt(a.srtContent)
})

const aiBusy = computed(() => {
  const s = displayAsset.value?.analysisStatus
  return s === 'pending' || s === 'analyzing' || s === 'running'
})

// P1 口播稿独立忙状态，不影响 AI 解析(P2)的按钮和列表角标
const transcriptBusy = computed(() => {
  const s = displayAsset.value?.transcriptStatus
  return s === 'pending' || s === 'analyzing' || s === 'running'
})

const currentTime = ref(0)
const currentSrtIdx = computed(() => {
  const lines = parsedTranscript.value
  const t = currentTime.value
  return lines.findIndex((l) => t >= l.startSec && t < l.endSec)
})

function seekTo(sec: number) {
  const p = player.value
  if (p) {
    p.currentTime(sec)
    p.play()?.catch?.(() => {})
  }
}

// ===== P2 视觉数据解析 =====
interface VisionSection { [key: string]: string | undefined }
interface ShotboardRow { [key: string]: string | number | null | undefined }
interface VisionData {
  title?: string
  summary?: string
  tags?: string[]
  basicInfo?: string | VisionSection
  scriptAnalysis?: string | VisionSection
  videoElements?: string | VisionSection
  reverseAnalysis?: string | VisionSection
  audienceAnalysis?: string | VisionSection
  direction?: string | VisionSection
  /**
   * 分镜表(storyboard):AI 可能用中文键「分镜表」或英文别名(shotList / storyboard)返回。
   * 统一为对象数组,每行键名不固定(常见:时间范围/脚本文案/画面描述/镜头景别/运镜/音效/角色等)。
   */
  分镜表?: ShotboardRow[]
  shotList?: ShotboardRow[]
  storyboard?: ShotboardRow[]
  scene?: string
  mood?: string
  videoType?: string
  hasPerson?: boolean
}

const parsedVisionData = computed<VisionData | null>(() => {
  const a = displayAsset.value
  if (!hasDetail(a)) return null

  // 优先用 visionRaw（完整 JSON）
  if (a.visionRaw) {
    try {
      return JSON.parse(a.visionRaw) as VisionData
    } catch {
      // visionRaw 存在但解析失败（不应发生，JSONB 列保证合法 JSON）
    }
  }

  // visionRaw 为空但 visionSummary 有内容 —— 可能是 AI 输出被截断导致 JSON 存储失败，
  // 原始文本被降级存入 visionSummary。尝试从中提取可用的 JSON 结构。
  if (a.visionSummary && a.visionSummary.startsWith('{')) {
    try {
      return JSON.parse(a.visionSummary) as VisionData
    } catch {
      // 截断的 JSON 无法直接解析，尝试修复
      const repaired = tryRepairTruncatedJson(a.visionSummary)
      if (repaired) {
        try {
          return JSON.parse(repaired) as VisionData
        } catch { /* 修复也失败，走 fallback */ }
      }
    }
  }

  return null
})

/**
 * 尝试修复被截断的 JSON：找到最后一个完整的顶层 key-value 对，截断后关闭 JSON。
 */
function tryRepairTruncatedJson(text: string): string | null {
  if (!text.startsWith('{')) return null
  const knownKeys = ['direction', 'audienceAnalysis', 'reverseAnalysis',
    'videoElements', 'scriptAnalysis', 'basicInfo', 'tags', 'summary', 'title']
  let lastCompleteEnd = -1
  for (const key of knownKeys) {
    const pattern = `"${key}"`
    const keyIdx = text.indexOf(pattern)
    if (keyIdx < 0) continue
    const colonIdx = text.indexOf(':', keyIdx + pattern.length)
    if (colonIdx < 0) continue
    let valueStart = colonIdx + 1
    while (valueStart < text.length && /\s/.test(text[valueStart])) valueStart++
    if (valueStart >= text.length) continue
    const ch = text[valueStart]
    let valueEnd = -1
    if (ch === '"') {
      valueEnd = findJsonStringEnd(text, valueStart)
    } else if (ch === '[') {
      valueEnd = findMatchingBracket(text, valueStart, '[', ']')
    } else if (ch === '{') {
      valueEnd = findMatchingBracket(text, valueStart, '{', '}')
    }
    if (valueEnd > lastCompleteEnd) lastCompleteEnd = valueEnd
  }
  if (lastCompleteEnd <= 0) return null
  let repaired = text.substring(0, lastCompleteEnd + 1).trimEnd()
  if (repaired.endsWith(',')) repaired = repaired.slice(0, -1)
  return repaired + '\n}'
}

function findJsonStringEnd(text: string, openQuote: number): number {
  for (let i = openQuote + 1; i < text.length; i++) {
    if (text[i] === '\\') { i++; continue }
    if (text[i] === '"') return i
  }
  return -1
}

function findMatchingBracket(text: string, openIdx: number, open: string, close: string): number {
  let depth = 0
  let inStr = false
  for (let i = openIdx; i < text.length; i++) {
    const c = text[i]
    if (inStr) {
      if (c === '\\') { i++; continue }
      if (c === '"') inStr = false
    } else {
      if (c === '"') inStr = true
      else if (c === open) depth++
      else if (c === close) { depth--; if (depth === 0) return i }
    }
  }
  return -1
}

/**
 * 将截断的 JSON 文本清理为可读的 markdown。
 * 提取 JSON 值中的中文/markdown 内容，去掉 JSON 语法噪声。
 */
function cleanTruncatedJsonForDisplay(text: string): string {
  const sectionLabels: Record<string, string> = {
    basicInfo: '素材基础信息',
    scriptAnalysis: '脚本内容与结构化分析',
    videoElements: '视频元素与用户行为预测',
    reverseAnalysis: '逆向分析',
    audienceAnalysis: '人群与卖点挖掘',
    direction: '方向与建议',
  }
  const parts: string[] = []
  // 尝试提取 summary
  const summaryMatch = text.match(/"summary"\s*:\s*"((?:[^"\\]|\\.)*)"/s)
  if (summaryMatch) {
    try {
      parts.push('> ' + JSON.parse('"' + summaryMatch[1] + '"'))
    } catch { /* ignore */ }
  }
  // 提取各分析 section 中的 markdown 内容
  for (const [key, label] of Object.entries(sectionLabels)) {
    const pattern = new RegExp(`"${key}"\\s*:\\s*"((?:[^"\\\\]|\\\\.)*)(?:"|$)`, 's')
    const m = text.match(pattern)
    if (m) {
      try {
        const content = JSON.parse('"' + m[1].replace(/\n$/, '') + '"')
        if (content.length > 20) {
          parts.push(`## ${label}\n\n${content}`)
        }
      } catch { /* skip broken section */ }
    }
  }
  if (parts.length > 0) {
    return parts.join('\n\n---\n\n') + '\n\n---\n*注：AI 输出被截断，以上为已解析的部分内容。建议重新运行 AI 解析获取完整结果。*'
  }
  // 完全无法提取时，返回原始文本的前 2000 字符并提示
  return text.substring(0, 2000) + '\n\n---\n*注：AI 输出格式异常，建议重新运行 AI 解析。*'
}

const mdSectionMeta: { key: keyof VisionData; label: string; icon: string }[] = [
  { key: 'basicInfo',        label: '素材基础信息',           icon: 'ⓘ' },
  { key: 'scriptAnalysis',   label: '脚本内容与结构化分析',   icon: '📝' },
  { key: '分镜表',            label: '分镜表',                 icon: '🎞️' },
  { key: 'videoElements',    label: '视频元素与用户行为预测', icon: '🎯' },
  { key: 'reverseAnalysis',  label: '逆向分析',               icon: '🔄' },
  { key: 'audienceAnalysis', label: '人群与卖点挖掘',         icon: '👥' },
  { key: 'direction',        label: '方向与建议',             icon: '🎬' },
]

/** 英文别名 → 中文主键(同一逻辑字段 AI 可能返回多种键名,统一兜底) */
const shotboardAliasKeys: (keyof VisionData)[] = ['分镜表', 'shotList', 'storyboard']

/** 分镜表列名:当 AI 返回的键名在此列表中时,按此顺序排列;其他自定义键追加在尾部。 */
const SHOTBOARD_COLUMN_ORDER = [
  '时间范围', '持续时长', '脚本文案', '文案解读',
  '画面描述', '镜头景别', '运镜', '音效', '角色',
]

/**
 * 将分镜表数组转为 Markdown 表格,复用 MarkdownRenderer 现成的 table 样式。
 * 容错:
 *   - 单元格中的 `|` 转义为 `\|`
 *   - 换行替换为空格(markdown 表格单元格不支持原生换行)
 *   - 空值渲染为 `—`
 */
function shotboardToMarkdown(rows: ShotboardRow[]): string {
  if (!Array.isArray(rows) || rows.length === 0) return ''

  // 1. 收集所有出现过的列,保持首选顺序在前
  const seen = new Set<string>()
  for (const r of rows) {
    if (r && typeof r === 'object') {
      for (const k of Object.keys(r)) seen.add(k)
    }
  }
  const columns: string[] = []
  for (const k of SHOTBOARD_COLUMN_ORDER) {
    if (seen.has(k)) { columns.push(k); seen.delete(k) }
  }
  for (const k of seen) columns.push(k)

  if (columns.length === 0) return ''

  const escape = (v: unknown): string => {
    if (v == null || v === '') return '—'
    return String(v).replace(/\r?\n/g, ' ').replace(/\|/g, '\\|').trim() || '—'
  }

  const header = '| ' + columns.join(' | ') + ' |'
  const divider = '| ' + columns.map(() => '---').join(' | ') + ' |'
  const body = rows
    .filter(r => r && typeof r === 'object')
    .map(r => '| ' + columns.map(c => escape(r[c])).join(' | ') + ' |')
    .join('\n')

  return [header, divider, body].join('\n')
}

const v1SectionMeta: Record<string, Record<string, string>> = {
  basicInfo: {
    hook: '吸睛方式', scene: '拍摄场景', valueType: '卖点类型',
    camerawork: '镜头语言', colorTone: '色调', subtitle: '字幕',
    character: '人物形象', musicStyle: '音乐风格',
  },
  scriptAnalysis: {
    openingHook: '开头钩子', structure: '内容结构', pacing: '节奏把控',
    cta: '行动号召', copywriting: '文案风格', emotionArc: '情绪曲线',
    keyMessages: '核心信息', narrationStyle: '叙述方式',
  },
  videoElements: {
    visualElements: '视觉元素', transitions: '转场方式', effects: '后期效果',
    engagement: '互动设计', retention: '留存预测', shareability: '分享潜力',
    commentTrigger: '评论引导', replayValue: '重播价值',
  },
  audienceAnalysis: {
    targetAudience: '目标人群', ageGroup: '年龄层', painPoints: '痛点挖掘',
    sellingPoints: '卖点提炼', emotionalTrigger: '情感触发',
    purchaseMotivation: '购买动机', userPersona: '用户画像', marketPosition: '市场定位',
  },
  direction: {
    improvement: '优化建议', contentAngle: '内容角度', platform: '平台适配',
    timing: '发布时机', hashtags: '话题标签', collaboration: '合作建议',
    seriesIdea: '系列构思', monetization: '变现思路',
  },
}

interface AnalysisSection {
  key: string
  label: string
  icon: string
  md?: string
  fields?: { label: string; value: string }[]
}

const analysisSections = computed<AnalysisSection[]>(() => {
  const v = parsedVisionData.value
  const a = displayAsset.value
  const out: AnalysisSection[] = []

  if (v) {
    for (const meta of mdSectionMeta) {
      // 分镜表:数组 → Markdown 表格;兼容 AI 返回的英文别名(shotList / storyboard)
      if (meta.key === '分镜表') {
        let shotRows: ShotboardRow[] | undefined
        for (const aliasKey of shotboardAliasKeys) {
          const aliasVal = v[aliasKey]
          if (Array.isArray(aliasVal) && aliasVal.length > 0) {
            shotRows = aliasVal as ShotboardRow[]
            break
          }
        }
        if (shotRows) {
          const mdTable = shotboardToMarkdown(shotRows)
          if (mdTable) {
            out.push({ key: 'shotboard', label: meta.label, icon: meta.icon, md: mdTable })
          }
        }
        continue
      }

      const raw = v[meta.key]
      if (typeof raw === 'string' && raw.trim()) {
        out.push({ key: String(meta.key), label: meta.label, icon: meta.icon, md: raw })
        continue
      }
      // 数组类型已在上面「分镜表」分支处理,此处跳过防止 Object.entries 把数组当对象误渲染
      if (Array.isArray(raw)) continue
      if (raw && typeof raw === 'object') {
        const fieldMap = v1SectionMeta[meta.key as string] ?? {}
        const obj = raw as Record<string, unknown>
        const fields: { label: string; value: string }[] = []
        for (const [fk, fv] of Object.entries(obj)) {
          if (fv == null || fv === '') continue
          fields.push({ label: fieldMap[fk] || fk, value: String(fv) })
        }
        if (fields.length > 0) {
          out.push({ key: String(meta.key), label: meta.label, icon: meta.icon, fields })
        }
      }
    }
  }

  // 兜底：AI 返回了内容但 JSON 解析失败时（visionRaw 为 null 或 API 包装体），
  // 从 visionSummary 提取原始文本展示，保证用户能看到 AI 的实际输出。
  if (out.length === 0 && hasDetail(a) && a.visionSummary) {
    let fallbackText = a.visionSummary
    // 如果 fallback 文本看起来是截断的 JSON，清理掉 JSON 语法噪声，只保留可读内容
    if (fallbackText.startsWith('{')) {
      fallbackText = cleanTruncatedJsonForDisplay(fallbackText)
    }
    out.push({
      key: 'fallback',
      label: 'AI 解析结果（部分）',
      icon: '📄',
      md: fallbackText,
    })
  }

  return out
})

/** 当前激活的 analysis section index */
const activeSectionIdx = ref(0)
watch(
  () => analysisSections.value.length,
  (n) => {
    if (n === 0) activeSectionIdx.value = 0
    else if (activeSectionIdx.value >= n) activeSectionIdx.value = 0
  },
)

const activeSection = computed(() => analysisSections.value[activeSectionIdx.value] ?? null)

// V28 重构：原顶部 tabs(创作策略/素材解析)已拆为独立块。素材切换时只需重置 section 索引。
watch(
  () => props.asset?.id,
  () => {
    activeSectionIdx.value = 0
  },
)

// ===== 右侧三 Tab(AI 解析 / 口播稿 / AI 爆款解析)=====
type RightTab = 'vision' | 'transcript' | 'hotspot'
const rightTab = ref<RightTab>('vision')
const TRANSCRIPT_PREVIEW_ROWS = 8
const transcriptExpanded = ref(false)

/** 切换素材时,自动落到「优先有内容」的 tab,降低用户点击成本 */
watch(
  () => props.asset?.id,
  () => {
    if (hasVisionResult.value) rightTab.value = 'vision'
    else if (parsedTranscript.value.length > 0) rightTab.value = 'transcript'
    else if (hasHotspots.value) rightTab.value = 'hotspot'
    else rightTab.value = 'vision'
  },
  { immediate: true },
)

// ===== 播放器方向 =====
const isVerticalVideo = computed(() => {
  const a = displayAsset.value
  if (!hasDetail(a)) return false
  if (a.width && a.height) return a.height > a.width
  if (a.resolution) {
    const m = a.resolution.match(/(\d+)\s*[x×]\s*(\d+)/)
    if (m) return Number(m[2]) > Number(m[1])
  }
  return false
})

// ===== AI 解析手动触发 =====
type AiParseUiState = 'idle' | 'submitting' | 'success' | 'error'

const confirmOpen = ref(false)
const confirmLevel = ref<'P1' | 'P2'>('P2')
const aiParseState = ref<AiParseUiState>('idle')
const aiParseMessage = ref('')

function openConfirm(level: 'P1' | 'P2' = 'P2') {
  if (!displayAsset.value) return
  confirmLevel.value = level
  aiParseMessage.value = ''
  aiParseState.value = 'idle'
  confirmOpen.value = true
}

async function confirmTrigger() {
  const a = displayAsset.value
  if (!a || aiParseState.value === 'submitting') return
  aiParseState.value = 'submitting'
  try {
    await triggerAiParse(a.id, confirmLevel.value)
    aiParseState.value = 'success'
    aiParseMessage.value = '已加入解析队列'
    queryClient.invalidateQueries({ queryKey: ['asset-detail', a.id] })
    queryClient.invalidateQueries({ queryKey: ['assets'] })
    // V28:触发后弹出任务中心并跳到对应 tab(P1=口播稿,P2=AI 解析)
    taskCenter.open(confirmLevel.value === 'P1' ? 'transcript' : 'ai')
    setTimeout(() => { confirmOpen.value = false }, 600)
  } catch (err) {
    aiParseState.value = 'error'
    const apiCode = (err as BackendError).code
    if (apiCode === 400005) aiParseMessage.value = '该素材已有解析任务在排队,请稍候'
    else if (apiCode === 400006) aiParseMessage.value = '解析等级不合法(仅支持 P1 / P2)'
    else aiParseMessage.value = err instanceof Error ? err.message : 'AI 解析触发失败'
  }
}

function onDownload() {
  const a = displayAsset.value
  const url = (hasDetail(a) && a.playbackUrl) ? a.playbackUrl : a?.sourceUrl
  if (!url) return
  downloadManager.startDownload(url, a?.title ?? 'asset', a?.id)
}

// ===== video.js 生命周期 =====
const videoEl = ref<HTMLVideoElement | null>(null)
const player = shallowRef<Player | null>(null)

function disposePlayer() {
  if (player.value) {
    player.value.dispose()
    player.value = null
    // video.js dispose() 会把 video 标签从 DOM 移除，但 videoEl ref 不会自动清空；
    // 手动置 null 避免新 player 认为 videoEl 还有效（其实已在 DOM 中消失）。
    videoEl.value = null
  }
}

async function mountPlayerIfPossible() {
  const a = displayAsset.value
  if (!hasDetail(a) || !a.playbackUrl) return
  await nextTick()
  // 组件已卸载或 KeepAlive 缓存切走 → 忽略
  if (!videoEl.value) return
  if (player.value) {
    // 轮询刷新时 playbackUrl 签名会变，但底层文件相同；正在播放时不打断。
    if (!player.value.paused() && !player.value.ended()) return
    player.value.src({ src: a.playbackUrl, type: a.mimeType || 'video/mp4' })
    if (a.thumbnailUrl) player.value.poster(a.thumbnailUrl)
    return
  }
  const { default: videojs } = await loadVideoJs()
  if (!videoEl.value) return
  player.value = videojs(videoEl.value, {
    controls: true,
    preload: 'metadata',
    fill: true,
    playbackRates: [0.5, 0.75, 1, 1.25, 1.5, 2],
    poster: a.thumbnailUrl ?? undefined,
    sources: [{ src: a.playbackUrl, type: a.mimeType || 'video/mp4' }],
  })
  player.value.on('timeupdate', () => {
    const t = player.value?.currentTime?.()
    if (typeof t === 'number') currentTime.value = t
  })

  player.value.on('error', async () => {
    const savedTime = player.value?.currentTime?.() ?? 0
    try {
      const fresh = await detailQuery.refetch()
      const freshUrl = fresh.data?.playbackUrl
      if (!freshUrl || !player.value) return
      player.value.src({ src: freshUrl, type: a.mimeType || 'video/mp4' })
      player.value.load()
      player.value.one('loadedmetadata', () => {
        player.value?.currentTime(savedTime)
      })
    } catch {
      /* 静默:UI 已有错误状态 */
    }
  })
}

watch(
  () => detailQuery.data.value,
  async () => { await mountPlayerIfPossible() },
  { immediate: true },
)

watch(
  () => props.asset?.id,
  () => { disposePlayer(); currentTime.value = 0 },
)

onBeforeUnmount(disposePlayer)

// 来自脚本生成 Dialog 的引导跳转: 在素材加载就绪后自动打开对应 AI 解析确认框。
// 用一次性 flag,避免 query 未清空时重复弹窗。
const triggerFired = ref(false)
// 重置 triggerFired：当切换到不同素材时，允许新素材重新触发引导弹窗
watch(
  () => props.asset?.id,
  () => { triggerFired.value = false },
)
watch(
  () => [props.triggerOnMount, displayAsset.value?.id] as const,
  ([trigger, id]) => {
    if (!trigger || triggerFired.value || id == null) return
    triggerFired.value = true
    // 推迟一帧确保 Dialog mount 完成
    nextTick(() => openConfirm(trigger))
  },
  { immediate: true },
)
</script>

<template>
  <div class="adp3">
    <!-- ═══════════════ Sticky Header ═══════════════ -->
    <header class="adp3-head">
      <div class="adp3-head-left">
        <button type="button" class="adp3-back" @click="onBack">
          <ArrowLeft :size="16" :stroke-width="1.75" />
          <span>返回列表</span>
        </button>
        <div class="adp3-sep" />
        <div class="adp3-title" :title="displayAsset?.title ?? ''">
          {{ displayAsset?.title ?? '加载中…' }}
        </div>
        <span
          v-if="aiHeadPill"
          class="adp3-pill"
          :class="`adp3-pill-${aiHeadPill.tone}`"
        >
          <Sparkles v-if="aiHeadPill.tone !== 'danger'" :size="11" :stroke-width="2" />
          <AlertCircle v-else :size="11" :stroke-width="2" />
          {{ aiHeadPill.label }}
        </span>
      </div>
      <div class="adp3-head-actions">
        <button
          type="button"
          class="adp3-header-btn"
          title="基于本素材 AI 数据生成脚本草稿"
          @click="showScriptGenDialog = true"
        >
          <Sparkles :size="13" :stroke-width="1.5" />
          AI 生成脚本
        </button>
        <button class="adp3-icon-btn" title="下载" @click="onDownload">
          <Download :size="15" :stroke-width="1.5" />
        </button>
        <button class="adp3-icon-btn" title="重命名" @click="onRename">
          <Pencil :size="15" :stroke-width="1.5" />
        </button>
        <button class="adp3-icon-btn adp3-icon-danger" title="删除" @click="onDelete">
          <Trash2 :size="15" :stroke-width="1.5" />
        </button>
      </div>
    </header>

    <!-- ═══════════════ Body ═══════════════ -->
    <div class="adp3-body">
      <!-- 左:视频面板(始终挂载,CSS transition 控制宽度) -->
      <div class="adp3-video-col" :class="{ 'is-vertical': isVerticalVideo }">
        <div class="adp3-player-wrap" :class="{ 'is-vertical': isVerticalVideo }">
          <video
            v-if="hasDetail(displayAsset) && displayAsset.playbackUrl"
            ref="videoEl"
            class="video-js vjs-default-skin adp3-player"
            playsinline
          />
          <div v-else class="adp3-player-placeholder">
            <img
              v-if="displayAsset?.thumbnailUrl"
              :src="displayAsset.thumbnailUrl"
              :alt="displayAsset?.title ?? ''"
            />
            <div v-else class="adp3-player-empty">
              <Film :size="40" :stroke-width="1.25" />
              <span>无可播放的媒体源</span>
            </div>
          </div>
        </div>

        <!-- 视频下方:标题 + 标签(紧凑版) -->
        <h1 class="adp3-h1">{{ displayAsset?.title ?? '—' }}</h1>
        <p v-if="displayAsset?.description" class="adp3-desc">{{ displayAsset.description }}</p>
        <div class="adp3-rating">
          <Star
            v-for="(filled, i) in ratingFilled"
            :key="i"
            :size="15"
            :stroke-width="1.5"
            :class="['adp3-star', filled ? 'is-on' : '']"
          />
          <span class="adp3-rating-num">{{ Number(displayAsset?.rating ?? 0).toFixed(1) }}</span>
        </div>
        <!-- 标签区：可编辑 -->
        <div class="adp3-tag-cloud">
          <!-- 用户标签：可删除 -->
          <span
            v-for="t in displayAsset?.tags ?? []"
            :key="`u-${t}`"
            class="adp3-tag adp3-tag-editable"
          >
            {{ t }}
            <button
              type="button"
              class="adp3-tag-remove"
              :disabled="tagUpdating"
              @click="removeTag(t)"
            >
              <X :size="10" :stroke-width="2" />
            </button>
          </span>
          <!-- AI 标签：只读 -->
          <span
            v-for="t in (hasDetail(displayAsset) && displayAsset.visionTags) || []"
            :key="`ai-${t}`"
            class="adp3-tag adp3-tag-ai"
          >
            <Sparkles :size="10" :stroke-width="2" /> {{ t }}
          </span>
          <!-- 添加标签按钮 -->
          <button
            type="button"
            class="adp3-tag-add"
            :disabled="tagUpdating"
            @click="openTagPicker"
          >
            <Plus :size="10" :stroke-width="2" />
            添加标签
          </button>
        </div>

        <!-- TagPicker Popover -->
        <div v-if="tagPickerOpen" class="adp3-tag-picker-wrap">
          <TagPicker
            v-model="pickedNewTags"
            class="adp3-tag-picker-popup"
            @update:modelValue="onTagAdded($event)"
          />
          <button
            type="button"
            class="adp3-tag-picker-close"
            @click="tagPickerOpen = false"
          >
            <X :size="14" :stroke-width="1.5" />
          </button>
        </div>
      </div>

      <!-- 右:内容面板 · 三个独立 Tab -->
      <div class="adp3-right">
        <!-- Tab 切换栏 -->
        <nav class="adp3-rtabs">
          <button
            type="button"
            class="adp3-rtab"
            :class="{ 'is-active': rightTab === 'vision' }"
            @click="rightTab = 'vision'"
          >
            <Sparkles :size="13" :stroke-width="1.75" />
            <span>AI 解析</span>
            <span v-if="hasVisionResult" class="adp3-rtab-dot" />
          </button>
          <button
            type="button"
            class="adp3-rtab"
            :class="{ 'is-active': rightTab === 'transcript' }"
            @click="rightTab = 'transcript'"
          >
            <Mic :size="13" :stroke-width="1.75" />
            <span>口播稿</span>
            <span v-if="parsedTranscript.length > 0" class="adp3-rtab-badge">{{ parsedTranscript.length }}</span>
          </button>
          <button
            type="button"
            class="adp3-rtab"
            :class="{ 'is-active': rightTab === 'hotspot' }"
            @click="rightTab = 'hotspot'"
          >
            <Lightbulb :size="13" :stroke-width="1.75" />
            <span>AI 爆款解析</span>
            <span v-if="hasHotspots" class="adp3-rtab-badge">{{ hotspots.length }}</span>
          </button>
        </nav>

        <!-- Tab 内容区 -->
        <div class="adp3-rtab-body">
          <!-- Tab A · AI 解析(P2 视觉)-->
          <section v-if="rightTab === 'vision'" class="adp3-tab-pane">
            <template v-if="hasVisionResult">
              <!-- ── 顶部：摘要英雄卡 + AI 标签 ── -->
              <div class="adp3-vision-hero">
                <div class="adp3-vision-hero-head">
                  <Sparkles :size="15" :stroke-width="1.75" class="adp3-vision-hero-icon" />
                  <span class="adp3-vision-hero-title">AI 解析</span>
                  <span class="adp3-vision-hero-spacer" />
                  <button
                    type="button"
                    class="adp3-block-cta"
                    @click="showScriptGenDialog = true"
                    title="基于本素材 AI 数据生成脚本草稿"
                  >
                    <Sparkles :size="12" :stroke-width="1.75" />
                    AI 生成脚本
                  </button>
                </div>
                <!-- 摘要卡片 -->
                <div
                  v-if="hasDetail(displayAsset) && displayAsset.visionSummary"
                  class="adp3-vision-summary"
                >
                  <p class="adp3-vision-summary-text">{{ displayAsset.visionSummary }}</p>
                </div>
              </div>

              <!-- ── 分段详情：左导航 + 右内容 ── -->
              <div class="adp3-analysis">
                <nav class="adp3-section-nav">
                  <button
                    v-for="(s, i) in analysisSections"
                    :key="s.key"
                    type="button"
                    class="adp3-nav-item"
                    :class="{ 'is-active': i === activeSectionIdx }"
                    @click="activeSectionIdx = i"
                  >
                    <span class="adp3-nav-icon">{{ s.icon }}</span>
                    <span class="adp3-nav-label">{{ s.label }}</span>
                  </button>
                </nav>
                <div class="adp3-section-body">
                  <div v-if="activeSection" class="adp3-section-content">
                    <div class="adp3-section-title">
                      <span class="adp3-section-icon">{{ activeSection.icon }}</span>
                      <span>{{ activeSection.label }}</span>
                    </div>
                    <div v-if="activeSection.md" class="adp3-section-md">
                      <MarkdownRenderer :content="activeSection.md" />
                    </div>
                    <div v-else-if="activeSection.fields && activeSection.fields.length > 0" class="adp3-field-grid">
                      <div v-for="f in activeSection.fields" :key="f.label" class="adp3-field-card">
                        <div class="adp3-field-card-label">{{ f.label }}</div>
                        <div class="adp3-field-card-val">{{ f.value }}</div>
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </template>
            <template v-else>
              <header class="adp3-block-head">
                <Sparkles :size="14" :stroke-width="1.75" />
                <span class="adp3-block-title">AI 解析</span>
                <span class="adp3-block-spacer" />
                <span class="adp3-block-hint">未运行</span>
              </header>
              <div class="adp3-tab-empty">
                <div class="adp3-tab-empty-icon">
                  <Sparkles :size="44" :stroke-width="1.25" />
                </div>
                <h3 class="adp3-tab-empty-title">尚未运行 AI 解析</h3>
                <p class="adp3-tab-empty-desc">基于通义千问 VL 理解关键帧画面,生成视频摘要、智能标签、场景人物分析与结构化创作策略,预计 3-5 分钟完成。</p>
                <button
                  type="button"
                  class="adp3-tab-empty-btn"
                  :disabled="aiBusy"
                  @click="openConfirm('P2')"
                >
                  <Sparkles :size="15" :stroke-width="1.75" />
                  开始 AI 解析
                </button>
              </div>
            </template>
          </section>

          <!-- Tab B · 口播稿(P1 Whisper)-->
          <section v-if="rightTab === 'transcript'" class="adp3-tab-pane">
            <template v-if="parsedTranscript.length > 0">
              <header class="adp3-block-head">
                <Mic :size="14" :stroke-width="1.75" />
                <span class="adp3-block-title">口播稿 · {{ parsedTranscript.length }} 行</span>
                <span class="adp3-block-spacer" />
                <button
                  type="button"
                  class="adp3-block-cta"
                  :disabled="transcriptBusy"
                  @click="openConfirm('P1')"
                  title="重新运行 Whisper 提取口播字幕"
                >
                  <Mic :size="12" :stroke-width="1.75" />
                  重新提取
                </button>
              </header>
              <div class="adp3-transcript">
                <button
                  v-for="(line, i) in (transcriptExpanded ? parsedTranscript : parsedTranscript.slice(0, TRANSCRIPT_PREVIEW_ROWS))"
                  :key="line.index"
                  type="button"
                  class="adp3-srt-row"
                  :class="{ 'is-active': i === currentSrtIdx }"
                  @click="seekTo(line.startSec)"
                >
                  <span class="adp3-srt-time">{{ formatSrtTime(line.startSec) }}</span>
                  <span class="adp3-srt-text">{{ line.text }}</span>
                  <Play v-if="i === currentSrtIdx" :size="12" :stroke-width="2" class="adp3-srt-arrow" />
                </button>
                <button
                  v-if="parsedTranscript.length > TRANSCRIPT_PREVIEW_ROWS"
                  type="button"
                  class="adp3-transcript-toggle"
                  @click="transcriptExpanded = !transcriptExpanded"
                >
                  {{ transcriptExpanded ? '收起' : `展开全部 (${parsedTranscript.length} 行)` }}
                </button>
              </div>
            </template>
            <template v-else>
              <header class="adp3-block-head">
                <Mic :size="14" :stroke-width="1.75" />
                <span class="adp3-block-title">口播稿</span>
                <span class="adp3-block-spacer" />
                <span class="adp3-block-hint">未提取</span>
              </header>
              <div class="adp3-tab-empty">
                <div class="adp3-tab-empty-icon">
                  <Mic :size="44" :stroke-width="1.25" />
                </div>
                <h3 class="adp3-tab-empty-title">尚未提取口播稿</h3>
                <p class="adp3-tab-empty-desc">自动转写视频中的口播内容,生成可点击跳转的时间戳字幕,约 30 秒完成。</p>
                <button
                  type="button"
                  class="adp3-tab-empty-btn"
                  :disabled="transcriptBusy"
                  @click="openConfirm('P1')"
                >
                  <Mic :size="15" :stroke-width="1.75" />
                  提取口播稿
                </button>
              </div>
            </template>
          </section>

          <!-- Tab C · AI 爆款解析(只读;触发入口在拉片工作台)-->
          <section v-if="rightTab === 'hotspot'" class="adp3-tab-pane">
            <template v-if="hasHotspots">
              <header class="adp3-block-head">
                <Lightbulb :size="14" :stroke-width="1.75" />
                <span class="adp3-block-title">AI 爆款解析 · {{ hotspots.length }} 个爆点</span>
                <span class="adp3-block-spacer" />
                <button
                  type="button"
                  class="adp3-block-cta"
                  @click="goBreakdown"
                  title="在拉片工作台继续编辑爆点"
                >
                  进入拉片工作台
                  <ArrowUpRight :size="12" :stroke-width="2" />
                </button>
              </header>
              <ul class="adp3-hotspot-list">
                <li
                  v-for="h in hotspots"
                  :key="h.hotspotId"
                  class="adp3-hotspot-card"
                >
                  <!-- 卡片头部：时间段 + 分类 + AI 标记 + 评分 -->
                  <div class="adp3-hc-header">
                    <button
                      type="button"
                      class="adp3-hc-timerange"
                      @click="seekTo(h.startMs / 1000)"
                      title="跳转到该片段"
                    >
                      <Play :size="10" :stroke-width="2.5" />
                      {{ formatSrtTime(h.startMs / 1000) }} – {{ formatSrtTime(h.endMs / 1000) }}
                    </button>
                    <span v-if="h.category" class="adp3-hc-category">{{ h.category }}</span>
                    <span v-if="h.source === 'ai'" class="adp3-hc-ai">AI</span>
                    <span class="adp3-hc-spacer" />
                    <span
                      v-if="h.score != null"
                      class="adp3-hc-score"
                      :class="{ 'is-high': h.score >= 80, 'is-mid': h.score >= 60 && h.score < 80 }"
                    >
                      {{ h.score }}<small>分</small>
                    </span>
                  </div>

                  <h4 class="adp3-hc-title">{{ h.title || '(未命名爆点)' }}</h4>

                  <!-- 标签 -->
                  <div v-if="h.tags.length > 0" class="adp3-hc-tags">
                    <span v-for="tag in h.tags" :key="tag" class="adp3-hc-tag">{{ tag }}</span>
                  </div>

                  <!-- 五段式正文 -->
                  <div
                    v-if="h.productDisplay || h.keyElements || h.contentStrategy || h.productionSkill || h.hotspotRelation"
                    class="adp3-hc-body"
                  >
                    <div v-if="h.productDisplay" class="adp3-hc-sec">
                      <div class="adp3-hc-sec-label">🎯 卖点展示</div>
                      <p class="adp3-hc-sec-text">{{ h.productDisplay }}</p>
                    </div>
                    <div v-if="h.keyElements" class="adp3-hc-sec">
                      <div class="adp3-hc-sec-label">🔑 关键要素</div>
                      <p class="adp3-hc-sec-text">{{ h.keyElements }}</p>
                    </div>
                    <div v-if="h.contentStrategy" class="adp3-hc-sec">
                      <div class="adp3-hc-sec-label">📐 内容策略</div>
                      <p class="adp3-hc-sec-text">{{ h.contentStrategy }}</p>
                    </div>
                    <div v-if="h.productionSkill" class="adp3-hc-sec">
                      <div class="adp3-hc-sec-label">🎬 生产技巧</div>
                      <p class="adp3-hc-sec-text">{{ h.productionSkill }}</p>
                    </div>
                    <div v-if="h.hotspotRelation" class="adp3-hc-sec">
                      <div class="adp3-hc-sec-label">🔗 爆点关联</div>
                      <p class="adp3-hc-sec-text">{{ h.hotspotRelation }}</p>
                    </div>
                  </div>
                </li>
              </ul>
            </template>
            <template v-else>
              <header class="adp3-block-head">
                <Lightbulb :size="14" :stroke-width="1.75" />
                <span class="adp3-block-title">AI 爆款解析</span>
                <span class="adp3-block-spacer" />
                <span class="adp3-block-hint">未分析</span>
              </header>
              <div class="adp3-tab-empty">
                <div class="adp3-tab-empty-icon">
                  <Lightbulb :size="44" :stroke-width="1.25" />
                </div>
                <h3 class="adp3-tab-empty-title">尚无爆款分析结果</h3>
                <p class="adp3-tab-empty-desc">AI 爆款解析需要在拉片工作台触发,系统会按选区或全片识别可复用的爆点片段。</p>
                <button
                  type="button"
                  class="adp3-tab-empty-btn"
                  @click="goBreakdown"
                >
                  <ArrowUpRight :size="15" :stroke-width="1.75" />
                  进入拉片工作台
                </button>
              </div>
            </template>
          </section>
        </div>
      </div>
    </div>

    <!-- 文件信息已整合到素材库右侧信息栏(AssetInfoSidebar) -->

    <!-- AI 解析确认弹窗 -->
    <AppDialog
      v-model:open="confirmOpen"
      :title="confirmLevel === 'P1' ? '开始口播稿解析' : '开始 AI 深度解析'"
      :description="
        confirmLevel === 'P1'
          ? '将对此素材进行语音转写，生成带时间戳的口播稿文本，预计 30 秒完成。'
          : '将对此素材进行 AI 深度解析（画面理解 + 标签生成），预计 3-5 分钟完成。使用的引擎由「系统设置 → AI 模型」决定。'
      "
      size="sm"
    >
      <p
        v-if="aiParseMessage"
        class="adp3-confirm-msg"
        :class="{
          'is-success': aiParseState === 'success',
          'is-error': aiParseState === 'error',
        }"
      >
        <CheckCircle2 v-if="aiParseState === 'success'" :size="14" :stroke-width="1.5" />
        <AlertCircle v-else-if="aiParseState === 'error'" :size="14" :stroke-width="1.5" />
        {{ aiParseMessage }}
      </p>
      <template #footer>
        <button
          type="button"
          class="btn-secondary"
          :disabled="aiParseState === 'submitting'"
          @click="confirmOpen = false"
        >
          取消
        </button>
        <button
          type="button"
          class="btn-primary"
          :disabled="aiParseState === 'submitting' || aiParseState === 'success'"
          @click="confirmTrigger"
        >
          <Loader2 v-if="aiParseState === 'submitting'" :size="14" :stroke-width="2" class="adp3-spin" />
          <Mic v-else-if="confirmLevel === 'P1'" :size="14" :stroke-width="1.75" />
          <Sparkles v-else :size="14" :stroke-width="1.75" />
          {{ aiParseState === 'submitting' ? '提交中…' : '开始解析' }}
        </button>
      </template>
    </AppDialog>
  </div>
  <!-- AI 脚本生成弹窗（嵌入素材详情，无需跳转到脚本页） -->
  <AiGenerateScriptDialog
    v-model:open="showScriptGenDialog"
    :prefill-asset-ids="displayAsset?.id ? [String(displayAsset.id)] : []"
    :asset-title="displayAsset?.title"
    :asset-thumbnail-url="displayAsset?.thumbnailUrl ?? undefined"
  />
</template>

<style scoped>
.adp3 {
  display: flex;
  flex-direction: column;
  width: 100%;
  min-height: 0;
  flex: 1;
  background: var(--c-bg);
  overflow: hidden;
}

/* ═══════════════ Sticky Header ═══════════════ */
.adp3-head {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-3);
  padding: 6px 12px;
  min-height: 44px;
  background: rgba(255, 255, 255, 0.86);
  backdrop-filter: blur(16px) saturate(180%);
  -webkit-backdrop-filter: blur(16px) saturate(180%);
  border-bottom: 1px solid var(--c-border);
  z-index: 5;
}

.adp3-head-left {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  min-width: 0;
  flex: 1;
}

.adp3-back {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 0 var(--s-2);
  height: 28px;
  background: transparent;
  border: none;
  border-radius: var(--r-sm);
  color: var(--c-text-2);
  font-size: var(--fs-13);
  font-weight: 500;
  cursor: pointer;
  transition: all var(--dur-fast) var(--ease-default);
  flex-shrink: 0;
}
.adp3-back:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}

.adp3-sep {
  width: 1px;
  height: 16px;
  background: var(--c-border);
  flex-shrink: 0;
}

.adp3-title {
  font-size: var(--fs-15);
  font-weight: 600;
  color: var(--c-text);
  letter-spacing: -0.01em;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 50%;
}

.adp3-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px var(--s-2);
  border-radius: 999px;
  font-size: var(--fs-11);
  font-weight: 600;
  white-space: nowrap;
  flex-shrink: 0;
}
.adp3-pill-neutral { background: var(--c-surface-2); color: var(--c-text-3); }
.adp3-pill-pulse {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  animation: adp3-pulse 1.8s ease-in-out infinite;
}
.adp3-pill-done { background: var(--c-success-bg); color: var(--c-success); }
.adp3-pill-danger { background: var(--c-danger-bg); color: var(--c-danger); }

.adp3-head-actions {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  flex-shrink: 0;
}

.adp3-header-btn {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: 5px var(--s-3);
  height: 30px;
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  background: var(--c-surface-2);
  color: var(--c-text-2);
  font-size: var(--fs-12);
  font-weight: 500;
  font-family: inherit;
  cursor: pointer;
  transition: all var(--dur-fast);
  white-space: nowrap;
}

.adp3-header-btn:hover {
  background: var(--c-primary-bg);
  border-color: var(--c-primary);
  color: var(--c-primary);
}

.adp3-icon-btn {
  width: 30px;
  height: 30px;
  border: none;
  background: transparent;
  border-radius: var(--r-sm);
  color: var(--c-text-2);
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: all var(--dur-fast) var(--ease-default);
}
.adp3-icon-btn:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}
.adp3-icon-danger:hover {
  background: var(--c-danger-bg);
  color: var(--c-danger);
}

/* ═══════════════ Body ═══════════════ */
.adp3-body {
  flex: 1;
  min-height: 0;
  display: flex;
  padding: 12px 14px 0;
  gap: 12px;
  overflow: hidden;
}

/* ─── 视频列 · V28 固定宽度,不随 AI 数据有无切换 ─── */
.adp3-video-col {
  flex: 0 0 420px;
  max-width: 420px;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  min-width: 0;
}
.adp3-video-col.is-vertical {
  flex: 0 0 320px;
  max-width: 320px;
}

@media (max-width: 1100px) {
  .adp3-video-col,
  .adp3-video-col.is-vertical {
    flex: 0 0 340px;
    max-width: 340px;
  }
}

.adp3-player-wrap {
  position: relative;
  width: 100%;
  aspect-ratio: 16 / 9;
  background: #000;
  border-radius: var(--r-lg);
  overflow: hidden;
  box-shadow: var(--sh-3);
}
.adp3-player-wrap.is-vertical {
  aspect-ratio: 9 / 16;
  max-height: calc(100vh - 240px);
  min-height: 540px;
  margin: 0 auto;
  width: auto;
  max-width: 100%;
}
.adp3-player {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}

.adp3-player-placeholder {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--c-surface-2);
}
.adp3-player-placeholder img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.adp3-player-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--s-2);
  color: var(--c-text-3);
  font-size: var(--fs-13);
}

.adp3-h1 {
  margin: var(--s-1) 0 0 0;
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
  letter-spacing: -0.005em;
  line-height: 1.5;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.adp3-desc {
  margin: 0;
  font-size: var(--fs-11);
  color: var(--c-text-3);
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.adp3-rating {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  align-self: flex-start;
}
.adp3-star { color: var(--c-border-2); }
.adp3-star.is-on { color: var(--c-warning); fill: var(--c-warning); }
.adp3-rating-num {
  margin-left: 4px;
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-text-2);
  font-variant-numeric: tabular-nums;
}

.adp3-tag-cloud {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}
.adp3-tag {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 2px var(--s-2);
  font-size: var(--fs-11);
  font-weight: 500;
  color: var(--c-text-2);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: 999px;
}
.adp3-tag-ai {
  background: color-mix(in srgb, var(--c-purple) 10%, transparent);
  color: var(--c-purple);
  border-color: color-mix(in srgb, var(--c-purple) 20%, transparent);
}

.adp3-tag-editable {
  cursor: default;
}

.adp3-tag-remove {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 14px;
  height: 14px;
  padding: 0;
  margin-left: 2px;
  border: none;
  background: none;
  color: var(--c-text-3);
  border-radius: 50%;
  cursor: pointer;
  transition: all var(--dur-fast);
  font-family: inherit;
}
.adp3-tag-remove:hover {
  color: var(--c-danger);
  background: rgba(217, 59, 48, 0.08);
}
.adp3-tag-remove:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.adp3-tag-add {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 2px var(--s-2);
  font-size: var(--fs-11);
  font-weight: 500;
  color: var(--c-primary);
  background: var(--c-primary-bg);
  border: 1px dashed rgba(212, 175, 55, 0.3);
  border-radius: 999px;
  cursor: pointer;
  transition: all var(--dur-fast);
  font-family: inherit;
}
.adp3-tag-add:hover {
  background: color-mix(in srgb, var(--c-primary) 12%, transparent);
  border-color: var(--c-primary);
}
.adp3-tag-add:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.adp3-tag-picker-wrap {
  position: relative;
}
.adp3-tag-picker-popup {
  position: absolute;
  top: 0;
  left: 0;
  z-index: 100;
  width: 280px;
  box-shadow: var(--sh-4);
}
.adp3-tag-picker-close {
  position: absolute;
  top: -8px;
  right: -8px;
  width: 24px;
  height: 24px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: none;
  background: var(--c-surface);
  border-radius: 50%;
  color: var(--c-text-3);
  cursor: pointer;
  box-shadow: var(--sh-2);
  transition: all var(--dur-fast);
  z-index: 101;
}
.adp3-tag-picker-close:hover {
  color: var(--c-text);
  background: var(--c-surface-2);
}

/* ═══════════════ 右侧内容面板 ═══════════════ */
.adp3-right {
  flex: 1;
  min-width: 0;
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  animation: adp3-slide-in 0.4s var(--ease-default);
}

.adp3-right-empty {
  animation: none;
}

@keyframes adp3-slide-in {
  from { opacity: 0; transform: translateX(20px); }
  to { opacity: 1; transform: translateX(0); }
}

/* ─── Top tabs ─── */
.adp3-tabs {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: var(--s-3);
  padding: 0 var(--s-4);
  border-bottom: 1px solid var(--c-border);
}
.adp3-tab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 10px var(--s-2);
  background: transparent;
  border: none;
  border-bottom: 2px solid transparent;
  margin-bottom: -1px;
  color: var(--c-text-3);
  font-size: var(--fs-13);
  font-weight: 500;
  cursor: pointer;
  transition: color var(--dur-fast) var(--ease-default), border-color var(--dur-fast) var(--ease-default);
}
.adp3-tab:hover {
  color: var(--c-text-2);
}
.adp3-tab.is-active {
  color: var(--c-primary);
  border-bottom-color: var(--c-primary);
  font-weight: 600;
}

/* ═══════════════ AI 解析 · 顶部摘要英雄卡 ═══════════════ */
.adp3-vision-hero {
  flex-shrink: 0;
  padding: var(--s-4);
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
  background: linear-gradient(
    180deg,
    color-mix(in srgb, var(--c-primary) 4%, var(--c-surface)) 0%,
    var(--c-surface) 100%
  );
}
.adp3-vision-hero-head {
  display: flex;
  align-items: center;
  gap: var(--s-2);
}
.adp3-vision-hero-icon {
  color: var(--c-primary);
}
.adp3-vision-hero-title {
  font-size: var(--fs-15);
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.01em;
}
.adp3-vision-hero-spacer { flex: 1; }

/* 摘要卡片 */
.adp3-vision-summary {
  padding: var(--s-4);
  background: var(--c-surface);
  border-radius: var(--r-lg);
  border-left: 3px solid var(--c-primary);
  box-shadow:
    0 1px 2px color-mix(in srgb, var(--c-text) 4%, transparent),
    0 4px 12px color-mix(in srgb, var(--c-text) 3%, transparent);
}
.adp3-vision-summary-text {
  margin: 0;
  font-size: var(--fs-13);
  color: var(--c-text);
  line-height: 1.8;
  letter-spacing: 0.01em;
}

/* AI 标签行 */
.adp3-vision-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.adp3-vision-tag {
  display: inline-flex;
  align-items: center;
  padding: 3px var(--s-3);
  font-size: var(--fs-11);
  font-weight: 500;
  color: var(--c-purple);
  background: color-mix(in srgb, var(--c-purple) 8%, transparent);
  border: 1px solid color-mix(in srgb, var(--c-purple) 16%, transparent);
  border-radius: var(--r-sm);
  transition: all var(--dur-fast) var(--ease-default);
}
.adp3-vision-tag:hover {
  background: color-mix(in srgb, var(--c-purple) 14%, transparent);
  border-color: color-mix(in srgb, var(--c-purple) 28%, transparent);
}

/* ═══════════════ AI 解析 · 左导航 + 右内容 ═══════════════ */
.adp3-analysis {
  flex: 1;
  min-height: 0;
  display: flex;
  overflow: hidden;
}

/* ─── 左侧分段导航（Linear 风格） ─── */
.adp3-section-nav {
  flex: 0 0 180px;
  padding: var(--s-3) var(--s-2) var(--s-3) var(--s-3);
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 2px;
  /* 用微投影代替硬线条 */
  box-shadow: 1px 0 0 0 color-mix(in srgb, var(--c-border) 50%, transparent);
}

.adp3-nav-item {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: 8px var(--s-3);
  background: transparent;
  border: none;
  border-radius: var(--r-md);
  text-align: left;
  cursor: pointer;
  font-size: var(--fs-12);
  font-weight: 450;
  color: var(--c-text-2);
  transition: background 120ms var(--ease-default), color 120ms var(--ease-default);
  width: 100%;
}
.adp3-nav-item:hover {
  background: color-mix(in srgb, var(--c-text) 5%, transparent);
  color: var(--c-text);
}
.adp3-nav-item.is-active {
  background: color-mix(in srgb, var(--c-primary) 10%, transparent);
  color: var(--c-primary);
  font-weight: 600;
}
.adp3-nav-icon {
  font-size: var(--fs-14);
  line-height: 1;
  flex-shrink: 0;
  width: 20px;
  text-align: center;
}
.adp3-nav-label {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ─── 右侧内容区 ─── */
.adp3-section-body {
  flex: 1;
  min-width: 0;
  padding: 20px 24px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.adp3-section-content {
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
  max-width: 680px;
}

/* section 标题 */
.adp3-section-title {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding-bottom: 10px;
  /* 渐变分隔线 */
  border-bottom: none;
  background-image: linear-gradient(
    to right,
    color-mix(in srgb, var(--c-border) 60%, transparent),
    transparent
  );
  background-size: 100% 1px;
  background-position: bottom;
  background-repeat: no-repeat;
  font-size: var(--fs-15);
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.01em;
}
.adp3-section-icon {
  font-size: 18px;
  line-height: 1;
}

/* ─── Markdown 内容区排版 ─── */
.adp3-section-md {
  font-size: var(--fs-13);
  color: var(--c-text);
  line-height: 1.8;
  letter-spacing: 0.01em;
}
.adp3-section-md :deep(p) {
  margin: 0 0 14px 0;
}
.adp3-section-md :deep(p:last-child) {
  margin-bottom: 0;
}
.adp3-section-md :deep(ul),
.adp3-section-md :deep(ol) {
  margin: 0 0 14px 0;
  padding-left: var(--s-5);
}
.adp3-section-md :deep(li) {
  margin-bottom: 8px;
  line-height: 1.75;
}
.adp3-section-md :deep(li:last-child) {
  margin-bottom: 0;
}
.adp3-section-md :deep(strong) {
  color: var(--c-text);
  font-weight: 650;
}
.adp3-section-md :deep(h1),
.adp3-section-md :deep(h2) {
  margin: 24px 0 12px 0;
  font-weight: 700;
  color: var(--c-text);
  font-size: var(--fs-15);
  letter-spacing: -0.01em;
}
.adp3-section-md :deep(h3) {
  margin: 20px 0 8px 0;
  font-weight: 650;
  color: var(--c-text);
  font-size: var(--fs-14);
}
.adp3-section-md :deep(h1:first-child),
.adp3-section-md :deep(h2:first-child),
.adp3-section-md :deep(h3:first-child) {
  margin-top: 0;
}
.adp3-section-md :deep(code) {
  font-family: var(--font-mono);
  font-size: var(--fs-12);
  padding: 2px 6px;
  background: color-mix(in srgb, var(--c-text) 6%, transparent);
  border-radius: var(--r-sm);
}
.adp3-section-md :deep(blockquote) {
  margin: 16px 0;
  padding: 12px 16px;
  border-left: 3px solid color-mix(in srgb, var(--c-primary) 40%, transparent);
  background: color-mix(in srgb, var(--c-primary) 3%, var(--c-surface));
  border-radius: 0 var(--r-md) var(--r-md) 0;
  font-size: var(--fs-13);
  color: var(--c-text-2);
}
.adp3-section-md :deep(blockquote p) {
  margin: 0;
}
.adp3-section-md :deep(hr) {
  border: none;
  height: 1px;
  margin: 20px 0;
  background: linear-gradient(
    to right,
    transparent,
    color-mix(in srgb, var(--c-border) 50%, transparent) 20%,
    color-mix(in srgb, var(--c-border) 50%, transparent) 80%,
    transparent
  );
}
.adp3-section-md :deep(table) {
  width: 100%;
  border-collapse: collapse;
  margin: 14px 0;
  font-size: var(--fs-12);
}
.adp3-section-md :deep(th) {
  text-align: left;
  padding: 8px 12px;
  font-weight: 600;
  color: var(--c-text-2);
  font-size: var(--fs-11);
  text-transform: uppercase;
  letter-spacing: 0.03em;
  background: var(--c-surface-2);
  border-bottom: 1px solid var(--c-border);
}
.adp3-section-md :deep(td) {
  padding: 8px 12px;
  color: var(--c-text);
  border-bottom: 1px solid color-mix(in srgb, var(--c-border) 50%, transparent);
  line-height: 1.6;
}
.adp3-section-md :deep(tr:last-child td) {
  border-bottom: none;
}

/* ─── 字段卡片网格（替代旧的 dashed-line 列表） ─── */
.adp3-field-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  gap: var(--s-3);
}
.adp3-field-card {
  padding: var(--s-3);
  background: var(--c-surface-2);
  border-radius: var(--r-md);
  display: flex;
  flex-direction: column;
  gap: 4px;
  transition: background var(--dur-fast) var(--ease-default);
}
.adp3-field-card:hover {
  background: color-mix(in srgb, var(--c-primary) 4%, var(--c-surface-2));
}
.adp3-field-card-label {
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-text-3);
  letter-spacing: 0.02em;
}
.adp3-field-card-val {
  font-size: var(--fs-13);
  color: var(--c-text);
  line-height: 1.6;
  font-weight: 450;
}

/* ─── 字幕时间轴(追加在最后一个 section 末尾) ─── */
.adp3-transcript-wrap {
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
  padding-top: var(--s-4);
  border-top: 1px dashed var(--c-border);
}
.adp3-transcript {
  background: var(--c-surface-2);
  border-radius: var(--r-md);
  padding: var(--s-2);
  /* tab-pane 本身 overflow-y:auto，不需要内层再限高；否则形成双重滚动容器截断列表 */
}
.adp3-srt-row {
  display: flex;
  align-items: flex-start;
  gap: var(--s-3);
  width: 100%;
  padding: var(--s-2) var(--s-3);
  border: none;
  background: transparent;
  border-radius: var(--r-sm);
  text-align: left;
  cursor: pointer;
  transition: background var(--dur-fast) var(--ease-default);
}
.adp3-srt-row:hover { background: var(--c-surface); }
.adp3-srt-row.is-active {
  background: var(--c-primary-bg);
  padding-left: calc(var(--s-3) - 3px);
  border-left: 3px solid var(--c-primary);
}
.adp3-srt-time {
  font-family: var(--font-mono);
  font-size: var(--fs-11);
  color: var(--c-text-3);
  flex-shrink: 0;
  font-variant-numeric: tabular-nums;
  width: 52px;
}
.adp3-srt-row.is-active .adp3-srt-time { color: var(--c-primary); font-weight: 600; }
.adp3-srt-text {
  flex: 1;
  font-size: var(--fs-12);
  color: var(--c-text);
  line-height: 1.6;
}
.adp3-srt-row.is-active .adp3-srt-text { color: var(--c-primary); font-weight: 500; }
.adp3-srt-arrow { color: var(--c-primary); flex-shrink: 0; align-self: center; }

.adp3-transcript-toggle {
  display: block;
  width: 100%;
  padding: var(--s-2) var(--s-3);
  background: transparent;
  border: none;
  border-top: 1px solid var(--c-border);
  font-size: var(--fs-12);
  color: var(--c-primary);
  cursor: pointer;
  text-align: center;
  transition: background var(--dur-fast);
}
.adp3-transcript-toggle:hover { background: var(--c-primary-bg); }

/* ═══════════════ 创作策略 tab ═══════════════ */
.adp3-strategy {
  flex: 1;
  min-height: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--s-6);
  overflow-y: auto;
}
.adp3-strategy-card {
  max-width: 480px;
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: var(--s-3);
}
.adp3-strategy-icon {
  color: var(--c-warning);
  opacity: 0.5;
}
.adp3-strategy-title {
  margin: 0;
  font-size: var(--fs-19);
  font-weight: 700;
  color: var(--c-text);
}
.adp3-strategy-desc {
  margin: 0;
  font-size: var(--fs-13);
  color: var(--c-text-3);
  line-height: 1.7;
}
.adp3-strategy-btn {
  display: inline-flex;
  align-items: center;
  gap: var(--s-2);
  padding: 0 var(--s-5);
  height: 42px;
  background: var(--c-primary);
  color: #fff;
  border: none;
  border-radius: var(--r-md);
  font-size: var(--fs-14);
  font-weight: 600;
  cursor: pointer;
  margin-top: var(--s-3);
  transition: all var(--dur-fast) var(--ease-default);
  box-shadow: 0 4px 12px color-mix(in srgb, var(--c-primary) 25%, transparent);
}
.adp3-strategy-btn:hover {
  background: var(--c-primary-hover);
  transform: translateY(-1px);
}

/* ═══════════════ 空态(无 AI) ═══════════════ */
.adp3-empty {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  padding: var(--s-8);
  gap: var(--s-3);
}
.adp3-empty-icon { color: var(--c-primary); opacity: 0.35; margin-bottom: var(--s-2); }
.adp3-empty-title { margin: 0; font-size: var(--fs-19); font-weight: 700; color: var(--c-text); }
.adp3-empty-desc { margin: 0; max-width: 340px; font-size: var(--fs-13); color: var(--c-text-3); line-height: 1.7; }
.adp3-empty-btn {
  display: inline-flex;
  align-items: center;
  gap: var(--s-2);
  padding: 0 var(--s-5);
  height: 44px;
  background: var(--c-primary);
  color: #fff;
  border: none;
  border-radius: var(--r-md);
  font-size: var(--fs-14);
  font-weight: 600;
  cursor: pointer;
  margin-top: var(--s-3);
  transition: all var(--dur-fast) var(--ease-default);
  box-shadow: 0 4px 12px color-mix(in srgb, var(--c-primary) 25%, transparent);
}
.adp3-empty-btn:hover:not(:disabled) {
  background: var(--c-primary-hover);
  transform: translateY(-1px);
}
.adp3-empty-btn:disabled { opacity: 0.6; cursor: not-allowed; }
.adp3-empty-btn-secondary {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-top: var(--s-2);
  padding: 0 var(--s-4);
  height: 36px;
  background: var(--c-surface);
  color: var(--c-text-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  font-size: var(--fs-12);
  font-weight: 500;
  cursor: pointer;
  transition: color var(--dur-fast) var(--ease-default),
    border-color var(--dur-fast) var(--ease-default);
}
.adp3-empty-btn-secondary:hover:not(:disabled) {
  color: var(--c-primary);
  border-color: var(--c-primary);
}
.adp3-empty-btn-secondary:disabled { opacity: 0.5; cursor: not-allowed; }

.adp3-tabs-spacer { flex: 1; }
.adp3-tool-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px var(--s-2);
  border-radius: var(--r-sm);
  border: 1px solid var(--c-border);
  background: var(--c-surface);
  color: var(--c-text-2);
  font-size: var(--fs-11);
  cursor: pointer;
  transition: color var(--dur-fast) var(--ease-default),
    border-color var(--dur-fast) var(--ease-default);
}
.adp3-tool-chip:hover:not(:disabled) {
  color: var(--c-primary);
  border-color: var(--c-primary);
}
.adp3-tool-chip:disabled { opacity: 0.5; cursor: not-allowed; }
.adp3-empty-status {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-top: var(--s-2);
  font-size: var(--fs-12);
  color: var(--c-text-3);
}

/* ═══════════════ V28 · 右侧三 Tab 切换栏 ═══════════════ */
.adp3-rtabs {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 2px;
  padding: var(--s-2) var(--s-3) 0;
  border-bottom: 1px solid var(--c-border);
  background: var(--c-surface);
  position: sticky;
  top: 0;
  z-index: 2;
}
.adp3-rtab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 10px var(--s-3);
  background: transparent;
  border: none;
  border-bottom: 2px solid transparent;
  margin-bottom: -1px;
  color: var(--c-text-3);
  font-size: var(--fs-13);
  font-weight: 500;
  font-family: inherit;
  cursor: pointer;
  transition: color var(--dur-fast) var(--ease-default),
    border-color var(--dur-fast) var(--ease-default);
}
.adp3-rtab:hover {
  color: var(--c-text-2);
}
.adp3-rtab.is-active {
  color: var(--c-primary);
  border-bottom-color: var(--c-primary);
  font-weight: 600;
}
.adp3-rtab-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--c-primary);
}
.adp3-rtab-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 18px;
  height: 18px;
  padding: 0 6px;
  border-radius: 999px;
  background: color-mix(in srgb, var(--c-primary) 14%, transparent);
  color: var(--c-primary);
  font-size: var(--fs-10);
  font-weight: 700;
  line-height: 1;
}
.adp3-rtab-body {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow: hidden;
}
.adp3-tab-pane {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  overflow-y: auto;
}

/* ─── Tab 内空态(头部仍是 block-head,body 撑满展示 CTA)─── */
.adp3-tab-empty {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  padding: var(--s-6) var(--s-4);
  gap: var(--s-3);
  background: linear-gradient(
    180deg,
    color-mix(in srgb, var(--c-primary) 4%, var(--c-surface)) 0%,
    var(--c-surface) 60%
  );
}
.adp3-tab-empty-icon {
  width: 72px;
  height: 72px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: color-mix(in srgb, var(--c-primary) 10%, transparent);
  color: var(--c-primary);
  margin-bottom: var(--s-2);
}
.adp3-tab-empty-title {
  margin: 0;
  font-size: var(--fs-17);
  font-weight: 700;
  color: var(--c-text);
}
.adp3-tab-empty-desc {
  margin: 0;
  max-width: 380px;
  font-size: var(--fs-12);
  color: var(--c-text-3);
  line-height: 1.7;
}
.adp3-tab-empty-btn {
  display: inline-flex;
  align-items: center;
  gap: var(--s-2);
  padding: 0 var(--s-5);
  height: 40px;
  background: var(--c-primary);
  color: #fff;
  border: none;
  border-radius: var(--r-md);
  font-size: var(--fs-13);
  font-weight: 600;
  cursor: pointer;
  margin-top: var(--s-2);
  transition: all var(--dur-fast) var(--ease-default);
  box-shadow: 0 4px 12px color-mix(in srgb, var(--c-primary) 25%, transparent);
}
.adp3-tab-empty-btn:hover:not(:disabled) {
  background: var(--c-primary-hover);
  transform: translateY(-1px);
}
.adp3-tab-empty-btn:disabled { opacity: 0.6; cursor: not-allowed; }
.adp3-tab-empty-hint {
  margin: var(--s-2) 0 0;
  font-size: var(--fs-11);
  color: var(--c-text-3);
}

/* ═══════════════ V28 · 三块独立内容(AI 解析 / 口播稿 / AI 爆款解析) ═══════════════ */
.adp3-block {
  display: flex;
  flex-direction: column;
  border-bottom: 1px solid var(--c-border);
}
.adp3-block:last-child {
  border-bottom: none;
}
.adp3-block-head {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: var(--s-3) var(--s-4);
  background: var(--c-surface);
  position: sticky;
  top: 0;
  z-index: 1;
  border-bottom: 1px solid var(--c-border);
  color: var(--c-text-2);
}
.adp3-block-title {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
}
.adp3-block-spacer { flex: 1; }
.adp3-block-cta {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px var(--s-2);
  border-radius: var(--r-sm);
  border: 1px solid var(--c-border);
  background: var(--c-surface);
  color: var(--c-text-2);
  font-size: var(--fs-11);
  cursor: pointer;
  transition: color var(--dur-fast) var(--ease-default),
    border-color var(--dur-fast) var(--ease-default);
}
.adp3-block-cta:hover:not(:disabled) {
  color: var(--c-primary);
  border-color: var(--c-primary);
}
.adp3-block-cta:disabled { opacity: 0.5; cursor: not-allowed; }
.adp3-block-hint {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  margin: 0;
}

/* ─── 口播稿块的滚动列表 ─── */
.adp3-block .adp3-transcript {
  margin: var(--s-3) var(--s-4);
}

/* ─── 爆点详情卡片(CreatiBi 风格全展开) ─── */
.adp3-hotspot-list {
  list-style: none;
  margin: 0;
  padding: var(--s-3) var(--s-4) var(--s-4);
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
}
.adp3-hotspot-card {
  padding: var(--s-4);
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  transition: border-color var(--dur-fast) var(--ease-default),
    box-shadow var(--dur-fast) var(--ease-default);
}
.adp3-hotspot-card:hover {
  border-color: var(--c-border-2);
  box-shadow: var(--sh-2);
}

/* 卡片头部行 */
.adp3-hc-header {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  margin-bottom: var(--s-2);
}
.adp3-hc-timerange {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px var(--s-2);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  font-family: var(--font-mono);
  font-size: var(--fs-11);
  font-variant-numeric: tabular-nums;
  color: var(--c-text-2);
  cursor: pointer;
  transition: all var(--dur-fast) var(--ease-default);
  flex-shrink: 0;
}
.adp3-hc-timerange:hover {
  background: var(--c-primary-bg);
  border-color: var(--c-primary);
  color: var(--c-primary);
}
.adp3-hc-category {
  display: inline-flex;
  align-items: center;
  padding: 2px var(--s-2);
  font-size: var(--fs-11);
  font-weight: 500;
  color: var(--c-text-2);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: 999px;
}
.adp3-hc-ai {
  display: inline-flex;
  align-items: center;
  padding: 1px 6px;
  font-size: var(--fs-10);
  font-weight: 700;
  color: var(--c-primary);
  background: var(--c-primary-bg);
  border-radius: var(--r-xs);
  letter-spacing: 0.02em;
}
.adp3-hc-spacer { flex: 1; }
.adp3-hc-score {
  display: inline-flex;
  align-items: baseline;
  gap: 1px;
  padding: 2px var(--s-2);
  border-radius: var(--r-sm);
  font-size: var(--fs-14);
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  color: var(--c-text-3);
  background: var(--c-surface-2);
}
.adp3-hc-score small {
  font-size: var(--fs-10);
  font-weight: 500;
  margin-left: 1px;
}
.adp3-hc-score.is-high {
  color: var(--c-success);
  background: var(--c-success-bg);
}
.adp3-hc-score.is-mid {
  color: var(--c-warning);
  background: var(--c-warning-bg);
}

/* 标题 */
.adp3-hc-title {
  margin: 0 0 var(--s-2) 0;
  font-size: var(--fs-14);
  font-weight: 600;
  color: var(--c-text);
  line-height: 1.5;
}

/* 标签 */
.adp3-hc-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  margin-bottom: var(--s-3);
}
.adp3-hc-tag {
  display: inline-flex;
  align-items: center;
  padding: 2px var(--s-2);
  font-size: var(--fs-11);
  font-weight: 500;
  color: var(--c-purple);
  background: color-mix(in srgb, var(--c-purple) 10%, transparent);
  border: 1px solid color-mix(in srgb, var(--c-purple) 20%, transparent);
  border-radius: 999px;
}

/* 五段式正文 */
.adp3-hc-body {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  padding-top: var(--s-3);
  border-top: 1px solid var(--c-border);
}
.adp3-hc-sec {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.adp3-hc-sec-label {
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-text-2);
  letter-spacing: 0.01em;
}
.adp3-hc-sec-text {
  margin: 0;
  font-size: var(--fs-12);
  color: var(--c-text);
  line-height: 1.7;
}

/* ─── 缺项 CTA 卡片(已有部分 AI 内容时,补充缺失能力的触发入口)─── */
.adp3-cta-block {
  border-bottom: 1px solid var(--c-border);
}
.adp3-cta-card {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  margin: var(--s-3) var(--s-4);
  padding: var(--s-3) var(--s-4);
  background: linear-gradient(
    135deg,
    color-mix(in srgb, var(--c-primary) 6%, var(--c-surface)) 0%,
    var(--c-surface) 100%
  );
  border: 1px dashed color-mix(in srgb, var(--c-primary) 30%, var(--c-border));
  border-radius: var(--r-md);
}
.adp3-cta-icon {
  flex-shrink: 0;
  width: 40px;
  height: 40px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: var(--r-md);
  background: color-mix(in srgb, var(--c-primary) 12%, transparent);
  color: var(--c-primary);
}
.adp3-cta-text {
  flex: 1;
  min-width: 0;
}
.adp3-cta-title {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
  margin-bottom: 2px;
}
.adp3-cta-desc {
  margin: 0;
  font-size: var(--fs-11);
  color: var(--c-text-3);
  line-height: 1.5;
}
.adp3-cta-btn {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 0 var(--s-4);
  height: 34px;
  background: var(--c-primary);
  color: #fff;
  border: none;
  border-radius: var(--r-md);
  font-size: var(--fs-12);
  font-weight: 600;
  cursor: pointer;
  transition: all var(--dur-fast) var(--ease-default);
  box-shadow: 0 2px 8px color-mix(in srgb, var(--c-primary) 25%, transparent);
}
.adp3-cta-btn:hover:not(:disabled) {
  background: var(--c-primary-hover);
  transform: translateY(-1px);
}
.adp3-cta-btn:disabled { opacity: 0.6; cursor: not-allowed; }

/* ─── 三者皆空时的内联空态 ─── */
.adp3-right-inline-empty {
  align-items: center;
  justify-content: center;
}
.adp3-empty-inline {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: var(--s-3);
  padding: var(--s-6);
  max-width: 360px;
}
.adp3-empty-inline-icon {
  color: var(--c-primary);
  opacity: 0.4;
}
.adp3-empty-inline-desc {
  margin: 0;
  font-size: var(--fs-14);
  color: var(--c-text-2);
}
.adp3-empty-inline-actions {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--s-2);
  margin-top: var(--s-2);
}
.adp3-empty-inline-hint {
  margin: var(--s-2) 0 0;
  font-size: var(--fs-11);
  color: var(--c-text-3);
}

/* ═══════════════ Footer:文件信息 ═══════════════ */
.adp3-foot {
  flex-shrink: 0;
  padding: 10px 14px;
  background: var(--c-surface);
  border-top: 1px solid var(--c-border);
}
.adp3-foot-head {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.04em;
  margin-bottom: var(--s-2);
}

.adp3-dl {
  margin: 0;
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(160px, 1fr));
  gap: var(--s-2) var(--s-4);
}
.adp3-dl-row {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}
.adp3-dl-row-wide { grid-column: 1 / -1; }
.adp3-dl-row dt {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-weight: 500;
}
.adp3-dl-row dd {
  margin: 0;
  font-size: var(--fs-13);
  color: var(--c-text);
  font-weight: 500;
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  min-width: 0;
}
.adp3-dl-row dd.mono {
  font-family: var(--font-mono);
  font-size: var(--fs-11);
  color: var(--c-text-2);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.adp3-dl-sub {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-weight: 400;
}
.adp3-dl-link {
  background: transparent;
  border: none;
  padding: 0;
  color: var(--c-primary);
  cursor: pointer;
  display: inline-flex;
  align-items: center;
}
.adp3-folder-chip {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 2px var(--s-2);
  background: var(--c-surface-2);
  border-radius: var(--r-sm);
  font-size: var(--fs-11);
  color: var(--c-text-2);
  font-weight: 500;
}
.adp3-dl-metrics {
  display: flex;
  flex-wrap: wrap;
  gap: var(--s-3);
}
.adp3-dl-metric {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: var(--fs-12);
  color: var(--c-text-3);
  font-weight: 400;
}
.adp3-dl-metric strong {
  color: var(--c-text);
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}
.adp3-dl-metric.is-zero { opacity: 0.45; }
.adp3-notes {
  font-size: var(--fs-12);
  color: var(--c-text-2);
  line-height: 1.6;
  background: var(--c-surface-2);
  padding: var(--s-3);
  border-radius: var(--r-md);
  white-space: pre-wrap;
  font-weight: 400;
}

/* ═══════════════ 动画 ═══════════════ */
@keyframes adp3-pulse {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.6; }
}
.adp3-spin { animation: adp3-spin 0.8s linear infinite; }
@keyframes adp3-spin { to { transform: rotate(360deg); } }

/* 确认弹窗消息 */
.adp3-confirm-msg {
  display: inline-flex;
  align-items: center;
  gap: var(--s-2);
  margin: 0;
  padding: var(--s-3);
  font-size: var(--fs-13);
  background: var(--c-surface-2);
  color: var(--c-text-2);
  border-radius: var(--r-sm);
  border-left: 3px solid var(--c-border-2);
}
.adp3-confirm-msg.is-success {
  color: var(--c-success);
  background: var(--c-success-bg);
  border-left-color: var(--c-success);
}
.adp3-confirm-msg.is-error {
  color: var(--c-danger);
  background: var(--c-danger-bg);
  border-left-color: var(--c-danger);
}
</style>
