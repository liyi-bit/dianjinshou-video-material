<script setup lang="ts">
/**
 * 素材库管理页 · /library/manage
 *
 * 功能:
 *   - 列表:当前工作区所有素材库 + 资产数 / 大小 / 文件夹数(走 /stats)
 *   - 新建:复用 NewLibraryDialog
 *   - 编辑:名称 / 描述 / 访问设置
 *   - 删除:后端 soft delete + 级联文件夹/素材,二次确认
 *   - 进入:跳转回 /library 并选中该库
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import {
  ArrowLeft, Plus, Pencil, Trash2, FolderOpen, Loader2, Search, Library as LibraryIcon,
} from 'lucide-vue-next'
import { useLibraryStore } from '@/stores/library'
import {
  listLibraries,
  updateLibrary,
  getLibraryStats,
} from '@/api/library'
import type { LibraryDTO, LibraryAccessType, CreateLibraryPayload, UpdateLibraryPayload } from '@/types/library'
import NewLibraryDialog from '@/components/library/NewLibraryDialog.vue'
import { AppInput, AppTextarea, AppSelect, AppDialog } from '@/components/primitives'
import { formatFileSize } from '@/utils/format'

const router = useRouter()
const libraryStore = useLibraryStore()
const qc = useQueryClient()

// ── 列表 ─────────────────────────────────────────────────────────────────────
const listQuery = useQuery({
  queryKey: ['library-manage-list'] as const,
  queryFn: async () => {
    const res = await listLibraries()
    return res.data.data ?? []
  },
})

const libraries = computed<LibraryDTO[]>(() => listQuery.data.value ?? [])

// ── 搜索 ─────────────────────────────────────────────────────────────────────
const keyword = ref('')
const filtered = computed(() => {
  const q = keyword.value.trim().toLowerCase()
  if (!q) return libraries.value
  return libraries.value.filter(
    l => l.name.toLowerCase().includes(q) || l.libraryId.toLowerCase().includes(q),
  )
})

// ── 逐行拉 stats(一次性、不重试、静默失败) ──────────────────────────────────
const statsMap = reactive<Record<number, { assetCount: number; totalSize: number; folderCount: number }>>({})

async function loadStats(ids: number[]) {
  await Promise.all(
    ids.map(async (id) => {
      if (statsMap[id]) return
      try {
        const res = await getLibraryStats(id)
        const s = res.data.data
        statsMap[id] = {
          assetCount: s.assetCount,
          totalSize: s.totalSize,
          folderCount: s.folderCount,
        }
      } catch {
        statsMap[id] = { assetCount: 0, totalSize: 0, folderCount: 0 }
      }
    }),
  )
}

// 列表加载成功后批量拉 stats
onMounted(async () => {
  await listQuery.refetch()
  loadStats(libraries.value.map(l => l.id))
})

// ── 新建 ─────────────────────────────────────────────────────────────────────
const createDialogOpen = ref(false)

async function onCreate(payload: CreateLibraryPayload) {
  try {
    await libraryStore.create(payload)
    createDialogOpen.value = false
    qc.invalidateQueries({ queryKey: ['library-manage-list'] })
    await listQuery.refetch()
    loadStats(libraries.value.map(l => l.id))
    showToast('已创建')
  } catch (e) {
    showToast(e instanceof Error ? e.message : '创建失败')
  }
}

// ── 编辑 ─────────────────────────────────────────────────────────────────────
const editDialog = ref<{
  id: number
  name: string
  description: string
  accessType: LibraryAccessType
} | null>(null)
const editSubmitting = ref(false)
const editError = ref<string | null>(null)

const accessOptions: { label: string; value: LibraryAccessType; description: string }[] = [
  { label: '👥 团队可见', value: 'team',    description: '工作区成员可见' },
  { label: '🔒 小组可见', value: 'group',   description: '指定团队组可见' },
  { label: '🙈 仅自己',   value: 'private', description: '只有创建者可见' },
]

const accessLabel: Record<LibraryAccessType, string> = {
  team: '团队可见',
  group: '小组可见',
  private: '仅自己',
}

function openEdit(lib: LibraryDTO) {
  editDialog.value = {
    id: lib.id,
    name: lib.name,
    description: lib.description ?? '',
    accessType: lib.accessType,
  }
  editError.value = null
}
function closeEdit() {
  if (editSubmitting.value) return
  editDialog.value = null
  editError.value = null
}
async function submitEdit() {
  if (!editDialog.value) return
  const name = editDialog.value.name.trim()
  if (!name) {
    editError.value = '请输入素材库名称'
    return
  }
  if (name.length > 200) {
    editError.value = '名称上限 200 字'
    return
  }
  editSubmitting.value = true
  editError.value = null
  try {
    const payload: UpdateLibraryPayload = {
      name,
      description: editDialog.value.description.trim() || undefined,
      accessType: editDialog.value.accessType,
    }
    await updateLibrary(editDialog.value.id, payload)
    editDialog.value = null
    await listQuery.refetch()
    // 如果编辑的是当前选中的库,store 也要刷新
    await libraryStore.fetchAll()
    showToast('已更新')
  } catch (e) {
    editError.value = e instanceof Error ? e.message : '更新失败'
  } finally {
    editSubmitting.value = false
  }
}

// ── 删除 ─────────────────────────────────────────────────────────────────────
const deleteDialog = ref<{ lib: LibraryDTO; confirmText: string } | null>(null)
const deleteSubmitting = ref(false)
const deleteError = ref<string | null>(null)

function openDelete(lib: LibraryDTO) {
  deleteDialog.value = { lib, confirmText: '' }
  deleteError.value = null
}
function closeDelete() {
  if (deleteSubmitting.value) return
  deleteDialog.value = null
  deleteError.value = null
}

const canConfirmDelete = computed(() =>
  deleteDialog.value != null &&
  deleteDialog.value.confirmText.trim() === deleteDialog.value.lib.name,
)

async function confirmDelete() {
  if (!deleteDialog.value || !canConfirmDelete.value) return
  deleteSubmitting.value = true
  deleteError.value = null
  try {
    await libraryStore.remove(deleteDialog.value.lib.id)
    deleteDialog.value = null
    await listQuery.refetch()
    showToast('已删除')
  } catch (e) {
    deleteError.value = e instanceof Error ? e.message : '删除失败'
  } finally {
    deleteSubmitting.value = false
  }
}

// ── 进入(跳回素材库页面) ────────────────────────────────────────────────────
function enterLibrary(lib: LibraryDTO) {
  libraryStore.select(lib.id)
  router.push({ name: 'library' })
}

// ── Toast ────────────────────────────────────────────────────────────────────
const toastMsg = ref<string | null>(null)
let toastTimer: number | undefined
function showToast(msg: string) {
  toastMsg.value = msg
  if (toastTimer) window.clearTimeout(toastTimer)
  toastTimer = window.setTimeout(() => { toastMsg.value = null }, 2200)
}

// ── 颜色 ─────────────────────────────────────────────────────────────────────
const gradients = [
  'linear-gradient(135deg, #D4AF37, #E6C558)',
  'linear-gradient(135deg, #E89200, #E11D74)',
  'linear-gradient(135deg, #2FA95A, #34C074)',
  'linear-gradient(135deg, #8B5CF6, #5856D6)',
  'linear-gradient(135deg, #667eea, #764ba2)',
]
function gradientFor(id: number): string {
  return gradients[id % gradients.length]
}
function initialOf(name: string): string {
  const trimmed = name?.trim() ?? ''
  return trimmed ? trimmed.slice(0, 1) : '?'
}

function goBack() {
  router.push({ name: 'library' })
}
</script>

<template>
  <div class="lm">
    <!-- 顶部操作栏 -->
    <header class="lm-head">
      <button type="button" class="lm-back" @click="goBack">
        <ArrowLeft :size="16" :stroke-width="1.5" />
        返回素材库
      </button>
      <div class="lm-title">
        <LibraryIcon :size="20" :stroke-width="1.5" />
        <h1>素材库管理</h1>
      </div>
      <div class="lm-head-actions">
        <div class="lm-search">
          <Search :size="13" :stroke-width="1.5" />
          <input
            v-model="keyword"
            type="text"
            placeholder="搜索素材库名称或 ID"
          />
        </div>
        <button type="button" class="btn-primary" @click="createDialogOpen = true">
          <Plus :size="14" :stroke-width="2" />
          新建素材库
        </button>
      </div>
    </header>

    <!-- 列表主体 -->
    <section class="lm-body">
      <div v-if="listQuery.isLoading.value" class="lm-loading">
        <Loader2 :size="20" :stroke-width="1.5" class="lm-spin" />
        加载中…
      </div>
      <div v-else-if="listQuery.isError.value" class="lm-error">
        加载失败:{{ (listQuery.error.value as Error)?.message }}
      </div>
      <div v-else-if="filtered.length === 0" class="lm-empty">
        <template v-if="libraries.length === 0">
          当前工作区还没有素材库,点击右上角「新建素材库」开始
        </template>
        <template v-else>
          没有匹配的素材库
        </template>
      </div>
      <table v-else class="lm-table">
        <thead>
          <tr>
            <th class="col-name">名称</th>
            <th class="col-access">访问设置</th>
            <th class="col-num">素材数</th>
            <th class="col-num">文件夹</th>
            <th class="col-num">占用</th>
            <th class="col-creator">创建者</th>
            <th class="col-ops">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="lib in filtered" :key="lib.id">
            <td class="col-name">
              <div class="cell-name">
                <div class="cell-logo" :style="{ background: gradientFor(lib.id) }">
                  {{ initialOf(lib.name) }}
                </div>
                <div class="cell-text">
                  <div class="cell-title">{{ lib.name }}</div>
                  <div class="cell-id">{{ lib.libraryId }}</div>
                </div>
              </div>
            </td>
            <td class="col-access">
              <span class="badge">{{ accessLabel[lib.accessType] }}</span>
            </td>
            <td class="col-num">{{ statsMap[lib.id]?.assetCount ?? '—' }}</td>
            <td class="col-num">{{ statsMap[lib.id]?.folderCount ?? '—' }}</td>
            <td class="col-num">
              {{ statsMap[lib.id] ? formatFileSize(statsMap[lib.id]!.totalSize) : '—' }}
            </td>
            <td class="col-creator">{{ lib.createdBy?.name ?? '—' }}</td>
            <td class="col-ops">
              <button type="button" class="op-btn" title="进入素材库" @click="enterLibrary(lib)">
                <FolderOpen :size="14" :stroke-width="1.5" />
              </button>
              <button type="button" class="op-btn" title="编辑" @click="openEdit(lib)">
                <Pencil :size="14" :stroke-width="1.5" />
              </button>
              <button type="button" class="op-btn op-btn-danger" title="删除" @click="openDelete(lib)">
                <Trash2 :size="14" :stroke-width="1.5" />
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </section>

    <!-- 新建 Dialog 复用 NewLibraryDialog -->
    <NewLibraryDialog
      :open="createDialogOpen"
      @close="createDialogOpen = false"
      @submit="onCreate"
    />

    <!-- 编辑 Dialog -->
    <AppDialog
      :open="editDialog != null"
      title="编辑素材库"
      size="md"
      @update:open="(v) => !v && closeEdit()"
    >
      <div v-if="editDialog" class="form-grid">
        <AppInput
          v-model="editDialog.name"
          label="素材库名称"
          placeholder="输入素材库名称"
          :maxlength="200"
          required
        />
        <AppSelect
          v-model="editDialog.accessType"
          label="访问设置"
          :options="accessOptions"
        />
        <AppTextarea
          v-model="editDialog.description"
          label="描述(可选)"
          placeholder="这个素材库用来存放..."
          :rows="3"
          :maxlength="500"
        />
        <div v-if="editError" class="form-error">{{ editError }}</div>
      </div>
      <template #footer>
        <button class="btn-secondary" :disabled="editSubmitting" @click="closeEdit">
          取消
        </button>
        <button class="btn-primary" :disabled="editSubmitting" @click="submitEdit">
          {{ editSubmitting ? '保存中…' : '保存' }}
        </button>
      </template>
    </AppDialog>

    <!-- 删除确认 Dialog -->
    <AppDialog
      :open="deleteDialog != null"
      title="删除素材库"
      size="md"
      @update:open="(v) => !v && closeDelete()"
    >
      <div v-if="deleteDialog" class="del">
        <div class="del-warn">
          <Trash2 :size="18" :stroke-width="1.5" />
          <div>
            <p class="del-msg">
              将删除素材库 <strong>{{ deleteDialog.lib.name }}</strong>。
            </p>
            <p class="del-hint">
              该素材库下的 <strong>{{ statsMap[deleteDialog.lib.id]?.assetCount ?? 0 }}</strong>
              项素材与 <strong>{{ statsMap[deleteDialog.lib.id]?.folderCount ?? 0 }}</strong>
              个文件夹也会一并进入软删状态。
            </p>
          </div>
        </div>
        <label class="del-confirm-label">
          请输入素材库名称 <code>{{ deleteDialog.lib.name }}</code> 以确认删除:
        </label>
        <input
          v-model="deleteDialog.confirmText"
          type="text"
          class="del-confirm-input"
          :placeholder="deleteDialog.lib.name"
          autocomplete="off"
          @keyup.enter="canConfirmDelete && confirmDelete()"
        />
        <div v-if="deleteError" class="form-error">{{ deleteError }}</div>
      </div>
      <template #footer>
        <button class="btn-secondary" :disabled="deleteSubmitting" @click="closeDelete">
          取消
        </button>
        <button
          class="btn-danger"
          :disabled="deleteSubmitting || !canConfirmDelete"
          @click="confirmDelete"
        >
          {{ deleteSubmitting ? '删除中…' : '确认删除' }}
        </button>
      </template>
    </AppDialog>

    <!-- Toast -->
    <Transition name="lm-toast">
      <div v-if="toastMsg" class="lm-toast">{{ toastMsg }}</div>
    </Transition>
  </div>
</template>

<style scoped>
.lm {
  padding: var(--s-4);
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
  height: calc(100vh - 52px - var(--s-6) * 2);
  overflow: hidden;
}

.lm-head {
  display: flex;
  align-items: center;
  gap: var(--s-4);
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-4) var(--s-5);
}

.lm-back {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  background: transparent;
  border: none;
  color: var(--c-text-2);
  font-size: var(--fs-13);
  cursor: pointer;
  padding: 4px 8px;
  border-radius: var(--r-sm);
  transition: background var(--dur-fast);
}
.lm-back:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}

.lm-title {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  color: var(--c-text);
}
.lm-title h1 {
  font-size: var(--fs-17);
  font-weight: 700;
  letter-spacing: -0.01em;
}

.lm-head-actions {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: var(--s-3);
}

.lm-search {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 6px 10px;
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  min-width: 240px;
  color: var(--c-text-3);
}
.lm-search:focus-within {
  border-color: var(--c-primary);
}
.lm-search input {
  flex: 1;
  border: none;
  background: transparent;
  outline: none;
  font-size: var(--fs-12);
  color: var(--c-text);
}
.lm-search input::placeholder {
  color: var(--c-text-3);
}

/* ---------- 列表主体 ---------- */
.lm-body {
  flex: 1;
  min-height: 0;
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  padding: var(--s-4);
  overflow-y: auto;
}

.lm-loading,
.lm-error,
.lm-empty {
  padding: var(--s-8) 0;
  text-align: center;
  color: var(--c-text-3);
  font-size: var(--fs-13);
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
}
.lm-error {
  color: var(--c-danger);
}

.lm-spin {
  animation: lm-spin 0.8s linear infinite;
}
@keyframes lm-spin {
  to { transform: rotate(360deg); }
}

/* ---------- 表格 ---------- */
.lm-table {
  width: 100%;
  border-collapse: separate;
  border-spacing: 0;
  font-size: var(--fs-13);
}

.lm-table thead th {
  text-align: left;
  font-weight: 500;
  color: var(--c-text-3);
  font-size: var(--fs-12);
  padding: var(--s-3) var(--s-3);
  border-bottom: 1px solid var(--c-border);
  background: var(--c-surface);
  position: sticky;
  top: 0;
  z-index: 1;
}

.lm-table tbody td {
  padding: var(--s-3) var(--s-3);
  border-bottom: 1px solid var(--c-border);
  vertical-align: middle;
  color: var(--c-text);
}

.lm-table tbody tr:hover td {
  background: var(--c-overlay-soft);
}

.col-num {
  font-variant-numeric: tabular-nums;
  color: var(--c-text-2);
}

.col-ops {
  width: 140px;
  text-align: right;
  white-space: nowrap;
}

.cell-name {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  min-width: 0;
}
.cell-logo {
  width: 36px;
  height: 36px;
  border-radius: 9px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: var(--fs-13);
  font-weight: 700;
  flex-shrink: 0;
  box-shadow: var(--sh-1);
}
.cell-text {
  min-width: 0;
}
.cell-title {
  font-weight: 600;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.cell-id {
  font-size: 11px;
  font-family: var(--font-mono);
  color: var(--c-text-3);
  margin-top: 2px;
}

.badge {
  display: inline-flex;
  align-items: center;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  background: var(--c-primary-bg);
  color: var(--c-primary);
  border: 1px solid var(--c-primary);
}

.op-btn {
  width: 28px;
  height: 28px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--c-border);
  background: var(--c-surface);
  color: var(--c-text-2);
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: all var(--dur-fast);
  margin-left: 4px;
}
.op-btn:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
  border-color: var(--c-border-2);
}
.op-btn-danger:hover {
  color: var(--c-danger);
  background: var(--c-danger-bg);
  border-color: var(--c-danger);
}

/* ---------- Dialog 内容 ---------- */
.form-grid {
  display: grid;
  gap: var(--s-3);
}
.form-error {
  font-size: var(--fs-12);
  color: var(--c-danger);
  background: var(--c-danger-bg);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  border-left: 3px solid var(--c-danger);
}

.del {
  display: grid;
  gap: var(--s-3);
}
.del-warn {
  display: flex;
  align-items: flex-start;
  gap: var(--s-3);
  padding: var(--s-3);
  background: var(--c-danger-bg);
  border-radius: var(--r-sm);
  color: var(--c-danger);
}
.del-warn svg { flex-shrink: 0; margin-top: 2px; }
.del-msg {
  font-size: var(--fs-13);
  font-weight: 600;
}
.del-hint {
  font-size: var(--fs-12);
  margin-top: var(--s-1);
  opacity: 0.88;
}
.del-confirm-label {
  font-size: var(--fs-12);
  color: var(--c-text-2);
}
.del-confirm-label code {
  padding: 1px 6px;
  background: var(--c-surface-2);
  border-radius: 4px;
  font-family: var(--font-mono);
  font-size: var(--fs-12);
  color: var(--c-text);
}
.del-confirm-input {
  padding: 8px 10px;
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  font-size: var(--fs-13);
  outline: none;
}
.del-confirm-input:focus {
  border-color: var(--c-primary);
}

/* ---------- Toast ---------- */
.lm-toast {
  position: fixed;
  left: 50%;
  bottom: var(--s-6);
  transform: translateX(-50%);
  z-index: 120;
  background: var(--c-text);
  color: #fff;
  font-size: var(--fs-13);
  padding: var(--s-2) var(--s-4);
  border-radius: var(--r-md);
  box-shadow: var(--sh-3);
  pointer-events: none;
}
.lm-toast-enter-active,
.lm-toast-leave-active {
  transition: opacity var(--dur-default) var(--ease-default),
              transform var(--dur-default) var(--ease-default);
}
.lm-toast-enter-from,
.lm-toast-leave-to {
  opacity: 0;
  transform: translate(-50%, 8px);
}
</style>
