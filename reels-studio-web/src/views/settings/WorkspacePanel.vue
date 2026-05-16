<script setup lang="ts">
/**
 * 工作区设置 · TASK-M1-016 子页 1 · Step 2 API 对接实装
 *
 * 契约:collab/api-contracts/settings.http(stable 2026-04-11)
 * 后端 handoff:collab/handoff/2026-04-11-be-to-fe-m1-016-settings-ready.md
 *
 * 交付:
 *   - useQuery 拉 GET /v1/settings/workspace
 *   - 本地编辑态,与服务端 committed 态分离,dirty 检测
 *   - PUT /v1/settings/workspace 全量提交(name/description/autoCleanup)
 *   - 保存成功后 invalidateQueries + 友好 toast
 *   - type/workspaceId 只读展示
 *   - 权限不足(403001)友好文案
 */
import { computed, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useQuery, useMutation, useQueryClient } from '@tanstack/vue-query'
import { Save, RotateCcw, Settings, Loader2, ShieldAlert, AlertTriangle } from 'lucide-vue-next'
import { getWorkspaceSettings, updateWorkspaceSettings } from '@/api/settings'
import type {
  WorkspaceSettings,
  UpdateWorkspaceSettingsPayload,
} from '@/types/settings'
import { AppInput, AppTextarea } from '@/components/primitives'
import AppDialog from '@/components/primitives/AppDialog.vue'
import { deleteWorkspace } from '@/api/workspace'
import { useWorkspaceStore } from '@/stores/workspace'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const workspaceStore = useWorkspaceStore()
const authStore = useAuthStore()

// ===== 删除工作区 =====
const showDeleteDialog = ref(false)
const deleting = ref(false)
const deleteError = ref('')

async function onDeleteConfirm() {
  const wsId = workspaceStore.currentId
  if (!wsId) return
  deleting.value = true
  deleteError.value = ''
  try {
    await deleteWorkspace(wsId)
    showDeleteDialog.value = false
    workspaceStore.clear()
    await authStore.refreshWorkspaces()
    router.push('/workspace-select')
  } catch (e: unknown) {
    const code = (e as { code?: number }).code
    if (code === 400030) {
      deleteError.value = '组织内最后一个工作区不可删除'
    } else {
      deleteError.value = e instanceof Error ? e.message : '删除失败，请稍后重试'
    }
  } finally {
    deleting.value = false
  }
}

function onDeleteDialogClose() {
  if (deleting.value) return
  showDeleteDialog.value = false
  deleteError.value = ''
}

// ===== 拉数据 =====
const query = useQuery({
  queryKey: ['settings-workspace'],
  queryFn: async () => {
    const res = await getWorkspaceSettings()
    return res.data.data
  },
  // 403 / 404 不应自动 retry · 节省无效请求 + 让 isError 立即命中
  retry: (failureCount, err) => {
    const code = (err as { code?: number }).code
    if (code === 401002 || code === 403001 || code === 403003) return false
    return failureCount < 1
  },
})

// ===== 错误态 map(GET 路径 · 与 mutation onError map 区分 · GET 用 system:settings 权限)=====
const errorMessage = computed(() => {
  if (!query.isError.value) return null
  const err = query.error.value as { code?: number; message?: string } | null
  const code = err?.code ?? 0
  const map: Record<number, string> = {
    401002: '登录已过期,请重新登录',
    403001: '无权限访问系统设置(需要 system:settings 权限,请联系管理员)',
    403003: '未选择工作区,请先切换工作区',
    404002: '工作区不存在或已被删除',
  }
  return map[code] ?? err?.message ?? '加载工作区设置失败,请稍后重试'
})

function goBack() {
  router.push('/dashboard')
}

// ===== 编辑态(dirty detection)=====
// 从服务端 data 拷贝一份本地可变副本;reset 可回滚
type EditableFields = {
  name: string
  description: string
  autoCleanupEnabled: boolean
  autoCleanupRetentionDays: number
}

const form = reactive<EditableFields>({
  name: '',
  description: '',
  autoCleanupEnabled: true,
  autoCleanupRetentionDays: 30,
})

function hydrateFromServer(s: WorkspaceSettings) {
  form.name = s.name ?? ''
  form.description = s.description ?? ''
  form.autoCleanupEnabled = s.autoCleanup?.enabled ?? true
  form.autoCleanupRetentionDays = s.autoCleanup?.retentionDays ?? 30
}

watch(
  () => query.data.value,
  (next) => {
    if (next) hydrateFromServer(next)
  },
  { immediate: true },
)

const isDirty = computed(() => {
  const s = query.data.value
  if (!s) return false
  return (
    form.name !== (s.name ?? '') ||
    form.description !== (s.description ?? '') ||
    form.autoCleanupEnabled !== s.autoCleanup?.enabled ||
    form.autoCleanupRetentionDays !== s.autoCleanup?.retentionDays
  )
})

function resetForm() {
  if (query.data.value) hydrateFromServer(query.data.value)
}

// ===== 保存 =====
const queryClient = useQueryClient()
const toast = ref<{ type: 'ok' | 'err'; msg: string } | null>(null)

const mutation = useMutation({
  mutationFn: (payload: UpdateWorkspaceSettingsPayload) => updateWorkspaceSettings(payload),
  onSuccess: (res) => {
    queryClient.setQueryData(['settings-workspace'], res.data.data)
    toast.value = { type: 'ok', msg: '✓ 设置已保存' }
    setTimeout(() => (toast.value = null), 2500)
  },
  onError: (err) => {
    const code = (err as { code?: number }).code
    const map: Record<number, string> = {
      400001: '参数有误,请检查字段',
      401002: '登录已过期,请重新登录',
      403001: '无权限修改工作区设置(需要 workspace:manage 权限)',
      403003: '未选择工作区,请先切换工作区',
    }
    toast.value = {
      type: 'err',
      msg: map[code ?? 0] ?? (err instanceof Error ? err.message : '保存失败'),
    }
  },
})

function onSave() {
  if (!query.data.value) return
  const payload: UpdateWorkspaceSettingsPayload = {
    name: form.name,
    description: form.description,
    autoCleanup: {
      enabled: form.autoCleanupEnabled,
      retentionDays: form.autoCleanupRetentionDays,
    },
  }
  mutation.mutate(payload)
}

const typeLabel = computed(() =>
  query.data.value?.type === 'team' ? '团队工作区' : '个人工作区',
)

const updatedAtHuman = computed(() => {
  const t = query.data.value?.updatedAt
  if (!t) return null
  const d = new Date(t)
  return d.toLocaleString('zh-CN', { hour12: false })
})
</script>

<template>
  <div class="wp">
    <header class="wp-head">
      <div class="wp-head-left">
        <div class="wp-title">工作区设置</div>
        <div class="wp-sub">管理当前工作区的基本信息与回收站自动清理策略</div>
      </div>
      <div v-if="updatedAtHuman" class="wp-meta">更新于 {{ updatedAtHuman }}</div>
    </header>

    <!-- 加载态 -->
    <div v-if="query.isLoading.value" class="wp-loading">
      <Loader2 :size="20" :stroke-width="1.5" class="wp-spin" />
      <span>加载中…</span>
    </div>

    <!-- 错误态(friendly error view · M1-016 W7 nit 修复) -->
    <div v-else-if="query.isError.value" class="wp-error-card">
      <ShieldAlert :size="40" :stroke-width="1.5" class="wp-error-icon" />
      <div class="wp-error-title">无法加载系统设置</div>
      <div class="wp-error-msg">{{ errorMessage }}</div>
      <button type="button" class="btn-secondary btn-md" @click="goBack">
        返回仪表盘
      </button>
    </div>

    <!-- 正常态 -->
    <template v-else-if="query.data.value">
      <!-- 组 1 · 基本信息 -->
      <section class="wp-card">
        <div class="wp-card-title">基本信息</div>

        <div class="wp-row">
          <div class="wp-label">工作区代码</div>
          <div class="wp-ro">{{ query.data.value.workspaceId }}</div>
        </div>

        <div class="wp-row">
          <div class="wp-label">工作区类型</div>
          <div class="wp-ro">
            <span class="wp-badge">{{ typeLabel }}</span>
          </div>
        </div>

        <div class="wp-row">
          <div class="wp-label">名称 *</div>
          <div class="wp-field">
            <AppInput v-model="form.name" size="md" />
          </div>
        </div>

        <div class="wp-row">
          <div class="wp-label">描述</div>
          <div class="wp-field">
            <AppTextarea v-model="form.description" :rows="2" placeholder="可选,简要说明工作区用途" />
          </div>
        </div>
      </section>

      <!-- 组 2 · 自动清理 -->
      <section class="wp-card">
        <div class="wp-card-title">回收站自动清理</div>

        <label class="wp-row wp-row-check">
          <input
            type="checkbox"
            class="wp-check"
            :checked="form.autoCleanupEnabled"
            @change="form.autoCleanupEnabled = !form.autoCleanupEnabled"
          />
          <span>启用自动清理</span>
        </label>

        <div class="wp-row" :class="{ 'wp-row-disabled': !form.autoCleanupEnabled }">
          <div class="wp-label">保留天数</div>
          <div class="wp-field wp-field-narrow">
            <AppInput
              v-model.number="form.autoCleanupRetentionDays"
              type="number"
              size="md"
              :disabled="!form.autoCleanupEnabled"
            />
            <span class="wp-unit">天</span>
          </div>
        </div>
      </section>

      <!-- 动作条 -->
      <footer class="wp-actions">
        <div v-if="toast" class="wp-toast" :class="`wp-toast-${toast.type}`">
          {{ toast.msg }}
        </div>
        <div class="wp-actions-right">
          <button
            type="button"
            class="btn-secondary btn-md"
            :disabled="!isDirty || mutation.isPending.value"
            @click="resetForm"
          >
            <RotateCcw :size="14" :stroke-width="1.5" />
            重置
          </button>
          <button
            type="button"
            class="btn-primary btn-md"
            :disabled="!isDirty || mutation.isPending.value"
            @click="onSave"
          >
            <Save :size="14" :stroke-width="1.5" />
            {{ mutation.isPending.value ? '保存中…' : '保存修改' }}
          </button>
        </div>
      </footer>
      <!-- 危险区 -->
      <section class="wp-danger-zone">
        <div class="wp-card-title wp-danger-title">
          <AlertTriangle :size="14" :stroke-width="1.5" />
          危险操作
        </div>
        <div class="wp-danger-body">
          <div class="wp-danger-desc">
            <div class="wp-danger-name">删除工作区</div>
            <div class="wp-danger-hint">此操作不可撤销。工作区下的素材、脚本、成品数据将保留但无法通过此工作区访问。</div>
          </div>
          <button type="button" class="btn-danger btn-md" @click="showDeleteDialog = true">
            删除此工作区
          </button>

          <AppDialog
            :open="showDeleteDialog"
            title="删除工作区"
            size="sm"
            :closable="!deleting"
            @update:open="onDeleteDialogClose"
          >
            <template #default>
              <p class="wp-del-dlg-body">
                确认删除工作区「<strong>{{ query.data.value?.name }}</strong>」？<br>
                此操作不可撤销，工作区内数据将保留但无法通过此工作区访问。
              </p>
              <p v-if="deleteError" class="wp-del-dlg-err">{{ deleteError }}</p>
            </template>
            <template #footer>
              <button
                type="button"
                class="btn-secondary btn-md"
                :disabled="deleting"
                @click="onDeleteDialogClose"
              >
                取消
              </button>
              <button
                type="button"
                class="btn-danger btn-md"
                :disabled="deleting"
                @click="onDeleteConfirm"
              >
                <Loader2 v-if="deleting" :size="14" :stroke-width="1.5" class="wp-spin" />
                {{ deleting ? '删除中…' : '确认删除' }}
              </button>
            </template>
          </AppDialog>
        </div>
      </section>
    </template>

    <!-- 未 hydrated 空态(极少命中) -->
    <div v-else class="wp-empty">
      <Settings :size="32" :stroke-width="1.5" />
      <span>无法读取工作区设置</span>
    </div>
  </div>
</template>

<style scoped>
.wp {
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
}

.wp-head {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-5) var(--s-6);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-4);
}

.wp-title {
  font-size: var(--fs-19);
  font-weight: 700;
  color: var(--c-text);
  letter-spacing: -0.01em;
}

.wp-sub {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  margin-top: var(--s-1);
}

.wp-meta {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-family: var(--font-mono);
  flex-shrink: 0;
}

.wp-loading {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-8);
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  color: var(--c-text-3);
  font-size: var(--fs-13);
}

.wp-spin {
  animation: wp-spin 0.8s linear infinite;
}

@keyframes wp-spin {
  to { transform: rotate(360deg); }
}

.wp-error-card {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-10) var(--s-8);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--s-3);
  text-align: center;
}

.wp-error-icon {
  color: var(--c-warning);
  margin-bottom: var(--s-2);
}

.wp-error-title {
  font-size: var(--fs-17);
  font-weight: 600;
  color: var(--c-text);
  letter-spacing: -0.01em;
}

.wp-error-msg {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  max-width: 380px;
  line-height: 1.6;
  margin-bottom: var(--s-3);
}

.wp-empty {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  padding: var(--s-8);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--s-2);
  color: var(--c-text-3);
}

.wp-card {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-5) var(--s-6);
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
}

.wp-card-title {
  font-size: var(--fs-15);
  font-weight: 600;
  color: var(--c-text);
  padding-bottom: var(--s-2);
  border-bottom: 1px solid var(--c-border);
  margin-bottom: var(--s-2);
  display: flex;
  align-items: center;
  gap: var(--s-2);
}

.wp-card-title::before {
  content: '';
  width: 3px;
  height: 14px;
  background: var(--c-primary);
  border-radius: 2px;
}

.wp-row {
  display: grid;
  grid-template-columns: 140px 1fr;
  gap: var(--s-4);
  align-items: start;
}

.wp-row-check {
  grid-template-columns: auto 1fr;
  cursor: pointer;
  padding: var(--s-2) 0;
  align-items: center;
}

.wp-row-disabled {
  opacity: 0.55;
}

.wp-label {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  font-weight: 500;
  padding-top: 8px;
}

.wp-ro {
  font-size: var(--fs-13);
  color: var(--c-text);
  padding-top: 8px;
}

.wp-field {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  min-width: 0;
}

.wp-field-narrow {
  max-width: 180px;
}

.wp-unit {
  font-size: var(--fs-12);
  color: var(--c-text-3);
}

.wp-badge {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  padding: 2px var(--s-2);
  border-radius: var(--r-sm);
  font-size: var(--fs-12);
  font-weight: 500;
  background: var(--c-primary-bg);
  color: var(--c-primary);
}

.wp-check {
  width: 16px;
  height: 16px;
  accent-color: var(--c-primary);
  cursor: pointer;
  flex-shrink: 0;
}

.wp-actions {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-4) var(--s-6);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-4);
  position: sticky;
  bottom: var(--s-4);
  z-index: 5;
}

.wp-toast {
  padding: var(--s-1) var(--s-3);
  border-radius: var(--r-sm);
  font-size: var(--fs-12);
  font-weight: 500;
}

.wp-toast-ok {
  color: var(--c-success);
  background: var(--c-success-bg);
}

.wp-toast-err {
  color: var(--c-danger);
  background: var(--c-danger-bg);
}

.wp-actions-right {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  margin-left: auto;
}

/* 危险区 */
.wp-danger-zone {
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-5) var(--s-6);
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
  border: 1px solid var(--c-danger);
}

.wp-danger-title {
  color: var(--c-danger);
  border-bottom-color: color-mix(in srgb, var(--c-danger) 20%, transparent);
}

.wp-danger-body {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--s-4);
  flex-wrap: wrap;
}

.wp-danger-desc {
  flex: 1;
  min-width: 0;
}

.wp-danger-name {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
  margin-bottom: var(--s-1);
}

.wp-danger-hint {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  line-height: 1.6;
}

.wp-del-dlg-body {
  font-size: var(--fs-13);
  color: var(--c-text-secondary);
  line-height: 1.6;
  margin: 0 0 var(--s-2);
}

.wp-del-dlg-err {
  font-size: var(--fs-12);
  color: var(--c-danger);
  margin: 0;
}

.btn-danger {
  background: var(--c-danger);
  color: #fff;
  border: none;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: var(--s-2);
  border-radius: var(--r-md);
  font-size: var(--fs-13);
  font-weight: 500;
  padding: 0 var(--s-4);
  height: 36px;
  transition: opacity 0.15s;
}

.btn-danger:hover:not(:disabled) {
  opacity: 0.85;
}

.btn-danger:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
</style>
