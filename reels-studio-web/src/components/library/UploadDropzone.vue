<script setup lang="ts">
import { ref } from 'vue'
import { UploadCloud, Loader2, CheckCircle2, AlertCircle } from 'lucide-vue-next'
import { useQueryClient } from '@tanstack/vue-query'
import { uploadFile } from '@/api/asset-upload'

const props = defineProps<{ libraryId: number | null; folderId?: number | null }>()
const emit = defineEmits<{ (e: 'done'): void }>()

const queryClient = useQueryClient()

interface UploadItem {
  id: string
  name: string
  size: number
  status: 'uploading' | 'done' | 'error'
  progress: number // 0~1
  loaded: number   // bytes transferred
  error?: string
  assetId?: string
}

const dragActive = ref(false)
const fileInput = ref<HTMLInputElement | null>(null)
const items = ref<UploadItem[]>([])

function triggerBrowse() {
  if (!props.libraryId) return
  fileInput.value?.click()
}

function onFileChange(e: Event) {
  const target = e.target as HTMLInputElement
  if (target.files) handleFiles(target.files)
  target.value = ''
}

function onDragEnter(e: DragEvent) {
  e.preventDefault()
  dragActive.value = true
}
function onDragLeave(e: DragEvent) {
  e.preventDefault()
  dragActive.value = false
}
function onDrop(e: DragEvent) {
  e.preventDefault()
  dragActive.value = false
  if (e.dataTransfer?.files) handleFiles(e.dataTransfer.files)
}

async function handleFiles(list: FileList) {
  if (!props.libraryId) return
  const files = Array.from(list).filter((f) => f.size > 0)
  for (const file of files) {
    const localId = `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
    const item: UploadItem = {
      id: localId,
      name: file.name,
      size: file.size,
      status: 'uploading',
      progress: 0,
      loaded: 0,
    }
    items.value.unshift(item)
    // unshift 后 Vue 3 将元素包装为响应式代理,必须从数组取代理引用,
    // 否则闭包里的 item 是原始对象,修改不触发视图更新(进度永远 0%)
    const entry = items.value[0]
    try {
      const result = await uploadFile(file, {
        libraryId: props.libraryId!,
        folderId: props.folderId ?? undefined,
        onProgress: (ratio) => {
          entry.progress = ratio
          entry.loaded = Math.round(ratio * file.size)
        },
      })
      entry.status = 'done'
      entry.progress = 1
      entry.loaded = file.size
      entry.assetId = result.assetId
      // 刷新当前素材列表,让新上传的 asset 立即冒泡
      queryClient.invalidateQueries({ queryKey: ['assets'] })
      emit('done')
    } catch (e) {
      entry.status = 'error'
      entry.error = e instanceof Error ? e.message : '上传失败'
    }
  }
}

function clearDone() {
  items.value = items.value.filter((i) => i.status === 'uploading')
}

function formatSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  if (bytes < 1024 * 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(1)} MB`
  return `${(bytes / 1024 / 1024 / 1024).toFixed(2)} GB`
}
</script>

<template>
  <div class="udz-wrap">
    <div
      class="udz"
      :class="{ 'udz-active': dragActive, 'udz-disabled': !libraryId }"
      :title="libraryId ? '' : '请先选择或新建素材库'"
      @click="triggerBrowse"
      @dragover.prevent
      @dragenter="onDragEnter"
      @dragleave="onDragLeave"
      @drop="onDrop"
    >
      <UploadCloud :size="22" :stroke-width="1.5" class="udz-icon" />
      <div class="udz-title">
        {{ libraryId ? '拖拽视频到这里上传' : '请先选择素材库' }}
      </div>
      <div class="udz-sub">
        或点击浏览本地文件 · 支持 mp4 / mov / mkv · 5 MiB 分片自动合并
      </div>
      <input
        ref="fileInput"
        type="file"
        class="udz-file"
        multiple
        accept="video/mp4,video/quicktime,video/x-matroska,video/*"
        @change="onFileChange"
      />
    </div>

    <Transition name="udz-list">
      <ul v-if="items.length > 0" class="udz-list">
        <li v-for="item in items" :key="item.id" class="udz-item" :class="`udz-item--${item.status}`">
          <div class="udz-item-head">
            <Loader2
              v-if="item.status === 'uploading'"
              :size="14"
              :stroke-width="1.75"
              class="udz-spin"
            />
            <CheckCircle2
              v-else-if="item.status === 'done'"
              :size="14"
              :stroke-width="1.75"
            />
            <AlertCircle v-else :size="14" :stroke-width="1.75" />
            <span class="udz-item-name" :title="item.name">{{ item.name }}</span>
            <span class="udz-item-size">{{ formatSize(item.size) }}</span>
          </div>

          <div v-if="item.status === 'uploading' || item.status === 'done'" class="udz-bar">
            <div class="udz-bar-fill" :class="{ 'udz-bar-fill--done': item.status === 'done' }" :style="{ width: `${Math.round(item.progress * 100)}%` }" />
          </div>

          <div v-if="item.status === 'uploading'" class="udz-item-foot udz-item-foot--progress">
            {{ formatSize(item.loaded) }} / {{ formatSize(item.size) }} · {{ Math.round(item.progress * 100) }}%
          </div>
          <div v-else-if="item.status === 'done'" class="udz-item-foot">
            ✓ 上传完成 · {{ formatSize(item.size) }}
          </div>
          <div v-else class="udz-item-foot udz-item-foot--danger">
            {{ item.error }}
          </div>
        </li>

        <li v-if="items.some((i) => i.status !== 'uploading')" class="udz-clear-row">
          <button type="button" class="udz-clear" @click="clearDone">
            清除已完成
          </button>
        </li>
      </ul>
    </Transition>
  </div>
</template>

<style scoped>
.udz-wrap {
  display: grid;
  gap: var(--s-3);
}

.udz {
  position: relative;
  border: 1.5px dashed var(--c-border-2);
  border-radius: var(--r-md);
  padding: var(--s-5) var(--s-4);
  text-align: center;
  background: var(--c-surface);
  color: var(--c-text-3);
  transition: all var(--dur-default);
  cursor: pointer;
  display: grid;
  gap: var(--s-1);
  justify-items: center;
}

.udz:hover:not(.udz-disabled) {
  border-color: var(--c-primary);
  background: var(--c-primary-bg);
  color: var(--c-primary);
}

.udz-active {
  border-color: var(--c-primary);
  background: var(--c-primary-bg);
  color: var(--c-primary);
  box-shadow: var(--sh-focus);
}

.udz-disabled {
  cursor: not-allowed;
  opacity: 0.6;
}

.udz-icon {
  margin-bottom: var(--s-1);
}

.udz-title {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
}

.udz:hover:not(.udz-disabled) .udz-title,
.udz-active .udz-title {
  color: var(--c-primary);
}

.udz-sub {
  font-size: var(--fs-11);
  color: var(--c-text-3);
}

.udz-file {
  display: none;
}

.udz-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: var(--s-2);
  max-height: 260px;
  overflow-y: auto;
}

.udz-item {
  background: var(--c-surface-2);
  border-radius: var(--r-sm);
  padding: var(--s-2) var(--s-3);
  display: grid;
  gap: var(--s-1);
  font-size: var(--fs-12);
}

.udz-item--done {
  background: var(--c-success-bg);
}
.udz-item--error {
  background: var(--c-danger-bg);
}

.udz-item-head {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  color: var(--c-text);
  min-width: 0;
}

.udz-item--uploading .udz-item-head {
  color: var(--c-text);
}
.udz-item--done .udz-item-head {
  color: var(--c-success);
}
.udz-item--error .udz-item-head {
  color: var(--c-danger);
}

.udz-item-name {
  flex: 1;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  font-weight: 500;
}

.udz-item-size {
  flex-shrink: 0;
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
}

.udz-bar {
  height: 4px;
  background: var(--c-border);
  border-radius: 2px;
  overflow: hidden;
}
.udz-bar-fill {
  height: 100%;
  background: var(--c-primary);
  transition: width 0.4s var(--ease-default), background 0.3s;
}
.udz-bar-fill--done {
  background: var(--c-success);
}

.udz-item-foot {
  font-size: var(--fs-11);
  color: var(--c-text-3);
}
.udz-item-foot--progress {
  color: var(--c-primary);
  font-variant-numeric: tabular-nums;
}
.udz-item--done .udz-item-foot {
  color: var(--c-success);
  font-weight: 500;
}
.udz-item-foot--danger {
  color: var(--c-danger);
}

.udz-clear-row {
  display: flex;
  justify-content: flex-end;
}
.udz-clear {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  cursor: pointer;
  padding: var(--s-1) var(--s-2);
  border-radius: var(--r-sm);
  transition: all var(--dur-fast);
}
.udz-clear:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}

.udz-spin {
  animation: udz-spin 0.8s linear infinite;
  color: var(--c-primary);
}
@keyframes udz-spin {
  to {
    transform: rotate(360deg);
  }
}

.udz-list-enter-active,
.udz-list-leave-active {
  transition: all var(--dur-default) var(--ease-default);
}
.udz-list-enter-from,
.udz-list-leave-to {
  opacity: 0;
  transform: translateY(-4px);
}
</style>
