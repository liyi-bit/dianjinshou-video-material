<script setup lang="ts">
/**
 * 引用到脚本 Dialog · 悬浮菜单「引用到脚本」入口
 *
 * 交互:
 *   - 拉取当前工作区的可编辑脚本（draft / rejected）· 按更新时间倒序
 *   - 也可新建一个空白脚本并立即携带素材进入编辑器
 *   - 选中目标后 emit pick(scriptId) · 由 LibraryPage 负责带 query 跳转
 *
 * 脚本编辑器端会读取 ?refAssets=1,2,3 · 在加载完成后逐个 insertAssetRef
 */
import { computed, ref, watch } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import { Loader2, Plus, FileText } from 'lucide-vue-next'
import AppDialog from '@/components/primitives/AppDialog.vue'
import { listScripts, createScript } from '@/api/script'
import type { ScriptListItemDTO } from '@/types/script'
import dayjs from 'dayjs'

const props = defineProps<{
  open: boolean
  assetIds: number[]
}>()
const emit = defineEmits<{
  (e: 'update:open', v: boolean): void
  (e: 'pick', scriptId: number): void
}>()

const keyword = ref('')
const creating = ref(false)
const createErr = ref<string | null>(null)

const { data, isLoading, refetch } = useQuery({
  queryKey: ['scripts-for-ref'],
  queryFn: () =>
    listScripts({ status: 'draft', size: 30, sort: 'updatedAt:desc' }).then(
      (r) => r.data.data.items,
    ),
  enabled: computed(() => props.open),
  staleTime: 15_000,
})

const items = computed<ScriptListItemDTO[]>(() => {
  const all = data.value ?? []
  const q = keyword.value.trim().toLowerCase()
  if (!q) return all
  return all.filter(
    (s) =>
      s.title.toLowerCase().includes(q) ||
      s.scriptId.toLowerCase().includes(q),
  )
})

watch(
  () => props.open,
  (v) => {
    if (v) {
      keyword.value = ''
      createErr.value = null
      refetch()
    }
  },
)

function pick(id: number) {
  emit('pick', id)
  emit('update:open', false)
}

async function createAndPick() {
  if (creating.value) return
  creating.value = true
  createErr.value = null
  try {
    const title = `未命名脚本 · ${dayjs().format('MM-DD HH:mm')}`
    const res = await createScript({ title })
    pick(res.data.data.id)
  } catch (e) {
    createErr.value = e instanceof Error ? e.message : '新建脚本失败'
  } finally {
    creating.value = false
  }
}

function relativeTime(iso: string): string {
  const diff = Math.floor((Date.now() - new Date(iso).getTime()) / 1000)
  if (diff < 60) return '刚刚'
  if (diff < 3600) return `${Math.floor(diff / 60)} 分钟前`
  if (diff < 86400) return `${Math.floor(diff / 3600)} 小时前`
  if (diff < 86400 * 7) return `${Math.floor(diff / 86400)} 天前`
  return dayjs(iso).format('MM-DD')
}
</script>

<template>
  <AppDialog
    :open="open"
    title="引用到脚本"
    :description="`选择目标脚本，将 ${assetIds.length} 条素材作为引用插入到编辑器`"
    size="md"
    @update:open="emit('update:open', $event)"
  >
    <div class="rts-body">
      <!-- 搜索 -->
      <input
        v-model="keyword"
        class="rts-search"
        type="search"
        placeholder="搜索草稿脚本标题 / 编号…"
      />

      <!-- 新建空白脚本 -->
      <button class="rts-new" :disabled="creating" @click="createAndPick">
        <Plus :size="14" :stroke-width="1.75" />
        <span>新建空白脚本并引用</span>
        <Loader2 v-if="creating" :size="12" :stroke-width="1.5" class="rts-spin" />
      </button>
      <p v-if="createErr" class="rts-error">{{ createErr }}</p>

      <!-- 列表 -->
      <div class="rts-list">
        <div v-if="isLoading" class="rts-state">
          <Loader2 :size="18" :stroke-width="1.5" class="rts-spin" />
          <span>加载中…</span>
        </div>
        <div v-else-if="items.length === 0" class="rts-state">
          <FileText :size="28" :stroke-width="1" />
          <span>没有可编辑的草稿脚本</span>
        </div>
        <button
          v-for="s in items"
          v-else
          :key="s.id"
          class="rts-item"
          @click="pick(s.id)"
        >
          <div class="rts-item-main">
            <div class="rts-item-title">{{ s.title }}</div>
            <div class="rts-item-meta">
              {{ s.scriptId }} · v{{ s.currentVersion }} · {{ s.shotCount }} 镜
            </div>
          </div>
          <div class="rts-item-time">{{ relativeTime(s.updatedAt) }}</div>
        </button>
      </div>
    </div>
    <template #footer>
      <div class="rts-footer">
        <button class="btn-secondary" @click="emit('update:open', false)">取消</button>
      </div>
    </template>
  </AppDialog>
</template>

<style scoped>
.rts-body {
  display: flex;
  flex-direction: column;
  gap: var(--s-3);
  min-height: 360px;
}
.rts-search {
  border: 1px solid var(--c-border);
  background: var(--c-surface-2);
  border-radius: var(--r-md);
  padding: 8px 12px;
  font-size: var(--fs-13);
  font-family: inherit;
  color: var(--c-text);
  outline: none;
  transition: all 0.2s;
}
.rts-search:focus {
  border-color: var(--c-primary);
  background: var(--c-surface);
  box-shadow: var(--sh-focus);
}
.rts-new {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 10px 12px;
  border: 1.5px dashed var(--c-border);
  border-radius: var(--r-md);
  background: var(--c-surface);
  color: var(--c-primary);
  font-size: var(--fs-13);
  font-weight: 500;
  cursor: pointer;
  transition: all 0.15s;
}
.rts-new:hover:not(:disabled) {
  border-color: var(--c-primary);
  background: var(--c-primary-bg);
}
.rts-new:disabled { opacity: 0.5; cursor: not-allowed; }

.rts-error {
  font-size: var(--fs-12);
  color: var(--c-danger);
  margin: 0;
}

.rts-list {
  flex: 1;
  overflow-y: auto;
  border: 1px solid var(--c-border-soft, #f0f1f3);
  border-radius: var(--r-md);
  max-height: 300px;
}
.rts-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: var(--s-8) 0;
  color: var(--c-text-3);
  font-size: var(--fs-13);
}

.rts-item {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  width: 100%;
  padding: 10px 14px;
  background: transparent;
  border: none;
  border-bottom: 1px solid var(--c-border-soft, #f0f1f3);
  cursor: pointer;
  text-align: left;
  font-family: inherit;
  transition: background 0.12s;
}
.rts-item:last-child { border-bottom: none; }
.rts-item:hover { background: var(--c-surface-2); }
.rts-item-main { flex: 1; min-width: 0; }
.rts-item-title {
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--c-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.rts-item-meta {
  font-size: 11px;
  color: var(--c-text-3);
  margin-top: 2px;
  font-family: var(--font-mono, 'SF Mono', Consolas, monospace);
}
.rts-item-time {
  font-size: 11px;
  color: var(--c-text-3);
  flex-shrink: 0;
}

.rts-footer { display: flex; justify-content: flex-end; }
.rts-spin { animation: rts-rotate 0.8s linear infinite; }
@keyframes rts-rotate { to { transform: rotate(360deg); } }
</style>
