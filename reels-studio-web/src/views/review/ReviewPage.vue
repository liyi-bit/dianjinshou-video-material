<script setup lang="ts">
/**
 * 审核列表页 · TASK-M2-008
 *
 * 契约:collab/api-contracts/review.http(stable 2026-04-11)
 * 设计系统参考:collab/design-system/DESIGN.md
 * BE handoff:TASK-M2-007 BE 实装闭环
 *
 * 功能:
 *   - 状态 chip 筛选:全部/待审核/审核中/已通过/有条件/需修改
 *   - scope toggle:全部 / 我提交的 / 我审的
 *   - 类型筛选:全部 / 脚本 / 成片
 *   - 紧急度 badge 展示
 *   - 行点击 → /review/:id
 *   - 分页
 */
import { computed, onActivated, onBeforeUnmount, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useQuery, useQueryClient, keepPreviousData } from '@tanstack/vue-query'
import {
  Search,
  ChevronLeft,
  ChevronRight,
  MessageSquare,
  ClipboardCheck,
  FileText,
  Film,
  SearchX,
} from 'lucide-vue-next'
import { listReviews } from '@/api/review'
import type { BackendError } from '@/api/http'
import type { ReviewStatus, ReviewTargetType, ListReviewsQuery } from '@/types/review'
import { STATUS_LABELS } from '@/types/review'
import StatusBadge from '@/components/common/StatusBadge.vue'
import ListState from '@/components/common/ListState.vue'
import TableRowActions from '@/components/common/TableRowActions.vue'
import { useScrollRestore } from '@/composables/useScrollRestore'

defineOptions({ name: 'ReviewPage' })
useScrollRestore()

const router = useRouter()

// ===== 筛选状态 =====
type StatusFilter = ReviewStatus | ''
type ScopeFilter = '' | 'mine_submitted' | 'mine_assigned'

const ALL_STATUSES: StatusFilter[] = [
  '',
  'pending',
  'in_review',
  'approved',
  'conditional',
  'rejected',
]
const CHIP_LABELS: Record<string, string> = { '': '全部', ...STATUS_LABELS }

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
  status: StatusFilter
  scope: ScopeFilter
  type: ReviewTargetType
  dateRange: DateRange
  page: number
}>({ status: 'pending', scope: '', type: 'script', dateRange: '7d', page: 1 })

let debounceTimer: ReturnType<typeof setTimeout> | null = null
const keyword = ref('')
const debouncedKeyword = ref('')

function onKeyword(val: string | number) {
  keyword.value = String(val)
  if (debounceTimer) clearTimeout(debounceTimer)
  debounceTimer = setTimeout(() => {
    debouncedKeyword.value = keyword.value
    filters.page = 1
  }, 300)
}
onBeforeUnmount(() => { if (debounceTimer) clearTimeout(debounceTimer) })

function setStatus(s: StatusFilter) { filters.status = s; filters.page = 1 }
function setScope(s: ScopeFilter)   { filters.scope  = s; filters.page = 1 }
function setType(t: ReviewTargetType) { filters.type = t; filters.page = 1 }

// ===== 查询 =====
const queryParams = computed<ListReviewsQuery & { keyword?: string }>(() => ({
  ...(filters.status ? { status: filters.status } : {}),
  ...(filters.scope  ? { scope:  filters.scope  } : {}),
  type: filters.type,
  ...(debouncedKeyword.value ? { keyword: debouncedKeyword.value } : {}),
  ...dateRangeToParams(filters.dateRange),
  page: filters.page,
  size: 20,
  sort: 'createdAt:desc',
}))

const queryClient = useQueryClient()

const { data, isLoading, isFetching, isError, error } = useQuery({
  queryKey: computed(() => ['reviews', queryParams.value]),
  queryFn:  () => listReviews(queryParams.value).then((r) => r.data),
  placeholderData: keepPreviousData,
  staleTime: 30_000,
  retry: (count, err) => {
    const code = (err as BackendError).code
    if (code === 401002 || code === 403001 || code === 403003) return false
    return count < 1
  },
})

// keep-alive 缓存下页面不会重新挂载,每次进入 invalidate 一次保证看到其他页面提交的新数据
onActivated(() => {
  queryClient.invalidateQueries({ queryKey: ['reviews'] })
})

const listErrorText = computed(() => {
  const code = (error.value as BackendError | null)?.code
  if (code === 403001) return '当前角色无权限查看审核列表'
  if (code === 403003) return '工作区未初始化，请联系管理员'
  return '加载失败，请刷新重试'
})

const items      = computed(() => data.value?.data?.items ?? [])
const total      = computed(() => data.value?.data?.total ?? 0)
const totalPages = computed(() => Math.ceil(total.value / 20) || 1)

function getStatus() {
  if (isLoading.value) return 'loading'
  if (isError.value) return 'error'
  if (items.value.length === 0) return 'empty'
  return 'success'
}

// ===== 导航 =====
/** 操作列：去审核 / 继续审核 / 查看审核 → 审核详情页 */
function goReview(id: number) { router.push(`/review/${id}`) }

function openDetail(id: number) { goReview(id) }

/** 操作列：查看脚本 → 只读脚本查看页（仅 script 类型） */
function goViewScript(targetId: number) {
  router.push({ name: 'script-view', params: { id: targetId } })
}

/** 操作列主按钮文字 */
function primaryActionLabel(status: string): string {
  if (status === 'pending')   return '去审核'
  if (status === 'in_review') return '继续审核'
  return '查看审核'
}

// ===== 工具 =====
function relativeTime(iso: string): string {
  const diff = Date.now() - new Date(iso).getTime()
  const m = Math.floor(diff / 60000)
  if (m < 1) return '刚刚'
  if (m < 60) return `${m} 分钟前`
  const h = Math.floor(m / 60)
  if (h < 24) return `${h} 小时前`
  return `${Math.floor(h / 24)} 天前`
}
</script>

<template>
  <div class="rv-page">
    <!-- 顶部栏 -->
    <div class="rv-topbar">
      <h1 class="rv-title">审核</h1>
      <div class="rv-topbar-right">
        <div class="rv-search">
          <Search :size="13" :stroke-width="1.5" class="rv-search-icon" />
          <input
            class="rv-search-input"
            type="search"
            placeholder="搜索标题…"
            :value="keyword"
            @input="onKeyword(($event.target as HTMLInputElement).value)"
          />
        </div>
      </div>
    </div>

    <!-- 一级 Tab：脚本 / 成片 -->
    <div class="rv-tabs" role="tablist">
      <button
        class="rv-tab"
        :class="{ 'rv-tab--on': filters.type === 'script' }"
        role="tab"
        :aria-selected="filters.type === 'script'"
        @click="setType('script')"
      >
        <FileText :size="15" :stroke-width="1.5" />
        <span>脚本审核</span>
      </button>
      <button
        class="rv-tab"
        :class="{ 'rv-tab--on': filters.type === 'final' }"
        role="tab"
        :aria-selected="filters.type === 'final'"
        @click="setType('final')"
      >
        <Film :size="15" :stroke-width="1.5" />
        <span>成片审核</span>
      </button>
    </div>

    <!-- 筛选行 -->
    <div class="rv-filters">
      <div class="rv-chips">
        <button
          v-for="s in ALL_STATUSES"
          :key="s"
          class="chip"
          :class="{
            'chip-active': filters.status === s,
            'chip-approved': s === 'approved',
            'chip-rejected': s === 'rejected',
            'chip-conditional': s === 'conditional',
          }"
          @click="setStatus(s)"
        >{{ CHIP_LABELS[s] }}</button>
      </div>
      <div class="rv-filter-right">
        <div class="rv-seg" role="group" aria-label="范围筛选">
          <button class="rv-seg__item" :class="{ 'rv-seg__item--on': filters.scope === '' }"               :aria-pressed="filters.scope === ''"               @click="setScope('')">全部</button>
          <button class="rv-seg__item" :class="{ 'rv-seg__item--on': filters.scope === 'mine_submitted' }" :aria-pressed="filters.scope === 'mine_submitted'" @click="setScope('mine_submitted')">我提交的</button>
          <button class="rv-seg__item" :class="{ 'rv-seg__item--on': filters.scope === 'mine_assigned' }"  :aria-pressed="filters.scope === 'mine_assigned'"  @click="setScope('mine_assigned')">我审的</button>
        </div>
        <div class="rv-filter-divider" aria-hidden="true" />
        <div class="rv-date-seg" role="group" aria-label="时间范围">
          <button
            v-for="opt in DATE_RANGE_OPTS"
            :key="opt.value"
            class="rv-date-seg__item"
            :class="{ 'rv-date-seg__item--on': filters.dateRange === opt.value }"
            :aria-pressed="filters.dateRange === opt.value"
            @click="filters.dateRange = opt.value; filters.page = 1"
          >{{ opt.label }}</button>
        </div>
      </div>
    </div>

    <!-- 内容 -->
    <div class="rv-body" :class="{ 'rv-body--loading': isFetching && !isLoading }">
      <ListState
        v-if="getStatus() !== 'success'"
        :status="getStatus()"
        loading-component="skeleton-table"
        :skeleton-rows="8"
        :error-message="listErrorText"
        :empty-icon="filters.status || keyword || filters.scope || filters.dateRange !== 'all' ? SearchX : ClipboardCheck"
        :empty-title="filters.status || keyword || filters.scope || filters.dateRange !== 'all' ? '没有匹配的审核' : '暂无审核任务'"
        :empty-description="filters.status || keyword || filters.scope || filters.dateRange !== 'all' ? '试试切换状态筛选或时间范围' : '当有脚本或成片提交审核时，会出现在这里'"
        @retry="queryClient.invalidateQueries({ queryKey: ['reviews'] })"
      />

      <template v-if="getStatus() === 'success'">
        <div class="rv-list">
          <!-- 表头 -->
          <div class="rv-row rv-row--head">
            <span class="col-title">标题 / 编号</span>
            <span class="col-version">版本</span>
            <span class="col-person">提交人</span>
            <span class="col-person">审核人</span>
            <span class="col-status">状态</span>
            <span class="col-cmts">批注</span>
            <span class="col-time">更新</span>
            <span class="col-actions">操作</span>
          </div>

          <!-- 数据行 -->
          <div
            v-for="item in items"
            :key="item.id"
            class="rv-row rv-row--data"
            :class="`rv-row--urg-${item.urgency}`"
            @click="openDetail(item.id)"
          >
            <div class="col-title">
              <span class="row-t">{{ item.targetTitle }}</span>
              <span class="row-id">{{ item.reviewId }}</span>
            </div>
            <div class="col-version version-cell">{{ item.targetVersion ?? '—' }}</div>
            <div class="col-person person-cell">{{ item.submitterName }}</div>
            <div class="col-person person-cell">{{ item.reviewerName ?? '—' }}</div>
            <div class="col-status">
              <StatusBadge :status="item.status" />
            </div>
            <div class="col-cmts cmts-cell">
              <MessageSquare :size="13" :stroke-width="1.5" style="flex-shrink:0" />
              <span>{{ item.resolvedComments }}/{{ item.totalComments }}</span>
            </div>
            <div class="col-time time-cell">{{ relativeTime(item.updatedAt) }}</div>
            <div class="col-actions" @click.stop>
              <TableRowActions
                :primary="{ label: primaryActionLabel(item.status), onClick: () => goReview(item.id) }"
                :secondary="item.targetType === 'script'
                  ? [{ icon: FileText, tooltip: '查看脚本', onClick: () => goViewScript(item.targetId) }]
                  : []"
              />
            </div>
          </div>
        </div>

      </template>
    </div>

    <!-- 分页条 — 固定底部，始终可见 -->
    <div class="rv-pagination">
      <button class="pg-btn" :disabled="filters.page <= 1" @click="filters.page--">
        <ChevronLeft :size="16" :stroke-width="1.5" />
      </button>
      <span class="pg-info">{{ filters.page }} / {{ Math.max(totalPages, 1) }} · 共 {{ total }} 条</span>
      <button class="pg-btn" :disabled="filters.page >= totalPages" @click="filters.page++">
        <ChevronRight :size="16" :stroke-width="1.5" />
      </button>
    </div>
  </div>
</template>

<style scoped>
.rv-page {
  display: flex;
  flex-direction: column;
  height: 100%;
  overflow: hidden;
  background: var(--c-surface);
}

/* ===== 顶部栏 ===== */
.rv-topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 20px;
  border-bottom: 1px solid var(--c-border-soft, #f0f1f3);
  background: var(--c-surface);
  flex-shrink: 0;
}
.rv-title {
  font-size: var(--fs-17);
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.015em;
  margin: 0;
}
.rv-topbar-right { display: flex; align-items: center; gap: var(--s-3); }
.rv-search {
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
.rv-search:focus-within {
  border-color: var(--c-primary);
  box-shadow: var(--sh-focus);
  background: var(--c-surface);
}
.rv-search-icon { color: var(--c-text-3); flex-shrink: 0; }
.rv-search-input {
  border: none;
  background: transparent;
  outline: none;
  font-size: var(--fs-13);
  color: var(--c-text);
  flex: 1;
  min-width: 0;
}
.rv-search-input::placeholder { color: var(--c-text-3); }

/* ===== 一级 Tab（脚本 / 成片） ===== */
.rv-tabs {
  display: flex;
  gap: var(--s-1);
  padding: 0 20px;
  border-bottom: 1px solid var(--c-border-soft, #f0f1f3);
  background: var(--c-surface);
  flex-shrink: 0;
}
.rv-tab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 10px 12px;
  font-size: 13px;
  font-weight: 500;
  color: var(--c-text-3);
  background: transparent;
  border: none;
  border-bottom: 2px solid transparent;
  cursor: pointer;
  transition: color 0.14s ease, border-color 0.14s ease;
  margin-bottom: -1px;
}
.rv-tab:hover { color: var(--c-text-2); }
.rv-tab--on {
  color: var(--c-primary);
  border-bottom-color: var(--c-primary);
}

/* ===== 筛选行 ===== */
.rv-filters {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 20px;
  border-bottom: 1px solid var(--c-border-soft, #f0f1f3);
  background: var(--c-surface);
  flex-shrink: 0;
  gap: var(--s-3);
  overflow-x: auto;
}
.rv-chips { display: flex; gap: 6px; flex-wrap: nowrap; }
.rv-filter-right { display: flex; align-items: center; gap: 6px; flex-shrink: 0; }

.rv-filter-divider {
  width: 1px;
  height: 16px;
  background: var(--c-border);
  flex-shrink: 0;
  align-self: center;
}

.rv-date-seg {
  display: inline-flex;
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  overflow: hidden;
}
.rv-date-seg__item {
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
.rv-date-seg__item:last-child { border-right: none; }
.rv-date-seg__item:hover { background: var(--c-surface-2); color: var(--c-text); }
.rv-date-seg__item--on {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-weight: 500;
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
.chip:hover { background: var(--c-surface-2); color: var(--c-text); }
.chip-active {
  background: var(--c-primary-bg);
  border-color: color-mix(in srgb, var(--c-primary) 35%, transparent);
  color: var(--c-primary);
  font-weight: 600;
}
.chip-active:hover { background: var(--c-primary-bg); }

.chip-approved:not(.chip-active)    { color: var(--c-success); }
.chip-rejected:not(.chip-active)    { color: var(--c-danger);  }
.chip-conditional:not(.chip-active) { color: var(--c-warning); }

/* ===== 状态（错误） ===== */
.rv-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  min-height: 320px;
  height: 100%;
  color: var(--c-text-3);
  font-size: 14px;
}

/* ===== 内容区 ===== */
.rv-body {
  flex: 1;
  overflow-y: auto;
  background: var(--c-surface);
  transition: opacity 0.15s ease;
}
.rv-body--loading {
  opacity: 0.5;
  pointer-events: none;
}

/* ===== 列表 ===== */
.rv-list { background: var(--c-surface); }

.rv-row {
  display: grid;
  grid-template-columns: 1fr 72px 96px 96px 84px 72px 72px 100px;
  gap: var(--s-3);
  align-items: center;
  padding: 0 20px;
}

.version-cell {
  font-size: 12px;
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.rv-row--head {
  padding-top: 10px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--c-border);
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-text-3);
  letter-spacing: 0.04em;
  text-transform: uppercase;
  position: sticky;
  top: 0;
  z-index: 1;
  backdrop-filter: blur(12px);
  background: color-mix(in srgb, var(--c-surface) 85%, transparent);
}

.rv-row--data {
  padding-top: 14px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--c-border-soft);
  cursor: pointer;
  transition: background var(--dur-fast);
  position: relative;
}
.rv-row--data::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 3px;
  opacity: 0;
  transition: opacity var(--dur-fast);
}
.rv-row--urg-high::before   { background: var(--c-danger);  opacity: 1; }
.rv-row--urg-normal::before { opacity: 0; }
.rv-row--urg-low::before    { background: var(--c-text-3); opacity: 1; }
.rv-row--data:hover {
  background: color-mix(in srgb, var(--c-primary) 3%, var(--c-surface));
}

/* 列 */
.col-title {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}
.row-t {
  font-size: 14px;
  font-weight: 500;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.row-id {
  font-size: 11px;
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
}

.person-cell {
  font-size: 13px;
  color: var(--c-text-2);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.cmts-cell {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
}

.time-cell {
  font-size: 12px;
  color: var(--c-text-3);
  white-space: nowrap;
}

/* ===== 操作列 ===== */
.col-actions { display: flex; }

/* ===== 分页 ===== */
.rv-pagination {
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
.pg-btn {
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
.pg-btn:hover:not(:disabled) { background: var(--c-surface-2); }
.pg-btn:disabled { opacity: .4; cursor: not-allowed; }
.pg-info { font-size: 13px; color: var(--c-text-2); min-width: 60px; text-align: center; }

/* Segmented control — scope 切换 */
.rv-seg {
  display: inline-flex;
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  overflow: hidden;
  background: var(--c-surface-2);
}
.rv-seg__item {
  height: 26px;
  padding: 0 10px;
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-text-3);
  background: transparent;
  border: none;
  cursor: pointer;
  transition: all var(--dur-fast);
  font-family: inherit;
  white-space: nowrap;
}
.rv-seg__item + .rv-seg__item {
  border-left: 1px solid var(--c-border);
}
.rv-seg__item:hover {
  color: var(--c-text);
  background: var(--c-surface);
}
.rv-seg__item--on {
  background: var(--c-surface);
  color: var(--c-primary);
  font-weight: 600;
  box-shadow: var(--sh-1);
}
</style>
