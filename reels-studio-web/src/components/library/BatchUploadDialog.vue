<script setup lang="ts">
import { computed, ref, watch, onBeforeUnmount } from 'vue'
import { useQueryClient } from '@tanstack/vue-query'
import {
  X,
  UploadCloud,
  Loader2,
  CheckCircle2,
  AlertCircle,
  FileVideo,
  FolderOpen,
} from 'lucide-vue-next'
import { AppDialog, AppSelect } from '@/components/primitives'
import { uploadFile } from '@/api/asset-upload'
import { useToast } from '@/composables/useToast'
import type { FolderTreeNodeDTO } from '@/types/library'

interface Props {
  open: boolean
  libraryId: number | null
  defaultFolderId?: number | null
  folders?: FolderTreeNodeDTO[]
  initialFiles?: FileList | null
}

const props = withDefaults(defineProps<Props>(), {
  defaultFolderId: null,
  folders: () => [],
  initialFiles: null,
})

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'done'): void
}>()

type ItemStatus = 'queued' | 'uploading' | 'completing' | 'done' | 'error'

interface UploadItem {
  id: string
  file: File
  name: string
  size: number
  status: ItemStatus
  progress: number
  error?: string
  assetId?: string
  duplicateHint?: string
}

const items = ref<UploadItem[]>([])
const folderId = ref<number | null>(props.defaultFolderId)
const dragActive = ref(false)
const fileInput = ref<HTMLInputElement | null>(null)
const submitting = ref(false)
const queryClient = useQueryClient()
const toast = useToast()

const CONCURRENCY = 3

watch(
  () => props.open,
  (next) => {
    if (next) {
      items.value = []
      folderId.value = props.defaultFolderId
      dragActive.value = false
      submitting.value = false
      if (props.initialFiles?.length) {
        addFiles(props.initialFiles)
      }
      window.addEventListener('paste', onPaste)
      window.addEventListener('keydown', onKeyDown)
    } else {
      window.removeEventListener('paste', onPaste)
      window.removeEventListener('keydown', onKeyDown)
    }
  },
)

onBeforeUnmount(() => {
  window.removeEventListener('paste', onPaste)
  window.removeEventListener('keydown', onKeyDown)
})

function onPaste(e: ClipboardEvent) {
  if (!props.open || submitting.value || !props.libraryId) return
  const files = e.clipboardData?.files
  if (files && files.length > 0) {
    e.preventDefault()
    addFiles(files)
  }
}

function onKeyDown(e: KeyboardEvent) {
  if (!props.open) return
  if ((e.metaKey || e.ctrlKey) && e.key === 'Enter') {
    e.preventDefault()
    startUpload()
  }
}

function triggerBrowse() {
  if (!props.libraryId || submitting.value) return
  fileInput.value?.click()
}

function onFileChange(e: Event) {
  const target = e.target as HTMLInputElement
  if (target.files) addFiles(target.files)
  target.value = ''
}

function onDragEnter(e: DragEvent) {
  e.preventDefault()
  if (submitting.value || !props.libraryId) return
  dragActive.value = true
}
function onDragLeave(e: DragEvent) {
  e.preventDefault()
  dragActive.value = false
}
function onDrop(e: DragEvent) {
  e.preventDefault()
  dragActive.value = false
  if (submitting.value || !props.libraryId) return
  if (e.dataTransfer?.files) addFiles(e.dataTransfer.files)
}

function addFiles(list: FileList) {
  const files = Array.from(list).filter((f) => f.size > 0)
  for (const file of files) {
    items.value.push({
      id: `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
      file,
      name: file.name,
      size: file.size,
      status: 'queued',
      progress: 0,
    })
  }
  // 自动开始上传(对齐原型图:拖入即开始)
  if (files.length > 0 && !submitting.value) {
    startUpload()
  }
}

function removeItem(id: string) {
  if (submitting.value) return
  items.value = items.value.filter((i) => i.id !== id)
}

function clearAll() {
  if (submitting.value) return
  items.value = []
}

async function runOne(item: UploadItem) {
  item.status = 'uploading'
  item.progress = 0
  try {
    const res = await uploadFile(item.file, {
      libraryId: props.libraryId!,
      folderId: folderId.value,
      onProgress: (ratio) => {
        item.progress = ratio
      },
      onCompleting: () => {
        item.status = 'completing'
      },
    })
    item.status = 'done'
    item.progress = 1
    item.assetId = res.assetId
    if (res.duplicate) {
      const d = res.duplicate
      const path = [d.libraryName, d.folderPath, d.fileName].filter(Boolean).join(' / ')
      item.duplicateHint = `该文件已存在于 ${path}`
    }
  } catch (e) {
    item.status = 'error'
    item.error = e instanceof Error ? e.message : '上传失败'
    toast.error(`${item.name} 上传失败`, item.error)
  }
}

async function startUpload() {
  if (!props.libraryId || submitting.value) return
  const queued = items.value.filter((i) => i.status === 'queued')
  if (queued.length === 0) return

  submitting.value = true

  const workers = Array.from({ length: CONCURRENCY }, async () => {
    while (true) {
      const next = items.value.find((i) => i.status === 'queued')
      if (!next) return
      await runOne(next)
    }
  })
  await Promise.all(workers)

  submitting.value = false
  queryClient.invalidateQueries({ queryKey: ['assets'] })
  emit('done')

  const errCnt = items.value.filter((i) => i.status === 'error').length
  const okCnt = items.value.filter((i) => i.status === 'done').length
  if (errCnt > 0 && okCnt === 0) {
    toast.error('全部上传失败', `共 ${errCnt} 个文件上传失败`)
  } else if (errCnt > 0) {
    toast.warning(`${errCnt} 个文件上传失败`, `${okCnt} 个成功 / ${errCnt} 个失败`)
  } else if (okCnt > 0) {
    toast.success(`上传完成`, `共 ${okCnt} 个文件上传成功`)
  }
  // 不再自动关闭 · 让用户自己点"完成"确认
}

const doneCount = computed(() => items.value.filter((i) => i.status === 'done').length)
const errorCount = computed(() => items.value.filter((i) => i.status === 'error').length)
const totalProgress = computed(() => {
  if (items.value.length === 0) return 0
  const sum = items.value.reduce((a, i) => a + (['done', 'completing'].includes(i.status) ? 1 : i.progress), 0)
  return Math.round((sum / items.value.length) * 100)
})

const folderOptions = computed(() => {
  const opts: { label: string; value: number | null; description?: string }[] = [
    { label: '根目录(不放入文件夹)', value: null },
  ]
  const depthOf = new Map<number, number>()
  for (const n of props.folders) {
    const d = n.parentId == null ? 0 : (depthOf.get(n.parentId) ?? 0) + 1
    depthOf.set(n.id, d)
    const indent = '\u00A0\u00A0'.repeat(d)
    opts.push({
      label: `${indent}${n.name}`,
      value: n.id,
      description: `${n.assetCount} 条素材`,
    })
  }
  return opts
})

function formatSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  if (bytes < 1024 * 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(1)} MB`
  return `${(bytes / 1024 / 1024 / 1024).toFixed(2)} GB`
}

function onOpenChange(v: boolean) {
  if (!v && !submitting.value) emit('close')
}
</script>

<template>
  <AppDialog
    :open="props.open"
    size="xl"
    title="批量上传"
    description="拖拽视频文件到下方区域，或点击浏览、按 Ctrl+V 粘贴。添加后自动开始上传。"
    @update:open="onOpenChange"
  >
    <template #hero>
      <UploadCloud :size="24" :stroke-width="1.5" />
    </template>

    <div class="bu-body">
      <AppSelect
        v-model="folderId"
        label="保存到文件夹"
        :options="folderOptions"
        :disabled="submitting"
      />

      <div
        class="bu-drop"
        :class="{
          'bu-drop--active': dragActive,
          'bu-drop--disabled': !libraryId,
        }"
        @click="triggerBrowse"
        @dragover.prevent
        @dragenter="onDragEnter"
        @dragleave="onDragLeave"
        @drop="onDrop"
      >
        <div class="bu-drop__icon">
          <FolderOpen :size="44" :stroke-width="1.25" />
        </div>
        <div class="bu-drop__title">
          {{ libraryId ? '拖拽文件到这里上传' : '请先选择素材库' }}
        </div>
        <div class="bu-drop__link">或 <span class="bu-drop__link-text">点击选择文件</span></div>
        <div class="bu-drop__sub">
          支持 MP4 / MOV / AVI · 单文件最大 2GB · 单次最多 50 个
        </div>
        <input
          ref="fileInput"
          type="file"
          class="bu-drop__file"
          multiple
          accept="video/mp4,video/quicktime,video/x-matroska,video/*"
          @change="onFileChange"
        />
      </div>

      <div v-if="items.length > 0" class="bu-queue">
        <div class="bu-queue__head">
          <span class="bu-queue__title">上传队列 ({{ items.length }})</span>
          <div class="bu-queue__chips">
            <span v-if="doneCount > 0" class="bu-chip bu-chip--ok">完成 {{ doneCount }}</span>
            <span v-if="errorCount > 0" class="bu-chip bu-chip--bad">失败 {{ errorCount }}</span>
          </div>
        </div>

        <ul class="bu-list">
          <li
            v-for="(item, idx) in items"
            :key="item.id"
            class="bu-item"
            :class="`bu-item--${item.status}`"
            :style="{ animationDelay: `${Math.min(idx, 8) * 40}ms` }"
          >
            <div class="bu-item__icon">
              <FileVideo :size="16" :stroke-width="1.5" />
            </div>

            <div class="bu-item__main">
              <div class="bu-item__name" :title="item.name">{{ item.name }}</div>
              <div class="bu-bar">
                <div
                  class="bu-bar__fill"
                  :style="{
                    width: `${item.status === 'done' ? 100 : Math.round(item.progress * 100)}%`,
                  }"
                />
              </div>
            </div>

            <div class="bu-item__status">
              <span class="bu-item__size">{{ formatSize(item.size) }}</span>
              <span v-if="item.status === 'done'" class="bu-st-ok" title="已入库">
                <CheckCircle2 :size="14" :stroke-width="2" />
              </span>
              <span v-else-if="item.status === 'completing'" class="bu-st-completing">
                <Loader2 :size="13" :stroke-width="2" class="bu-spin" />
                服务端处理中
              </span>
              <span v-else-if="item.status === 'uploading'" class="bu-st-pct">
                {{ Math.round(item.progress * 100) }}%
              </span>
              <span v-else-if="item.status === 'queued'" class="bu-st-wait">等待中</span>
              <span v-else-if="item.status === 'error'" class="bu-st-err" :title="item.error">
                <AlertCircle :size="14" :stroke-width="2" />
              </span>
            </div>

            <button
              v-if="item.status === 'queued'"
              type="button"
              class="bu-item__remove"
              :disabled="submitting"
              aria-label="移除"
              @click="removeItem(item.id)"
            >
              <X :size="14" :stroke-width="1.75" />
            </button>
          </li>
        </ul>
      </div>
    </div>

    <template #footer>
      <div class="bu-foot-spacer" />
      <button
        type="button"
        class="btn-secondary"
        :disabled="items.length === 0"
        @click="clearAll"
      >
        取消全部
      </button>
      <button
        type="button"
        class="btn-primary bu-submit"
        :disabled="submitting"
        @click="emit('close')"
      >
        <Loader2 v-if="submitting" :size="14" :stroke-width="2" class="bu-spin" />
        {{ submitting ? `上传中 ${totalProgress}%` : '完成' }}
      </button>
    </template>
  </AppDialog>
</template>

<style scoped>
.bu-body {
  display: grid;
  gap: var(--s-5);
}

/* ---------- Drop Zone ---------- */
.bu-drop {
  position: relative;
  min-height: 200px;
  padding: var(--s-8) var(--s-6);
  border-radius: var(--r-lg);
  border: 2px dashed var(--c-border-2);
  background: var(--c-surface-2);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--s-2);
  cursor: pointer;
  transition: all var(--dur-default) var(--ease-default);
}

.bu-drop:hover:not(.bu-drop--disabled) {
  border-color: var(--c-primary);
  background: var(--c-primary-bg);
}

.bu-drop--active {
  border-style: solid;
  border-color: var(--c-primary);
  background: var(--c-primary-bg);
  box-shadow: var(--sh-focus);
}

.bu-drop--disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.bu-drop__icon {
  color: var(--c-warning);
  transition: transform var(--dur-default) var(--ease-default);
  margin-bottom: var(--s-1);
}
.bu-drop:hover:not(.bu-drop--disabled) .bu-drop__icon,
.bu-drop--active .bu-drop__icon {
  transform: translateY(-2px);
}

.bu-drop__title {
  font-size: var(--fs-15);
  font-weight: 600;
  color: var(--c-text);
  letter-spacing: -0.01em;
}

.bu-drop__link {
  font-size: var(--fs-13);
  color: var(--c-text-2);
  margin-top: 2px;
}
.bu-drop__link-text {
  color: var(--c-primary);
  font-weight: 500;
}

.bu-drop__sub {
  margin-top: var(--s-1);
  font-size: var(--fs-12);
  color: var(--c-text-3);
}

.bu-drop__file { display: none; }

/* ---------- Queue ---------- */
.bu-queue {
  display: grid;
  gap: var(--s-3);
}

.bu-queue__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--s-3);
  flex-wrap: wrap;
}

.bu-queue__title {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
}

.bu-queue__chips {
  display: flex;
  gap: var(--s-1);
  flex-wrap: wrap;
}

.bu-chip {
  display: inline-flex;
  align-items: center;
  padding: 2px var(--s-2);
  border-radius: 999px;
  font-size: var(--fs-11);
  font-weight: 500;
  background: var(--c-surface-2);
  color: var(--c-text-2);
  border: 1px solid var(--c-border);
  font-variant-numeric: tabular-nums;
}
.bu-chip--info {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  border-color: transparent;
}
.bu-chip--ok {
  background: var(--c-success-bg);
  color: var(--c-success);
  border-color: transparent;
}
.bu-chip--bad {
  background: var(--c-danger-bg);
  color: var(--c-danger);
  border-color: transparent;
}

.bu-list {
  list-style: none;
  margin: 0;
  padding: var(--s-2);
  display: grid;
  gap: var(--s-1);
  max-height: 280px;
  overflow-y: auto;
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  background: var(--c-surface-2);
}

.bu-item {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  padding: var(--s-3);
  border-radius: var(--r-md);
  background: var(--c-surface);
  border: 1px solid transparent;
  animation: dlg-row-in var(--dur-default) var(--ease-default) both;
  transition: border-color var(--dur-fast) var(--ease-default);
}

.bu-item--uploading { border-color: var(--c-primary-bg); }
.bu-item--done      { border-color: var(--c-success-bg); }
.bu-item--error     { border-color: var(--c-danger-bg); background: var(--c-danger-bg); }

.bu-item__icon {
  width: 28px;
  height: 28px;
  border-radius: var(--r-sm);
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--c-surface-2);
  color: var(--c-text-2);
}

.bu-item__main {
  flex: 1;
  min-width: 0;
  display: grid;
  gap: 4px;
}

.bu-item__name {
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.bu-bar {
  height: 3px;
  border-radius: 2px;
  background: var(--c-border);
  overflow: hidden;
  position: relative;
}
.bu-bar__fill {
  height: 100%;
  background: var(--c-primary);
  transition: width var(--dur-default) var(--ease-default);
  border-radius: 2px;
}
.bu-item--done .bu-bar__fill { background: var(--c-success); }
.bu-item--error .bu-bar__fill { background: var(--c-danger); }

.bu-item__status {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  font-size: var(--fs-12);
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
  flex-shrink: 0;
}

.bu-item__size { color: var(--c-text-3); }
.bu-st-pct { color: var(--c-primary); font-weight: 600; }
.bu-st-wait { color: var(--c-text-3); }
.bu-st-ok { color: var(--c-success); display: inline-flex; }
.bu-st-err { color: var(--c-danger); display: inline-flex; }
.bu-st-completing {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--c-text-2);
  font-size: var(--fs-11);
  white-space: nowrap;
}

.bu-spin { animation: spin 0.8s linear infinite; }
.bu-pop  { animation: dlg-pop-in 0.35s var(--ease-default); }
@keyframes spin { to { transform: rotate(360deg); } }

.bu-item__remove {
  width: 24px;
  height: 24px;
  border-radius: var(--r-sm);
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--c-text-3);
  background: transparent;
  flex-shrink: 0;
  transition: all var(--dur-fast) var(--ease-default);
}
.bu-item__remove:hover:not(:disabled) {
  background: var(--c-overlay-soft);
  color: var(--c-danger);
}

/* ---------- Footer ---------- */
.bu-ghost {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 36px;
  padding: 0 var(--s-3);
  border-radius: var(--r-md);
  background: transparent;
  color: var(--c-text-2);
  font-size: var(--fs-13);
  transition: all var(--dur-fast) var(--ease-default);
}
.bu-ghost:hover:not(:disabled) {
  background: var(--c-overlay-soft);
  color: var(--c-danger);
}
.bu-ghost:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.bu-foot-spacer { flex: 1; }

.bu-submit {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
</style>
