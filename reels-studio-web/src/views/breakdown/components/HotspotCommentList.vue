<script setup lang="ts">
/**
 * P05 · 爆点评论列表
 *
 * 折叠在爆点卡片底部。enabled 控制是否拉取数据(卡片未展开时不拉)。
 * 样式全部走设计系统 tokens。
 */
import { computed, inject, ref, toRef } from 'vue'
import { MessageSquare, Send, Pencil, Trash2, Check, X, Loader2 } from 'lucide-vue-next'
import { useHotspotComments } from '../composables/useHotspotComments'
import type { HotspotCommentVo } from '@/api/breakdown'
import AppDialog from '@/components/primitives/AppDialog.vue'

const props = defineProps<{
  hotspotId: string
  expanded: boolean
  currentUserId: number | null
}>()

const emit = defineEmits<{
  (e: 'count', v: number): void
}>()

const hotspotIdRef = toRef(props, 'hotspotId')
const expandedRef = toRef(props, 'expanded')

const nullableId = computed(() => hotspotIdRef.value ?? null)
const { comments, loading, create, update, remove } = useHotspotComments(
  nullableId,
  expandedRef,
)

const draft = ref('')
const posting = ref(false)
const editingId = ref<string | null>(null)
const editingText = ref('')

// 向父组件同步数量
function syncCount() {
  emit('count', comments.value.length)
}
// 注:Vue 的 watchEffect 不会在 ref 到达前触发,这里用 computed + watch
import { watch } from 'vue'
watch(
  () => comments.value.length,
  () => syncCount(),
  { immediate: true },
)

async function onSubmit() {
  const text = draft.value.trim()
  if (!text || posting.value) return
  posting.value = true
  try {
    await create(text)
    draft.value = ''
  } finally {
    posting.value = false
  }
}

function startEdit(c: HotspotCommentVo) {
  editingId.value = c.commentId
  editingText.value = c.content
}

function cancelEdit() {
  editingId.value = null
  editingText.value = ''
}

async function saveEdit() {
  const id = editingId.value
  if (!id) return
  await update(id, editingText.value.trim())
  cancelEdit()
}

const toast = inject<(msg: string) => void>('breakdown:toast', () => {})
const pendingDelete = ref<HotspotCommentVo | null>(null)
const deleting = ref(false)

function onDelete(c: HotspotCommentVo) {
  pendingDelete.value = c
}
function closeDelete() {
  if (deleting.value) return
  pendingDelete.value = null
}
async function confirmDelete() {
  const target = pendingDelete.value
  if (!target || deleting.value) return
  deleting.value = true
  try {
    await remove(target.commentId)
    pendingDelete.value = null
    toast('评论已删除')
  } finally {
    deleting.value = false
  }
}

function relativeTime(iso: string): string {
  try {
    const then = new Date(iso).getTime()
    const now = Date.now()
    const diff = Math.max(0, now - then)
    const s = Math.floor(diff / 1000)
    if (s < 60) return `${s}秒前`
    const m = Math.floor(s / 60)
    if (m < 60) return `${m}分钟前`
    const h = Math.floor(m / 60)
    if (h < 24) return `${h}小时前`
    const d = Math.floor(h / 24)
    if (d < 30) return `${d}天前`
    return new Date(iso).toLocaleDateString('zh-CN')
  } catch {
    return iso
  }
}

function avatarInitial(name: string | null): string {
  if (!name) return '?'
  return name.trim().charAt(0).toUpperCase()
}
</script>

<template>
  <section v-if="props.expanded" class="hcl-root">
    <header class="hcl-head">
      <MessageSquare :size="12" :stroke-width="1.5" />
      <span>评论 {{ comments.length }}</span>
      <Loader2 v-if="loading" :size="12" :stroke-width="1.5" class="hcl-spin" />
    </header>

    <p v-if="!loading && comments.length === 0" class="hcl-empty">
      暂无评论，成为第一个发言的人
    </p>

    <div v-if="comments.length > 0" class="hcl-list">
      <article v-for="c in comments" :key="c.commentId" class="hcl-item">
        <div class="hcl-avatar" :title="c.createdByName || ''">
          <img v-if="c.createdByAvatar" :src="c.createdByAvatar" alt="" />
          <span v-else>{{ avatarInitial(c.createdByName) }}</span>
        </div>
        <div class="hcl-body">
          <div class="hcl-meta">
            <span class="hcl-name">{{ c.createdByName || `用户${c.createdBy}` }}</span>
            <span class="hcl-time">{{ relativeTime(c.createdAt) }}</span>
            <span v-if="c.updatedAt && c.updatedAt !== c.createdAt" class="hcl-time">· 已编辑</span>
          </div>

          <template v-if="editingId === c.commentId">
            <textarea
              v-model="editingText"
              class="hcl-edit-input"
              rows="2"
              @keydown.ctrl.enter="saveEdit"
            />
            <div class="hcl-edit-bar">
              <button type="button" class="hcl-icon-btn hcl-icon-btn-save" @click="saveEdit">
                <Check :size="12" :stroke-width="1.5" /> 保存
              </button>
              <button type="button" class="hcl-icon-btn" @click="cancelEdit">
                <X :size="12" :stroke-width="1.5" /> 取消
              </button>
            </div>
          </template>
          <template v-else>
            <p class="hcl-content">{{ c.content }}</p>
            <div v-if="props.currentUserId === c.createdBy" class="hcl-actions">
              <button type="button" class="hcl-icon-btn" @click="startEdit(c)">
                <Pencil :size="11" :stroke-width="1.5" /> 编辑
              </button>
              <button type="button" class="hcl-icon-btn hcl-icon-btn-danger" @click="onDelete(c)">
                <Trash2 :size="11" :stroke-width="1.5" /> 删除
              </button>
            </div>
          </template>
        </div>
      </article>
    </div>

    <form class="hcl-form" @submit.prevent="onSubmit">
      <textarea
        v-model="draft"
        class="hcl-input"
        rows="2"
        placeholder="写下评论,Ctrl+Enter 发送"
        :disabled="posting"
        @keydown.ctrl.enter="onSubmit"
      />
      <button
        type="submit"
        class="hcl-send"
        :disabled="posting || !draft.trim()"
        :title="posting ? '发送中…' : '发送'"
      >
        <Loader2 v-if="posting" :size="12" :stroke-width="1.5" class="hcl-spin" />
        <Send v-else :size="12" :stroke-width="1.5" />
      </button>
    </form>

    <AppDialog
      :open="pendingDelete != null"
      title="删除评论"
      size="sm"
      @update:open="(v) => !v && closeDelete()"
    >
      <p class="hcl-del-msg">确认删除该条评论？删除后无法恢复。</p>
      <template #footer>
        <button type="button" class="btn-secondary" :disabled="deleting" @click="closeDelete">
          取消
        </button>
        <button type="button" class="btn-danger" :disabled="deleting" @click="confirmDelete">
          {{ deleting ? '删除中…' : '确认删除' }}
        </button>
      </template>
    </AppDialog>
  </section>
</template>

<style scoped>
.hcl-root {
  margin-top: var(--s-2);
  padding-top: var(--s-2);
  border-top: 1px dashed var(--c-border);
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
}
.hcl-head {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-weight: 600;
}
.hcl-spin { animation: hcl-spin 1s linear infinite; }
@keyframes hcl-spin { to { transform: rotate(360deg); } }

.hcl-list {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
}
.hcl-item {
  display: flex;
  gap: var(--s-2);
}
.hcl-avatar {
  width: 22px;
  height: 22px;
  flex-shrink: 0;
  border-radius: 50%;
  overflow: hidden;
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-size: 10px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.hcl-avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.hcl-body {
  flex: 1;
  min-width: 0;
}
.hcl-meta {
  display: flex;
  align-items: baseline;
  gap: var(--s-2);
  font-size: var(--fs-11);
}
.hcl-name {
  font-weight: 600;
  color: var(--c-text);
}
.hcl-time {
  color: var(--c-text-3);
}
.hcl-content {
  margin: 2px 0 0;
  font-size: var(--fs-12);
  line-height: 1.5;
  color: var(--c-text-2);
  white-space: pre-wrap;
  word-break: break-word;
}
.hcl-actions {
  display: flex;
  gap: var(--s-2);
  margin-top: 2px;
}
.hcl-icon-btn {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 2px 4px;
  border-radius: var(--r-sm);
  font-size: var(--fs-11);
  color: var(--c-text-3);
  transition: color var(--dur-fast) var(--ease-default);
}
.hcl-icon-btn:hover { color: var(--c-text-2); background: var(--c-bg); }
.hcl-icon-btn-danger:hover { color: var(--c-danger); }
.hcl-icon-btn-save { color: var(--c-success); }

.hcl-edit-input {
  width: 100%;
  margin-top: 2px;
  padding: var(--s-1) var(--s-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  background: var(--c-surface);
  color: var(--c-text);
  font-size: var(--fs-12);
  font-family: inherit;
  resize: vertical;
}
.hcl-edit-input:focus {
  outline: none;
  border-color: var(--c-primary);
}
.hcl-edit-bar {
  display: flex;
  gap: var(--s-1);
  margin-top: 2px;
}

.hcl-form {
  display: flex;
  gap: var(--s-1);
  align-items: flex-end;
}
.hcl-input {
  flex: 1;
  padding: var(--s-1) var(--s-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  background: var(--c-surface);
  color: var(--c-text);
  font-size: var(--fs-12);
  font-family: inherit;
  resize: vertical;
}
.hcl-input:focus {
  outline: none;
  border-color: var(--c-primary);
}
.hcl-send {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  border-radius: var(--r-sm);
  background: var(--c-primary);
  color: #fff;
  transition: background var(--dur-fast) var(--ease-default);
}
.hcl-send:hover:not(:disabled) { background: var(--c-primary-hover); }
.hcl-send:disabled {
  background: var(--c-border-2);
  cursor: not-allowed;
}

.hcl-empty {
  margin: 0;
  padding: var(--s-2) 0;
  font-size: var(--fs-11);
  color: var(--c-text-3);
  text-align: center;
}
.hcl-del-msg {
  margin: 0;
  font-size: var(--fs-13);
  color: var(--c-text);
  line-height: 1.6;
}
</style>
