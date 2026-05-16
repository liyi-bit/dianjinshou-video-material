<script setup lang="ts">
import { ref, computed, toRef } from 'vue'
import { useVirtualizer } from '@tanstack/vue-virtual'
import { Film, Star } from 'lucide-vue-next'
import type { AssetListItemDTO } from '@/types/asset'
import { formatDuration, formatFileSize, formatRelativeDate } from '@/utils/format'

const props = defineProps<{
  assets: AssetListItemDTO[]
  selectedIds: Set<number>
}>()

const emit = defineEmits<{
  (e: 'toggle-select', id: number): void
  (e: 'select', id: number): void
  (e: 'open-detail', id: number): void
  (e: 'contextmenu', id: number, event: MouseEvent): void
  (e: 'drag-start', id: number, event: DragEvent): void
}>()

const scrollerRef = ref<HTMLDivElement | null>(null)
const assetsRef = toRef(props, 'assets')

const virtualizer = useVirtualizer(
  computed(() => ({
    count: assetsRef.value.length,
    getScrollElement: () => scrollerRef.value,
    estimateSize: () => 64,
    overscan: 8,
  }))
)

const items = computed(() => virtualizer.value.getVirtualItems())
const totalSize = computed(() => virtualizer.value.getTotalSize())
const rowCount = computed(() => assetsRef.value.length)
</script>

<template>
  <div ref="scrollerRef" class="al">
    <div class="al-head">
      <span></span>
      <span></span>
      <span>标题</span>
      <span>时长</span>
      <span>大小 · 分辨率</span>
      <span>评分</span>
      <span>创建时间</span>
    </div>

    <div :style="{ height: totalSize + 'px', position: 'relative' }">
      <div
        v-for="row in items"
        :key="String(row.key)"
        class="al-row"
        :class="{ 'al-row-selected': selectedIds.has(assets[row.index].id) }"
        :style="{
          position: 'absolute',
          top: 0,
          left: 0,
          width: '100%',
          transform: `translateY(${row.start}px)`,
          height: row.size + 'px',
        }"
        draggable="true"
        @click="emit('select', assets[row.index].id)"
        @dblclick="emit('open-detail', assets[row.index].id)"
        @contextmenu.prevent="emit('contextmenu', assets[row.index].id, $event)"
        @dragstart="emit('drag-start', assets[row.index].id, $event)"
      >
        <input
          type="checkbox"
          class="al-check"
          :checked="selectedIds.has(assets[row.index].id)"
          @click.stop
          @change="emit('toggle-select', assets[row.index].id)"
        />
        <div class="al-thumb">
          <img v-if="assets[row.index].thumbnailUrl" :src="assets[row.index].thumbnailUrl!" loading="lazy" />
          <Film v-else :size="18" :stroke-width="1.5" />
        </div>
        <div class="al-title-cell">
          <div class="al-title">{{ assets[row.index].title }}</div>
          <div class="al-id">{{ assets[row.index].assetId }}</div>
        </div>
        <div class="al-cell">{{ formatDuration(assets[row.index].duration ?? 0) }}</div>
        <div class="al-cell-sub">
          {{ formatFileSize(assets[row.index].fileSize) }} · {{ assets[row.index].resolution }}
        </div>
        <div class="al-rating">
          <Star :size="12" :stroke-width="1.5" class="al-rating-icon" />
          {{ assets[row.index].rating.toFixed(1) }}
        </div>
        <div class="al-cell-sub">{{ formatRelativeDate(assets[row.index].createdAt) }}</div>
      </div>
    </div>

    <div v-if="rowCount === 0" class="al-empty">暂无素材</div>
  </div>
</template>

<style scoped>
.al {
  flex: 1;
  min-height: 0;
  overflow: auto;
  background: var(--c-surface);
  border-radius: var(--r-lg);
  box-shadow: var(--sh-2);
}

.al-head,
.al-row {
  display: grid;
  grid-template-columns: 40px 64px 1fr 100px 160px 90px 140px;
  align-items: center;
  gap: var(--s-3);
  padding: 0 var(--s-4);
}

.al-head {
  position: sticky;
  top: 0;
  z-index: 10;
  height: 40px;
  background: var(--c-surface-2);
  border-bottom: 1px solid var(--c-border);
  font-size: var(--fs-11);
  font-weight: 600;
  color: var(--c-text-3);
  text-transform: uppercase;
  letter-spacing: 0.04em;
}

.al-row {
  border-bottom: 1px solid var(--c-border);
  font-size: var(--fs-13);
  color: var(--c-text);
  cursor: pointer;
  transition: background var(--dur-fast);
}

.al-row:hover {
  background: var(--c-surface-2);
}

.al-row-selected,
.al-row-selected:hover {
  background: var(--c-primary-bg);
  box-shadow: inset 3px 0 0 var(--c-primary);
}

.al-check {
  width: 16px;
  height: 16px;
  accent-color: var(--c-primary);
  cursor: pointer;
}

.al-thumb {
  width: 48px;
  height: 48px;
  border-radius: var(--r-sm);
  background: var(--c-surface-2);
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--c-text-3);
}

.al-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.al-title-cell {
  min-width: 0;
}

.al-title {
  font-weight: 600;
  color: var(--c-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.al-id {
  font-size: var(--fs-11);
  color: var(--c-text-3);
  font-family: var(--font-mono);
  margin-top: 2px;
}

.al-cell {
  color: var(--c-text);
  font-variant-numeric: tabular-nums;
}

.al-cell-sub {
  color: var(--c-text-2);
  font-size: var(--fs-12);
}

.al-rating {
  display: inline-flex;
  align-items: center;
  gap: var(--s-1);
  color: var(--c-warning);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.al-rating-icon {
  fill: currentColor;
}

.al-empty {
  padding: var(--s-12) 0;
  text-align: center;
  font-size: var(--fs-13);
  color: var(--c-text-3);
}
</style>
