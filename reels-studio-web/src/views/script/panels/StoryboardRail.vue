<script setup lang="ts">
/**
 * StoryboardRail · 左侧分镜缩略图栈 · S2
 *
 * 对标 Descript storyboard view:每个分镜一张卡片,含缩略图 + 时长 + 景别徽章。
 * 点击 → 滚动到编辑器对应的 shotCard。
 */
import { Film } from 'lucide-vue-next'
import type { ShotOutlineItem } from '../editor/shotConverter'

defineProps<{
  items: ShotOutlineItem[]
}>()

const emit = defineEmits<{
  (e: 'pick', order: number): void
}>()

const SHOT_TYPE_LABEL: Record<string, string> = {
  wide: '全景',
  medium: '中景',
  closeup: '特写',
  extreme_closeup: '大特写',
}

function formatDuration(d: number | null): string {
  if (d == null) return '—'
  return `${d}s`
}
</script>

<template>
  <aside class="sbr">
    <header class="sbr-head">
      <span class="sbr-title">分镜</span>
      <span class="sbr-count">{{ items.length }}</span>
    </header>

    <div v-if="items.length === 0" class="sbr-empty">
      还没有分镜<br />点右上角 <strong>+</strong> 开始
    </div>

    <ul v-else class="sbr-list">
      <li
        v-for="item in items"
        :key="item.order"
        class="sbr-item"
        @click="emit('pick', item.order)"
      >
        <!-- 缩略图 -->
        <div class="sbr-thumb">
          <img
            v-if="item.previewSrc"
            :src="item.previewSrc"
            :alt="`分镜 ${item.order}`"
            class="sbr-thumb-img"
          />
          <Film v-else :size="18" :stroke-width="1.5" class="sbr-thumb-icon" />
          <span class="sbr-thumb-order">#{{ item.order }}</span>
          <span v-if="item.duration != null" class="sbr-thumb-dur">
            {{ formatDuration(item.duration) }}
          </span>
        </div>

        <!-- 文本 + 徽章 -->
        <div class="sbr-body">
          <p class="sbr-preview">{{ item.preview }}</p>
          <div v-if="item.shotType" class="sbr-meta">
            <span class="sbr-badge">{{ SHOT_TYPE_LABEL[item.shotType] ?? item.shotType }}</span>
          </div>
        </div>
      </li>
    </ul>
  </aside>
</template>

<style scoped>
.sbr {
  width: 220px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  background: var(--c-surface);
  border-right: 1px solid var(--c-border);
  overflow: hidden;
}

.sbr-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  padding: var(--s-3) var(--s-4) var(--s-2);
  flex-shrink: 0;
}

.sbr-title {
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.06em;
}

.sbr-count {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-variant-numeric: tabular-nums;
}

.sbr-empty {
  padding: var(--s-4);
  font-size: var(--fs-12);
  color: var(--c-text-3);
  line-height: 1.8;
  text-align: center;
}

.sbr-list {
  list-style: none;
  margin: 0;
  padding: 0 var(--s-3) var(--s-4);
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  flex: 1;
}

.sbr-item {
  display: flex;
  flex-direction: column;
  gap: var(--s-2);
  padding: var(--s-2);
  border-radius: var(--r-md);
  cursor: pointer;
  transition: background var(--dur-fast);
}

.sbr-item:hover {
  background: var(--c-overlay-soft);
}

/* 缩略图 16:9 · 左上角 #序号,右下角时长 */
.sbr-thumb {
  position: relative;
  width: 100%;
  aspect-ratio: 16 / 9;
  background: var(--c-surface-2);
  border: 1px solid var(--c-border);
  border-radius: var(--r-sm);
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--c-text-3);
}

.sbr-thumb-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.sbr-thumb-icon {
  opacity: 0.5;
}

.sbr-thumb-order {
  position: absolute;
  top: 4px;
  left: 4px;
  padding: 0 6px;
  height: 16px;
  display: inline-flex;
  align-items: center;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  font-size: var(--fs-10);
  font-weight: 700;
  border-radius: 999px;
  font-variant-numeric: tabular-nums;
  backdrop-filter: blur(4px);
}

.sbr-thumb-dur {
  position: absolute;
  bottom: 4px;
  right: 4px;
  padding: 0 5px;
  height: 16px;
  display: inline-flex;
  align-items: center;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  font-size: var(--fs-10);
  font-weight: 600;
  border-radius: var(--r-sm);
  font-variant-numeric: tabular-nums;
}

.sbr-body {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.sbr-preview {
  font-size: var(--fs-12);
  color: var(--c-text);
  line-height: 1.5;
  margin: 0;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.sbr-meta {
  display: flex;
  gap: var(--s-1);
  flex-wrap: wrap;
}

.sbr-badge {
  padding: 1px 6px;
  font-size: var(--fs-10);
  font-weight: 600;
  color: var(--c-text-2);
  background: var(--c-overlay-medium);
  border-radius: 999px;
}
</style>
