<script setup lang="ts">
/**
 * 仪表盘页面 · TASK-M1-018 Step 2 · 真 API 对接
 *
 * 契约:collab/api-contracts/dashboard.http(stable 2026-04-11 · BE curl 33/33)
 * BE handoff:2026-04-11-be-to-fe-m1-018-dashboard-ready.md
 * 设计系统参考:collab/design-system/DESIGN.md
 *
 * 3 端点:
 *   GET /v1/dashboard/kpi?scope=xxx          → 6 section KPI · 30s 轮询
 *   GET /v1/dashboard/trend?metric&range     → 折线图 · metric/range/scope 切换时请求
 *   GET /v1/dashboard/todos?limit=20         → 待办 · 60s 轮询
 *
 * 前置守护:
 *   - scope=org 仅对 org_admin/super_admin 显示 toggle(V32 后 ws_admin 已并入 org_admin · be handoff §1)
 *   - 403003 WORKSPACE_NOT_INITIALIZED → 页面级错误卡
 *   - 403001 PERMISSION_DENIED → 页面级错误卡(无 analytics:view 权限的角色)
 *   - 401002 由 http.ts 拦截器全局处理
 *
 * 轮询选择:
 *   契约建议 2s 轮询 kpi,但 M1 实际无 WebSocket 对比,2s 刷新对于 KPI 数字无感知收益
 *   且显著增大 BE 压力。本实装选 30s polling(同 M1-017 通知 pattern),节流友好。
 */
import { computed, onMounted, onUnmounted, ref, watchEffect, shallowRef } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { useRouter } from 'vue-router'
import {
  LayoutDashboard,
  FolderOpen,
  Sparkles,
  FileText,
  ShieldCheck,
  HardDrive,
  Users,
  TrendingUp,
  Inbox,
  AlertTriangle,
  ShieldAlert,
  ArrowUpRight,
  Loader2,
  RotateCcw,
  ChevronDown,
} from 'lucide-vue-next'

import { use } from 'echarts/core'
import { CanvasRenderer } from 'echarts/renderers'
import { LineChart } from 'echarts/charts'
import { GridComponent, TooltipComponent, MarkAreaComponent } from 'echarts/components'
import VChart from 'vue-echarts'
import type { EChartsOption } from 'echarts'

import { getKpi, getTrend, getTodos } from '@/api/dashboard'
import type {
  DashboardScope,
  TrendMetric,
  TrendRange,
  TrendDTO,
  TodoItemDTO,
  TodoPriority,
} from '@/types/dashboard'
import type { BackendError } from '@/api/http'
import { useAuthStore } from '@/stores/auth'
import { useWorkspaceStore } from '@/stores/workspace'

use([CanvasRenderer, LineChart, GridComponent, TooltipComponent, MarkAreaComponent])

// ===== 权限 & scope =====
const auth = useAuthStore()
const workspace = useWorkspaceStore()
const router = useRouter()

const canSwitchOrgScope = computed<boolean>(() => {
  if (auth.user?.isSuperAdmin) return true
  return workspace.current?.myRole === 'org_admin'
})

const isOrgAdmin = computed<boolean>(() => {
  if (auth.user?.isSuperAdmin) return true
  return workspace.current?.myRole === 'org_admin'
})

const scope = ref<DashboardScope>('workspace')

// ===== KPI 查询(30s 轮询)=====
const kpiQ = useQuery({
  queryKey: ['dashboard', 'kpi', scope] as const,
  queryFn: async () => (await getKpi(scope.value)).data.data,
  refetchInterval: 30_000,
  staleTime: 10_000,
})

// ===== Trend 查询 =====
const trendMetric = ref<TrendMetric>('asset.added')
const trendRange = ref<TrendRange>('7d')

const trendQ = useQuery({
  queryKey: ['dashboard', 'trend', trendMetric, trendRange, scope] as const,
  queryFn: async () =>
    (
      await getTrend({
        metric: trendMetric.value,
        range: trendRange.value,
        scope: scope.value,
      })
    ).data.data,
  staleTime: 30_000,
})

// ===== Todos 查询(60s 轮询)=====
const todosQ = useQuery({
  queryKey: ['dashboard', 'todos'] as const,
  queryFn: async () => (await getTodos({ limit: 20 })).data.data,
  refetchInterval: 60_000,
  staleTime: 15_000,
})

// ===== 错误分流(页面级)=====
const pageError = computed<{ code?: number; message: string } | null>(() => {
  const err = kpiQ.error.value as BackendError | null
  if (!err) return null
  const code = err.code
  if (code === 403001 || code === 403003) {
    return { code, message: err.message ?? '无权访问' }
  }
  return null
})

// ===== 格式化辅助 =====
function formatNumber(n: number | null | undefined): string {
  if (n == null) return '—'
  return n.toLocaleString('zh-CN')
}

function formatBytes(n: number | null | undefined): string {
  if (n == null) return '—'
  if (n === 0) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB', 'TB']
  const i = Math.min(Math.floor(Math.log(n) / Math.log(1024)), units.length - 1)
  const v = n / Math.pow(1024, i)
  return `${v.toFixed(v < 10 ? 2 : 1)} ${units[i]}`
}

function formatRelativeTime(iso: string): string {
  const t = new Date(iso).getTime()
  const now = Date.now()
  const diff = Math.floor((now - t) / 1000)
  if (diff < 60) return '刚刚'
  if (diff < 3600) return `${Math.floor(diff / 60)} 分钟前`
  if (diff < 86400) return `${Math.floor(diff / 3600)} 小时前`
  if (diff < 86400 * 7) return `${Math.floor(diff / 86400)} 天前`
  return new Date(iso).toLocaleDateString('zh-CN')
}

// ===== 刷新时间戳 =====
const nowTs = ref(Date.now())
let _refreshTimer: ReturnType<typeof setInterval>

const lastUpdatedText = computed(() => {
  const ts = kpiQ.dataUpdatedAt.value
  if (!ts) return '每 30 秒自动刷新'
  const diff = Math.floor((nowTs.value - ts) / 1000)
  if (diff < 10) return '刚刚更新'
  if (diff < 3600) return `${Math.max(1, Math.floor(diff / 60))} 分钟前更新`
  return `${Math.floor(diff / 3600)} 小时前更新`
})

// ===== Todos 展开/收起 =====
const showAllTodos = ref(false)

const displayedTodos = computed(() => {
  const list = todosQ.data.value ?? []
  return showAllTodos.value ? list : list.slice(0, 5)
})

// ===== 存储进度条 =====
const storageRatio = computed<number | null>(() => {
  const storage = kpiQ.data.value?.storage
  if (!storage?.quotaBytes || storage.totalBytes == null) return null
  return Math.min(1, storage.totalBytes / storage.quotaBytes)
})

const storageBarColor = computed<string>(() => {
  const r = storageRatio.value
  if (r == null) return 'var(--c-success)'
  if (r >= 0.9) return 'var(--c-danger)'
  if (r >= 0.8) return 'var(--c-warning)'
  return 'var(--c-success)'
})

// ===== Trend 轴/标签/选项 =====
const metricOptions: { key: TrendMetric; label: string }[] = [
  { key: 'asset.added', label: '素材新增' },
  { key: 'ai.analyzed', label: 'AI 解析完成' },
  { key: 'storage.bytes', label: '存储占用' },
]

const rangeOptions: { key: TrendRange; label: string }[] = [
  { key: '7d', label: '近 7 天' },
  { key: '30d', label: '近 30 天' },
  { key: '90d', label: '近 90 天' },
]

// ECharts 颜色必须 100% 从 tokens.css 读取,不允许任何字面量色值
interface ChartTokens {
  surface: string
  text: string
  text3: string
  border: string
  bg: string
  primary: string
  primaryAreaTop: string
  primaryAreaBottom: string
}

const chartTokens = ref<ChartTokens | null>(null)

function readChartTokens(): ChartTokens {
  const s = getComputedStyle(document.documentElement)
  return {
    surface: s.getPropertyValue('--c-surface').trim(),
    text: s.getPropertyValue('--c-text').trim(),
    text3: s.getPropertyValue('--c-text-3').trim(),
    border: s.getPropertyValue('--c-border').trim(),
    bg: s.getPropertyValue('--c-bg').trim(),
    primary: s.getPropertyValue('--c-primary').trim(),
    primaryAreaTop: s.getPropertyValue('--c-primary-area-top').trim(),
    primaryAreaBottom: s.getPropertyValue('--c-primary-area-bottom').trim(),
  }
}

onMounted(() => {
  chartTokens.value = readChartTokens()
  _refreshTimer = setInterval(() => { nowTs.value = Date.now() }, 10_000)
})

onUnmounted(() => clearInterval(_refreshTimer))

const chartOption = shallowRef<EChartsOption>({})

watchEffect(() => {
  const data = trendQ.data.value as TrendDTO | undefined
  const tk = chartTokens.value
  if (!data || !tk) {
    chartOption.value = {}
    return
  }
  const isBytes = data.unit === 'bytes'
  chartOption.value = {
    grid: { left: 48, right: 16, top: 16, bottom: 32 },
    tooltip: {
      trigger: 'axis',
      backgroundColor: tk.surface,
      borderColor: tk.border,
      borderWidth: 1,
      textStyle: { color: tk.text, fontSize: 12 },
      formatter: (params: unknown) => {
        const arr = params as Array<{ axisValueLabel: string; value: number }>
        const p = arr[0]
        if (!p) return ''
        const label = isBytes ? formatBytes(p.value) : formatNumber(p.value)
        return `<div style="font-size:12px;color:${tk.text3}">${p.axisValueLabel}</div><div style="font-size:14px;font-weight:600;color:${tk.primary};margin-top:4px">${label}</div>`
      },
    },
    xAxis: {
      type: 'category',
      data: data.buckets.map((b) => b.ts.slice(5, 10)),
      boundaryGap: false,
      axisLine: { lineStyle: { color: tk.border } },
      axisTick: { show: false },
      axisLabel: { color: tk.text3, fontSize: 11 },
    },
    yAxis: {
      type: 'value',
      axisLine: { show: false },
      axisTick: { show: false },
      splitLine: { lineStyle: { color: tk.bg } },
      axisLabel: {
        color: tk.text3,
        fontSize: 11,
        formatter: (v: number) => (isBytes ? formatBytes(v) : formatNumber(v)),
      },
    },
    series: [
      {
        type: 'line',
        smooth: true,
        showSymbol: false,
        data: data.buckets.map((b) => b.value),
        lineStyle: { color: tk.primary, width: 2 },
        areaStyle: {
          color: {
            type: 'linear',
            x: 0,
            y: 0,
            x2: 0,
            y2: 1,
            colorStops: [
              { offset: 0, color: tk.primaryAreaTop },
              { offset: 1, color: tk.primaryAreaBottom },
            ],
          },
        },
        emphasis: {
          itemStyle: { color: tk.primary, borderColor: tk.surface, borderWidth: 2 },
        },
      },
    ],
  }
})

// ===== 待办交互 =====
function openTodo(t: TodoItemDTO) {
  router.push(t.link)
}

const priorityLabel: Record<TodoPriority, string> = {
  high: '高',
  normal: '常规',
  low: '低',
}
</script>

<template>
  <div class="dp">
    <!-- Hero -->
    <header class="dp-hero">
      <div class="dp-hero-icon">
        <LayoutDashboard :size="22" :stroke-width="1.5" />
      </div>
      <div class="dp-hero-text">
        <h1 class="dp-title">仪表盘</h1>
        <p class="dp-sub">
          {{
            scope === 'org'
              ? '组织全局 · 跨工作区聚合'
              : workspace.current?.name ?? '当前工作区'
          }}
          · {{ lastUpdatedText }}
        </p>
      </div>
      <button
        type="button"
        class="dp-refresh-btn"
        :disabled="kpiQ.isFetching.value"
        title="手动刷新"
        @click="kpiQ.refetch()"
      >
        <RotateCcw :size="14" :stroke-width="1.5" :class="{ 'dp-spin': kpiQ.isFetching.value }" />
      </button>
      <div v-if="canSwitchOrgScope" class="dp-scope">
        <button
          type="button"
          class="dp-scope-btn"
          :class="{ 'is-active': scope === 'workspace' }"
          @click="scope = 'workspace'"
        >
          当前工作区
        </button>
        <button
          type="button"
          class="dp-scope-btn"
          :class="{ 'is-active': scope === 'org' }"
          @click="scope = 'org'"
        >
          全组织
        </button>
      </div>
    </header>

    <!-- 错误态(403001 / 403003)-->
    <div v-if="pageError" class="dp-error">
      <div class="dp-error-icon">
        <ShieldAlert :size="32" :stroke-width="1.5" />
      </div>
      <div class="dp-error-body">
        <div class="dp-error-title">
          {{ pageError.code === 403003 ? '当前工作区未初始化' : '无权访问仪表盘' }}
        </div>
        <div class="dp-error-msg">{{ pageError.message }}</div>
        <div class="dp-error-hint">
          {{
            pageError.code === 403003
              ? '请联系工作区管理员完成初始化。'
              : '当前角色未被授予 analytics:view 权限,仪表盘不可用。'
          }}
        </div>
      </div>
    </div>

    <template v-else>
      <!-- KPI 骨架屏(首次加载) -->
      <div v-if="kpiQ.isPending.value" class="dp-kpi">
        <div v-for="i in 6" :key="i" class="kpi-card kpi-card-skel">
          <div class="skel skel-head"></div>
          <div class="skel skel-num"></div>
          <div class="skel skel-caption"></div>
          <div class="skel-divider"></div>
          <div class="skel skel-line"></div>
          <div class="skel skel-line skel-line-short"></div>
        </div>
      </div>

      <!-- KPI 网格:6 section -->
      <div v-else class="dp-kpi">
        <!-- asset -->
        <section class="kpi-card" style="--accent-color: var(--c-primary)">
          <div class="kpi-accent"></div>
          <div class="kpi-head">
            <FolderOpen :size="16" :stroke-width="1.5" />
            <span>素材</span>
          </div>
          <div class="kpi-main">
            <div class="kpi-num">{{ formatNumber(kpiQ.data.value?.asset.total) }}</div>
            <div class="kpi-caption">总量</div>
          </div>
          <div class="kpi-sub">
            <div class="kpi-sub-row">
              <span class="kpi-sub-label">今日新增</span>
              <span class="kpi-sub-val">
                +{{ formatNumber(kpiQ.data.value?.asset.addedToday) }}
              </span>
            </div>
            <div class="kpi-sub-row">
              <span class="kpi-sub-label">待拉片</span>
              <span class="kpi-sub-val">
                {{ formatNumber(kpiQ.data.value?.asset.pendingReview) }}
              </span>
            </div>
          </div>
          <button type="button" class="kpi-nav" @click="router.push('/library')">
            <ArrowUpRight :size="14" :stroke-width="1.5" />
          </button>
        </section>

        <!-- ai -->
        <section class="kpi-card" style="--accent-color: var(--c-purple)">
          <div class="kpi-accent"></div>
          <div class="kpi-head">
            <Sparkles :size="16" :stroke-width="1.5" />
            <span>AI 解析</span>
          </div>
          <div class="kpi-main">
            <div class="kpi-num">{{ formatNumber(kpiQ.data.value?.ai.totalAnalyzed) }}</div>
            <div class="kpi-caption">已完成</div>
          </div>
          <div class="kpi-sub">
            <div class="kpi-sub-row">
              <span class="kpi-sub-label">P0 / P1 / P2</span>
              <span class="kpi-sub-val kpi-sub-val-mono">
                {{ kpiQ.data.value?.ai.p0Count ?? '—' }}
                /
                {{ kpiQ.data.value?.ai.p1Count ?? '—' }}
                /
                {{ kpiQ.data.value?.ai.p2Count ?? '—' }}
              </span>
            </div>
            <div class="kpi-sub-row">
              <span class="kpi-sub-label">今日触发</span>
              <span class="kpi-sub-val">
                {{ formatNumber(kpiQ.data.value?.ai.todayTriggered) }}
              </span>
            </div>
          </div>
          <button type="button" class="kpi-nav" @click="router.push('/library')">
            <ArrowUpRight :size="14" :stroke-width="1.5" />
          </button>
        </section>

        <!-- storage -->
        <section class="kpi-card" style="--accent-color: var(--c-teal)">
          <div class="kpi-accent"></div>
          <div class="kpi-head">
            <HardDrive :size="16" :stroke-width="1.5" />
            <span>存储</span>
          </div>
          <div class="kpi-main">
            <div class="kpi-num">{{ formatBytes(kpiQ.data.value?.storage.totalBytes) }}</div>
            <div class="kpi-caption">
              {{
                kpiQ.data.value?.storage.quotaBytes != null
                  ? `配额 ${formatBytes(kpiQ.data.value.storage.quotaBytes)}`
                  : '已用'
              }}
            </div>
          </div>
          <div v-if="storageRatio !== null" class="kpi-storage-bar-wrap">
            <div
              class="kpi-storage-bar"
              :style="{ width: `${(storageRatio * 100).toFixed(1)}%`, background: storageBarColor }"
            ></div>
          </div>
          <div class="kpi-sub">
            <div class="kpi-sub-row">
              <span class="kpi-sub-label">文件数</span>
              <span class="kpi-sub-val">
                {{ formatNumber(kpiQ.data.value?.storage.fileCount) }}
              </span>
            </div>
          </div>
        </section>

        <!-- team -->
        <section class="kpi-card" style="--accent-color: var(--c-success)">
          <div class="kpi-accent"></div>
          <div class="kpi-head">
            <Users :size="16" :stroke-width="1.5" />
            <span>团队</span>
          </div>
          <div class="kpi-main">
            <div class="kpi-num">{{ formatNumber(kpiQ.data.value?.team.memberCount) }}</div>
            <div class="kpi-caption">成员</div>
          </div>
          <div class="kpi-sub">
            <div class="kpi-sub-row">
              <span class="kpi-sub-label">今日活跃</span>
              <span class="kpi-sub-val">
                {{ formatNumber(kpiQ.data.value?.team.activeToday) }}
              </span>
            </div>
          </div>
          <button v-if="isOrgAdmin" type="button" class="kpi-nav" @click="router.push('/team')">
            <ArrowUpRight :size="14" :stroke-width="1.5" />
          </button>
        </section>

        <!-- script -->
        <section class="kpi-card" style="--accent-color: var(--c-warning)">
          <div class="kpi-accent"></div>
          <div class="kpi-head">
            <FileText :size="16" :stroke-width="1.5" />
            <span>脚本</span>
          </div>
          <div class="kpi-main">
            <div class="kpi-num">{{ formatNumber(kpiQ.data.value?.script.total) }}</div>
            <div class="kpi-caption">脚本总数</div>
          </div>
          <div class="kpi-sub">
            <div class="kpi-sub-row">
              <span class="kpi-sub-label">草稿 / 已提交</span>
              <span class="kpi-sub-val kpi-sub-val-mono">
                {{ kpiQ.data.value?.script.drafts ?? 0 }}
                /
                {{ kpiQ.data.value?.script.submitted ?? 0 }}
              </span>
            </div>
          </div>
          <button type="button" class="kpi-nav" @click="router.push('/script')">
            <ArrowUpRight :size="14" :stroke-width="1.5" />
          </button>
        </section>

        <!-- review -->
        <section class="kpi-card" style="--accent-color: var(--c-danger)">
          <div class="kpi-accent"></div>
          <div class="kpi-head">
            <ShieldCheck :size="16" :stroke-width="1.5" />
            <span>审核</span>
          </div>
          <div class="kpi-main">
            <div class="kpi-num">{{ formatNumber(kpiQ.data.value?.review.pending) }}</div>
            <div class="kpi-caption">待审核</div>
          </div>
          <div class="kpi-sub">
            <div class="kpi-sub-row">
              <span class="kpi-sub-label">通过 / 拒绝</span>
              <span class="kpi-sub-val kpi-sub-val-mono">
                {{ kpiQ.data.value?.review.approved ?? 0 }}
                /
                {{ kpiQ.data.value?.review.rejected ?? 0 }}
              </span>
            </div>
          </div>
          <button type="button" class="kpi-nav" @click="router.push('/review')">
            <ArrowUpRight :size="14" :stroke-width="1.5" />
          </button>
        </section>
      </div>

      <!-- Trend + Todos 两栏 -->
      <div class="dp-main">
        <!-- Trend 图 -->
        <section class="dp-trend">
          <header class="dp-section-head">
            <h2 class="sec-title">
              <TrendingUp :size="16" :stroke-width="1.5" />
              趋势
            </h2>
            <div class="dp-trend-controls">
              <div class="seg">
                <button
                  v-for="m in metricOptions"
                  :key="m.key"
                  type="button"
                  class="seg-btn"
                  :class="{ 'is-active': trendMetric === m.key }"
                  @click="trendMetric = m.key"
                >
                  {{ m.label }}
                </button>
              </div>
              <div class="seg">
                <button
                  v-for="r in rangeOptions"
                  :key="r.key"
                  type="button"
                  class="seg-btn"
                  :class="{ 'is-active': trendRange === r.key }"
                  @click="trendRange = r.key"
                >
                  {{ r.label }}
                </button>
              </div>
            </div>
          </header>
          <div class="dp-chart-wrap">
            <div v-if="trendQ.isPending.value" class="dp-chart-state">
              <Loader2 :size="20" :stroke-width="1.5" class="dp-spin" />
              <span>加载趋势中…</span>
            </div>
            <div v-else-if="trendQ.isError.value" class="dp-chart-state">
              <AlertTriangle :size="20" :stroke-width="1.5" />
              <span>趋势加载失败</span>
            </div>
            <VChart
              v-else
              class="dp-chart"
              :option="chartOption"
              autoresize
            />
          </div>
        </section>

        <!-- Todos 列表 -->
        <section class="dp-todos">
          <header class="dp-section-head">
            <h2 class="sec-title">
              <Inbox :size="16" :stroke-width="1.5" />
              待办
            </h2>
            <span class="dp-todos-count">
              {{ todosQ.data.value?.length ?? 0 }} 项
            </span>
          </header>
          <div class="dp-todos-list">
            <div v-if="todosQ.isPending.value" class="dp-todos-state">
              <Loader2 :size="18" :stroke-width="1.5" class="dp-spin" />
              <span>加载中…</span>
            </div>
            <div v-else-if="todosQ.isError.value" class="dp-todos-state">
              <AlertTriangle :size="18" :stroke-width="1.5" />
              <span>加载失败</span>
            </div>
            <div
              v-else-if="!todosQ.data.value || todosQ.data.value.length === 0"
              class="dp-todos-empty"
            >
              <Inbox :size="28" :stroke-width="1.5" />
              <div>暂无待办</div>
              <div class="dp-todos-empty-hint">AI 解析未失败、素材已全部拉片完毕</div>
            </div>
            <template v-else>
              <button
                v-for="t in displayedTodos"
                :key="t.id"
                type="button"
                class="todo-item"
                @click="openTodo(t)"
              >
                <span
                  class="todo-prio"
                  :class="`is-${t.priority}`"
                >
                  {{ priorityLabel[t.priority] }}
                </span>
                <div class="todo-body">
                  <div class="todo-title">{{ t.title }}</div>
                  <div v-if="t.subtitle" class="todo-subtitle">{{ t.subtitle }}</div>
                  <div class="todo-meta">
                    <span>{{ formatRelativeTime(t.createdAt) }}</span>
                  </div>
                </div>
                <ArrowUpRight :size="16" :stroke-width="1.5" class="todo-arrow" />
              </button>
              <button
                v-if="todosQ.data.value.length > 5"
                type="button"
                class="todos-expand-btn"
                @click="showAllTodos = !showAllTodos"
              >
                <span>{{ showAllTodos ? '收起' : `查看全部 ${todosQ.data.value.length} 项` }}</span>
                <ChevronDown
                  :size="14"
                  :stroke-width="1.5"
                  :class="{ 'is-rotated': showAllTodos }"
                />
              </button>
            </template>
          </div>
        </section>
      </div>
    </template>
  </div>
</template>

<style scoped>
.dp {
  display: grid;
  gap: var(--s-6);
}

/* ---------- Hero ---------- */
.dp-hero {
  display: flex;
  align-items: center;
  gap: var(--s-4);
  padding: var(--s-2) 0 var(--s-1);
}

.dp-hero-icon {
  width: 44px;
  height: 44px;
  border-radius: var(--r-md);
  background: linear-gradient(135deg, var(--c-primary), var(--c-purple));
  color: var(--c-surface);
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: var(--sh-logo-glow);
  flex-shrink: 0;
}

.dp-hero-text {
  flex: 1;
  min-width: 0;
}

.dp-title {
  font-size: var(--fs-28);
  font-weight: 600;
  color: var(--c-text);
  letter-spacing: -0.025em;
  line-height: 1.15;
}

.dp-sub {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  margin-top: var(--s-1);
}

/* 手动刷新按钮 */
.dp-refresh-btn {
  appearance: none;
  background: transparent;
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  width: 30px;
  height: 30px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--c-text-3);
  cursor: pointer;
  flex-shrink: 0;
  transition: color var(--dur-fast),
              border-color var(--dur-fast),
              background var(--dur-fast);
}

.dp-refresh-btn:hover {
  color: var(--c-primary);
  border-color: var(--c-primary);
  background: var(--c-primary-bg);
}

.dp-refresh-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

/* Scope segmented control */
.dp-scope {
  display: inline-flex;
  padding: var(--s-1);
  background: var(--c-surface-2);
  border-radius: var(--r-md);
  border: 1px solid var(--c-border);
}

.dp-scope-btn {
  appearance: none;
  background: transparent;
  border: none;
  padding: var(--s-2) var(--s-4);
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--c-text-2);
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: all 0.15s;
}

.dp-scope-btn:hover {
  color: var(--c-text);
}

.dp-scope-btn.is-active {
  background: var(--c-surface);
  color: var(--c-primary);
  box-shadow: var(--sh-1);
}

/* ---------- KPI 网格 ---------- */
.dp-kpi {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--s-4);
}

.kpi-card {
  position: relative;
  overflow: hidden;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  padding: var(--s-5) var(--s-6);
  box-shadow: var(--sh-1);
  display: grid;
  gap: var(--s-4);
  transition: box-shadow var(--dur-default) var(--ease-default),
              transform var(--dur-default) var(--ease-default),
              border-color var(--dur-fast);
  min-width: 0;
}

.kpi-card:hover {
  box-shadow: var(--sh-3);
  transform: translateY(-1px);
  border-color: var(--c-border-2);
}

/* accent 彩色左边条 */
.kpi-accent {
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 3px;
  background: var(--accent-color, var(--c-border));
}

/* hover 跳转按钮 */
.kpi-nav {
  position: absolute;
  top: var(--s-4);
  right: var(--s-4);
  appearance: none;
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  width: 24px;
  height: 24px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--c-text-3);
  cursor: pointer;
  opacity: 0;
  transform: scale(0.8);
  transition: opacity var(--dur-fast),
              transform var(--dur-fast),
              color var(--dur-fast),
              background var(--dur-fast),
              border-color var(--dur-fast);
}

.kpi-card:hover .kpi-nav {
  opacity: 1;
  transform: scale(1);
}

.kpi-nav:hover {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  border-color: var(--c-primary);
}

/* 骨架屏 */
.kpi-card-skel {
  gap: var(--s-3);
  pointer-events: none;
}

@keyframes shimmer {
  0%   { background-position: -200% 0; }
  100% { background-position:  200% 0; }
}

.skel {
  border-radius: var(--r-sm);
  background: linear-gradient(
    90deg,
    var(--c-surface-2) 25%,
    var(--c-border)    50%,
    var(--c-surface-2) 75%
  );
  background-size: 200% 100%;
  animation: shimmer 1.5s ease-in-out infinite;
}

.skel-head    { height: 14px; width: 55%; }
.skel-num     { height: 36px; width: 48%; margin-top: var(--s-1); }
.skel-caption { height: 11px; width: 28%; }
.skel-divider { height: 1px; background: var(--c-border); margin: var(--s-1) 0; }
.skel-line    { height: 11px; width: 92%; }
.skel-line-short { width: 60%; }

.kpi-card-muted {
  background: var(--c-surface-2);
}

.kpi-card-muted .kpi-num {
  color: var(--c-text-3);
}

.kpi-head {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  font-size: var(--fs-13);
  color: var(--c-text-2);
  font-weight: 500;
  letter-spacing: -0.005em;
}

.kpi-chip {
  margin-left: auto;
  padding: 2px var(--s-2);
  border-radius: var(--r-sm);
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-size: var(--fs-11);
  font-weight: 600;
  letter-spacing: 0.04em;
}

.kpi-main {
  display: grid;
  gap: 2px;
}

.kpi-num {
  font-size: var(--fs-34);
  font-weight: 600;
  color: var(--c-text);
  letter-spacing: -0.03em;
  font-variant-numeric: tabular-nums;
  line-height: 1.08;
}

.kpi-caption {
  font-size: var(--fs-12);
  color: var(--c-text-3);
}

/* 存储进度条 */
.kpi-storage-bar-wrap {
  height: 4px;
  background: var(--c-surface-2);
  border-radius: 2px;
  overflow: hidden;
  margin-top: calc(var(--s-2) * -1);
}

.kpi-storage-bar {
  height: 100%;
  border-radius: 2px;
  transition: width 0.4s ease, background 0.3s ease;
  min-width: 2px;
}

.kpi-sub {
  display: grid;
  gap: var(--s-2);
  padding-top: var(--s-3);
  border-top: 1px solid var(--c-border);
}

.kpi-sub-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: var(--fs-12);
}

.kpi-sub-label {
  color: var(--c-text-3);
}

.kpi-sub-val {
  color: var(--c-text);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.kpi-sub-val-mono {
  font-family: var(--font-mono);
  font-weight: 500;
}

/* ---------- 主区两栏 ---------- */
.dp-main {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 360px);
  gap: var(--s-4);
}

.dp-trend,
.dp-todos {
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  padding: var(--s-6);
  box-shadow: var(--sh-1);
  min-width: 0;
  display: grid;
  gap: var(--s-4);
  align-content: start;
}

.dp-section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-3);
  flex-wrap: wrap;
}

.sec-title {
  font-size: var(--fs-17);
  font-weight: 600;
  color: var(--c-text);
  display: flex;
  align-items: center;
  gap: var(--s-2);
  margin: 0;
  letter-spacing: -0.015em;
}

/* Trend 控件 */
.dp-trend-controls {
  display: flex;
  gap: var(--s-3);
  flex-wrap: wrap;
}

.seg {
  display: inline-flex;
  padding: var(--s-1);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
}

.seg-btn {
  appearance: none;
  background: transparent;
  border: none;
  padding: var(--s-1) var(--s-3);
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-text-2);
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: all 0.15s;
}

.seg-btn:hover {
  color: var(--c-text);
}

.seg-btn.is-active {
  background: var(--c-surface);
  color: var(--c-primary);
  box-shadow: var(--sh-1);
}

.dp-chart-wrap {
  position: relative;
  height: 280px;
}

.dp-chart {
  width: 100%;
  height: 100%;
}

.dp-chart-state {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  color: var(--c-text-3);
  font-size: var(--fs-12);
}

.dp-spin {
  animation: dp-spin 1s linear infinite;
}

@keyframes dp-spin {
  to { transform: rotate(360deg); }
}

/* Todos */
.dp-todos-count {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
}

.dp-todos-list {
  display: grid;
  gap: var(--s-2);
  max-height: 520px;
  overflow-y: auto;
}

.dp-todos-state {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-4);
  color: var(--c-text-3);
  font-size: var(--fs-12);
}

.dp-todos-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-8) var(--s-4);
  color: var(--c-text-3);
  font-size: var(--fs-13);
  text-align: center;
}

.dp-todos-empty-hint {
  font-size: var(--fs-11);
  color: var(--c-text-3);
}

.todo-item {
  appearance: none;
  width: 100%;
  background: var(--c-surface-2);
  border: 1px solid transparent;
  border-radius: var(--r-md);
  padding: var(--s-3) var(--s-4);
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: var(--s-3);
  text-align: left;
  cursor: pointer;
  transition: background var(--dur-fast),
              border-color var(--dur-fast),
              transform var(--dur-fast);
}

.todo-item:hover {
  background: var(--c-surface);
  border-color: var(--c-border-2);
  transform: translateX(2px);
}

.todo-item:focus-visible {
  outline: none;
  border-color: var(--c-primary);
  box-shadow: var(--sh-focus);
}

.todo-prio {
  padding: 2px var(--s-2);
  border-radius: var(--r-sm);
  font-size: var(--fs-11);
  font-weight: 600;
  letter-spacing: 0.02em;
  flex-shrink: 0;
}

.todo-prio.is-high {
  background: var(--c-danger-bg);
  color: var(--c-danger);
}

.todo-prio.is-normal {
  background: var(--c-warning-bg);
  color: var(--c-warning);
}

.todo-prio.is-low {
  background: var(--c-surface-2);
  color: var(--c-text-3);
}

.todo-body {
  display: grid;
  gap: 2px;
  min-width: 0;
}

.todo-title {
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.todo-subtitle {
  font-size: var(--fs-11);
  color: var(--c-text-2);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.todo-meta {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
}

.todo-arrow {
  color: var(--c-text-3);
  flex-shrink: 0;
}

.todo-item:hover .todo-arrow {
  color: var(--c-primary);
}

/* todos 展开/收起按钮 */
.todos-expand-btn {
  appearance: none;
  width: 100%;
  background: transparent;
  border: 1px dashed var(--c-border);
  border-radius: var(--r-md);
  padding: var(--s-2) var(--s-4);
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  font-size: var(--fs-12);
  color: var(--c-text-3);
  cursor: pointer;
  transition: color var(--dur-fast), border-color var(--dur-fast);
  margin-top: var(--s-1);
}

.todos-expand-btn:hover {
  color: var(--c-primary);
  border-color: var(--c-primary);
}

.todos-expand-btn svg {
  transition: transform 0.2s ease;
  flex-shrink: 0;
}

.todos-expand-btn svg.is-rotated {
  transform: rotate(180deg);
}

/* ---------- 错误态 ---------- */
.dp-error {
  display: flex;
  gap: var(--s-5);
  align-items: flex-start;
  padding: var(--s-8);
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
}

.dp-error-icon {
  width: 56px;
  height: 56px;
  border-radius: var(--r-md);
  background: var(--c-danger-bg);
  color: var(--c-danger);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.dp-error-body {
  display: grid;
  gap: var(--s-2);
  min-width: 0;
}

.dp-error-title {
  font-size: var(--fs-17);
  font-weight: 600;
  color: var(--c-text);
}

.dp-error-msg {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  font-family: var(--font-mono);
}

.dp-error-hint {
  font-size: var(--fs-12);
  color: var(--c-text-3);
}

/* ---------- 响应式 ---------- */
@media (max-width: 1280px) {
  .dp-kpi {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .dp-main {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 720px) {
  .dp-kpi {
    grid-template-columns: minmax(0, 1fr);
  }
  .dp-hero {
    flex-wrap: wrap;
  }
}
</style>
