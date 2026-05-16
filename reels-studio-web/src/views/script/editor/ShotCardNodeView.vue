<script setup lang="ts">
/**
 * ShotCard NodeView · Vue 渲染层
 *
 * 渲染:
 *   - Header:#编号 + attrs 更新入口(景别/运镜/时长 select + input)+ 删除按钮
 *   - Left 列:预览帧占位(对齐 P06)
 *   - Right 列:NodeViewContent 区 · ProseMirror 接管 · 3 个 slot 子 Node 依次渲染
 *
 * 关键约束(spike 验证):
 *   - 只能有一个 NodeViewContent 元素(ProseMirror 硬约束,v3 保持)
 *   - attrs 更新必须走 props.updateAttributes,不能直接 mutate node.attrs
 *   - 删除走 props.deleteNode(),复制用 insertContentAt + node.toJSON()
 */
import { computed, ref } from 'vue'
import { NodeViewWrapper, NodeViewContent, nodeViewProps } from '@tiptap/vue-3'
import {
  Film,
  Copy,
  Trash2,
  GripVertical,
  Upload,
  X as IconX,
  Loader2,
} from 'lucide-vue-next'
import {
  uploadShotPreview,
  deleteShotPreview,
} from '@/api/script'
import { useToast } from '@/composables/useToast'
import type { BackendError } from '@/api/http'

const props = defineProps(nodeViewProps)
const toast = useToast()

/** editor.isEditable = false 时进入只读模式，隐藏所有操作控件 */
const isReadonly = computed(() => !props.editor.isEditable)

/** V43 · scriptId 由 ScriptEditorCore 写入 editor.storage.shotCard.scriptId */
const scriptId = computed<number | null>(
  () => (props.editor.storage?.shotCard?.scriptId as number | null) ?? null,
)

/** 当前 shotCard 在 doc 里的 1-based 序号(order 属性优先,兜底 attrs.order) */
const shotIndex = computed<number>(() => {
  const attrs = props.node.attrs as { order?: number }
  return attrs.order && attrs.order > 0 ? attrs.order : 1
})

const previewBusy = ref<'idle' | 'uploading' | 'deleting'>('idle')
const fileInputEl = ref<HTMLInputElement | null>(null)

function pickFile() {
  if (isReadonly.value || previewBusy.value !== 'idle') return
  fileInputEl.value?.click()
}

async function onFilePicked(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''  // 允许再次选同一文件
  if (!file) return
  if (!scriptId.value) {
    toast.error('无法上传', '脚本尚未就绪,请稍后再试')
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    toast.error('文件过大', '预览帧需 ≤ 5MB')
    return
  }
  previewBusy.value = 'uploading'
  try {
    const res = await uploadShotPreview(scriptId.value, shotIndex.value, file)
    const url = res.data.data[String(shotIndex.value)]
    if (url) props.updateAttributes({ previewSrc: url })
  } catch (err) {
    const msg = (err as BackendError)?.message ?? '上传失败'
    toast.error('上传失败', msg)
  } finally {
    previewBusy.value = 'idle'
  }
}

async function removePreview() {
  if (isReadonly.value || previewBusy.value !== 'idle') return
  if (!scriptId.value) {
    props.updateAttributes({ previewSrc: null })
    return
  }
  previewBusy.value = 'deleting'
  try {
    await deleteShotPreview(scriptId.value, shotIndex.value)
    props.updateAttributes({ previewSrc: null })
  } catch (err) {
    const msg = (err as BackendError)?.message ?? '移除失败'
    toast.error('移除失败', msg)
  } finally {
    previewBusy.value = 'idle'
  }
}

const attrs = computed(() => props.node.attrs as {
  shotId: string | null
  order: number
  duration: number | null
  shotType: string | null
  cameraType: string | null
  assetRefs: number[]
  previewSrc: string | null
})

const shotTypes = [
  { value: null, label: '—' },
  { value: 'wide', label: '全景' },
  { value: 'medium', label: '中景' },
  { value: 'closeup', label: '特写' },
  { value: 'extreme_closeup', label: '大特写' },
]

const cameraTypes = [
  { value: null, label: '—' },
  { value: 'static', label: '固定' },
  { value: 'pan', label: '平移' },
  { value: 'zoom_in', label: '推' },
  { value: 'zoom_out', label: '拉' },
  { value: 'dolly', label: '跟' },
  { value: 'handheld', label: '手持' },
]

const shotTypeLabel  = computed(() => shotTypes.find(t => t.value === attrs.value.shotType)?.label  ?? '—')
const cameraTypeLabel = computed(() => cameraTypes.find(t => t.value === attrs.value.cameraType)?.label ?? '—')

function onShotTypeChange(e: Event) {
  const v = (e.target as HTMLSelectElement).value || null
  props.updateAttributes({ shotType: v })
}

function onCameraTypeChange(e: Event) {
  const v = (e.target as HTMLSelectElement).value || null
  props.updateAttributes({ cameraType: v })
}

function onDurationInput(e: Event) {
  const raw = (e.target as HTMLInputElement).value.trim()
  const num = raw ? Number(raw) : null
  props.updateAttributes({ duration: Number.isFinite(num) ? num : null })
}

function onDelete() {
  props.deleteNode()
}

function onDuplicate() {
  const basePos = props.getPos()
  if (basePos == null) return
  const pos = basePos + props.node.nodeSize
  props.editor
    .chain()
    .focus()
    .insertContentAt(pos, props.node.toJSON())
    .run()
}
</script>

<template>
  <NodeViewWrapper class="sc" :data-drag-handle="!isReadonly || undefined">
    <!-- Header -->
    <header class="sc-head">
      <div class="sc-head-left">
        <GripVertical v-if="!isReadonly" :size="14" :stroke-width="1.5" class="sc-drag" />
        <span class="sc-num">#{{ attrs.order || 1 }}</span>
        <span class="sc-id">{{ attrs.shotId }}</span>
      </div>

      <div class="sc-head-right">
        <!-- 只读：静态文本标签 -->
        <template v-if="isReadonly">
          <span v-if="attrs.shotType" class="sc-attr-label">{{ shotTypeLabel }}</span>
          <span v-if="attrs.cameraType" class="sc-attr-label">{{ cameraTypeLabel }}</span>
          <template v-if="attrs.duration != null">
            <span class="sc-attr-label sc-attr-mono">{{ attrs.duration }}</span>
            <span class="sc-sec">s</span>
          </template>
        </template>

        <!-- 编辑：原有交互控件 -->
        <template v-else>
          <!-- 景别 -->
          <select class="sc-select" :value="attrs.shotType ?? ''" @change="onShotTypeChange">
            <option
              v-for="opt in shotTypes"
              :key="opt.label"
              :value="opt.value ?? ''"
            >
              {{ opt.label }}
            </option>
          </select>

          <!-- 运镜 -->
          <select class="sc-select" :value="attrs.cameraType ?? ''" @change="onCameraTypeChange">
            <option
              v-for="opt in cameraTypes"
              :key="opt.label"
              :value="opt.value ?? ''"
            >
              {{ opt.label }}
            </option>
          </select>

          <!-- 时长 -->
          <input
            type="number"
            class="sc-duration"
            :value="attrs.duration ?? ''"
            placeholder="时长"
            min="0"
            @input="onDurationInput"
          />
          <span class="sc-sec">s</span>

          <button type="button" class="sc-btn" title="复制分镜" @click="onDuplicate">
            <Copy :size="13" :stroke-width="1.5" />
          </button>
          <button type="button" class="sc-btn sc-btn-danger" title="删除分镜" @click="onDelete">
            <Trash2 :size="13" :stroke-width="1.5" />
          </button>
        </template>
      </div>
    </header>

    <!-- 双列:Left preview + Right slots -->
    <div class="sc-body">
      <div class="sc-preview">
        <!-- 空态占位:上传图片 -->
        <div
          v-if="!attrs.previewSrc"
          class="sc-preview-placeholder"
          :class="{ 'is-disabled': isReadonly }"
        >
          <template v-if="previewBusy !== 'idle'">
            <Loader2 :size="22" :stroke-width="1.5" class="sc-preview-spin" />
            <span>上传中…</span>
          </template>
          <template v-else>
            <Film :size="22" :stroke-width="1.5" class="sc-preview-icon" />
            <span class="sc-preview-hint">预览帧</span>
            <div v-if="!isReadonly" class="sc-preview-actions">
              <button
                type="button"
                class="sc-preview-btn sc-preview-btn-primary"
                title="上传本地图片(JPG / PNG / WebP,≤5MB)"
                @click.stop="pickFile"
              >
                <Upload :size="12" :stroke-width="1.6" />
                上传
              </button>
            </div>
          </template>
        </div>

        <!-- 已有预览帧:图 + 悬浮工具条(替换 / 移除) -->
        <div v-else class="sc-preview-wrap">
          <img :src="attrs.previewSrc" alt="预览帧" class="sc-preview-img" />
          <div v-if="!isReadonly" class="sc-preview-overlay">
            <button
              type="button"
              class="sc-preview-overlay-btn"
              title="替换"
              :disabled="previewBusy !== 'idle'"
              @click.stop="pickFile"
            >
              <Upload :size="12" :stroke-width="1.6" />
            </button>
            <button
              type="button"
              class="sc-preview-overlay-btn sc-preview-overlay-danger"
              title="移除"
              :disabled="previewBusy !== 'idle'"
              @click.stop="removePreview"
            >
              <IconX :size="12" :stroke-width="1.6" />
            </button>
          </div>
          <div v-if="previewBusy !== 'idle'" class="sc-preview-busy">
            <Loader2 :size="18" :stroke-width="1.5" class="sc-preview-spin" />
          </div>
        </div>

        <!-- 隐藏的 file input,两种空/已有态共用 -->
        <input
          ref="fileInputEl"
          type="file"
          accept="image/jpeg,image/png,image/webp"
          class="sc-preview-file"
          @change="onFilePicked"
        />
      </div>

      <!-- 这里是 ProseMirror 接管的 contenteditable 区,放 3 个 slot 子 Node -->
      <NodeViewContent class="sc-slots" />
    </div>
  </NodeViewWrapper>
</template>

<style scoped>
.sc {
  border: 1px solid var(--c-border);
  border-radius: var(--r-lg);
  background: var(--c-surface);
  margin: var(--s-4) 0;
  box-shadow: var(--sh-1);
  overflow: hidden;
}

.sc:hover {
  box-shadow: var(--sh-2);
}

.sc-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--s-2) var(--s-3);
  background: var(--c-surface-2);
  border-bottom: 1px solid var(--c-border);
}

.sc-head-left {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  min-width: 0;
}

.sc-drag {
  color: var(--c-text-3);
  cursor: grab;
}

.sc-num {
  font-size: var(--fs-13);
  font-weight: 600;
  color: var(--c-text);
}

.sc-id {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-family: var(--font-mono);
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sc-head-right {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  flex-shrink: 0;
}

.sc-select {
  height: 24px;
  padding: 0 var(--s-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  font-size: var(--fs-11);
  color: var(--c-text);
  background: var(--c-surface);
  cursor: pointer;
}

.sc-duration {
  width: 48px;
  height: 24px;
  padding: 0 var(--s-1);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  font-size: var(--fs-11);
  text-align: right;
  font-variant-numeric: tabular-nums;
}

.sc-sec {
  font-size: var(--fs-11);
  color: var(--c-text-3);
}

.sc-attr-label {
  font-size: var(--fs-11);
  color: var(--c-text-2);
  padding: 0 var(--s-1);
}
.sc-attr-mono {
  font-variant-numeric: tabular-nums;
}

.sc-btn {
  width: 22px;
  height: 22px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: none;
  background: transparent;
  color: var(--c-text-2);
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: all var(--dur-fast);
}

.sc-btn:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}

.sc-btn-danger:hover {
  background: var(--c-danger-bg);
  color: var(--c-danger);
}

.sc-body {
  display: grid;
  grid-template-columns: 140px 1fr;
  min-height: 140px;
}

.sc-preview {
  padding: var(--s-3);
  border-right: 1px solid var(--c-border);
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--c-surface-2);
}

.sc-preview-placeholder {
  width: 100%;
  height: 100%;
  min-height: 100px;
  border: 1px dashed var(--c-border-2);
  border-radius: var(--r-md);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: var(--s-1);
  color: var(--c-text-3);
  font-size: var(--fs-11);
  padding: var(--s-2);
}

.sc-preview-placeholder.is-disabled {
  opacity: 0.6;
}

.sc-preview-icon {
  opacity: 0.7;
}

.sc-preview-hint {
  color: var(--c-text-3);
}

.sc-preview-actions {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-top: 4px;
  width: 100%;
}

.sc-preview-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  width: 100%;
  height: 22px;
  padding: 0 6px;
  border: 1px solid var(--c-border);
  background: var(--c-surface);
  color: var(--c-text-2);
  font-size: var(--fs-11);
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: all var(--dur-fast);
}

.sc-preview-btn:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
  border-color: var(--c-border-2);
}

.sc-preview-btn-primary {
  background: var(--c-primary-bg);
  color: var(--c-primary);
  border-color: color-mix(in srgb, var(--c-primary) 30%, transparent);
}

.sc-preview-btn-primary:hover {
  background: color-mix(in srgb, var(--c-primary) 14%, transparent);
  color: var(--c-primary);
  border-color: var(--c-primary);
}

.sc-preview-wrap {
  position: relative;
  width: 100%;
  height: 100%;
  min-height: 100px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.sc-preview-img {
  max-width: 100%;
  max-height: 100%;
  border-radius: var(--r-md);
  object-fit: cover;
}

.sc-preview-overlay {
  position: absolute;
  top: 4px;
  right: 4px;
  display: flex;
  gap: 4px;
  opacity: 0;
  transition: opacity var(--dur-fast);
}

.sc-preview-wrap:hover .sc-preview-overlay {
  opacity: 1;
}

.sc-preview-overlay-btn {
  width: 22px;
  height: 22px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: none;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  border-radius: 999px;
  cursor: pointer;
  backdrop-filter: blur(4px);
  transition: background var(--dur-fast);
}

.sc-preview-overlay-btn:hover {
  background: rgba(0, 0, 0, 0.75);
}

.sc-preview-overlay-danger:hover {
  background: var(--c-danger);
}

.sc-preview-overlay-btn:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.sc-preview-busy {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(0, 0, 0, 0.35);
  border-radius: var(--r-md);
  color: #fff;
}

.sc-preview-spin {
  animation: sc-spin 0.8s linear infinite;
}

@keyframes sc-spin {
  to { transform: rotate(360deg); }
}

.sc-preview-file {
  display: none;
}

/* NodeViewContent 区域,ProseMirror 会在这里渲染 3 个 slot 子 Node */
.sc-slots {
  padding: var(--s-2) var(--s-3);
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: var(--s-1);
}

/* 非 scoped 部分 · slot 视觉需要穿透到 ProseMirror 生成的 div */
:deep(.shot-slot) {
  padding: var(--s-2) var(--s-3);
  border-radius: var(--r-sm);
  font-size: var(--fs-13);
  line-height: 1.55;
  min-height: 28px;
  transition: background var(--dur-fast);
  position: relative;
}

:deep(.shot-slot::before) {
  content: attr(data-label);
  display: block;
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.04em;
  margin-bottom: 2px;
}

:deep(.shot-slot-script) {
  background: var(--c-primary-bg);
}

:deep(.shot-slot-script::before) {
  content: '脚本文案';
  color: var(--c-primary);
}

:deep(.shot-slot-note::before) {
  content: '备注';
}

:deep(.shot-slot-desc::before) {
  content: '画面描述';
}

:deep(.shot-slot:empty::after),
:deep(.shot-slot p:empty::after) {
  content: '';
}

:deep(.shot-slot.ProseMirror-focused) {
  outline: 2px solid rgba(212, 175, 55, 0.22);
  outline-offset: 1px;
}
</style>
