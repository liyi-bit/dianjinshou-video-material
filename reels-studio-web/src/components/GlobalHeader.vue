<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useQuery } from '@tanstack/vue-query'
import { Bell, Cpu, Download, LogOut, RefreshCw, Puzzle, Settings, Users, UserCircle } from 'lucide-vue-next'
import { useAuthStore } from '@/stores/auth'
import { useWorkspaceStore } from '@/stores/workspace'
import { useTaskCenterStore } from '@/stores/taskCenter'
import {
  AppDropdownMenu,
  AppDropdownMenuItem,
  AppDropdownMenuSeparator,
  AppPopover,
} from '@/components/primitives'
import NotificationPanel from '@/components/NotificationPanel.vue'
import AiParseDialog from '@/components/AiParseDialog.vue'
import { getUnreadCount } from '@/api/notification'
import { listAiParseTasks } from '@/api/asset-ai-parse'
import { useRole } from '@/composables/useRole'
const { canManageTeam } = useRole()

const auth = useAuthStore()
const workspace = useWorkspaceStore()
const taskCenter = useTaskCenterStore()
const router = useRouter()
const route = useRoute()

// TASK-M1-017 Step 2 · 30s 轮询未读数 · be 推荐频率(brainstorming Q4)
const unreadQ = useQuery({
  queryKey: ['notifications-unread'],
  queryFn: async () => {
    const res = await getUnreadCount()
    return res.data.data
  },
  // 登录态才跑 · 未登录时不轮询(避免 401 污染)
  enabled: computed(() => auth.isAuthenticated && workspace.hasWorkspace),
  refetchInterval: 30_000,
  // 无权限错误不 retry
  retry: (failureCount, err) => {
    const code = (err as { code?: number }).code
    if (code === 401002 || code === 403003) return false
    return failureCount < 1
  },
})

const unreadCount = computed(() => unreadQ.data.value?.total ?? 0)

// 通知面板 Popover 开关
const notificationOpen = ref(false)

function onNotificationPanelClose() {
  notificationOpen.value = false
}

// F2 · AI 任务面板 · 10s 轮询活跃任务数(pending+running)
const aiTasksQ = useQuery({
  queryKey: ['ai-tasks-active-count'],
  queryFn: async () => {
    const res = await listAiParseTasks({ status: 'pending,running', pageSize: 1, level: 'P1,P2' })
    return res.data.data
  },
  enabled: computed(() => auth.isAuthenticated && workspace.hasWorkspace),
  refetchInterval: 10_000,
  retry: (failureCount, err) => {
    const code = (err as { code?: number }).code
    if (code === 401002 || code === 403003) return false
    return failureCount < 1
  },
})

const aiTasksActiveCount = computed(() => aiTasksQ.data.value?.total ?? 0)

function toggleAiDialog() {
  if (taskCenter.isOpen) taskCenter.close()
  else taskCenter.open('ai')
}

// P3.6 · 采集任务面板 · 8s 轮询活跃采集任务数 + 失败检查
const captureTasksQ = useQuery({
  queryKey: ['capture-tasks-active-count'],
  queryFn: async () => {
    const res = await listAiParseTasks({ status: 'pending,running', pageSize: 1, level: 'CAPTURE' })
    return res.data.data
  },
  enabled: computed(() => auth.isAuthenticated && workspace.hasWorkspace),
  refetchInterval: 8_000,
  retry: (failureCount, err) => {
    const code = (err as { code?: number }).code
    if (code === 401002 || code === 403003) return false
    return failureCount < 1
  },
})

const captureFailedQ = useQuery({
  queryKey: ['capture-tasks-failed-count'],
  queryFn: async () => {
    const res = await listAiParseTasks({ status: 'failed', pageSize: 1, level: 'CAPTURE' })
    return res.data.data
  },
  enabled: computed(() => auth.isAuthenticated && workspace.hasWorkspace),
  refetchInterval: 30_000,
  retry: (failureCount, err) => {
    const code = (err as { code?: number }).code
    if (code === 401002 || code === 403003) return false
    return failureCount < 1
  },
})

const captureActiveCount = computed(() => captureTasksQ.data.value?.total ?? 0)
const captureFailedCount = computed(() => captureFailedQ.data.value?.total ?? 0)
const captureRunning = computed(() => captureActiveCount.value > 0)

function openCaptureDialog() {
  taskCenter.open('capture')
}

// 脚本生成任务面板 · 8s 轮询进行中任务数
const scriptGenQ = useQuery({
  queryKey: ['script-gen-active-count'],
  queryFn: async () => {
    const res = await listAiParseTasks({ status: 'pending,running', pageSize: 1, level: 'SCRIPT_GEN' })
    return res.data.data
  },
  enabled: computed(() => auth.isAuthenticated && workspace.hasWorkspace),
  refetchInterval: 8_000,
  retry: (failureCount, err) => {
    const code = (err as { code?: number }).code
    if (code === 401002 || code === 403003) return false
    return failureCount < 1
  },
})

const scriptGenActiveCount = computed(() => scriptGenQ.data.value?.total ?? 0)
const scriptGenRunning = computed(() => scriptGenActiveCount.value > 0)

function openScriptGenDialog() {
  taskCenter.open('script-gen')
}

// P3.6 · 浏览器插件 toast 跳「查看进度」时,主站 URL 带 ?openTasks=capture,
// 监听到就自动弹任务面板并切到「采集」tab,然后清掉 query
watch(
  () => route.query.openTasks,
  (v) => {
    if (v === 'capture' || v === 'ai' || v === 'transcript' || v === 'hotspot' || v === 'all') {
      taskCenter.open(v)
      // 清 query,避免刷新又弹一次
      const q = { ...route.query }
      delete q.openTasks
      router.replace({ path: route.path, query: q })
    }
  },
  { immediate: true },
)

async function onLogout() {
  await auth.logout()
  workspace.clear()
  router.push('/login')
}

function onSwitchWorkspace() {
  router.push({ name: 'workspace-select' })
}

function onOpenSettings() {
  router.push('/settings/workspace')
}

function onOpenProfile() {
  router.push('/settings/profile')
}

function onOpenTeam() {
  router.push('/team')
}

function initials(name: string | undefined) {
  if (!name) return '?'
  return name.slice(0, 1).toUpperCase()
}

const extPopoverOpen = ref(false)
</script>

<template>
  <header class="gh">
    <div class="gh-left">
      <div class="gh-logo">R</div>
      <div class="gh-brand">
        <span class="gh-brand-name">点金手内容岛</span>
        <span class="gh-brand-tagline">全域素材智能打标</span>
      </div>
    </div>

    <div class="gh-right">
      <AppPopover
        :open="notificationOpen"
        side="bottom"
        align="end"
        :offset="8"
        @update:open="(v) => (notificationOpen = v)"
      >
        <template #trigger>
          <button class="gh-icon-btn" type="button" title="通知">
            <Bell :size="18" :stroke-width="1.5" />
            <span v-if="unreadCount > 0" class="gh-pill">
              {{ unreadCount > 99 ? '99+' : unreadCount }}
            </span>
          </button>
        </template>
        <NotificationPanel @close="onNotificationPanelClose" />
      </AppPopover>

      <!-- 采集任务(P3.6 浏览器插件) -->
      <button
        class="gh-icon-btn gh-capture-btn"
        :class="{ 'is-running': captureRunning, 'has-failed': captureFailedCount > 0 }"
        type="button"
        :title="captureRunning ? `采集中 · ${captureActiveCount} 个任务` : '采集任务'"
        @click="openCaptureDialog"
      >
        <Download :size="18" :stroke-width="1.5" />
        <span v-if="captureActiveCount > 0" class="gh-pill gh-pill-capture">
          {{ captureActiveCount > 99 ? '99+' : captureActiveCount }}
        </span>
        <span v-else-if="captureFailedCount > 0" class="gh-capture-dot" />
      </button>

      <!-- 脚本生成任务 Pill -->
      <button
        v-if="scriptGenRunning"
        type="button"
        class="gh-scriptgen-pill"
        :title="`脚本生成中 · ${scriptGenActiveCount} 个任务`"
        @click="openScriptGenDialog"
      >
        <span class="gh-scriptgen-dot" />
        脚本生成中 ({{ scriptGenActiveCount }})
      </button>

      <!-- AI 解析任务 Dialog -->
      <button class="gh-icon-btn" type="button" title="AI 解析任务" @click="toggleAiDialog">
        <Cpu :size="18" :stroke-width="1.5" />
        <span v-if="aiTasksActiveCount > 0" class="gh-pill gh-pill-ai">
          {{ aiTasksActiveCount > 99 ? '99+' : aiTasksActiveCount }}
        </span>
      </button>
      <AiParseDialog
        :open="taskCenter.isOpen"
        :initial-tab="taskCenter.tab"
        @update:open="(v) => taskCenter.setOpen(v)"
      />

      <!-- 浏览器插件下载 -->
      <AppPopover
        :open="extPopoverOpen"
        side="bottom"
        align="end"
        :offset="8"
        @update:open="(v) => (extPopoverOpen = v)"
      >
        <template #trigger>
          <button class="gh-icon-btn" type="button" title="浏览器插件">
            <Puzzle :size="18" :stroke-width="1.5" />
          </button>
        </template>
        <div class="gh-ext-panel">
          <div class="gh-ext-title">浏览器插件</div>
          <div class="gh-ext-desc">采集抖音、小红书等平台视频，直接入库 Reels Studio</div>
          <ol class="gh-ext-steps">
            <li>点击下载，解压得到 <code>reels-studio-extension</code> 文件夹</li>
            <li>打开浏览器 <code>chrome://extensions</code></li>
            <li>开启右上角「开发者模式」</li>
            <li>点击「加载已解压的扩展程序」，选择解压后的文件夹</li>
          </ol>
          <a class="gh-ext-download" href="/downloads/reels-studio-extension.zip" download>
            <Download :size="14" :stroke-width="1.5" />
            下载插件包
          </a>
        </div>
      </AppPopover>

      <div class="gh-user">
        <AppDropdownMenu align="end" :offset="8">
          <template #trigger>
            <button class="gh-user-btn" type="button">
              <span class="gh-avatar">{{ initials(auth.user?.displayName) }}</span>
              <span class="gh-user-name">{{ auth.user?.displayName ?? '未登录' }}</span>
            </button>
          </template>

          <div class="gh-menu-head">
            <div class="gh-menu-name">{{ auth.user?.displayName ?? '未登录' }}</div>
            <div class="gh-menu-email">{{ auth.user?.email }}</div>
            <div v-if="workspace.current" class="gh-menu-ws">
              <span>当前工作区</span>
              <strong>{{ workspace.current.name }}</strong>
            </div>
          </div>
          <AppDropdownMenuSeparator />
          <AppDropdownMenuItem @select="onOpenProfile">
            <template #leading>
              <UserCircle :size="16" :stroke-width="1.5" />
            </template>
            个人信息
          </AppDropdownMenuItem>
          <AppDropdownMenuItem @select="onSwitchWorkspace">
            <template #leading>
              <RefreshCw :size="16" :stroke-width="1.5" />
            </template>
            切换工作区
          </AppDropdownMenuItem>
          <AppDropdownMenuItem v-if="canManageTeam" @select="onOpenTeam">
            <template #leading>
              <Users :size="16" :stroke-width="1.5" />
            </template>
            团队管理
          </AppDropdownMenuItem>
          <AppDropdownMenuItem v-if="canManageTeam" @select="onOpenSettings">
            <template #leading>
              <Settings :size="16" :stroke-width="1.5" />
            </template>
            系统设置
          </AppDropdownMenuItem>
          <AppDropdownMenuSeparator />
          <AppDropdownMenuItem variant="danger" @select="onLogout">
            <template #leading>
              <LogOut :size="16" :stroke-width="1.5" />
            </template>
            退出登录
          </AppDropdownMenuItem>
        </AppDropdownMenu>
      </div>
    </div>
  </header>
</template>

<style scoped>
.gh {
  height: 52px;
  background: var(--c-ink);
  border-bottom: 1px solid var(--c-ink-3);
  display: flex;
  align-items: center;
  padding: 0 var(--s-6);
  gap: var(--s-6);
}

.gh-left {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  flex-shrink: 0;
}

.gh-logo {
  width: 28px;
  height: 28px;
  border-radius: var(--r-sm);
  background: var(--grad-gold-metal);
  color: var(--c-ink);
  font-size: var(--fs-15);
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: var(--sh-logo-glow);
}

.gh-brand {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.gh-brand-name {
  font-size: var(--fs-15);
  font-weight: 700;
  color: var(--c-ink-text);
  letter-spacing: -0.01em;
  line-height: 1.25;
  white-space: nowrap;
}

.gh-brand-tagline {
  font-size: 10px;
  font-weight: 500;
  color: var(--c-ink-text-2);
  letter-spacing: 0.1em;
  line-height: 1;
  white-space: nowrap;
  padding-bottom: 1px;
}

.gh-right {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: var(--s-1);
  flex-shrink: 0;
}

.gh-icon-btn {
  position: relative;
  width: 32px;
  height: 32px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: var(--r-sm);
  color: var(--c-ink-text-2);
  transition: all var(--dur-fast);
}

.gh-icon-btn:hover {
  background: rgba(245, 237, 214, 0.08);
  color: var(--c-ink-text);
}

.gh-pill {
  position: absolute;
  top: 4px;
  right: 4px;
  min-width: 14px;
  height: 14px;
  padding: 0 4px;
  border-radius: 7px;
  background: var(--c-danger);
  color: white;
  font-size: var(--fs-11);
  font-weight: 600;
  line-height: 14px;
  text-align: center;
  box-shadow: var(--sh-1);
}

/* AI 任务徽章 · 紫色(区别于通知红色徽章) */
.gh-pill-ai {
  background: var(--c-purple);
}

/* P3.6 · 采集任务徽章 · 蓝色 */
.gh-pill-capture {
  background: var(--c-primary);
}

/* 采集按钮:运行中绿色脉冲,有失败时图标变红 */
.gh-capture-btn.is-running {
  color: var(--c-success);
  animation: gh-capture-pulse 2s ease-in-out infinite;
}
.gh-capture-btn.has-failed:not(.is-running) {
  color: var(--c-danger);
}
.gh-capture-dot {
  position: absolute;
  top: 6px;
  right: 6px;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--c-danger);
  box-shadow: 0 0 0 2px var(--c-surface);
}
@keyframes gh-capture-pulse {
  0%, 100% { opacity: 1; }
  50%      { opacity: 0.55; }
}

.gh-user {
  margin-left: var(--s-2);
}

.gh-user-btn {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-1) var(--s-2);
  border-radius: var(--r-sm);
  color: var(--c-ink-text);
  transition: background var(--dur-fast);
  cursor: pointer;
}

.gh-user-btn:hover,
.gh-user-btn[data-state='open'] {
  background: rgba(245, 237, 214, 0.08);
}

.gh-avatar {
  width: 28px;
  height: 28px;
  border-radius: 14px;
  background: linear-gradient(135deg, var(--c-primary), var(--c-purple));
  color: white;
  font-size: var(--fs-13);
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: var(--sh-1);
}

.gh-user-name {
  font-size: var(--fs-13);
  color: var(--c-ink-text);
  max-width: 120px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.gh-menu-head {
  padding: var(--s-3) var(--s-3) var(--s-2);
}

.gh-menu-name {
  font-size: var(--fs-15);
  font-weight: 600;
  color: var(--c-text);
}

.gh-menu-email {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  margin-top: 2px;
}

.gh-menu-ws {
  margin-top: var(--s-3);
  padding-top: var(--s-3);
  border-top: 1px solid var(--c-border);
  font-size: var(--fs-12);
  color: var(--c-text-3);
}

.gh-menu-ws strong {
  display: block;
  margin-top: 2px;
  color: var(--c-primary);
  font-size: var(--fs-13);
  font-weight: 600;
}

/* 脚本生成 Pill 指示器 */
.gh-scriptgen-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px var(--s-3);
  border-radius: 999px;
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-size: var(--fs-12);
  font-weight: 500;
  border: 1px solid color-mix(in srgb, var(--c-primary) 25%, transparent);
  cursor: pointer;
  transition: all var(--dur-fast);
}

.gh-scriptgen-pill:hover {
  background: color-mix(in srgb, var(--c-primary) 15%, transparent);
}

.gh-scriptgen-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--c-primary);
  flex-shrink: 0;
  animation: gh-scriptgen-pulse 1.5s ease-in-out infinite;
}

@keyframes gh-scriptgen-pulse {
  0%, 100% { opacity: 1; transform: scale(1); }
  50%      { opacity: 0.5; transform: scale(0.8); }
}

/* 浏览器插件下载面板 */
.gh-ext-panel {
  width: 280px;
  padding: var(--s-4);
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
  background: var(--c-surface);
}

.gh-ext-title {
  font-size: var(--fs-14);
  font-weight: 600;
  color: var(--c-text);
}

.gh-ext-desc {
  font-size: var(--fs-12);
  color: var(--c-text-2);
  line-height: 1.5;
}

.gh-ext-steps {
  margin: 0;
  padding-left: var(--s-4);
  display: flex;
  flex-direction: column;
  gap: var(--s-1);
}

.gh-ext-steps li {
  font-size: var(--fs-12);
  color: var(--c-text-2);
  line-height: 1.5;
}

.gh-ext-steps code {
  font-family: var(--font-mono);
  font-size: var(--fs-11);
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: 3px;
  padding: 0 4px;
  color: var(--c-text);
}

.gh-ext-download {
  display: inline-flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  background: var(--c-primary);
  color: #fff;
  font-size: var(--fs-12);
  font-weight: 600;
  text-decoration: none;
  align-self: flex-start;
  transition: background var(--dur-fast);
}

.gh-ext-download:hover {
  background: var(--c-primary-hover);
}
</style>
