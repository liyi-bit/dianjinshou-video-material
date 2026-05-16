<script setup lang="ts">
import { ref, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRight, Plus, Loader2 } from 'lucide-vue-next'
import dayjs from 'dayjs'
import relativeTime from 'dayjs/plugin/relativeTime'
import 'dayjs/locale/zh-cn'
import { useQueryClient } from '@tanstack/vue-query'
import { useAuthStore } from '@/stores/auth'
import { useWorkspaceStore } from '@/stores/workspace'
import CreateWorkspaceDialog from '@/components/workspace/CreateWorkspaceDialog.vue'

dayjs.extend(relativeTime)
dayjs.locale('zh-cn')

const auth = useAuthStore()
const workspace = useWorkspaceStore()
const queryClient = useQueryClient()
const route = useRoute()
const router = useRouter()

const switching = ref<number | null>(null)
const errorMsg = ref('')
const showCreateDialog = ref(false)

async function onWorkspaceCreated() {
  await auth.refreshWorkspaces()
}

// 后端 listWorkspaces 已按 lastAccessedAt DESC NULLS LAST 排序
const workspaces = computed(() => auth.workspaces)

// 只有超管或任意工作区中担任 org_admin 的用户才显示「创建新工作区」
const canCreateWorkspace = computed(() =>
  auth.user?.isSuperAdmin ||
  auth.workspaces.some((ws) => ws.myRole === 'org_admin'),
)

function formatLastAccessed(iso: string | null): string | null {
  if (!iso) return null
  return `上次访问:${dayjs(iso).fromNow()}`
}

// 给每个工作区分配一个稳定的渐变配色(按 id 取模)
const gradients = [
  'linear-gradient(135deg, #E89200, #E11D74)',
  'linear-gradient(135deg, #2FA95A, #34C074)',
  'linear-gradient(135deg, #D4AF37, #E6C558)',
  'linear-gradient(135deg, #8B5CF6, #5856D6)',
  'linear-gradient(135deg, #FF6B6B, #FFE66D)',
]
function gradientFor(id: number): string {
  return gradients[id % gradients.length]
}

async function onPick(workspaceId: number) {
  if (switching.value) return
  errorMsg.value = ''
  switching.value = workspaceId
  try {
    await auth.switchTo(workspaceId)
    workspace.select(workspaceId)
    // 切换工作区后清空所有缓存，避免旧工作区数据残留
    queryClient.clear()
    const redirect = (route.query.redirect_uri as string) || '/dashboard'
    router.push(redirect)
  } catch (e) {
    errorMsg.value = e instanceof Error ? e.message : '切换工作区失败'
  } finally {
    switching.value = null
  }
}

async function onLogout() {
  await auth.logout()
  workspace.clear()
  queryClient.clear()
  router.push('/login')
}

function shortLabel(name: string): string {
  const trimmed = name?.trim() ?? ''
  if (!trimmed) return '?'
  // 取前 2 个字符,中文两个字刚好,英文名取首字母大写
  if (/[\u4e00-\u9fa5]/.test(trimmed)) return trimmed.slice(0, 2)
  return trimmed.slice(0, 2).toUpperCase()
}
</script>

<template>
  <div class="ws-shell">
    <div class="ws-card">
      <header class="ws-brand">
        <div class="ws-logo">R</div>
        <h1 class="ws-title">选择工作区</h1>
        <p class="ws-sub">
          你好,{{ auth.user?.displayName ?? '用户' }} 👋 选择一个工作区开始工作
        </p>
      </header>

      <p v-if="errorMsg" class="ws-error">{{ errorMsg }}</p>

      <div v-if="workspaces.length === 0" class="ws-empty">
        暂无可访问的工作区,请联系管理员
      </div>

      <div v-else class="ws-list">
        <button
          v-for="ws in workspaces"
          :key="ws.id"
          type="button"
          class="ws-row"
          :class="{ 'ws-row-switching': switching === ws.id }"
          :disabled="switching !== null"
          @click="onPick(ws.id)"
        >
          <div class="ws-row-logo" :style="{ background: gradientFor(ws.id) }">
            {{ shortLabel(ws.name) }}
          </div>

          <div class="ws-row-main">
            <div class="ws-row-name">{{ ws.name }}</div>
            <div class="ws-row-meta">
              {{ ws.memberCount }} 名成员 ·
              {{ ws.stats.assetCount }} 条素材 ·
              {{ ws.stats.scriptCount }} 个脚本 ·
              {{ ws.stats.finalCount }} 个成品
            </div>
            <div v-if="formatLastAccessed(ws.lastAccessedAt)" class="ws-row-last">
              {{ formatLastAccessed(ws.lastAccessedAt) }}
            </div>
          </div>

          <div class="ws-row-tail">
            <Loader2
              v-if="switching === ws.id"
              :size="16"
              :stroke-width="2"
              class="ws-spin"
            />
            <ArrowRight v-else :size="16" :stroke-width="1.5" class="ws-arrow" />
          </div>
        </button>
      </div>

      <footer class="ws-foot">
        <template v-if="canCreateWorkspace">
          <button type="button" class="ws-foot-link ws-foot-primary" @click="showCreateDialog = true">
            <Plus :size="12" :stroke-width="2" />
            创建新工作区
          </button>
          <span class="ws-foot-sep">|</span>
        </template>
        <a class="ws-foot-link" @click="onLogout">退出登录</a>
      </footer>
    </div>
  </div>

  <CreateWorkspaceDialog
    v-model:open="showCreateDialog"
    @created="onWorkspaceCreated"
  />
</template>

<style scoped>
.ws-shell {
  min-height: 100vh;
  background: var(--c-bg);
  padding: var(--s-8) var(--s-6);
  display: flex;
  align-items: center;
  justify-content: center;
}

.ws-card {
  width: 520px;
  max-width: 100%;
}

/* ---------- 品牌区 ---------- */
.ws-brand {
  text-align: center;
  margin-bottom: var(--s-6);
}

.ws-logo {
  width: 52px;
  height: 52px;
  border-radius: var(--r-md);
  background: var(--grad-gold-metal);
  color: var(--c-ink);
  font-size: var(--fs-22);
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  margin: 0 auto var(--s-4);
  box-shadow: var(--sh-logo-glow);
}

.ws-title {
  font-size: var(--fs-28);
  font-weight: 600;
  color: var(--c-text);
  letter-spacing: -0.025em;
  line-height: 1.15;
}

.ws-sub {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  margin-top: var(--s-1);
}

.ws-error {
  font-size: var(--fs-13);
  color: var(--c-danger);
  background: var(--c-danger-bg);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  border-left: 3px solid var(--c-danger);
  margin-bottom: var(--s-4);
}

.ws-empty {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  padding: var(--s-8);
  text-align: center;
  color: var(--c-text-2);
  font-size: var(--fs-13);
  box-shadow: var(--sh-2);
}

/* ---------- 工作区列表 ---------- */
.ws-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: var(--s-5);
}

.ws-row {
  width: 100%;
  display: flex;
  align-items: center;
  gap: var(--s-4);
  padding: var(--s-4) var(--s-5);
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  text-align: left;
  cursor: pointer;
  transition: border-color var(--dur-fast),
              background var(--dur-fast),
              transform var(--dur-fast),
              box-shadow var(--dur-fast);
}

.ws-row:hover:not(:disabled) {
  border-color: var(--c-border-2);
  background: var(--c-surface);
  transform: translateY(-1px);
  box-shadow: var(--sh-2);
}

.ws-row:first-child:not(:disabled) {
  border-color: var(--c-primary);
  box-shadow: 0 0 0 3px var(--c-primary-bg);
}

.ws-row:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.ws-row-switching {
  border-color: var(--c-primary);
  background: var(--c-primary-bg);
}

.ws-row-logo {
  width: 44px;
  height: 44px;
  flex-shrink: 0;
  border-radius: 10px;
  color: #fff;
  font-size: var(--fs-14);
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: var(--sh-1);
}

.ws-row-main {
  flex: 1;
  min-width: 0;
}

.ws-row-name {
  font-size: var(--fs-14);
  font-weight: 600;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ws-row-meta {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  margin-top: 2px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ws-row-last {
  font-size: var(--fs-11);
  color: var(--c-primary);
  margin-top: 4px;
  font-weight: 500;
}

.ws-row-tail {
  flex-shrink: 0;
  color: var(--c-text-3);
}

.ws-row:hover:not(:disabled) .ws-arrow {
  color: var(--c-primary);
  transform: translateX(2px);
  transition: all var(--dur-fast);
}

.ws-spin {
  color: var(--c-primary);
  animation: ws-spin 0.8s linear infinite;
}

@keyframes ws-spin {
  to { transform: rotate(360deg); }
}

/* ---------- 底部链接 ---------- */
.ws-foot {
  text-align: center;
  display: flex;
  justify-content: center;
  align-items: center;
  gap: var(--s-3);
  font-size: var(--fs-12);
}

.ws-foot-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--c-text-3);
  cursor: pointer;
  transition: color var(--dur-fast);
}

.ws-foot-link:hover {
  color: var(--c-primary);
}

.ws-foot-primary {
  color: var(--c-primary);
  font-weight: 500;
}

.ws-foot-sep {
  color: var(--c-border-2);
}
</style>
