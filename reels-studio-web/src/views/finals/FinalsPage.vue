<script setup lang="ts">
/**
 * FinalsPage · 成品管理页 · TASK-M2-011
 * 原型图 P17 · 契约:collab/api-contracts/finals.http(stable · 2026-04-12)
 *
 * 功能:
 *   ✅ 成品列表(分页 + 状态筛选 + 关键词搜索)
 *   ✅ 创建成品 dialog
 *   ✅ 提交审核(复用 SubmitReviewDialog · targetType='final')
 *   ✅ 删除(draft / rejected · 二次确认)
 *   ✅ 跳转审核详情页
 */
import { ref, computed, watch, onActivated } from 'vue'
import { useRouter } from 'vue-router'
import { useQuery, useMutation, useQueryClient } from '@tanstack/vue-query'
import {
  Upload,
  Search,
  Trash2,
  Film,
  ChevronLeft,
  ChevronRight,
  SearchX,
  Star,
} from 'lucide-vue-next'

import StatusBadge from '@/components/common/StatusBadge.vue'
import ListState from '@/components/common/ListState.vue'
import TableRowActions from '@/components/common/TableRowActions.vue'
import AppDialog from '@/components/primitives/AppDialog.vue'
import SubmitReviewDialog from '@/views/review/SubmitReviewDialog.vue'
import CreateFinalsDialog from './CreateFinalsDialog.vue'
import { listFinals, deleteFinals, type FinalsStatus, type FinalsListItemDTO } from '@/api/finals'
import type { BackendError } from '@/api/http'
import dayjs from 'dayjs'
import { useScrollRestore } from '@/composables/useScrollRestore'
import { useRole } from '@/composables/useRole'

defineOptions({ name: 'FinalsPage' })
useScrollRestore()
const { canUploadFinal, canDeleteFinal } = useRole()

const router = useRouter()
const queryClient = useQueryClient()

// ── Filters ──────────────────────────────────────────────────────────────────
type FilterTab = 'all' | FinalsStatus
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

const activeTab  = ref<FilterTab>('all')
const keyword    = ref('')
const page       = ref(1)
const dateRange  = ref<DateRange>('7d')

watch([activeTab, keyword, dateRange], () => { page.value = 1 })

// ── Query ─────────────────────────────────────────────────────────────────────
const { data: listData, isLoading, isFetching, isError, error: listError } = useQuery({
  queryKey: ['finals', activeTab, keyword, page, dateRange] as const,
  queryFn: () =>
    listFinals({
      status: activeTab.value === 'all' ? undefined : activeTab.value,
      keyword: keyword.value || undefined,
      ...dateRangeToParams(dateRange.value),
      page: page.value,
      size: 30,
      sort: 'updatedAt:desc',
    }).then((r) => r.data.data),
  staleTime: 30_000,
  retry: (count, err) => {
    const code = (err as BackendError).code
    if (code === 401002 || code === 403001 || code === 403003) return false
    return count < 1
  },
})

// keep-alive 缓存下页面不会重新挂载,每次进入 invalidate 一次保证看到其他页面提交的新数据
onActivated(() => {
  queryClient.invalidateQueries({ queryKey: ['finals'] })
})

const listErrorText = computed(() => {
  const code = (listError.value as BackendError | null)?.code
  if (code === 403001) return '当前角色无权限查看成品列表'
  if (code === 403003) return '工作区未初始化，请联系管理员'
  return '加载失败，请刷新重试'
})

const items  = computed<FinalsListItemDTO[]>(() => listData.value?.items ?? [])
const total  = computed(() => listData.value?.total ?? 0)
const totalPages = computed(() => Math.ceil(total.value / 30))

function getStatus() {
  if (isLoading.value) return 'loading'
  if (isError.value) return 'error'
  if (items.value.length === 0) return 'empty'
  return 'success'
}

// ── Tab counts (just labels, actual counts from API total) ───────────────────
const TABS: { key: FilterTab; label: string }[] = [
  { key: 'all',            label: '全部' },
  { key: 'draft',          label: '草稿' },
  { key: 'pending_review', label: '待审核' },
  { key: 'in_review',      label: '审核中' },
  { key: 'approved',       label: '已通过' },
  { key: 'rejected',       label: '已退回' },
]

function formatDuration(secs: number | null): string {
  if (secs == null) return '—'
  const m = Math.floor(secs / 60)
  const s = secs % 60
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`
}

function formatDate(iso: string) {
  return dayjs(iso).format('MM-DD HH:mm')
}

// ── Create dialog ─────────────────────────────────────────────────────────────
const showCreate = ref(false)

function onCreated() {
  queryClient.invalidateQueries({ queryKey: ['finals'] })
}

// ── Submit review ─────────────────────────────────────────────────────────────
const submitTarget = ref<FinalsListItemDTO | null>(null)
const showSubmit   = ref(false)

function openSubmitReview(item: FinalsListItemDTO) {
  submitTarget.value = item
  showSubmit.value   = true
}

function onSubmitSuccess() {
  showSubmit.value = false
  queryClient.invalidateQueries({ queryKey: ['finals'] })
}

// ── Delete ────────────────────────────────────────────────────────────────────
const deleteTarget  = ref<FinalsListItemDTO | null>(null)
const showDelDialog = ref(false)

function openDelete(item: FinalsListItemDTO) {
  deleteTarget.value  = item
  showDelDialog.value = true
}

const { mutate: doDelete, isPending: isDeleting } = useMutation({
  mutationFn: (id: number) => deleteFinals(id).then(() => null),
  onSuccess: () => {
    showDelDialog.value = false
    deleteTarget.value  = null
    queryClient.invalidateQueries({ queryKey: ['finals'] })
  },
})

// ── Navigate to review ────────────────────────────────────────────────────────
function goReview(reviewId: number | null) {
  if (!reviewId) return
  router.push({ name: 'review-detail', params: { id: reviewId }, query: { from: 'finals' } })
}
</script>

<template>
  <div class="fp-shell">
    <!-- ── Top bar ──────────────────────────────────────────────────────────── -->
    <div class="fp-topbar">
      <h1 class="fp-title">成品库</h1>
      <div class="fp-topbar-right">
        <!-- 搜索 -->
        <div class="fp-search-wrap">
          <Search :size="14" :stroke-width="1.5" class="fp-search-icon" />
          <input
            v-model="keyword"
            class="fp-search-input"
            placeholder="搜索成品…"
          />
        </div>
        <!-- 上传成片 -->
        <button v-if="canUploadFinal" class="btn-primary fp-upload-btn" @click="showCreate = true">
          <Upload :size="14" :stroke-width="1.5" />
          上传成片
        </button>
      </div>
    </div>

    <!-- ── Filter chips + 时间范围 ───────────────────────────────────────────── -->
    <div class="fp-filter-bar">
      <div class="fp-tabs">
        <button
          v-for="tab in TABS"
          :key="tab.key"
          class="fp-tab"
          :data-key="tab.key"
          :class="{ 'fp-tab--active': activeTab === tab.key }"
          @click="activeTab = tab.key"
        >
          {{ tab.label }}
        </button>
      </div>
      <div class="fp-filter-divider" aria-hidden="true" />
      <div class="fp-date-seg" role="group" aria-label="时间范围">
        <button
          v-for="opt in DATE_RANGE_OPTS"
          :key="opt.value"
          class="fp-date-seg__item"
          :class="{ 'fp-date-seg__item--on': dateRange === opt.value }"
          :aria-pressed="dateRange === opt.value"
          @click="dateRange = opt.value"
        >{{ opt.label }}</button>
      </div>
    </div>

    <!-- ── List ─────────────────────────────────────────────────────────────── -->
    <div class="fp-list-wrap" :class="{ 'fp-list-wrap--loading': isFetching && !isLoading }">
      <ListState
        v-if="getStatus() !== 'success'"
        :status="getStatus()"
        loading-component="skeleton-table"
        :skeleton-rows="8"
        :error-message="listErrorText"
        :empty-icon="activeTab !== 'all' || dateRange !== 'all' ? SearchX : Film"
        :empty-title="activeTab !== 'all' || dateRange !== 'all' ? '当前筛选下暂无成品' : '还没有成品'"
        :empty-description="activeTab !== 'all' || dateRange !== 'all' ? '试试切换分类或时间范围' : '上传视频，关联脚本，提交审核'"
        @retry="queryClient.invalidateQueries({ queryKey: ['finals'] })"
      />

      <!-- 表格 -->
      <template v-if="getStatus() === 'success'">
        <!-- Header(原型 P17 顺序:封面/标题/来源脚本/版本/状态/发布平台/操作) -->
        <div class="fp-table-head">
          <div class="fp-col fp-col-cover">封面</div>
          <div class="fp-col fp-col-title">标题</div>
          <div class="fp-col fp-col-script">来源脚本</div>
          <div class="fp-col fp-col-version">版本</div>
          <div class="fp-col fp-col-status">状态</div>
          <div class="fp-col fp-col-score">评分</div>
          <div class="fp-col fp-col-platforms">发布平台</div>
          <div class="fp-col fp-col-actions">操作</div>
        </div>

        <!-- Rows -->
        <div
          v-for="item in items"
          :key="item.id"
          class="fp-table-row"
        >
          <!-- 封面 -->
          <div class="fp-col fp-col-cover">
            <div class="fp-cover">
              <img v-if="item.coverUrl" :src="item.coverUrl" alt="" class="fp-cover-img" />
              <Film v-else :size="20" :stroke-width="1" class="fp-cover-placeholder" />
            </div>
          </div>

          <!-- 标题 -->
          <div class="fp-col fp-col-title">
            <button
              class="fp-title-main fp-title-link"
              @click="router.push({ name: 'finals-detail', params: { id: item.id } })"
            >{{ item.title }}</button>
            <div class="fp-title-sub">
              {{ item.finalId }} · {{ formatDuration(item.durationSeconds) }} · {{ formatDate(item.updatedAt) }}
            </div>
          </div>

          <!-- 来源脚本 -->
          <div class="fp-col fp-col-script">
            <span v-if="item.scriptId" class="fp-script-link">
              SCR-{{ String(item.scriptId).padStart(5, '0') }}
            </span>
            <span v-else class="fp-no-script">—</span>
          </div>

          <!-- 版本 -->
          <div class="fp-col fp-col-version">
            <span v-if="item.scriptVersion" class="fp-version-tag">{{ item.scriptVersion }}</span>
            <span v-else class="fp-no-script">—</span>
          </div>

          <!-- 状态 -->
          <div class="fp-col fp-col-status">
            <StatusBadge :status="item.status" />
          </div>

          <!-- 评分(最新一条审核的 score) -->
          <div class="fp-col fp-col-score">
            <span
              v-if="item.latestReviewScore != null"
              class="fp-score"
              :title="`最新审核评分 ${item.latestReviewScore}/5`"
            >
              <Star
                :size="13"
                :stroke-width="1.5"
                class="fp-score-star"
                fill="currentColor"
              />
              <span class="fp-score-num">{{ item.latestReviewScore }}.0</span>
            </span>
            <span v-else class="fp-score-empty">—</span>
          </div>

          <!-- 发布平台(原型 P17 · M4 多平台分发接入后填充) -->
          <div class="fp-col fp-col-platforms">
            <span class="fp-platform-empty">—</span>
          </div>

          <!-- 操作 -->
          <div class="fp-col fp-col-actions" @click.stop>
            <TableRowActions
              :primary="item.status === 'draft' || item.status === 'rejected'
                ? { label: item.status === 'rejected' ? '重新提交' : '提交审核', onClick: () => openSubmitReview(item) }
                : item.currentReviewId
                  ? { label: '查看审核', onClick: () => goReview(item.currentReviewId!) }
                  : undefined"
              :ghost="item.status !== 'draft' && item.status !== 'rejected' && !!item.currentReviewId"
              :secondary="(item.status === 'draft' || item.status === 'rejected') && canDeleteFinal(item)
                ? [{ icon: Trash2, danger: true, tooltip: '删除', onClick: () => openDelete(item) }]
                : []"
            />
          </div>
        </div>

      </template>
    </div>

    <!-- Bottom pagination — always rendered, fixed to bottom of fp-shell -->
    <div class="fp-pagination">
      <button
        class="fp-pg-btn"
        :disabled="page <= 1"
        aria-label="上一页"
        @click="page--"
      >
        <ChevronLeft :size="16" :stroke-width="1.5" />
      </button>
      <span class="fp-page-info">{{ page }} / {{ Math.max(totalPages, 1) }} · 共 {{ total }} 条</span>
      <button
        class="fp-pg-btn"
        :disabled="page >= totalPages"
        aria-label="下一页"
        @click="page++"
      >
        <ChevronRight :size="16" :stroke-width="1.5" />
      </button>
    </div>
  </div>

  <!-- ── Dialogs ──────────────────────────────────────────────────────────── -->

  <!-- 创建成品 -->
  <CreateFinalsDialog
    v-model:open="showCreate"
    @created="onCreated"
  />

  <!-- 提交审核 -->
  <SubmitReviewDialog
    v-if="submitTarget"
    v-model:open="showSubmit"
    target-type="final"
    :target-id="submitTarget.id"
    :target-name="submitTarget.title"
    @success="onSubmitSuccess"
  />

  <!-- 删除确认 -->
  <AppDialog
    v-model:open="showDelDialog"
    title="确认删除"
    size="sm"
  >
    <p class="fp-del-text">
      确认删除成品「<strong>{{ deleteTarget?.title }}</strong>」？<br />
      此操作不可恢复。
    </p>
    <template #footer>
      <button class="btn-secondary" :disabled="isDeleting" @click="showDelDialog = false">
        取消
      </button>
      <button
        class="btn-danger"
        :disabled="isDeleting"
        @click="doDelete(deleteTarget!.id)"
      >
        {{ isDeleting ? '删除中…' : '确认删除' }}
      </button>
    </template>
  </AppDialog>
</template>

<style scoped>
/* ── Shell ── */
.fp-shell {
  display: flex;
  flex-direction: column;
  height: 100%;
  background: var(--c-surface);
}

/* ── Top bar ── */
.fp-topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 20px;
  border-bottom: 1px solid var(--c-border-soft, #f0f1f3);
  background: var(--c-surface);
  flex-shrink: 0;
}

.fp-title {
  font-size: var(--fs-17);
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.015em;
  margin: 0;
}

.fp-topbar-right {
  display: flex;
  align-items: center;
  gap: var(--s-3);
}

/* 搜索 */
.fp-search-wrap {
  position: relative;
  display: flex;
  align-items: center;
}

.fp-search-icon {
  position: absolute;
  left: var(--s-3);
  color: var(--c-text-3);
  pointer-events: none;
}

.fp-search-input {
  width: 220px;
  padding: var(--s-2) var(--s-4) var(--s-2) calc(var(--s-3) + 18px);
  font-size: var(--fs-13);
  color: var(--c-text);
  background: var(--c-surface);
  border: 1px solid var(--c-border-2);
  border-radius: var(--r-md);
  outline: none;
  transition: all 0.2s;
}

.fp-search-input::placeholder { color: var(--c-text-3); }

.fp-search-input:focus {
  border-color: var(--c-primary);
  box-shadow: var(--sh-focus);
}

.fp-upload-btn {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  font-size: var(--fs-13);
}

/* ── Filter bar (tabs + date range) ── */
.fp-filter-bar {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  padding: 0 var(--s-5);
  background: var(--c-surface);
  border-bottom: 1px solid var(--c-border-soft, #f0f1f3);
  flex-shrink: 0;
  overflow-x: auto;
}

.fp-filter-divider {
  width: 1px;
  height: 20px;
  background: var(--c-border);
  flex-shrink: 0;
  align-self: center;
}

.fp-date-seg {
  display: inline-flex;
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  overflow: hidden;
  flex-shrink: 0;
}
.fp-date-seg__item {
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
.fp-date-seg__item:last-child { border-right: none; }
.fp-date-seg__item:hover { background: var(--c-surface-2); color: var(--c-text); }
.fp-date-seg__item--on {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-weight: 500;
}

/* ── Filter chips ── */
.fp-tabs {
  display: flex;
  gap: 4px;
  flex-wrap: nowrap;
}

.fp-tab {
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

.fp-tab:hover {
  background: var(--c-surface-2);
  color: var(--c-text);
}

.fp-tab--active {
  background: var(--c-primary-bg);
  border-color: color-mix(in srgb, var(--c-primary) 35%, transparent);
  color: var(--c-primary);
  font-weight: 600;
}
.fp-tab--active:hover { background: var(--c-primary-bg); }

/* 非激活态语义色提示 */
.fp-tab[data-key='approved']:not(.fp-tab--active)  { color: var(--c-success); }
.fp-tab[data-key='rejected']:not(.fp-tab--active)  { color: var(--c-danger);  }
.fp-tab[data-key='published']:not(.fp-tab--active) { color: var(--c-primary); }

/* Tab 计数 pill（替代旧版括号文字） */
.fp-tab-count-pill {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 18px;
  height: 16px;
  padding: 0 5px;
  border-radius: 999px;
  font-size: var(--fs-11);
  font-weight: 500;
  font-variant-numeric: tabular-nums;
  background: var(--c-surface-2);
  color: var(--c-text-3);
  border: 1px solid var(--c-border);
}
.fp-tab--active .fp-tab-count-pill {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  border-color: color-mix(in srgb, var(--c-primary) 25%, transparent);
}

/* ── List area ── */
.fp-list-wrap {
  flex: 1;
  overflow-y: auto;
  background: var(--c-surface);
  transition: opacity 0.15s ease;
}
.fp-list-wrap--loading {
  opacity: 0.5;
  pointer-events: none;
}
.fp-state {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-6) var(--s-4);
  color: var(--c-text-3);
  font-size: var(--fs-13);
}

/* ── Table ── */
.fp-table-head,
.fp-table-row {
  display: grid;
  grid-template-columns: 56px 1fr 90px 80px 90px 76px 120px 90px;
  gap: var(--s-3);
  align-items: center;
  padding: 0 20px;
}

.fp-table-head {
  padding-top: 10px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--c-border);
  position: sticky;
  top: 0;
  z-index: 1;
  backdrop-filter: blur(12px);
  background: color-mix(in srgb, var(--c-surface) 85%, transparent);
}

.fp-col {
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-text-3);
  letter-spacing: 0.04em;
  text-transform: uppercase;
}

.fp-table-row {
  padding-top: 14px;
  padding-bottom: 14px;
  background: var(--c-surface);
  border-bottom: 1px solid var(--c-border-soft);
  transition: background var(--dur-fast);
  position: relative;
}
.fp-table-row::before {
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
.fp-table-row:hover {
  background: color-mix(in srgb, var(--c-primary) 3%, var(--c-surface));
}
.fp-table-row:hover::before {
  opacity: 1;
}

/* column overrides (font-size in rows) */
.fp-table-row .fp-col {
  font-size: var(--fs-13);
  font-weight: 400;
  color: var(--c-text);
  text-transform: none;
  letter-spacing: 0;
}

/* ── Cover ── */
.fp-cover {
  width: 56px;
  height: 36px;
  border-radius: var(--r-sm);
  overflow: hidden;
  background: var(--c-surface-2);
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--c-border);
  flex-shrink: 0;
}

.fp-cover-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.fp-cover-placeholder { color: var(--c-border-2); }

/* ── Title ── */
.fp-title-main {
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--c-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.fp-title-link {
  background: transparent;
  border: none;
  padding: 0;
  cursor: pointer;
  text-align: left;
  transition: color var(--dur-fast);
}
.fp-title-link:hover { color: var(--c-primary); }

.fp-title-sub {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  margin-top: 2px;
  white-space: nowrap;
}

/* ── Script link ── */
.fp-script-link {
  font-size: var(--fs-12);
  color: var(--c-primary);
  font-family: "SF Mono", Consolas, monospace;
}

.fp-no-script { color: var(--c-text-3); }

/* ── Version ── */
.fp-version-tag {
  display: inline-flex;
  padding: 1px var(--s-2);
  background: var(--c-primary-bg);
  color: var(--c-primary);
  border-radius: var(--r-sm);
  font-size: var(--fs-11);
  font-weight: 600;
}

/* ── Date ── */
.fp-date-text { font-size: var(--fs-12); color: var(--c-text-3); }

/* ── Score(最新一条审核 score) ── */
.fp-col-score {
  display: flex;
  align-items: center;
}
.fp-score {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: var(--fs-12);
  font-variant-numeric: tabular-nums;
  font-weight: 600;
  color: var(--c-text-1);
}
.fp-score-star {
  color: color-mix(in srgb, var(--c-warning, #f59e0b) 100%, transparent);
}
.fp-score-num { letter-spacing: 0.01em; }
.fp-score-empty { color: var(--c-text-3); font-size: var(--fs-12); }

/* ── Platform badges(原型 P17 M4 多平台分发接入后填充) ── */
.fp-col-platforms {
  display: flex;
  align-items: center;
  gap: 3px;
}
.fp-platform-empty { color: var(--c-text-3); font-size: var(--fs-11); }

/* ── Actions ── */
.fp-col-actions {
  display: flex;
  align-items: center;
  gap: var(--s-1);
}

/* ── Pagination — 固定底部，始终可见 ── */
.fp-pagination {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  padding: var(--s-3) var(--s-5);
  background: var(--c-surface);
  border-top: 1px solid var(--c-border);
  position: sticky;
  bottom: 0;
  z-index: 2;
}

.fp-pg-btn {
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
.fp-pg-btn:hover:not(:disabled) { background: var(--c-surface-2); }
.fp-pg-btn:disabled { opacity: 0.4; cursor: not-allowed; }

.fp-page-info {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  min-width: 60px;
  text-align: center;
}

/* ── btn-danger ── */
.btn-danger {
  padding: var(--s-2) var(--s-5);
  background: var(--c-danger);
  color: var(--c-bg);
  border: none;
  border-radius: var(--r-md);
  font-size: var(--fs-14);
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s;
}

.btn-danger:hover {
  background: var(--c-danger-hover, var(--c-danger));
  box-shadow: 0 2px 12px rgba(217, 59, 48, 0.4);
  transform: translateY(-1px);
}

.btn-danger:active { transform: translateY(0); }

.btn-danger:disabled {
  background: var(--c-text-3);
  cursor: not-allowed;
  box-shadow: none;
  transform: none;
}

/* ── Delete text ── */
.fp-del-text {
  font-size: var(--fs-14);
  color: var(--c-text-2);
  line-height: 1.6;
}

.fp-del-text strong { color: var(--c-text); }
</style>
