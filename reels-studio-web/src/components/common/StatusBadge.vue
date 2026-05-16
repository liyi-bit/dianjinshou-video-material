<script setup lang="ts">
import { computed } from 'vue'

interface Props {
  status: string
}
const props = defineProps<Props>()

interface Config { color: string; label: string }

const MAP: Record<string, Config> = {
  draft:          { color: 'var(--c-text-3)',  label: '草稿' },
  pending_review: { color: 'var(--c-warning)', label: '待审核' },
  pending:        { color: 'var(--c-warning)', label: '待审核' },
  in_review:      { color: 'var(--c-primary)', label: '审核中' },
  approved:       { color: 'var(--c-success)', label: '已通过' },
  conditional:    { color: 'var(--c-purple)',  label: '有条件通过' },
  rejected:       { color: 'var(--c-danger)',  label: '已退回' },
  published:      { color: 'var(--c-teal)',    label: '已发布' },
  archived:       { color: 'var(--c-text-3)',  label: '已归档' },
}

const cfg = computed<Config>(
  () => MAP[props.status] ?? { color: 'var(--c-text-3)', label: props.status },
)
</script>

<template>
  <span class="sb" :style="{ '--col': cfg.color }">
    <span class="sb__dot" />
    <span class="sb__text">{{ cfg.label }}</span>
  </span>
</template>

<style scoped>
.sb {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.sb__dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  flex-shrink: 0;
  background: var(--col);
  box-shadow: 0 0 0 2px color-mix(in srgb, var(--col) 18%, transparent);
}
.sb__text {
  font-size: var(--fs-12);
  font-weight: 500;
  white-space: nowrap;
  color: var(--col);
}
</style>
