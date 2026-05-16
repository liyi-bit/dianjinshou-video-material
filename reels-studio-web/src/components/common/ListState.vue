<script setup lang="ts">
import type { Component } from 'vue'
import { FolderOpen, AlertCircle, Loader2 } from 'lucide-vue-next'
import TableSkeletonRow from './TableSkeletonRow.vue'
import AssetSkeleton from '@/components/library/AssetSkeleton.vue'

interface Props {
  /** 列表状态 */
  status: 'loading' | 'error' | 'empty' | 'success'
  /** 骨架屏类型 */
  loadingComponent?: 'skeleton-grid' | 'skeleton-list' | 'skeleton-table'
  /** 错误信息 */
  errorMessage?: string
  /** 空状态标题 */
  emptyTitle?: string
  /** 空状态描述 */
  emptyDescription?: string
  /** 空状态图标 */
  emptyIcon?: Component
  /** 加载中文字 */
  loadingLabel?: string
  /** skeleton 行数（仅 table 类型） */
  skeletonRows?: number
  /** skeleton grid/list 显示数量 */
  skeletonCount?: number
}
const props = withDefaults(defineProps<Props>(), {
  loadingComponent: 'skeleton-table',
  emptyIcon: FolderOpen,
  skeletonRows: 8,
  skeletonCount: 12,
})

const emit = defineEmits<{
  retry: []
  action: []
}>()

const gridCols = ['1fr', '120px', '100px', '96px', '100px', '80px']
</script>

<template>
  <!-- success: 透传，不渲染任何内容 -->
  <template v-if="status === 'success'" />

  <!-- loading -->
  <div v-else-if="status === 'loading'" class="ls ls--loading">
    <!-- 骨架屏 -->
    <div v-if="loadingComponent === 'skeleton-table'" class="ls__skeleton">
      <TableSkeletonRow :columns="gridCols" :rows="skeletonRows" />
    </div>
    <AssetSkeleton
      v-else-if="loadingComponent === 'skeleton-grid'"
      variant="grid"
      :count="skeletonCount"
    />
    <AssetSkeleton
      v-else-if="loadingComponent === 'skeleton-list'"
      variant="list"
      :count="skeletonCount"
    />
    <!-- 加载文字 -->
    <div class="ls__loading-label">
      <Loader2 :size="14" :stroke-width="1.5" class="ls__spin" />
      <span>{{ loadingLabel ?? '正在加载…' }}</span>
    </div>
  </div>

  <!-- error -->
  <div v-else-if="status === 'error'" class="ls ls--error">
    <AlertCircle :size="28" :stroke-width="1.5" class="ls__error-icon" />
    <p class="ls__error-msg">{{ errorMessage ?? '加载失败，请稍后重试' }}</p>
    <button class="btn-secondary btn-sm" @click="emit('retry')">重试</button>
  </div>

  <!-- empty -->
  <div v-else-if="status === 'empty'" class="ls ls--empty">
    <component :is="emptyIcon" :size="40" :stroke-width="1" class="ls__empty-icon" />
    <p class="ls__empty-title">{{ emptyTitle ?? '这里还空着' }}</p>
    <p v-if="emptyDescription" class="ls__empty-desc">{{ emptyDescription }}</p>
    <button v-if="$attrs.onAction || emptyTitle" class="ls__empty-btn" @click="emit('action')">
      {{ emptyTitle }}
    </button>
  </div>
</template>

<style scoped>
.ls {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding-top: var(--s-20);
  padding-bottom: var(--s-12);
  gap: var(--s-3);
  text-align: center;
  min-height: 300px;
}

/* loading */
.ls--loading {
  padding-top: var(--s-6);
  gap: var(--s-4);
}
.ls__skeleton {
  width: 100%;
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
  overflow: hidden;
}
.ls__loading-label {
  display: flex;
  align-items: center;
  gap: var(--s-2);
  color: var(--c-text-3);
  font-size: var(--fs-13);
}
.ls__spin {
  animation: ls-spin 1s linear infinite;
}
@keyframes ls-spin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}

/* error */
.ls--error {
  padding-top: var(--s-20);
}
.ls__error-icon {
  color: var(--c-danger);
}
.ls__error-msg {
  font-size: var(--fs-14);
  color: var(--c-text-2);
  margin: 0;
  max-width: 300px;
}

/* empty */
.ls--empty {
  padding-top: var(--s-20);
}
.ls__empty-icon {
  color: var(--c-text-3);
}
.ls__empty-title {
  font-size: var(--fs-17);
  font-weight: 600;
  color: var(--c-text);
  margin: 0;
}
.ls__empty-desc {
  font-size: var(--fs-14);
  color: var(--c-text-3);
  max-width: 280px;
  margin: 0;
  line-height: 1.5;
}
.ls__empty-btn {
  margin-top: var(--s-1);
  height: 30px;
  padding: 0 var(--s-4);
  border: 1px solid var(--c-border-2);
  border-radius: var(--r-md);
  background: var(--c-surface);
  color: var(--c-text);
  font-size: var(--fs-13);
  font-weight: 500;
  cursor: pointer;
  transition: all var(--dur-fast);
  font-family: inherit;
}
.ls__empty-btn:hover {
  border-color: var(--c-primary);
  color: var(--c-primary);
  background: var(--c-primary-bg);
}
</style>
