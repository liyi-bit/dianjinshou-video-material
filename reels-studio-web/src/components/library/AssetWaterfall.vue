<script setup lang="ts">
import type { AssetListItemDTO } from '@/types/asset'
import AssetCard from './AssetCard.vue'

defineProps<{
  assets: AssetListItemDTO[]
  selectedIds: Set<number>
}>()

defineEmits<{
  (e: 'toggle-select', id: number): void
  (e: 'select', id: number): void
  (e: 'open-detail', id: number): void
  (e: 'contextmenu', id: number, event: MouseEvent): void
  (e: 'drag-start', id: number, event: DragEvent): void
}>()
</script>

<template>
  <div class="aw">
    <div v-for="asset in assets" :key="asset.id" class="aw-item">
      <AssetCard
        :asset="asset"
        :selected="selectedIds.has(asset.id)"
        variant="waterfall"
        @toggle-select="(id) => $emit('toggle-select', id)"
        @select="(id) => $emit('select', id)"
        @open-detail="(id) => $emit('open-detail', id)"
        @contextmenu="(id, ev) => $emit('contextmenu', id, ev)"
        @drag-start="(id, ev) => $emit('drag-start', id, ev)"
      />
    </div>
  </div>
</template>

<style scoped>
.aw {
  /* column-width 不支持百分比，直接固定 150px；容器宽度 ≥ 500px 时自然 3 列以上 */
  column-width: 150px;
  column-gap: var(--s-3);
  column-fill: balance;
}

.aw-item {
  margin-bottom: var(--s-3);
  break-inside: avoid;
}
</style>
