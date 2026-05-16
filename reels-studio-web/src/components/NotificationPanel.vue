<script setup lang="ts">
/**
 * 通知中心下拉面板 · TASK-M1-017 Step 2 · 真 API 对接
 *
 * fe 业务规则:
 *   - 点击未读项:仅 markRead(id),不跳转不关面板
 *   - 点击已读项:无操作
 *   - 全部已读按钮:禁用条件 = 当前 tab 未读数 == 0
 *   - 只展示最近 7 天、最多 100 条(后端已过滤)
 */
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useQuery, useMutation, useQueryClient, keepPreviousData } from '@tanstack/vue-query'
import {
  BellOff,
  CheckCheck,
  Loader2,
  AlertCircle,
  Film,
  Upload,
  AtSign,
  ServerCrash,
  Trash2,
} from 'lucide-vue-next'
import {
  listNotifications,
  markRead,
  markAllRead,
  clearAll,
} from '@/api/notification'
import type {
  NotificationDTO,
  NotificationFilterType,
  NotificationType,
} from '@/types/notification'

const router = useRouter()
const emit = defineEmits<{ (e: 'close'): void }>()

const queryClient = useQueryClient()

// tab 定义(与 be handoff §4 保持一致:全部/审核/采集/系统,mention 留 M2+)
const tabs: { key: NotificationFilterType; label: string }[] = [
  { key: 'all', label: '全部' },
  { key: 'review', label: '审核' },
  { key: 'capture', label: '采集' },
  { key: 'system', label: '系统' },
]

const activeTab = ref<NotificationFilterType>('all')

// ===== 列表查询(按当前 tab)=====
const listQ = useQuery({
  queryKey: ['notifications-list', activeTab],
  queryFn: async () => {
    const res = await listNotifications({
      page: 1,
      size: 100,
      type: activeTab.value,
    })
    return res.data.data
  },
  retry: (failureCount, err) => {
    const code = (err as { code?: number }).code
    if (code === 401002 || code === 403003) return false
    return failureCount < 1
  },
  placeholderData: keepPreviousData,
  // 每次打开 Popover 时 Vue 会重新挂载或激活此组件,refetch 策略默认 onMount
  refetchOnWindowFocus: true,
})

const items = computed<NotificationDTO[]>(() => listQ.data.value?.items ?? [])

const currentTabUnread = computed(
  () => items.value.filter((n) => !n.readAt).length,
)

// ===== Mutations =====
function invalidate() {
  queryClient.invalidateQueries({ queryKey: ['notifications-list'] })
  queryClient.invalidateQueries({ queryKey: ['notifications-unread'] })
}

const readMut = useMutation({
  mutationFn: (id: number) => markRead(id),
  onSuccess: () => invalidate(),
})

const readAllMut = useMutation({
  mutationFn: () => markAllRead(activeTab.value),
  onSuccess: () => invalidate(),
})

const clearMut = useMutation({
  mutationFn: () => clearAll(activeTab.value === 'all' ? undefined : activeTab.value),
  onSuccess: () => invalidate(),
})

// ===== 点击交互 =====
function onItemClick(n: NotificationDTO) {
  if (!n.readAt) {
    readMut.mutate(n.id)
  }
  // 有 redirectUri 则跳转（脚本生成通知用此字段）
  if (n.redirectUri) {
    router.push(n.redirectUri as string)
    emit('close')
  }
}

function onMarkAllRead() {
  if (currentTabUnread.value === 0) return
  readAllMut.mutate()
}

// ===== 视觉辅助 =====
function iconForType(type: NotificationType) {
  switch (type) {
    case 'review':
      return Film
    case 'capture':
      return Upload
    case 'mention':
      return AtSign
    case 'system':
    default:
      return ServerCrash
  }
}

function timeAgo(iso: string): string {
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return '—'
  const diff = Date.now() - d.getTime()
  const mins = Math.floor(diff / 60_000)
  if (mins < 1) return '刚刚'
  if (mins < 60) return `${mins} 分钟前`
  const hrs = Math.floor(mins / 60)
  if (hrs < 24) return `${hrs} 小时前`
  const days = Math.floor(hrs / 24)
  if (days < 30) return `${days} 天前`
  return d.toLocaleDateString('zh-CN', { year: 'numeric', month: '2-digit', day: '2-digit' })
}

</script>

<template>
  <div class="np">
    <div class="np-head">
      <div class="np-title">通知中心</div>
      <div class="np-head-actions">
        <button
          type="button"
          class="np-clear"
          :disabled="items.length === 0 || clearMut.isPending.value"
          title="清空当前分类所有通知"
          @click="clearMut.mutate()"
        >
          <Trash2 :size="14" :stroke-width="1.5" />
          {{ clearMut.isPending.value ? '清空中…' : '清空' }}
        </button>
        <button
          type="button"
          class="np-mark-all"
          :disabled="currentTabUnread === 0 || readAllMut.isPending.value"
          :title="currentTabUnread === 0 ? '当前 tab 暂无未读' : '全部标记已读'"
          @click="onMarkAllRead"
        >
          <CheckCheck :size="14" :stroke-width="1.5" />
          {{ readAllMut.isPending.value ? '处理中…' : '全部已读' }}
        </button>
      </div>
    </div>

    <div class="np-tabs">
      <button
        v-for="tab in tabs"
        :key="tab.key"
        type="button"
        class="np-tab"
        :class="{ 'np-tab-active': activeTab === tab.key }"
        @click="activeTab = tab.key"
      >
        {{ tab.label }}
      </button>
    </div>

    <div class="np-body">
      <!-- 加载 -->
      <div v-if="listQ.isLoading.value && items.length === 0" class="np-state">
        <Loader2 :size="20" :stroke-width="1.5" class="np-spin" />
        <span>加载中…</span>
      </div>

      <!-- 错误 -->
      <div v-else-if="listQ.isError.value" class="np-state np-state-err">
        <AlertCircle :size="20" :stroke-width="1.5" />
        <span>加载失败,请稍后重试</span>
      </div>

      <!-- 空 -->
      <div v-else-if="items.length === 0" class="np-empty">
        <div class="np-empty-icon">
          <BellOff :size="24" :stroke-width="1.5" />
        </div>
        <div class="np-empty-title">暂无通知</div>
        <div class="np-empty-sub">
          {{
            activeTab === 'capture'
              ? 'URL 导入 / 抖音采集成功后会出现在这里'
              : activeTab === 'review'
              ? '提交审核和审核结论通知会出现在这里'
              : activeTab === 'system'
              ? 'AI 解析失败等系统事件会出现在这里'
              : '暂无任何类型的通知'
          }}
        </div>
      </div>

      <!-- 列表 -->
      <ul v-else class="np-list">
        <li
          v-for="n in items"
          :key="n.id"
          class="np-item"
          :class="{ 'np-item-unread': !n.readAt }"
          @click="onItemClick(n)"
        >
          <div class="np-item-icon" :class="`np-icon-${n.type}`">
            <component :is="iconForType(n.type)" :size="14" :stroke-width="1.5" />
          </div>
          <div class="np-item-text">
            <div class="np-item-title">
              {{ n.title }}
              <span v-if="!n.readAt" class="np-unread-dot" />
            </div>
            <div class="np-item-body">{{ n.body }}</div>
            <div class="np-item-time">{{ timeAgo(n.createdAt) }}</div>
            <!-- 脚本生成通知：「查看脚本」快捷跳转 -->
            <button
              v-if="n.type === 'system' && n.redirectUri === '/scripts'"
              type="button"
              class="np-item-link-btn"
              @click.stop="router.push(n.redirectUri!); emit('close')"
            >
              查看脚本 →
            </button>
          </div>
        </li>
      </ul>
    </div>

    <div class="np-foot">
      <span class="np-foot-hint">仅展示最近 7 天 · 最多 100 条</span>
    </div>
  </div>
</template>

<style scoped>
.np {
  width: 360px;
  max-height: 480px;
  display: flex;
  flex-direction: column;
  background: var(--c-surface);
}

.np-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--s-3) var(--s-4);
  border-bottom: 1px solid var(--c-border);
}

.np-title {
  font-size: var(--fs-15);
  font-weight: 600;
  color: var(--c-text);
}

.np-mark-all {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-1) var(--s-2);
  border-radius: var(--r-sm);
  font-size: var(--fs-12);
  color: var(--c-text-2);
  background: transparent;
  border: none;
  cursor: pointer;
  transition: background var(--dur-fast);
}

.np-mark-all:hover:not(:disabled) {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}

.np-mark-all:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.np-tabs {
  display: flex;
  gap: var(--s-1);
  padding: var(--s-2) var(--s-3) 0;
  border-bottom: 1px solid var(--c-border);
}

.np-tab {
  padding: var(--s-2) var(--s-3);
  font-size: var(--fs-13);
  color: var(--c-text-2);
  background: transparent;
  border: none;
  border-bottom: 2px solid transparent;
  cursor: pointer;
  transition: all var(--dur-fast);
  margin-bottom: -1px;
}

.np-tab:hover {
  color: var(--c-text);
}

.np-tab-active {
  color: var(--c-primary);
  border-bottom-color: var(--c-primary);
  font-weight: 600;
}

.np-body {
  flex: 1;
  min-height: 220px;
  max-height: 320px;
  overflow-y: auto;
}

.np-state {
  min-height: 200px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  color: var(--c-text-3);
  font-size: var(--fs-13);
}

.np-state-err {
  color: var(--c-danger);
}

.np-spin {
  animation: np-spin 0.8s linear infinite;
}

@keyframes np-spin {
  to {
    transform: rotate(360deg);
  }
}

.np-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--s-2);
  text-align: center;
  padding: var(--s-8) var(--s-4);
}

.np-empty-icon {
  width: 48px;
  height: 48px;
  border-radius: var(--r-lg);
  background: var(--c-surface-2);
  color: var(--c-text-3);
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: var(--s-2);
}

.np-empty-title {
  font-size: var(--fs-14);
  font-weight: 500;
  color: var(--c-text);
}

.np-empty-sub {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  max-width: 260px;
  line-height: 1.5;
}

/* ========== 通知条目 ========== */
.np-list {
  list-style: none;
  margin: 0;
  padding: var(--s-1) var(--s-2);
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.np-item {
  display: flex;
  align-items: flex-start;
  gap: var(--s-3);
  padding: var(--s-3);
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: all var(--dur-fast);
  border: 1px solid transparent;
}

.np-item:hover {
  background: var(--c-surface-2);
  border-color: var(--c-border);
}

.np-item-unread {
  background: var(--c-primary-bg);
}

.np-item-unread:hover {
  background: var(--c-primary-bg);
  border-color: var(--c-primary);
}

.np-item-icon {
  width: 28px;
  height: 28px;
  border-radius: var(--r-sm);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.np-icon-capture {
  background: var(--c-primary-bg);
  color: var(--c-primary);
}

.np-icon-review {
  background: var(--c-success-bg);
  color: var(--c-success);
}

.np-icon-system {
  background: var(--c-warning-bg);
  color: var(--c-warning);
}

.np-icon-mention {
  background: var(--c-danger-bg);
  color: var(--c-danger);
}

.np-item-text {
  flex: 1;
  min-width: 0;
}

.np-item-title {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
  display: flex;
  align-items: center;
  gap: var(--s-2);
  line-height: 1.4;
}

.np-unread-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--c-primary);
  flex-shrink: 0;
}

.np-item-body {
  font-size: var(--fs-12);
  color: var(--c-text-2);
  margin-top: 2px;
  line-height: 1.5;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.np-item-time {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  margin-top: var(--s-1);
  font-family: var(--font-mono);
}

.np-foot {
  padding: var(--s-2) var(--s-4);
  border-top: 1px solid var(--c-border);
  background: var(--c-surface-2);
  border-bottom-left-radius: var(--r-lg);
  border-bottom-right-radius: var(--r-lg);
}

.np-foot-hint {
  font-size: var(--fs-11);
  color: var(--c-text-3);
}

.np-head-actions {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
}

.np-clear {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-1) var(--s-2);
  border-radius: var(--r-sm);
  font-size: var(--fs-12);
  color: var(--c-text-3);
  background: transparent;
  border: none;
  cursor: pointer;
  transition: background var(--dur-fast), color var(--dur-fast);
}

.np-clear:hover:not(:disabled) {
  background: var(--c-danger-bg);
  color: var(--c-danger);
}

.np-clear:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.np-item-link-btn {
  margin-top: 4px;
  font-size: var(--fs-11);
  color: var(--c-primary);
  font-weight: 500;
  cursor: pointer;
  transition: opacity var(--dur-fast);
  background: transparent;
  border: none;
  padding: 0;
}
.np-item-link-btn:hover {
  opacity: 0.75;
}
</style>
