<script setup lang="ts">
/**
 * 脚本列表页 · TASK-M2-003
 *
 * 契约:collab/api-contracts/script.http(stable 2026-04-11)
 * 设计系统参考:collab/design-system/DESIGN.md
 * BE handoff:2026-04-11-be-to-fe-m2-002-script-crud-ready.md
 *
 * 端点:
 *   GET  /v1/scripts             列表(分页+状态+我的+关键词)
 *   POST /v1/scripts             新建空白脚本
 *   POST /v1/scripts/from-template  基于模板新建
 *   DELETE /v1/scripts/{id}     软删(draft/rejected)
 *
 * 功能:
 *   - 状态 chip 筛选(全部/草稿/待审核/审核中/已通过/有条件/需修改)
 *   - 「我的」toggle + 关键词搜索(debounce 300ms)
 *   - 新建脚本 Dialog:空白 / 三模板,UX-07 localStorage 记住上次分类
 *   - ⌘N 快捷键打开新建 Dialog(UX-02)
 *   - 删除确认 Dialog
 *   - 行点击 → 编辑器(/script/editor/:id) for draft/conditional/rejected
 *             → 查看页(/script/view/:id)   for pending_review/in_review/approved
 */
import { computed, onActivated, onBeforeUnmount, reactive, ref, watch } from 'vue'
import CreateScriptDialog from '@/views/script/CreateScriptDialog.vue'
import { useRoute, useRouter } from 'vue-router'
import { useQuery, useMutation, useQueryClient, keepPreviousData } from '@tanstack/vue-query'
import {
  Plus,
  Search,
  Loader2,
  Trash2,
  ChevronLeft,
  ChevronRight,
  Sparkles,
  User as IconUser,
  ScrollText,
  SearchX,
} from 'lucide-vue-next'
import StatusBadge from '@/components/common/StatusBadge.vue'
import ListState from '@/components/common/ListState.vue'
import TableRowActions from '@/components/common/TableRowActions.vue'
import AiGenerateScriptDialog from './AiGenerateScriptDialog.vue'
import { listScripts, deleteScript } from '@/api/script'
import type {
  ScriptListItemDTO,
  ScriptStatus,
  ListScriptsQuery,
} from '@/types/script'
import { useAuthStore } from '@/stores/auth'
import { AppDialog } from '@/components/primitives'
import { useKeyboardShortcuts } from '@/composables/useKeyboardShortcuts'
import { useScrollRestore } from '@/composables/useScrollRestore'
import { useRole } from '@/composables/useRole'
const { canCreateScript, canDeleteScript } = useRole()

defineOptions({ name: 'ScriptPage' })
useScrollRestore()

// ===== 上下文 =====
const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const queryClient = useQueryClient()
const myId = computed(() => auth.user?.id ?? null)

// ===== 筛选状态 =====
const ALL_STATUSES: (ScriptStatus | '')[] = [
  '',
  'draft',
  'pending_review',
  'in_review',
  'approved',
  'conditional',
  'rejected',
]
const CHIP_LABELS: Record<string, string> = {
  '': '全部',
  draft: '草稿',
  pending_review: '待审核',
  in_review: '审核中',
  approved: '已通过',
  conditional: '有条件',
  rejected: '需修改',
}

type DateRange = 'today' | 'yesterday' | '7d' | '30d' | '90d' | 'all'

function isoDateDaysAgo(n: number): string {
  return new Date(Date.now() - n * 86400_000).toISOString().slice(0, 10)
}

const DATE_RANGE_OPTS: { value: DateRange; label: string }[] = [
  { value: 'today',     label: '今日'    },
  { value: 'yesterday', label: '昨日'    },
  { value: '7d',        label: '近7天'   },
  { value: '30d',       label: '近30天'  },
  { value: '90d',       label: '近90天'  },
  { value: 'all',       label: '全部时间' },
]

function dateRangeToParams(r: DateRange): { createdAfter?: string; createdBefore?: string } {
  if (r === 'today')     { const d = isoDateDaysAgo(0); return { createdAfter: d, createdBefore: d } }
  if (r === 'yesterday') { const d = isoDateDaysAgo(1); return { createdAfter: d, createdBefore: d } }
  if (r === '7d')        return { createdAfter: isoDateDaysAgo(7) }
  if (r === '30d')       return { createdAfter: isoDateDaysAgo(30) }
  if (r === '90d')       return { createdAfter: isoDateDaysAgo(90) }
  return {}
}

const filters = reactive<{
  status: ScriptStatus | ''
  myOnly: boolean
  dateRange: DateRange
  keyword: string
  page: number
  size: number
}>({
  status: '',
  myOnly: false,
  dateRange: '7d',
  keyword: '',
  page: 1,
  size: 30,
})

// debounce 关键词 300ms
const debouncedKeyword = ref('')
let kwTimer: number | undefined
watch(
  () => filters.keyword,
  (val) => {
    clearTimeout(kwTimer)
    kwTimer = window.setTimeout(() => {
      debouncedKeyword.value = val
      filters.page = 1
    }, 300)
  },
)
onBeforeUnmount(() => clearTimeout(kwTimer))

const queryParams = computed<ListScriptsQuery>(() => ({
  ...(filters.status ? { status: filters.status } : {}),
  ...(filters.myOnly && myId.value ? { creatorId: myId.value } : {}),
  ...(debouncedKeyword.value ? { keyword: debouncedKeyword.value } : {}),
  ...dateRangeToParams(filters.dateRange),
  page: filters.page,
  size: filters.size,
  sort: 'updatedAt:desc',
}))

// ===== 列表查询 =====
const {
  data: listData,
  isLoading,
  isFetching,
  isError,
  error: queryError,
} = useQuery({
  queryKey: computed(() => ['scripts', queryParams.value]),
  queryFn: () => listScripts(queryParams.value).then((r) => r.data.data),
  placeholderData: keepPreviousData,
  retry: (count, err: unknown) => {
    const status = (err as { response?: { status?: number } })?.response?.status
    if (status === 401 || status === 403) return false
    return count < 2
  },
})

const rawScripts = computed(() => listData.value?.items ?? [])
const totalItems = computed(() => listData.value?.total ?? 0)
const totalPages = computed(() => Math.ceil(totalItems.value / filters.size))

const scripts = computed(() => rawScripts.value)

function getStatus() {
  if (isLoading.value) return 'loading'
  if (isError.value) return 'error'
  if (scripts.value.length === 0) return 'empty'
  return 'success'
}

// ===== 新建脚本 Dialog =====
const newDlgOpen = ref(false)

function openNewDialog() {
  newDlgOpen.value = true
}

function onScriptCreated(scriptId: number) {
  queryClient.invalidateQueries({ queryKey: ['scripts'] })
  router.push({ name: 'script-editor', params: { id: scriptId } })
}

// ===== 删除 Dialog =====
const delDlgOpen = ref(false)
const delTarget = ref<ScriptListItemDTO | null>(null)
const delMut = useMutation({
  mutationFn: (id: number) => deleteScript(id).then((r) => r.data),
  onSuccess: () => {
    delDlgOpen.value = false
    delTarget.value = null
    queryClient.invalidateQueries({ queryKey: ['scripts'] })
  },
})

function openDelDialog(item: ScriptListItemDTO) {
  delTarget.value = item
  delDlgOpen.value = true
}

// ===== 行点击导航 =====
function onRowClick(item: ScriptListItemDTO) {
  if (item.status === 'draft' || item.status === 'conditional' || item.status === 'rejected') {
    router.push({ name: 'script-editor', params: { id: item.id } })
  } else {
    // pending_review / in_review / approved → 只读查看
    router.push({ name: 'script-view', params: { id: item.id } })
  }
}

// ===== 行操作文字 =====
function rowAction(status: ScriptStatus): string {
  if (status === 'draft') return '编辑'
  if (status === 'rejected' || status === 'conditional') return '修改'
  return '查看'
}

// ===== 创建人头像配色:按 user.id 哈希到 6 套金色系/多样性渐变 =====
const AVATAR_GRADIENTS = [
  'linear-gradient(135deg, #5856D6 0%, #8B5CF6 100%)', // 紫
  'linear-gradient(135deg, #E11D74 0%, #E89200 100%)', // 粉橙
  'linear-gradient(135deg, #A8862B 0%, #D4AF37 100%)', // 古铜金
  'linear-gradient(135deg, #D4AF37 0%, #E6C558 100%)', // 香槟金
  'linear-gradient(135deg, #E89200 0%, #FFCC00 100%)', // 橙黄
  'linear-gradient(135deg, #8B5CF6 0%, #E11D74 100%)', // 紫粉
] as const
function avatarBg(userId: number): string {
  return AVATAR_GRADIENTS[userId % AVATAR_GRADIENTS.length]
}

// ===== 时间格式化 =====
function relativeTime(iso: string): string {
  const diff = Math.floor((Date.now() - new Date(iso).getTime()) / 1000)
  if (diff < 60) return '刚刚'
  if (diff < 3600) return `${Math.floor(diff / 60)} 分钟前`
  if (diff < 86400) return `${Math.floor(diff / 3600)} 小时前`
  if (diff < 86400 * 7) return `${Math.floor(diff / 86400)} 天前`
  return new Date(iso).toLocaleDateString('zh-CN')
}

// ===== 总时长格式化 =====
function formatDuration(seconds: number): string {
  if (!seconds) return '-'
  const m = Math.floor(seconds / 60)
  const s = seconds % 60
  return m > 0 ? `${m}m${s}s` : `${s}s`
}

// ===== 错误码 =====
function errorMsg(e: unknown): string {
  const status = (e as { response?: { status?: number } })?.response?.status
  if (status === 401) return '登录已过期,请重新登录'
  if (status === 403) return '无权限访问脚本列表(需要 script:view 权限)'
  return '加载失败,请刷新重试'
}

// ===== AI 生成脚本草稿(M3 前置占位) =====
const aiGenOpen = ref(false)
/** 从外部入口(详情页"创作策略")跳转进来时的预填素材 ID */
const aiGenPrefillAssetIds = ref<string[]>([])

// 支持从素材详情页 "创作策略" tab 直接跳转并弹出 AI 生成弹窗
// 触发方式:router.push({ name: 'script', query: { ai: '1', assetIds: '123,456' } })
function handleAiQuery() {
  if (route.query.ai === '1') {
    const raw = route.query.assetIds
    const ids = typeof raw === 'string'
      ? raw.split(/[\s,，]+/).map(s => s.trim()).filter(Boolean)
      : []
    aiGenPrefillAssetIds.value = ids
    aiGenOpen.value = true
    // 清掉 query 避免刷新时反复弹窗
    router.replace({ name: 'script', query: {} })
  }
}
// keep-alive 下 onActivated 在首次挂载和后续激活时均触发，无需 onMounted 重复注册
onActivated(handleAiQuery)

// keep-alive 下页面被缓存,首次挂载后再次进入不会重新发请求。
// 这里每次激活都 invalidate 一次,确保列表反映其他页面提交的新数据(如刚创建的脚本)。
onActivated(() => {
  queryClient.invalidateQueries({ queryKey: ['scripts'] })
})

// ===== UX-02 ⌘N 快捷键 =====
useKeyboardShortcuts([
  { key: 'n', meta: true, handler: () => { if (canCreateScript.value) openNewDialog() }, description: '⌘N 新建脚本' },
])
</script>

<template>
  <div class="sp-wrap">
    <!-- ===== 顶部栏 ===== -->
    <div class="sp-topbar">
      <h1 class="sp-title">脚本库</h1>
      <div class="sp-topbar-right">
        <div class="sp-search">
          <Search :size="13" :stroke-width="1.5" class="sp-search-icon" />
          <input
            v-model="filters.keyword"
            class="sp-search-input"
            type="search"
            placeholder="搜索脚本标题…"
          />
        </div>
        <button class="btn-secondary sp-ai-gen-btn" @click="aiGenOpen = true">
          <Sparkles :size="14" :stroke-width="1.5" />
          AI 生成草稿
        </button>
        <button v-if="canCreateScript" class="btn-primary" @click="openNewDialog">
          <Plus :size="14" :stroke-width="2" />
          新建脚本
          <kbd class="btn-kbd">⌘N</kbd>
        </button>
      </div>
    </div>

    <!-- ===== 筛选行 ===== -->
    <div class="sp-filters">
      <div class="sp-chips">
        <button
          v-for="s in ALL_STATUSES"
          :key="s"
          class="chip"
          :class="{ 'chip-active': filters.status === s, [`chip-${s || 'all'}`]: true }"
          @click="filters.status = s; filters.page = 1"
        >
          {{ CHIP_LABELS[s] }}
        </button>
      </div>
      <div class="sp-filter-divider" aria-hidden="true" />
      <div class="sp-filter-right">
        <button
          class="chip chip-soft"
          :class="{ 'chip-soft-active': filters.myOnly }"
          @click="filters.myOnly = !filters.myOnly; filters.page = 1"
        >
          <IconUser :size="12" :stroke-width="1.75" />
          我的
        </button>
        <div class="sp-filter-divider" aria-hidden="true" />
        <div class="sp-date-seg" role="group" aria-label="时间范围">
          <button
            v-for="opt in DATE_RANGE_OPTS"
            :key="opt.value"
            class="sp-date-seg__item"
            :class="{ 'sp-date-seg__item--on': filters.dateRange === opt.value }"
            :aria-pressed="filters.dateRange === opt.value"
            @click="filters.dateRange = opt.value; filters.page = 1"
          >{{ opt.label }}</button>
        </div>
      </div>
    </div>

    <!-- ===== 列表区 ===== -->
    <div class="sp-table-wrap" :class="{ 'sp-table-wrap--loading': isFetching && !isLoading }">
      <!-- 表头 -->
      <div class="sp-row sp-head">
        <div>标题</div>
        <div>创建人</div>
        <div>状态</div>
        <div>版本 · 镜数</div>
        <div>更新时间</div>
        <div>操作</div>
      </div>

      <!-- 加载/错误/空态 -->
      <ListState
        v-if="getStatus() !== 'success'"
        :status="getStatus()"
        loading-component="skeleton-table"
        :skeleton-rows="8"
        :error-message="errorMsg(queryError)"
        :empty-icon="filters.status || filters.myOnly || filters.dateRange !== 'all' || filters.keyword ? SearchX : ScrollText"
        :empty-title="filters.status || filters.myOnly || filters.dateRange !== 'all' || filters.keyword ? '没有匹配的脚本' : '还没有脚本'"
        :empty-description="filters.status || filters.myOnly || filters.dateRange !== 'all' || filters.keyword ? '试试调整筛选条件或时间范围' : '创建第一个脚本，开始你的创作'"
        @retry="queryClient.invalidateQueries({ queryKey: ['scripts'] })"
      />

      <!-- 数据行 -->
      <template v-if="getStatus() === 'success'">
      <div
        v-for="item in scripts"
        :key="item.id"
        class="sp-row sp-data-row"
        @click="onRowClick(item)"
      >
        <!-- 标题 + scriptId -->
        <div class="sp-cell-title">
          <div class="sp-cell-title-name">{{ item.title }}</div>
          <div class="sp-cell-title-meta">
            {{ item.scriptId }}
            <template v-if="item.category"> · {{ item.category }}</template>
            <template v-if="item.totalDuration"> · {{ formatDuration(item.totalDuration) }}</template>
          </div>
        </div>

        <!-- 创建人 -->
        <div class="sp-cell-creator">
          <div class="sp-avatar" :style="{ background: avatarBg(item.createdBy.id) }" />
          <span>{{ item.createdBy.name }}</span>
        </div>

        <!-- 状态 badge -->
        <div>
          <StatusBadge :status="item.status" />
        </div>

        <!-- 版本 / 镜数（合并列） -->
        <div class="sp-cell-mono">
          v{{ item.currentVersion }} · {{ item.shotCount }} 镜
        </div>

        <!-- 更新时间 -->
        <div class="sp-cell-time">{{ relativeTime(item.updatedAt) }}</div>

        <!-- 操作 -->
        <TableRowActions
          :primary="{ label: rowAction(item.status), onClick: () => onRowClick(item) }"
          :ghost="item.status !== 'draft' && item.status !== 'conditional' && item.status !== 'rejected'"
          :secondary="(item.status === 'draft' || item.status === 'rejected') && canDeleteScript(item)
            ? [{ icon: Trash2, danger: true, tooltip: '删除', onClick: () => openDelDialog(item) }]
            : []"
        />
      </div>
      </template>
    </div>

    <!-- ===== 分页(常驻底部) ===== -->
    <div class="sp-pagination">
      <button
        class="sp-page-btn"
        :disabled="filters.page <= 1"
        @click="filters.page--"
      >
        <ChevronLeft :size="14" :stroke-width="1.5" />
      </button>
      <span class="sp-page-info">
        {{ filters.page }} / {{ Math.max(totalPages, 1) }} · 共 {{ totalItems }} 条
      </span>
      <button
        class="sp-page-btn"
        :disabled="filters.page >= totalPages"
        @click="filters.page++"
      >
        <ChevronRight :size="14" :stroke-width="1.5" />
      </button>
    </div>
  </div>

  <!-- ===== 新建脚本 Dialog ===== -->
  <CreateScriptDialog
    v-model:open="newDlgOpen"
    @created="onScriptCreated"
  />

  <!-- ===== 删除确认 Dialog ===== -->
  <AppDialog
    :open="delDlgOpen"
    title="删除脚本"
    size="sm"
    @update:open="delDlgOpen = $event"
  >
    <template #default>
      <p class="del-msg">
        确认删除脚本<strong>「{{ delTarget?.title }}」</strong>?此操作不可恢复。
      </p>
    </template>
    <template #footer>
      <div class="dlg-footer-btns">
        <button class="btn-secondary" :disabled="delMut.isPending.value" @click="delDlgOpen = false">
          取消
        </button>
        <button
          class="btn-danger"
          :disabled="delMut.isPending.value"
          @click="delTarget && delMut.mutate(delTarget.id)"
        >
          <Loader2 v-if="delMut.isPending.value" :size="13" :stroke-width="1.5" class="btn-spin" />
          确认删除
        </button>
      </div>
    </template>
  </AppDialog>

  <!-- ===== AI 生成脚本草稿 Dialog(M3 前置占位) ===== -->
  <AiGenerateScriptDialog v-model:open="aiGenOpen" :prefill-asset-ids="aiGenPrefillAssetIds" />
</template>

<style scoped>
/* ===== 整体布局 ===== */
.sp-wrap {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
  background: var(--c-surface);
}

/* ===== 顶部栏 ===== */
.sp-topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 20px;
  border-bottom: 1px solid var(--c-border-soft, #f0f1f3);
  flex-shrink: 0;
}

.sp-title {
  font-size: var(--fs-17);
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.015em;
  margin: 0;
}

.sp-topbar-right {
  display: flex;
  align-items: center;
  gap: var(--s-3);
}

/* 搜索框 */
.sp-search {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  padding: var(--s-2) var(--s-3);
  width: 220px;
  transition: all 0.2s;
}
.sp-search:focus-within {
  border-color: var(--c-primary);
  box-shadow: var(--sh-focus);
  background: var(--c-surface);
}
.sp-search-icon {
  color: var(--c-text-3);
  flex-shrink: 0;
}
.sp-search-input {
  border: none;
  background: transparent;
  outline: none;
  font-size: var(--fs-13);
  color: var(--c-text);
  flex: 1;
  min-width: 0;
}
.sp-search-input::placeholder {
  color: var(--c-text-3);
}

/* 新建按钮 + kbd hint */
.btn-primary {
  display: inline-flex;
  align-items: center;
  gap: var(--s-2);
  height: 32px;
  padding: 0 var(--s-4);
  background: var(--c-primary);
  color: #fff;
  border: none;
  border-radius: var(--r-md);
  font-size: var(--fs-13);
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s;
  white-space: nowrap;
}
.btn-primary:hover:not(:disabled) {
  background: var(--c-primary-hover);
  box-shadow: var(--sh-primary-glow);
  transform: translateY(-1px);
}
.btn-primary:active { transform: translateY(0); }
.btn-primary:disabled { background: var(--c-text-3); cursor: not-allowed; box-shadow: none; transform: none; }

.btn-secondary {
  display: inline-flex;
  align-items: center;
  gap: var(--s-2);
  height: 32px;
  padding: 0 var(--s-4);
  background: var(--c-surface);
  color: var(--c-text);
  border: 1px solid var(--c-border-2);
  border-radius: var(--r-md);
  font-size: var(--fs-13);
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s;
}
.btn-secondary:hover:not(:disabled) {
  background: var(--c-surface-2);
  border-color: var(--c-primary);
  color: var(--c-primary);
}
.btn-secondary:disabled { opacity: 0.5; cursor: not-allowed; }

.btn-danger {
  display: inline-flex;
  align-items: center;
  gap: var(--s-2);
  height: 32px;
  padding: 0 var(--s-4);
  background: var(--c-danger);
  color: #fff;
  border: none;
  border-radius: var(--r-md);
  font-size: var(--fs-13);
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s;
}
.btn-danger:hover:not(:disabled) {
  opacity: 0.9;
  transform: translateY(-1px);
}
.btn-danger:disabled { opacity: 0.5; cursor: not-allowed; transform: none; }

.btn-kbd {
  font-size: var(--fs-11);
  font-family: var(--font-mono, 'SF Mono', Consolas, monospace);
  color: rgba(255, 255, 255, 0.7);
  background: rgba(255, 255, 255, 0.15);
  border-radius: 3px;
  padding: 1px 4px;
  margin-left: var(--s-1);
}

/* ===== 筛选行 ===== */
.sp-filters {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 20px;
  border-bottom: 1px solid var(--c-border-soft, #f0f1f3);
  flex-shrink: 0;
  gap: var(--s-3);
  overflow-x: auto;
}

.sp-chips {
  display: flex;
  gap: 6px;
  flex-wrap: nowrap;
}
.sp-filter-right {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

/* 日期范围分段控件 */
.sp-date-seg {
  display: inline-flex;
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  overflow: hidden;
}
.sp-date-seg__item {
  height: 28px;
  padding: 0 var(--s-2);
  border: none;
  border-right: 1px solid var(--c-border);
  background: var(--c-surface);
  color: var(--c-text-2);
  font-size: var(--fs-12);
  cursor: pointer;
  transition: background var(--dur-fast), color var(--dur-fast);
  font-family: inherit;
  white-space: nowrap;
}
.sp-date-seg__item:last-child { border-right: none; }
.sp-date-seg__item:hover { background: var(--c-surface-2); color: var(--c-text); }
.sp-date-seg__item--on {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-weight: 500;
}

.sp-filter-divider {
  width: 1px;
  height: 16px;
  background: var(--c-border);
  flex-shrink: 0;
  align-self: center;
}

.chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 26px;
  padding: 0 12px;
  border: 1px solid transparent;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 500;
  color: var(--c-text-2);
  background: transparent;
  cursor: pointer;
  white-space: nowrap;
  transition: all 0.12s;
  font-family: inherit;
}
.chip:hover {
  background: var(--c-surface-2);
  color: var(--c-text);
}
.chip-active {
  background: var(--c-primary-bg);
  border-color: color-mix(in srgb, var(--c-primary) 35%, transparent);
  color: var(--c-primary);
  font-weight: 600;
}
.chip-active:hover {
  background: var(--c-primary-bg);
}

/* 非激活态的语义色提示：和原型截图一致 */
.chip-approved:not(.chip-active)   { color: var(--c-success); }
.chip-rejected:not(.chip-active)   { color: var(--c-danger);  }
.chip-conditional:not(.chip-active){ color: var(--c-warning); }

/* 快捷态(我的 / 本周): 中性灰描边胶囊 */
.chip-soft {
  border-color: var(--c-border);
  background: var(--c-surface);
  color: var(--c-text-3);
}
.chip-soft:hover {
  border-color: var(--c-border-2);
  color: var(--c-text);
  background: var(--c-surface);
}
.chip-soft-active {
  border-color: var(--c-primary);
  background: var(--c-primary-bg);
  color: var(--c-primary);
}

/* ===== 表格区 ===== */
.sp-table-wrap {
  flex: 1;
  overflow-y: auto;
  min-height: 0;
  position: relative;
  transition: opacity 0.15s ease;
}
.sp-table-wrap--loading {
  opacity: 0.5;
  pointer-events: none;
}

/* 6 列:title | creator | status | version·shots | updatedAt | action */
.sp-row {
  display: grid;
  grid-template-columns: 1fr 110px 100px 96px 100px 80px;
  gap: var(--s-3);
  padding: 14px 20px;
  align-items: center;
  border-bottom: 1px solid var(--c-border-soft, #f0f1f3);
}

.sp-head {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-weight: 600;
  letter-spacing: 0.04em;
  text-transform: uppercase;
  position: sticky;
  top: 0;
  z-index: 1;
  padding: 10px var(--s-5);
  border-bottom: 1px solid var(--c-border);
  backdrop-filter: blur(12px);
  background: color-mix(in srgb, var(--c-surface) 85%, transparent);
}

.sp-data-row {
  font-size: var(--fs-13);
  cursor: pointer;
  transition: background var(--dur-fast);
  position: relative;
}
.sp-data-row::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 2px;
  background: var(--c-primary);
  opacity: 0;
  transition: opacity var(--dur-fast);
}
.sp-data-row:hover {
  background: color-mix(in srgb, var(--c-primary) 3%, var(--c-surface));
}
.sp-data-row:hover::before {
  opacity: 1;
}


/* 单元格 */
.sp-cell-title { min-width: 0; }
.sp-cell-title-name {
  font-weight: 500;
  color: var(--c-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  letter-spacing: -0.005em;
}
.sp-cell-title-meta {
  font-size: 11px;
  color: var(--c-text-3);
  margin-top: 4px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-family: var(--font-mono, 'SF Mono', Consolas, monospace);
}

.sp-cell-creator {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: var(--fs-13);
  color: var(--c-text);
  min-width: 0;
  white-space: nowrap;
}
.sp-avatar {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  flex-shrink: 0;
  box-shadow: inset 0 0 0 1px rgba(0, 0, 0, 0.06);
}

.sp-cell-mono {
  font-size: var(--fs-12);
  color: var(--c-text-2);
  font-variant-numeric: tabular-nums;
}
.sp-cell-time {
  font-size: var(--fs-12);
  color: var(--c-text-3);
}

/* ===== 错误状态 ===== */
.sp-error-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--s-3);
  padding: var(--s-8);
  color: var(--c-text-3);
  text-align: center;
  background: color-mix(in srgb, var(--c-danger) 4%, transparent);
  border-radius: var(--r-lg);
  margin: var(--s-4);
}
.sp-error-icon { color: var(--c-danger); }
.sp-error-msg  { font-size: var(--fs-14); color: var(--c-text-2); }

/* ===== 分页 ===== */
.sp-pagination {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  padding: var(--s-3) var(--s-4);
  border-top: 1px solid var(--c-border);
  background: var(--c-surface);
  flex-shrink: 0;
  position: sticky;
  bottom: 0;
  z-index: 2;
}
.sp-page-info { font-size: 13px; color: var(--c-text-2); min-width: 60px; text-align: center; }
.sp-page-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  background: var(--c-surface);
  color: var(--c-text-2);
  cursor: pointer;
  transition: background 0.12s ease;
}
.sp-page-btn:hover:not(:disabled) { background: var(--c-surface-2); }
.sp-page-btn:disabled { opacity: 0.4; cursor: not-allowed; }

/* ===== 新建 Dialog 内容 ===== */
.new-form {
  display: grid;
  gap: var(--s-5);
}
.new-form-section { display: grid; gap: var(--s-3); }
.new-form-label {
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-text-2);
}

.new-templates {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--s-3);
}

.tpl-card {
  display: grid;
  gap: 4px;
  padding: var(--s-4) var(--s-5);
  border: 1.5px solid var(--c-border);
  border-radius: var(--r-md);
  background: var(--c-surface);
  cursor: pointer;
  text-align: left;
  transition: all 0.2s;
}
.tpl-card:hover { border-color: var(--c-primary); background: var(--c-primary-bg); }
.tpl-card-active {
  border-color: var(--c-primary);
  background: var(--c-primary-bg);
  box-shadow: var(--sh-focus);
}
.tpl-card-title {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
}
.tpl-card-active .tpl-card-title { color: var(--c-primary); }
.tpl-card-desc {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  line-height: 1.4;
}

.new-error {
  font-size: var(--fs-12);
  color: var(--c-danger);
  background: rgba(217, 59, 48, 0.06);
  border-radius: var(--r-sm);
  padding: var(--s-2) var(--s-3);
}

/* ===== 删除 Dialog ===== */
.del-msg {
  font-size: var(--fs-14);
  color: var(--c-text-2);
  line-height: 1.6;
}
.del-msg strong { color: var(--c-text); }

/* ===== Dialog footer 公共 ===== */
.dlg-footer-btns {
  display: flex;
  justify-content: flex-end;
  gap: var(--s-3);
}

.btn-spin {
  animation: spin 0.8s linear infinite;
}
</style>
