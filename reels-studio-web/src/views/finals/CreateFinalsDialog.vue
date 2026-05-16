<script setup lang="ts">
/**
 * CreateFinalsDialog · TASK-M2-011 (改造 10)
 * 上传成片对话框：本地拖/选视频文件 → 分片上传到素材库 → 自动关联 → 创建成品
 * 契约:collab/api-contracts/finals.http §1(POST /api/v1/finals)
 *      collab/api-contracts/asset-upload.http(分片上传)
 */
import { ref, computed, watch, onMounted } from 'vue'
import { useQuery, useMutation } from '@tanstack/vue-query'
import {
  Info, CloudUpload, FileVideo, CheckCircle2, AlertCircle, Loader2, X, Search, Upload,
} from 'lucide-vue-next'

import AppDialog from '@/components/primitives/AppDialog.vue'
import AppInput from '@/components/primitives/AppInput.vue'
import AppTextarea from '@/components/primitives/AppTextarea.vue'
import AppSelect from '@/components/primitives/AppSelect.vue'
import { createFinals, type CreateFinalsRequest } from '@/api/finals'
import { listScripts } from '@/api/script'
import { uploadFile } from '@/api/asset-upload'
import { useLibraryStore } from '@/stores/library'
import { useToast } from '@/composables/useToast'

interface Props {
  open: boolean
}

const props = defineProps<Props>()

const emit = defineEmits<{
  'update:open': [v: boolean]
  created: []
}>()

const libraryStore = useLibraryStore()
const toast = useToast()

// ── Form state ──────────────────────────────────────────────────────────────
const title        = ref('')
const description  = ref('')
const scriptId     = ref<number | null>(null)
const formError    = ref<string | null>(null)
const scriptSearch = ref('')   // ← moved here from script section below

// 上传状态
type UploadStatus = 'idle' | 'uploading' | 'done' | 'error'
const uploadStatus = ref<UploadStatus>('idle')
const uploadProgress = ref(0)
const uploadError = ref<string | null>(null)
const uploadedFile = ref<{ name: string; size: number } | null>(null)
const uploadedAssetId = ref<number | null>(null)
const dragActive = ref(false)
const fileInput = ref<HTMLInputElement | null>(null)

function resetForm() {
  title.value = ''
  description.value = ''
  scriptId.value = null
  scriptSearch.value = ''
  formError.value = null
  uploadStatus.value = 'idle'
  uploadProgress.value = 0
  uploadError.value = null
  uploadedFile.value = null
  uploadedAssetId.value = null
  dragActive.value = false
}

watch(() => props.open, (v) => {
  if (v) {
    resetForm()
    if (libraryStore.libraries.length === 0) {
      libraryStore.fetchAll().catch(() => {})
    }
    // 每次打开弹窗强制刷新已通过脚本列表,避免刚审批通过的脚本因 60s staleTime 未出现
    scriptsQuery.refetch().catch(() => {})
  }
})

onMounted(() => {
  if (libraryStore.libraries.length === 0) {
    libraryStore.fetchAll().catch(() => {})
  }
})

// ── Library 兜底 ─────────────────────────────────────────────────────────────
const libraryId = computed(() => libraryStore.currentLibraryId)

// ── Script 列表(只取已通过) ──────────────────────────────────────────────────
const scriptsQuery = useQuery({
  queryKey: ['scripts-select-approved'],
  queryFn: () => listScripts({ size: 100, status: 'approved' }).then((r) => r.data.data),
  staleTime: 60_000,
})

const allScriptOptions = computed<{ label: string; value: number | null; scriptId?: string }[]>(() => {
  const items = scriptsQuery.data.value?.items ?? []
  return items.map((s) => ({ label: s.title, value: s.id, scriptId: s.scriptId }))
})

const filteredScriptOptions = computed(() => {
  const kw = scriptSearch.value.trim().toLowerCase()
  if (!kw) return allScriptOptions.value
  return allScriptOptions.value.filter((o) =>
    o.label.toLowerCase().includes(kw) || (o.scriptId ?? '').toLowerCase().includes(kw),
  )
})

const scriptOptions = computed<{ label: string; value: number | null }[]>(() => [
  { label: '不关联脚本', value: null },
  ...filteredScriptOptions.value,
])

// ── 文件上传 ────────────────────────────────────────────────────────────────
const MAX_SIZE = 2 * 1024 * 1024 * 1024 // 2GB
const ACCEPT = 'video/mp4,video/quicktime,video/x-matroska,video/webm,video/*'

function triggerBrowse() {
  if (uploadStatus.value === 'uploading') return
  fileInput.value?.click()
}

function onFileChange(e: Event) {
  const target = e.target as HTMLInputElement
  if (target.files && target.files[0]) {
    handleFile(target.files[0])
  }
  target.value = ''
}

function onDrop(e: DragEvent) {
  e.preventDefault()
  dragActive.value = false
  if (uploadStatus.value === 'uploading') return
  const file = e.dataTransfer?.files?.[0]
  if (file) handleFile(file)
}

function onDragEnter(e: DragEvent) {
  e.preventDefault()
  if (uploadStatus.value === 'uploading') return
  dragActive.value = true
}
function onDragLeave(e: DragEvent) {
  e.preventDefault()
  dragActive.value = false
}

async function handleFile(file: File) {
  if (file.size === 0) {
    uploadError.value = '文件为空'
    uploadStatus.value = 'error'
    return
  }
  if (file.size > MAX_SIZE) {
    uploadError.value = '文件超过 2GB 上限'
    uploadStatus.value = 'error'
    return
  }
  if (!libraryId.value) {
    uploadError.value = '未找到默认素材库，请先在素材库页面创建一个'
    uploadStatus.value = 'error'
    return
  }

  uploadStatus.value = 'uploading'
  uploadProgress.value = 0
  uploadError.value = null
  uploadedFile.value = { name: file.name, size: file.size }

  try {
    const res = await uploadFile(file, {
      libraryId: libraryId.value,
      folderId: null,
      onProgress: (ratio) => {
        uploadProgress.value = ratio
      },
    })
    uploadedAssetId.value = res.id
    uploadStatus.value = 'done'
    uploadProgress.value = 1
    // 标题为空时,默认填文件名(去扩展名)
    if (!title.value.trim()) {
      title.value = file.name.replace(/\.[^.]+$/, '')
    }
  } catch (e) {
    uploadStatus.value = 'error'
    uploadError.value = e instanceof Error ? e.message : '上传失败'
    uploadedAssetId.value = null
    toast.error('视频上传失败', uploadError.value ?? undefined)
  }
}

function clearUpload() {
  if (uploadStatus.value === 'uploading') return
  uploadStatus.value = 'idle'
  uploadProgress.value = 0
  uploadedFile.value = null
  uploadedAssetId.value = null
  uploadError.value = null
}

function formatSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  if (bytes < 1024 * 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(1)} MB`
  return `${(bytes / 1024 / 1024 / 1024).toFixed(2)} GB`
}

// ── Validation ──────────────────────────────────────────────────────────────
const canSubmit = computed(
  () =>
    title.value.trim().length > 0 &&
    uploadStatus.value === 'done' &&
    uploadedAssetId.value != null,
)

// ── Create mutation ─────────────────────────────────────────────────────────
const { mutate: doCreate, isPending: isCreating } = useMutation({
  mutationFn: () => {
    const payload: CreateFinalsRequest = {
      title: title.value.trim(),
      videoAssetId: uploadedAssetId.value!,
      ...(description.value.trim() ? { description: description.value.trim() } : {}),
      ...(scriptId.value != null ? { scriptId: scriptId.value } : {}),
    }
    return createFinals(payload).then((r) => r.data.data)
  },
  onSuccess: () => {
    formError.value = null
    emit('created')
    emit('update:open', false)
  },
  onError: (err: unknown) => {
    const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message
    formError.value = msg ?? '创建失败，请重试'
    toast.error('创建成片失败', formError.value ?? undefined)
  },
})

function close() {
  if (isCreating.value || uploadStatus.value === 'uploading') return
  emit('update:open', false)
}
</script>

<template>
  <AppDialog
    :open="props.open"
    title="上传成片"
    size="md"
    :closable="!isCreating && uploadStatus !== 'uploading'"
    @update:open="close"
  >
    <div class="cfd-body">
      <!-- ── Hero Banner ── -->
      <div class="cfd-hero">
        <div class="cfd-hero-icon">
          <CloudUpload :size="20" :stroke-width="1.5" />
        </div>
        <div class="cfd-hero-text">
          上传完成的视频成片，支持 MP4 / MOV / WebM，最大 2 GB
        </div>
      </div>

      <!-- 视频文件上传区 -->
      <div class="cfd-field">
        <span class="cfd-label">视频文件 <em class="req">*</em></span>

        <!-- 空态：拖拽区 -->
        <div
          v-if="uploadStatus === 'idle' || uploadStatus === 'error'"
          class="cfd-drop"
          :class="{ 'cfd-drop--active': dragActive, 'cfd-drop--err': uploadStatus === 'error' }"
          @click="triggerBrowse"
          @dragover.prevent
          @dragenter="onDragEnter"
          @dragleave="onDragLeave"
          @drop="onDrop"
        >
          <CloudUpload :size="36" :stroke-width="1.25" class="cfd-drop__icon" />
          <div class="cfd-drop__title">拖拽视频到这里</div>
          <div class="cfd-drop__link">或 <span class="cfd-drop__link-text">点击选择文件</span></div>
          <div class="cfd-drop__sub">支持 MP4 / MOV / WebM · 单文件最大 2GB</div>
          <input
            ref="fileInput"
            type="file"
            class="cfd-drop__file"
            :accept="ACCEPT"
            @change="onFileChange"
          />
        </div>

        <!-- 上传中 / 已完成 -->
        <div
          v-else
          class="cfd-uploaded"
          :class="{ 'cfd-uploaded--done': uploadStatus === 'done' }"
        >
          <div class="cfd-uploaded__icon">
            <FileVideo :size="18" :stroke-width="1.5" />
          </div>
          <div class="cfd-uploaded__main">
            <div class="cfd-uploaded__name" :title="uploadedFile?.name">
              {{ uploadedFile?.name }}
            </div>
            <div class="cfd-uploaded__meta">
              <span>{{ uploadedFile ? formatSize(uploadedFile.size) : '' }}</span>
              <template v-if="uploadStatus === 'uploading'">
                <span class="cfd-bar">
                  <span class="cfd-bar__fill" :style="{ width: Math.round(uploadProgress * 100) + '%' }" />
                </span>
                <span class="cfd-pct">{{ Math.round(uploadProgress * 100) }}%</span>
              </template>
              <template v-else-if="uploadStatus === 'done'">
                <CheckCircle2 :size="13" :stroke-width="1.75" class="cfd-ok" />
                <span class="cfd-ok-text">已上传</span>
              </template>
            </div>
          </div>
          <button
            v-if="uploadStatus === 'done'"
            type="button"
            class="cfd-uploaded__remove"
            aria-label="移除"
            @click="clearUpload"
          >
            <X :size="14" :stroke-width="1.75" />
          </button>
          <Loader2
            v-else-if="uploadStatus === 'uploading'"
            :size="16"
            :stroke-width="1.75"
            class="cfd-spin"
          />
        </div>

        <!-- 错误提示 -->
        <div v-if="uploadStatus === 'error' && uploadError" class="cfd-upload-err">
          <AlertCircle :size="13" :stroke-width="1.75" />
          {{ uploadError }}
        </div>
      </div>

      <!-- 标题 -->
      <div class="cfd-field">
        <AppInput
          v-model="title"
          label="成片标题"
          placeholder="请输入成片标题"
          :required="true"
          :maxlength="500"
        />
      </div>

      <!-- 关联脚本(可选) -->
      <div class="cfd-field">
        <span class="cfd-label">关联脚本（可选）</span>

        <!-- 搜索框 -->
        <div class="cfd-script-search-wrap">
          <Search :size="13" :stroke-width="1.5" class="cfd-script-search-icon" />
          <input
            v-model="scriptSearch"
            class="cfd-script-search-input"
            placeholder="搜索脚本名称…"
            :disabled="scriptsQuery.isLoading.value"
          />
        </div>

        <!-- 下拉 -->
        <AppSelect
          v-model="scriptId"
          :options="scriptOptions"
          placeholder="不关联脚本"
          :disabled="scriptsQuery.isLoading.value"
        />

        <!-- 空态提示 -->
        <span
          v-if="!scriptsQuery.isLoading.value && allScriptOptions.length === 0"
          class="cfd-script-empty"
        >暂无已通过的脚本</span>
        <span
          v-else-if="!scriptsQuery.isLoading.value && filteredScriptOptions.length === 0 && scriptSearch.trim()"
          class="cfd-script-empty"
        >未找到匹配的脚本</span>
      </div>

      <!-- 简介(可选) -->
      <div class="cfd-field">
        <AppTextarea
          v-model="description"
          label="简介（可选）"
          placeholder="成片说明、版本备注…"
          :rows="3"
          resize="none"
        />
      </div>

      <!-- 提示：素材库归属 -->
      <div class="cfd-hint">
        <Info :size="12" :stroke-width="1.5" />
        视频会上传到当前工作区的素材库，并自动作为成片源文件
      </div>

      <!-- 错误提示 -->
      <p v-if="formError" class="cfd-error">{{ formError }}</p>
    </div>

    <template #footer>
      <button class="btn-secondary" :disabled="isCreating || uploadStatus === 'uploading'" @click="close">
        取消
      </button>
      <button
        class="btn-primary"
        :disabled="!canSubmit || isCreating"
        @click="doCreate()"
      >
        <Loader2 v-if="isCreating" :size="13" :stroke-width="1.5" class="cfd-spin" />
        <Upload v-else :size="13" :stroke-width="1.5" />
        {{ isCreating ? '创建中…' : '上传成片' }}
      </button>
    </template>
  </AppDialog>
</template>

<style scoped>
.cfd-body {
  display: flex;
  flex-direction: column;
  gap: var(--s-4);
}

.cfd-field {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
}

.cfd-label {
  font-size: var(--fs-12);
  font-weight: 500;
  color: var(--c-text-2);
}
.req { color: var(--c-danger); font-style: normal; margin-left: 2px; }

.cfd-hint {
  display: flex;
  align-items: flex-start;
  gap: var(--s-1);
  font-size: var(--fs-12);
  color: var(--c-text-3);
  line-height: 1.5;
}

.cfd-error {
  font-size: var(--fs-13);
  color: var(--c-danger);
  padding: var(--s-2) var(--s-3);
  background: var(--c-danger-bg);
  border-radius: var(--r-sm);
  margin: 0;
}

/* ===== 拖拽区 ===== */
.cfd-drop {
  position: relative;
  min-height: 160px;
  padding: var(--s-6) var(--s-4);
  border-radius: var(--r-md);
  border: 2px dashed var(--c-border-2);
  background: var(--c-surface-2);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--s-1);
  cursor: pointer;
  transition: all var(--dur-default) var(--ease-default);
}
.cfd-drop:hover { border-color: var(--c-primary); background: var(--c-primary-bg); }
.cfd-drop--active {
  border-style: solid;
  border-color: var(--c-primary);
  background: var(--c-primary-bg);
}
.cfd-drop--err { border-color: var(--c-danger); }
.cfd-drop__icon { color: var(--c-primary); margin-bottom: var(--s-1); }
.cfd-drop__title { font-size: var(--fs-15); font-weight: 600; color: var(--c-text); }
.cfd-drop__link { font-size: var(--fs-12); color: var(--c-text-2); }
.cfd-drop__link-text { color: var(--c-primary); font-weight: 500; }
.cfd-drop__sub { font-size: var(--fs-12); color: var(--c-text-3); margin-top: var(--s-1); }
.cfd-drop__file { display: none; }

/* ===== 已上传卡片 ===== */
.cfd-uploaded {
  display: flex;
  align-items: center;
  gap: var(--s-3);
  padding: var(--s-3);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  background: var(--c-surface-2);
}
.cfd-uploaded--done { border-color: var(--c-success); background: var(--c-success-bg); }

.cfd-uploaded__icon {
  width: 32px;
  height: 32px;
  border-radius: var(--r-sm);
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--c-surface);
  color: var(--c-text-2);
  flex-shrink: 0;
}

.cfd-uploaded__main { flex: 1; min-width: 0; display: grid; gap: var(--s-1); }

.cfd-uploaded__name {
  font-size: var(--fs-13);
  font-weight: 500;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.cfd-uploaded__meta {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
}

.cfd-bar {
  flex: 1;
  height: 3px;
  border-radius: 2px;
  background: var(--c-border);
  overflow: hidden;
  max-width: 160px;
}
.cfd-bar__fill {
  display: block;
  height: 100%;
  background: var(--c-primary);
  transition: width var(--dur-fast) var(--ease-default);
}
.cfd-pct { color: var(--c-primary); font-weight: 600; }
.cfd-ok { color: var(--c-success); }
.cfd-ok-text { color: var(--c-success); font-weight: 500; }

.cfd-uploaded__remove {
  width: 24px;
  height: 24px;
  border: none;
  border-radius: var(--r-sm);
  background: transparent;
  color: var(--c-text-3);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  transition: all var(--dur-fast) var(--ease-default);
}
.cfd-uploaded__remove:hover { color: var(--c-danger); background: var(--c-overlay-soft); }

.cfd-spin { animation: cfd-spin 0.8s linear infinite; color: var(--c-primary); flex-shrink: 0; }
@keyframes cfd-spin { to { transform: rotate(360deg); } }

.cfd-upload-err {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  font-size: var(--fs-12);
  color: var(--c-danger);
}

/* ===== 脚本搜索框 ===== */
.cfd-script-search-wrap {
  position: relative;
  display: flex;
  align-items: center;
}
.cfd-script-search-icon {
  position: absolute;
  left: var(--s-3);
  color: var(--c-text-3);
  pointer-events: none;
}
.cfd-script-search-input {
  width: 100%;
  padding: var(--s-2) var(--s-3) var(--s-2) calc(var(--s-3) + 20px);
  font-size: var(--fs-13);
  color: var(--c-text);
  background: var(--c-surface);
  border: 1px solid var(--c-border-2);
  border-radius: var(--r-md);
  outline: none;
  font-family: inherit;
  transition: border-color var(--dur-fast), box-shadow var(--dur-fast);
}
.cfd-script-search-input::placeholder { color: var(--c-text-3); }
.cfd-script-search-input:focus {
  border-color: var(--c-primary);
  box-shadow: var(--sh-focus);
}
.cfd-script-search-input:disabled { opacity: 0.5; cursor: not-allowed; }
.cfd-script-empty {
  font-size: var(--fs-12);
  color: var(--c-text-3);
  padding: var(--s-1) 0;
}

/* ── Hero Banner ── */
.cfd-hero {
  --cfd-hero-fg: #fff;
  --cfd-hero-icon-bg: rgba(255, 255, 255, 0.18);
  display: flex;
  align-items: flex-start;
  gap: var(--s-3);
  padding: var(--s-3) var(--s-4);
  background: linear-gradient(135deg, var(--c-primary) 0%, var(--c-purple) 100%);
  border-radius: var(--r-md);
  margin: calc(var(--s-1) * -1) 0 0; /* compensates for AppDialog top content padding */
}

.cfd-hero-icon {
  width: 32px;
  height: 32px;
  flex-shrink: 0;
  border-radius: var(--r-sm);
  background: var(--cfd-hero-icon-bg);
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--cfd-hero-fg);
}

.cfd-hero-text {
  font-size: var(--fs-12);
  color: color-mix(in srgb, var(--cfd-hero-fg) 90%, transparent);
  line-height: 1.55;
  padding-top: calc(var(--s-1) + 2px); /* optical alignment with icon center */
}
</style>
