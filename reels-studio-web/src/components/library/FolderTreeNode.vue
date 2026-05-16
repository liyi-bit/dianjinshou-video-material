<script setup lang="ts">
import { computed, ref } from 'vue'
import { ChevronRight, Folder, FolderOpen, MoreHorizontal } from 'lucide-vue-next'
import type { FolderTreeNode, FolderTreeNodeDTO } from '@/types/library'

defineOptions({ name: 'FolderTreeNode' })

const props = defineProps<{
  node: FolderTreeNode
  expanded: Set<number>
  selectedId: number | null
}>()

const emit = defineEmits<{
  (e: 'toggle', id: number): void
  (e: 'pick', id: number): void
  (e: 'menu-request', node: FolderTreeNodeDTO, event: MouseEvent): void
  (e: 'drop-assets', folderId: number, event: DragEvent): void
  (e: 'drop-folder', sourceFolderId: number, targetFolderId: number, event: DragEvent): void
}>()

const indent = computed(() => `${props.node.depth * 12 + 8}px`)
const isOpen = computed(() => props.expanded.has(props.node.id))
const hasChildren = computed(() => props.node.children.length > 0)
const isActive = computed(() => props.selectedId === props.node.id)

const dropOver = ref(false)

interface FolderDragPayload { id: number; path: string }

function types(e: DragEvent): string[] {
  return Array.from(e.dataTransfer?.types ?? [])
}
function hasAssetPayload(e: DragEvent): boolean {
  return types(e).includes('application/x-reels-asset-ids')
}
function hasFolderPayload(e: DragEvent): boolean {
  return types(e).includes('application/x-reels-folder-id')
}

function isSelfOrDescendant(sourcePath: string): boolean {
  // 不能把文件夹拖到自己或自己的后代里
  return props.node.path === sourcePath
      || props.node.path.startsWith(sourcePath + '/')
}

function onRowDragStart(e: DragEvent) {
  // 拖拽的是"文件夹行"本身 ⇒ 触发改父级
  const payload: FolderDragPayload = { id: props.node.id, path: props.node.path }
  e.dataTransfer?.setData('application/x-reels-folder-id', JSON.stringify(payload))
  if (e.dataTransfer) e.dataTransfer.effectAllowed = 'move'
}

function onDragOver(e: DragEvent) {
  if (hasAssetPayload(e)) {
    e.preventDefault()
    e.dataTransfer!.dropEffect = 'move'
    dropOver.value = true
    return
  }
  if (hasFolderPayload(e)) {
    // 不能拖到自己/后代(此时无法读 data,只能在 drop 时最终判断;dragover 放行让视觉反馈)
    e.preventDefault()
    e.dataTransfer!.dropEffect = 'move'
    dropOver.value = true
  }
}
function onDragLeave() {
  dropOver.value = false
}
function onDrop(e: DragEvent) {
  if (hasAssetPayload(e)) {
    e.preventDefault()
    dropOver.value = false
    emit('drop-assets', props.node.id, e)
    return
  }
  if (hasFolderPayload(e)) {
    e.preventDefault()
    dropOver.value = false
    const raw = e.dataTransfer?.getData('application/x-reels-folder-id')
    if (!raw) return
    let src: FolderDragPayload
    try { src = JSON.parse(raw) } catch { return }
    if (src.id === props.node.id) return
    if (isSelfOrDescendant(src.path)) return
    emit('drop-folder', src.id, props.node.id, e)
  }
}

function openMenu(e: MouseEvent) {
  e.preventDefault()
  e.stopPropagation()
  emit('menu-request', props.node, e)
}
</script>

<template>
  <div>
    <div
      class="ftn-row"
      :class="{ 'ftn-row-active': isActive, 'ftn-row-drop-over': dropOver }"
      :style="{ paddingLeft: indent }"
      draggable="true"
      @click="emit('pick', props.node.id)"
      @contextmenu="openMenu"
      @dragstart.stop="onRowDragStart"
      @dragover="onDragOver"
      @dragenter.prevent
      @dragleave="onDragLeave"
      @drop="onDrop"
    >
      <button
        type="button"
        class="ftn-toggle"
        :class="{ 'ftn-toggle-hidden': !hasChildren }"
        @click.stop="emit('toggle', props.node.id)"
      >
        <ChevronRight :size="12" :stroke-width="1.5" :class="{ 'ftn-chev-open': isOpen }" />
      </button>
      <component
        :is="isOpen && hasChildren ? FolderOpen : Folder"
        :size="14"
        :stroke-width="1.5"
        class="ftn-folder"
      />
      <span class="ftn-name" :title="props.node.name">{{ props.node.name }}</span>
      <span class="ftn-actions">
        <button type="button" class="ftn-more" title="文件夹操作" @click.stop="openMenu">
          <MoreHorizontal :size="14" :stroke-width="1.5" />
        </button>
        <span class="ftn-count">{{ props.node.assetCount }}</span>
      </span>
    </div>

    <template v-if="isOpen && hasChildren">
      <FolderTreeNode
        v-for="child in props.node.children"
        :key="child.id"
        :node="child"
        :expanded="props.expanded"
        :selected-id="props.selectedId"
        @toggle="(id) => emit('toggle', id)"
        @pick="(id) => emit('pick', id)"
        @menu-request="(n, ev) => emit('menu-request', n, ev)"
        @drop-assets="(id, ev) => emit('drop-assets', id, ev)"
        @drop-folder="(srcId, tgtId, ev) => emit('drop-folder', srcId, tgtId, ev)"
      />
    </template>
  </div>
</template>

<style scoped>
.ftn-row {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  font-size: var(--fs-13);
  color: var(--c-text);
  cursor: pointer;
  transition: background var(--dur-fast);
  position: relative;
}

.ftn-row:hover {
  background: var(--c-overlay-soft);
}

.ftn-row-active {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  font-weight: 600;
}

.ftn-row-drop-over {
  background: var(--c-primary-bg);
  outline: 2px dashed var(--c-primary);
  outline-offset: -2px;
}

.ftn-toggle {
  width: 16px;
  height: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--c-text-3);
  flex-shrink: 0;
  transition: color var(--dur-fast);
}

.ftn-toggle:hover {
  color: var(--c-text);
}

.ftn-toggle-hidden {
  visibility: hidden;
}

.ftn-chev-open {
  transform: rotate(90deg);
  transition: transform var(--dur-fast);
}

.ftn-folder {
  color: var(--c-warning);
  flex-shrink: 0;
}

.ftn-row-active .ftn-folder {
  color: var(--c-primary);
}

.ftn-name {
  flex: 1;
  min-width: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  /* 预留右侧 actions 宽度(更多按钮 + gap + 计数 + 右内边距),避免 ellipsis 覆盖到按钮 */
  padding-right: 52px;
}

/* 右侧操作区:绝对定位锚在行末,不参与 flex shrink,任何长度文件夹名都无法挤走 */
.ftn-actions {
  position: absolute;
  right: var(--s-2);
  top: 50%;
  transform: translateY(-50%);
  display: flex;
  align-items: center;
  gap: 2px;
  pointer-events: none;
}

.ftn-actions > * {
  pointer-events: auto;
}

.ftn-more {
  width: 22px;
  height: 22px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: var(--r-sm);
  color: var(--c-text-3);
  cursor: pointer;
  opacity: 1;
  background: transparent;
  border: none;
  padding: 0;
  transition: background var(--dur-fast), color var(--dur-fast);
}

.ftn-more:hover {
  background: var(--c-surface);
  color: var(--c-primary);
}

.ftn-row-active .ftn-more {
  color: var(--c-primary);
}

.ftn-count {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
  min-width: 14px;
  text-align: right;
}

.ftn-row-active .ftn-count {
  color: var(--c-primary);
  opacity: 0.7;
}
</style>
