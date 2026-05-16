<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { Inbox, Plus } from 'lucide-vue-next'
import type { FolderTreeNodeDTO, FolderTreeNode } from '@/types/library'
import FolderTreeNodeView from './FolderTreeNode.vue'

const props = defineProps<{
  nodes: FolderTreeNodeDTO[]
  selectedId: number | null
  loading?: boolean
}>()

const emit = defineEmits<{
  (e: 'select', id: number | null): void
  (e: 'create-root'): void
  (e: 'menu-request', node: FolderTreeNodeDTO, event: MouseEvent): void
  (e: 'drop-assets', folderId: number | null, event: DragEvent): void
  (e: 'drop-folder', sourceFolderId: number, targetFolderId: number | null, event: DragEvent): void
}>()

// 扁平 → 树。后端按 path 升序返回,父节点必先于子节点出现。
const tree = computed<FolderTreeNode[]>(() => {
  const map = new Map<number, FolderTreeNode>()
  const roots: FolderTreeNode[] = []
  for (const n of props.nodes) {
    map.set(n.id, { ...n, children: [], depth: 0 })
  }
  for (const n of props.nodes) {
    const node = map.get(n.id)!
    if (n.parentId == null) {
      node.depth = 0
      roots.push(node)
    } else {
      const parent = map.get(n.parentId)
      if (parent) {
        node.depth = parent.depth + 1
        parent.children.push(node)
      } else {
        roots.push(node)
      }
    }
  }
  return roots
})

const expanded = ref<Set<number>>(new Set())

// 每次 nodes 变化时,把所有节点都默认展开
watch(
  () => props.nodes,
  (ns) => {
    expanded.value = new Set(ns.map((n) => n.id))
  },
  { immediate: true },
)

function toggle(id: number) {
  const next = new Set(expanded.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  expanded.value = next
}

// 全部素材 drop 区:接收素材卡 or 文件夹(移到根)
const rootDropOver = ref(false)

function rootTypes(e: DragEvent): string[] {
  return Array.from(e.dataTransfer?.types ?? [])
}
function hasAssetPayload(e: DragEvent): boolean {
  return rootTypes(e).includes('application/x-reels-asset-ids')
}
function hasFolderPayload(e: DragEvent): boolean {
  return rootTypes(e).includes('application/x-reels-folder-id')
}

function onRootDragOver(e: DragEvent) {
  if (!hasAssetPayload(e) && !hasFolderPayload(e)) return
  e.preventDefault()
  e.dataTransfer!.dropEffect = 'move'
  rootDropOver.value = true
}
function onRootDragLeave() {
  rootDropOver.value = false
}
function onRootDrop(e: DragEvent) {
  if (hasAssetPayload(e)) {
    e.preventDefault()
    rootDropOver.value = false
    emit('drop-assets', null, e)
    return
  }
  if (hasFolderPayload(e)) {
    e.preventDefault()
    rootDropOver.value = false
    const raw = e.dataTransfer?.getData('application/x-reels-folder-id')
    if (!raw) return
    try {
      const src = JSON.parse(raw) as { id: number; path: string }
      emit('drop-folder', src.id, null, e)
    } catch {
      /* ignore */
    }
  }
}
</script>

<template>
  <div class="ft">
    <div class="ft-group">
      <span>文件夹</span>
      <button type="button" class="ft-add" title="新建文件夹" @click="emit('create-root')">
        <Plus :size="13" :stroke-width="1.5" />
      </button>
    </div>

    <button
      type="button"
      class="ft-all"
      :class="{ 'ft-all-active': props.selectedId == null, 'ft-all-drop-over': rootDropOver }"
      @click="emit('select', null)"
      @dragover="onRootDragOver"
      @dragenter.prevent
      @dragleave="onRootDragLeave"
      @drop="onRootDrop"
    >
      <Inbox :size="14" :stroke-width="1.5" />
      <span>全部素材</span>
    </button>

    <div v-if="loading" class="ft-empty">加载中…</div>
    <div v-else-if="tree.length === 0" class="ft-empty">暂无文件夹</div>

    <FolderTreeNodeView
      v-for="node in tree"
      :key="node.id"
      :node="node"
      :expanded="expanded"
      :selected-id="props.selectedId"
      @toggle="toggle"
      @pick="(id) => emit('select', id)"
      @menu-request="(n, ev) => emit('menu-request', n, ev)"
      @drop-assets="(id, ev) => emit('drop-assets', id, ev)"
      @drop-folder="(srcId, tgtId, ev) => emit('drop-folder', srcId, tgtId, ev)"
    />
  </div>
</template>

<style scoped>
.ft {
  display: flex;
  flex-direction: column;
  gap: 2px;
  /* 关键:grid item 默认 min-width: auto(按 min-content),中文长名会撑破 220px 侧栏 */
  min-width: 0;
}

.ft-group {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: var(--fs-11);
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.06em;
  font-weight: 600;
  padding: var(--s-2) var(--s-3) var(--s-1);
}

.ft-add {
  width: 20px;
  height: 20px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: var(--r-sm);
  color: var(--c-text-3);
  cursor: pointer;
  transition: all var(--dur-fast);
}
.ft-add:hover {
  background: var(--c-primary-bg);
  color: var(--c-primary);
}

.ft-all {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  font-size: var(--fs-13);
  color: var(--c-text);
  text-align: left;
  transition: background var(--dur-fast);
}

.ft-all:hover {
  background: var(--c-overlay-soft);
}

.ft-all-active {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-weight: 600;
}

.ft-all-drop-over {
  background: var(--c-primary-bg);
  outline: 2px dashed var(--c-primary);
  outline-offset: -2px;
}

.ft-empty {
  padding: var(--s-2) var(--s-3);
  font-size: var(--fs-12);
  color: var(--c-text-3);
}
</style>
