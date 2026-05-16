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
  <div class="ag">
    <AssetCard
      v-for="asset in assets"
      :key="asset.id"
      :asset="asset"
      :selected="selectedIds.has(asset.id)"
      variant="grid"
      @toggle-select="(id) => $emit('toggle-select', id)"
      @select="(id) => $emit('select', id)"
      @open-detail="(id) => $emit('open-detail', id)"
      @contextmenu="(id, ev) => $emit('contextmenu', id, ev)"
      @drag-start="(id, ev) => $emit('drag-start', id, ev)"
    />
  </div>
</template>

<style scoped>
.ag {
  display: grid;
  gap: var(--s-2);
  /* 竖屏卡片：目标 150px，随容器收窄保证至少 3 列，最小不低于 92px */
  grid-template-columns: repeat(auto-fill, clamp(92px, calc((100% - 2 * var(--s-2)) / 3), 150px));
  justify-content: center;
}
</style>
