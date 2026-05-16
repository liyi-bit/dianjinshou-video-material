<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { Sparkles, Tag, FolderInput, Download, Trash2, RotateCcw, X, Loader2, Check, FlameKindling } from 'lucide-vue-next'

defineProps<{ count: number; aiParsing?: boolean; downloading?: boolean; mode?: 'normal' | 'trash' }>()
defineEmits<{
  (e: 'clear'): void
  (e: 'ai-parse'): void
  (e: 'delete'): void
  (e: 'move'): void
  (e: 'restore'): void
  (e: 'tag'): void
  (e: 'download'): void
  (e: 'refer-script'): void
  (e: 'permanent-delete'): void
}>()

// 容器自适应:窄于 560px 收起次要按钮文字,只保留图标 + tooltip
const rootRef = ref<HTMLElement | null>(null)
const compact = ref(false)
let ro: ResizeObserver | null = null

onMounted(() => {
  if (!rootRef.value) return
  ro = new ResizeObserver((entries) => {
    for (const entry of entries) {
      compact.value = entry.contentRect.width < 560
    }
  })
  ro.observe(rootRef.value)
})

onBeforeUnmount(() => {
  ro?.disconnect()
  ro = null
})
</script>

<template>
  <Transition name="bab">
    <div v-if="count > 0" ref="rootRef" class="bab" :class="{ 'is-compact': compact }">
      <div class="bab-indicator">
        <span class="bab-check">
          <Check :size="11" :stroke-width="2.5" />
        </span>
        <span class="bab-label-count">已选 {{ count }} 项</span>
      </div>

      <div class="bab-actions">
        <template v-if="mode !== 'trash'">
          <button type="button" class="bab-btn" title="移动到文件夹" @click="$emit('move')">
            <FolderInput :size="12" :stroke-width="2" />
            <span class="bab-label">移动到</span>
          </button>
          <button type="button" class="bab-btn" title="打标签" @click="$emit('tag')">
            <Tag :size="12" :stroke-width="2" />
            <span class="bab-label">打标签</span>
          </button>
          <button
            type="button"
            class="bab-btn"
            :disabled="downloading"
            :title="downloading ? '下载中…' : '下载原片'"
            @click="$emit('download')"
          >
            <Loader2 v-if="downloading" :size="12" :stroke-width="2" class="bab-spin" />
            <Download v-else :size="12" :stroke-width="2" />
            <span class="bab-label">{{ downloading ? '下载中…' : '下载' }}</span>
          </button>
          <button
            type="button"
            class="bab-btn bab-btn-ai"
            :disabled="aiParsing"
            :title="aiParsing ? '提交中' : 'AI 解析'"
            @click="$emit('ai-parse')"
          >
            <Loader2 v-if="aiParsing" :size="12" :stroke-width="2" class="bab-spin" />
            <Sparkles v-else :size="12" :stroke-width="2" />
            <span class="bab-label">{{ aiParsing ? '提交中…' : 'AI 解析' }}</span>
          </button>
          <button type="button" class="bab-btn bab-btn-danger" title="移至回收站" @click="$emit('delete')">
            <Trash2 :size="12" :stroke-width="2" />
            <span class="bab-label">移至回收站</span>
          </button>
        </template>
        <template v-else>
          <button type="button" class="bab-btn bab-btn-ai" title="恢复" @click="$emit('restore')">
            <RotateCcw :size="12" :stroke-width="2" />
            <span class="bab-label">恢复</span>
          </button>
          <button
            type="button"
            class="bab-btn bab-btn-danger"
            title="彻底删除(不可恢复)"
            @click="$emit('permanent-delete')"
          >
            <FlameKindling :size="12" :stroke-width="2" />
            <span class="bab-label">彻底删除</span>
          </button>
        </template>
      </div>

      <button type="button" class="bab-close" title="取消多选" @click="$emit('clear')">
        <X :size="13" :stroke-width="2" />
      </button>
    </div>
  </Transition>
</template>

<style scoped>
.bab {
  display: flex;
  align-items: center;
  gap: 6px;
  min-height: 40px;
  padding: 0 16px 0 14px;
  background: #1a1d23;
  color: #fff;
  border-radius: var(--r-md);
  font-size: var(--fs-12);
  box-shadow: 0 2px 8px rgba(26, 29, 35, 0.18);
  flex-wrap: nowrap;
  white-space: nowrap;
  min-width: 0;
}

.bab-indicator {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin-right: 6px;
  flex-shrink: 0;
}

.bab-check {
  width: 18px;
  height: 18px;
  border-radius: 4px;
  background: var(--c-primary);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  flex-shrink: 0;
}

.bab-label-count {
  font-size: 12.5px;
  font-weight: 500;
  color: #fff;
}

.bab-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: 1;
  min-width: 0;
  overflow: hidden;
}

.bab-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 26px;
  padding: 0 11px;
  border-radius: 5px;
  background: rgba(255, 255, 255, 0.1);
  border: none;
  color: rgba(255, 255, 255, 0.9);
  font-size: 11.5px;
  font-weight: 500;
  font-family: inherit;
  cursor: pointer;
  transition: background var(--dur-fast);
  flex-shrink: 0;
  white-space: nowrap;
}

.bab-btn:hover:not(:disabled) {
  background: rgba(255, 255, 255, 0.18);
}

.bab-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.bab-btn-ai {
  background: rgba(61, 82, 213, 0.4);
  color: #9aacff;
}

.bab-btn-ai:hover:not(:disabled) {
  background: rgba(61, 82, 213, 0.55);
}

.bab-btn-danger {
  background: rgba(220, 60, 60, 0.2);
  color: #ff9090;
}

.bab-btn-danger:hover:not(:disabled) {
  background: rgba(220, 60, 60, 0.32);
}

.bab.is-compact .bab-btn {
  padding: 0 8px;
}

.bab.is-compact .bab-label {
  display: none;
}

.bab-close {
  margin-left: auto;
  width: 24px;
  height: 24px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(255, 255, 255, 0.1);
  border: none;
  color: rgba(255, 255, 255, 0.7);
  border-radius: 4px;
  cursor: pointer;
  transition: background var(--dur-fast);
  flex-shrink: 0;
}

.bab-close:hover {
  background: rgba(255, 255, 255, 0.2);
}

.bab-spin {
  animation: bab-spin 0.8s linear infinite;
}
@keyframes bab-spin {
  to { transform: rotate(360deg); }
}

.bab-enter-active,
.bab-leave-active {
  transition: all var(--dur-default) var(--ease-default);
}
.bab-enter-from,
.bab-leave-to {
  opacity: 0;
  transform: translateY(-6px);
}
</style>
