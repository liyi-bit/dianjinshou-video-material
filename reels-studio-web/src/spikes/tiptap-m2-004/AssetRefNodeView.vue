<script setup lang="ts">
/**
 * AssetRef NodeView · 素材引用渲染
 *
 * 视觉:横卡片,180px 宽,缩略图 + 标题 + 时长/格式 + 2 个操作按钮
 * 布局:在 assetRefSlot 内 flex wrap,多个 AssetRef 可并排
 *
 * 交互:
 *   - 点「更换」→ emit 到全局事件总线 `spike:replace-asset-ref`(pos + 当前 attrs)
 *     SpikePage 监听这个事件,打开 AssetPicker,用户选完后调 editor.replaceAssetRef(pos, newAttrs)
 *   - 点「移除」→ 直接调 props.deleteNode()
 *
 * 为什么用全局事件而不是 prop 回调:
 *   NodeView 不能直接接收外部 prop(它是 ProseMirror 托管的),和父 Vue 组件没有直接通信通道。
 *   PoC 使用 `window.dispatchEvent(new CustomEvent(...))` 作为最简约的桥接,M2-Sprint1 正式
 *   实装应改走 Pinia store 或 provide/inject 模式。
 */
import { computed } from 'vue'
import { NodeViewWrapper, nodeViewProps } from '@tiptap/vue-3'
import { Film, Replace, Trash2 } from 'lucide-vue-next'
import type { AssetRefAttrs } from './AssetRefNode'

const props = defineProps(nodeViewProps)

const attrs = computed(() => props.node.attrs as AssetRefAttrs)

const durationLabel = computed(() => {
  const d = attrs.value.duration
  if (d == null || !Number.isFinite(d)) return '—'
  if (d < 60) return `${d.toFixed(0)}s`
  const m = Math.floor(d / 60)
  const s = Math.round(d % 60)
  return `${m}:${String(s).padStart(2, '0')}`
})

function onReplace() {
  const pos = props.getPos()
  if (pos == null) return
  window.dispatchEvent(
    new CustomEvent('spike:replace-asset-ref', {
      detail: { pos, current: attrs.value },
    }),
  )
}

function onRemove() {
  props.deleteNode()
}
</script>

<template>
  <NodeViewWrapper class="ar">
    <div class="ar-thumb">
      <img
        v-if="attrs.thumbnailUrl"
        :src="attrs.thumbnailUrl"
        :alt="attrs.title"
        class="ar-thumb-img"
        draggable="false"
      />
      <div v-else class="ar-thumb-placeholder">
        <Film :size="18" :stroke-width="1.5" />
      </div>
      <span v-if="durationLabel !== '—'" class="ar-duration-badge">
        {{ durationLabel }}
      </span>
    </div>

    <div class="ar-body">
      <div class="ar-title" :title="attrs.title">{{ attrs.title || '未命名素材' }}</div>
      <div class="ar-meta">
        <span v-if="attrs.assetCode" class="ar-meta-code">{{ attrs.assetCode }}</span>
        <span v-if="attrs.format" class="ar-meta-format">{{ attrs.format.toUpperCase() }}</span>
      </div>
    </div>

    <div class="ar-actions" contenteditable="false">
      <button
        type="button"
        class="ar-btn"
        title="更换素材"
        @click.stop.prevent="onReplace"
        @mousedown.stop.prevent
      >
        <Replace :size="12" :stroke-width="1.5" />
      </button>
      <button
        type="button"
        class="ar-btn ar-btn-danger"
        title="移除"
        @click.stop.prevent="onRemove"
        @mousedown.stop.prevent
      >
        <Trash2 :size="12" :stroke-width="1.5" />
      </button>
    </div>
  </NodeViewWrapper>
</template>

<style scoped>
.ar {
  display: inline-flex;
  align-items: stretch;
  gap: var(--s-2);
  width: 260px;
  padding: var(--s-2);
  margin: var(--s-1) var(--s-2) var(--s-1) 0;
  background: var(--c-surface);
  border: 1px solid var(--c-border);
  border-radius: var(--r-md);
  box-shadow: var(--sh-1);
  transition: all var(--dur-fast);
  vertical-align: top;
}

.ar:hover {
  box-shadow: var(--sh-2);
  border-color: var(--c-primary);
}

.ar-thumb {
  position: relative;
  width: 64px;
  height: 40px;
  border-radius: var(--r-sm);
  overflow: hidden;
  background: var(--c-surface-2);
  flex-shrink: 0;
}

.ar-thumb-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.ar-thumb-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--c-text-3);
}

.ar-duration-badge {
  position: absolute;
  right: 2px;
  bottom: 2px;
  padding: 0 var(--s-1);
  background: var(--c-overlay-strong);
  color: var(--c-surface);
  border-radius: var(--r-sm);
  font-size: var(--fs-11);
  font-variant-numeric: tabular-nums;
  line-height: 1.4;
}

.ar-body {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 2px;
}

.ar-title {
  font-size: var(--fs-12);
  font-weight: 600;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.ar-meta {
  display: flex;
  gap: var(--s-2);
  font-size: var(--fs-11);
  color: var(--c-text-3);
}

.ar-meta-code {
  font-family: var(--font-mono);
}

.ar-meta-format {
  font-weight: 600;
  color: var(--c-primary);
}

.ar-actions {
  display: flex;
  align-items: center;
  gap: var(--s-1);
  flex-shrink: 0;
}

.ar-btn {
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

.ar-btn:hover {
  background: var(--c-overlay-soft);
  color: var(--c-text);
}

.ar-btn-danger:hover {
  background: var(--c-danger-bg);
  color: var(--c-danger);
}
</style>
